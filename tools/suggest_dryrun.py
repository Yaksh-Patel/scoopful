"""Next-meal suggestions dry run (chunk 36a): the rules in docs/brainstorming/next-meal-suggestions.md, run over a
log export, printed as a Markdown report. The Kotlin engine (chunk 36, log/Suggestions.kt) copies whatever this
settles on, so a rule changes here first.

    python3 -I tools/suggest_dryrun.py app/src/main/assets/thali-foods.db LOG.csv [NOW] > report.md
    python3 -I tools/suggest_dryrun.py ... --codes > expected.json   # picks as food codes, for SuggestionsParityTest

LOG.csv is You → Backup & export → CSV (backup/LogCsv.kt), or tools/fake_log.py's output. NOW (ISO, e.g.
2026-11-13T07:30) defaults to 07:30 the day after the last entry.
"""
import csv, json, sqlite3, sys, datetime as dt
from collections import Counter, defaultdict

GAP = dt.timedelta(minutes=60)    # entries further apart than this in one slot are separate eating occasions
MEAL_KCAL = 150                   # a slot's biggest occasion is a meal from here up; below, a snack
STAPLE_SHARE = 0.40               # on at least this share of logged days...
STAPLE_COMPANIONS = 5             # ...and eaten alongside this many different foods: a staple (roti, chai), never
                                  # counts for variety. Poha most mornings, eaten alone, stays a dish.
NEAR = dt.timedelta(hours=12)     # two picks this close in freshness are a tie: only then does nutrition fit decide
SIDE_SHARE = 0.10                 # under this share of the meal's kcal: a side (achar, salad), not part of the dish
BLOB_ITEMS = 7                    # an occasion this big is a whole day typed at once: kept for freshness only
WINDOW = dt.timedelta(days=120)
FLOOR = dt.timedelta(days=3)      # a dish eaten this recently is never suggested
SLOTS = ["breakfast", "lunch", "dinner"]

CODES = "--codes" in sys.argv
args = [a for a in sys.argv[1:] if a != "--codes"]
foods_db, log_csv = args[0], args[1]
db = sqlite3.connect(foods_db)
PARTS = defaultdict(list)
for comp, part in db.execute("select composite_code, part_code from composite_parts order by composite_code, seq"):
    PARTS[comp].append(part)
NAMES = dict(db.execute("select food_code, name from foods"))


def short(code, logged=None):
    n = logged or NAMES.get(code, code)
    return n.split("(")[0].split("/")[0].strip()


def slot_of(t):
    return "breakfast" if 4 <= t.hour < 12 else "lunch" if t.hour < 16 else "dinner"


def dishes(code):
    """A plate counts as its parts, so the Rajma chawal plate and rajma curry + rice are the same rajma."""
    return PARTS.get(code, [code])


# ---- read ----
entries = []
with open(log_csv, newline="") as fh:
    for r in csv.DictReader(fh):
        day = dt.date.fromisoformat(r["date"])
        t = dt.time.fromisoformat(r["time"])
        when = dt.datetime.combine(day + dt.timedelta(days=1) if t.hour < 4 else day, t)
        entries.append(dict(day=day, at=when, code=r["food_code"], name=r["food"], kcal=float(r["kcal"] or 0),
                            protein=float(r["protein_g"] or 0)))
entries.sort(key=lambda e: e["at"])
NAMES.update({e["code"]: e["name"] for e in entries if e["code"] not in NAMES})
NOW = dt.datetime.fromisoformat(args[2]) if len(args) > 2 else \
    dt.datetime.combine(entries[-1]["day"] + dt.timedelta(days=1), dt.time(7, 30))


# ---- the rules ----
def occasions(es):
    """(day, slot) → eating occasions, each a list of entries; split where the gap is over GAP."""
    out = defaultdict(list)
    for e in es:
        key = (e["day"], slot_of(e["at"]))
        occ = out[key]
        if occ and e["at"] - occ[-1][-1]["at"] <= GAP:
            occ[-1].append(e)
        else:
            occ.append([e])
    return out


def main_meals(es):
    """One meal per (day, slot): the biggest occasion, if it's a meal. Blobs are flagged, not dropped."""
    occ_map = occasions(es)
    kcal_of = lambda o: sum(e["kcal"] for e in o)
    moved = set()
    for (day, slot), occs in list(occ_map.items()):
        # Lunch logged 16:00-16:59 lands in the evening (Days.meal); with no lunch that day, it was lunch.
        if slot == "dinner" and (day, "lunch") not in occ_map and occs[0][0]["at"].hour == 16 \
                and kcal_of(occs[0]) >= MEAL_KCAL:
            occ_map[(day, "lunch")] = [occs.pop(0)]
            moved.add(day)
            if not occs:
                del occ_map[(day, slot)]
    meals = []
    for (day, slot), occs in occ_map.items():
        occ = max(occs, key=kcal_of)
        kcal = kcal_of(occ)
        if kcal >= MEAL_KCAL:
            meals.append(dict(day=day, slot=slot, at=occ[0]["at"], items=occ, kcal=kcal,
                              protein=sum(e["protein"] for e in occ), blob=len(occ) >= BLOB_ITEMS,
                              moved=slot == "lunch" and day in moved))
    return sorted(meals, key=lambda m: m["at"])


def shares(es, meals):
    """food → (share of logged days it's on, how many different foods it was eaten with in a meal)."""
    days = {e["day"] for e in es}
    on, withs = defaultdict(set), defaultdict(set)
    for e in es:
        for c in dishes(e["code"]):
            on[c].add(e["day"])
    for m in meals:
        if m["blob"]:
            continue
        codes = {c for e in m["items"] for c in dishes(e["code"])}
        for c in codes:
            withs[c] |= codes - {c}
    return {c: (len(ds) / len(days), len(withs[c])) for c, ds in on.items()}


def staples(es, meals):
    return {c: s for c, (s, n) in shares(es, meals).items() if s >= STAPLE_SHARE and n >= STAPLE_COMPANIONS}


def signature(meal, staple):
    sig = set()
    for e in meal["items"]:
        if meal["kcal"] and e["kcal"] / meal["kcal"] < SIDE_SHARE:
            continue
        sig |= {c for c in dishes(e["code"]) if c not in staple}
    return frozenset(sig)


class Engine:
    """Everything the suggestion needs, from the history before `now`."""

    def __init__(self, es, now, pool_rule="B"):
        self.now = now
        es = [e for e in es if now - WINDOW <= e["at"] < now]
        self.meals = main_meals(es)
        self.staple = staples(es, self.meals)
        self.last = {}                                   # dish → last eaten, any slot, any occasion
        self.eaten = Counter()                           # dish → meals it was in
        for e in es:
            for c in dishes(e["code"]):
                self.last[c] = max(self.last.get(c, e["at"]), e["at"])
        self.by_slot = defaultdict(lambda: defaultdict(list))   # slot → signature → meals
        for m in self.meals:
            for c in {c for e in m["items"] for c in dishes(e["code"])}:
                self.eaten[c] += 1
            if m["blob"]:
                continue
            sig = signature(m, self.staple)
            if sig:
                self.by_slot[m["slot"]][sig].append(m)
        self.pool_rule = pool_rule

    def pool(self, slot):
        out = {}
        for sig, ms in self.by_slot[slot].items():
            recipe = any(c.startswith("MY:") for c in sig)
            ok = len(ms) >= 2 if self.pool_rule == "A" else all(self.eaten[c] >= 2 for c in sig)
            if ok or recipe:
                out[sig] = ms
        return out

    def stale(self, sig):
        return min(self.now - self.last[c] for c in sig)

    def suggest(self, slot, n=3):
        cands = []
        for sig, ms in self.pool(slot).items():
            s = self.stale(sig)
            cands.append(dict(sig=sig, stale=s, days=s.days, count=len(ms), last=ms[-1]))
        fresh = [c for c in cands if c["stale"] >= FLOOR]
        floor_hit = not fresh and bool(cands)
        # Oldest first by its newest dish (the whole pool rotates); on a tie (two lunches with the same dal), by the
        # next-newest dish, and so on. Suggestions.kt's byAge.
        ranked = sorted(fresh or cands, key=lambda c: sorted((self.last[d] for d in c["sig"]), reverse=True))
        ties = sum(1 for a, b in zip(ranked, ranked[1:]) if a["stale"] - b["stale"] < NEAR)
        picks = []                                                    # alternatives share no dish with a pick
        for c in ranked:
            if all(not (c["sig"] & p["sig"]) for p in picks):
                picks.append(c)
            if len(picks) == n:
                break
        top_tie = len(ranked) > 1 and ranked[0]["stale"] - ranked[1]["stale"] < NEAR
        return picks, dict(pool=len(cands), fresh=len(fresh), floor_hit=floor_hit, near_ties=ties, top_tie=top_tie)


def show(meal):
    return " + ".join(short(e["code"], e["name"]) for e in meal["items"])


def sig_names(sig):
    return ", ".join(sorted(short(c) for c in sig))


# ---- report ----
if CODES:
    eng = Engine(entries, NOW)
    out = {"now": NOW.isoformat(timespec="minutes"), "slots": {}}
    for s in SLOTS:
        top, info = eng.suggest(s)
        out["slots"][s] = {"pool": info["pool"], "picks": [sorted(c["sig"]) for c in top],
                           "days": [c["days"] for c in top]}
    sim, seq = list(entries), defaultdict(list)
    for i in range(21):
        day = NOW.date() + dt.timedelta(days=i)
        for s, hm in zip(SLOTS, [(8, 30), (13, 30), (20, 30)]):
            when = dt.datetime.combine(day, dt.time(*hm))
            top, _ = Engine(sim, when).suggest(s, n=1)
            if top:
                seq[s].append(sorted(top[0]["sig"]))
                sim += [dict(e, day=day, at=when) for e in top[0]["last"]["items"]]
    for s in SLOTS:
        out["slots"][s]["simulation"] = seq[s]
    print(json.dumps(out, indent=1))
    sys.exit()
p = print
days = sorted({e["day"] for e in entries})
span = (days[-1] - days[0]).days + 1
p(f"# Suggestions dry run\n\nLog: `{log_csv.split('/')[-1]}`, {len(entries)} items on {len(days)} logged days "
  f"of {span} ({days[0]} to {days[-1]}). Now: {NOW:%Y-%m-%d %H:%M}.\n")

eng = Engine(entries, NOW)
p("## 1. Meals found\n")
by = Counter(m["slot"] for m in eng.meals)
p(f"Main meals: breakfast {by['breakfast']}, lunch {by['lunch']}, dinner {by['dinner']}. "
  f"Snack occasions dropped: {sum(len(o) - 1 for o in occasions(entries).values())}.\n")
blobs = [m for m in eng.meals if m["blob"]]
p(f"**Batch-logged blobs** (≥{BLOB_ITEMS} items in one occasion, kept for freshness, never suggested): {len(blobs)}")
for m in blobs:
    p(f"- {m['day']} {m['slot']} at {m['at']:%H:%M}: {len(m['items'])} items, {m['kcal']:.0f} kcal")
late = [m for m in eng.meals if m["moved"]]
p(f"\n**Late lunches moved back to lunch** (logged 16:00–16:59, no lunch that day): {len(late)}")
for m in late:
    p(f"- {m['day']} {m['at']:%H:%M}: {show(m)}")

p("\n## 2. Staples (never count for variety)\n")
sh = shares([e for e in entries if e["at"] < NOW], eng.meals)
p(f"Staple = on ≥{STAPLE_SHARE:.0%} of logged days **and** eaten with ≥{STAPLE_COMPANIONS} different foods.\n")
p("| food | days | eaten with | staple? |\n|---|---|---|---|")
for c, (s, n) in sorted(sh.items(), key=lambda x: -x[1][0]):
    if s >= 0.25:
        p(f"| {short(c)} | {s:.0%} | {n} | {'yes' if c in eng.staple else 'no'} |")

p("\n## 3. The pool per slot\n")
p("| slot | signatures seen | rule A: same combo ≥2× | rule B: combo ≥1×, each dish ≥2× | dropped by B |")
p("|---|---|---|---|---|")
engA = Engine(entries, NOW, "A")
for s in SLOTS:
    seen = eng.by_slot[s]
    dropped = [sig for sig in seen if sig not in eng.pool(s)]
    p(f"| {s} | {len(seen)} | {len(engA.pool(s))} | {len(eng.pool(s))} | "
      f"{'; '.join(sig_names(x) for x in dropped) or '–'} |")

p("\n## 4. Suggestions right now\n")
for s in SLOTS:
    top, info = eng.suggest(s)
    p(f"**{s.title()}** (pool {info['pool']}, {info['fresh']} outside the {FLOOR.days}-day floor"
      f"{', floor hit: showing the oldest anyway' if info['floor_hit'] else ''}):")
    for i, c in enumerate(top, 1):
        m = c["last"]
        p(f"{i}. {show(m)}: last had {c['days']} days ago, {c['count']}× in {s}, "
          f"{m['kcal']:.0f} kcal / {m['protein']:.0f} g protein last time")
    p("")

p("## 5. Backtest: the last 7 logged days\n")
p("What it would have suggested before each meal, against what was eaten. ✓ = eaten was in the top 3.\n")
p("| day | slot | suggested (top 3) | eaten | eaten's newest dish was |")
p("|---|---|---|---|---|")
hits = total = 0
for m in [m for m in main_meals(entries) if m["day"] >= days[-7]]:
    e2 = Engine(entries, m["at"])
    top, _ = e2.suggest(m["slot"])
    sig = signature(m, e2.staple)
    hit = any(c["sig"] == sig for c in top)
    hits += hit; total += 1
    newest = e2.stale(sig).days if sig and all(c in e2.last for c in sig) else None
    p(f"| {m['day']} | {m['slot']} | {' / '.join(sig_names(c['sig']) for c in top)} | {show(m)} {'✓' if hit else ''} | "
      f"{'new' if newest is None else f'{newest} d ago'} |")
p(f"\nTop-3 hit rate: {hits}/{total}. Low is expected and fine: the point is to suggest what you *haven't* "
  f"been eating, not to predict what you will.\n")

p("## 6. Forward simulation: 21 days of following every top pick\n")
sim, t = list(entries), NOW.date()
tie_top = picks_n = 0
seq = defaultdict(list)
for i in range(21):
    day = t + dt.timedelta(days=i)
    for s, hm in zip(SLOTS, [(8, 30), (13, 30), (20, 30)]):
        when = dt.datetime.combine(day, dt.time(*hm))
        e3 = Engine(sim, when)
        top, info = e3.suggest(s, n=1)
        if not top:
            continue
        pickd = top[0]
        seq[s].append((day, pickd["sig"], pickd["days"], info["floor_hit"]))
        tie_top += info["top_tie"]; picks_n += 1
        for e in pickd["last"]["items"]:
            sim.append(dict(e, day=day, at=when))
for s in SLOTS:
    run = seq[s]
    sigs = [x[1] for x in run]
    first_repeat = next((i for i, x in enumerate(sigs) if x in sigs[:i]), None)
    pool = len(Engine(entries, NOW).pool(s))
    gaps = [x[2] for x in run]
    p(f"**{s.title()}**: {len(set(sigs))} different in {len(run)} meals (pool {pool}); "
      f"first repeat at meal {'none' if first_repeat is None else first_repeat + 1}; "
      f"freshness at pick: min {min(gaps)} d, median {sorted(gaps)[len(gaps)//2]} d; "
      f"floor hits {sum(x[3] for x in run)}.")
    p("  " + " → ".join(sig_names(x) for x in sigs[:10]) + (" → …" if len(sigs) > 10 else ""))
    p("")

# a dish-level check across slots: how close together did any non-staple dish land?
last_seen, closest = {}, []
events = sorted((d, s, c) for s in SLOTS for d, sig, _, _ in seq[s] for c in sig)
for d, s, c in events:
    if c in last_seen and (d - last_seen[c]).days < FLOOR.days:
        closest.append(f"{short(c)} on {last_seen[c]} and {d}")
    last_seen[c] = d
p(f"Top pick within {NEAR.seconds // 3600} h of the runner-up (the only time nutrition fit would decide): "
  f"{tie_top} of {picks_n} picks.\n")
p(f"Same dish within {FLOOR.days} days anywhere in the simulation: {len(closest)}"
  + ("" if not closest else " (" + "; ".join(closest[:8]) + ")"))
