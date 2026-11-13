"""A made-up 8-week household log in the app's CSV export format (backup/LogCsv.kt), for the next-meal
suggestions dry run (chunk 36a) while no real log exists. Never a stand-in for real data: it only shows the
rules doing what they say, and its habits are guesses.

    python3 -I tools/fake_log.py app/src/main/assets/thali-foods.db OUT.csv

What it holds on purpose, so the dry run meets each risk in docs/brainstorming/next-meal-suggestions.md:
- staples: chai most mornings and evenings, roti at most lunches and dinners, rice often
- dal and sabzi chosen independently at lunch (most dal+sabzi pairs happen once)
- leftovers: last night's main as today's lunch sabzi, about 1 in 4 weekdays
- one dish under two codes: rajma as the Rajma chawal plate and as rajma curry + rice
- a home recipe (MY:1 "Ghar ki dal"), a one-off restaurant pizza, unlogged days and skipped lunches
- 3 batch-logged days (the whole day typed at 22:40) and some lunches logged after 16:00
"""
import csv, random, sqlite3, sys, datetime as dt

foods_db, out = sys.argv[1], sys.argv[2]
db = sqlite3.connect(foods_db)
random.seed(36)

# Plates have no figures of their own (the app sums their parts); rough fixed ones here: kcal, P, C, F per plate.
PLATES = {"CMP:rajma_chawal": (430, 14, 72, 9), "CMP:chole_bhature": (720, 18, 80, 36),
          "CMP:kadhi_chawal": (390, 10, 62, 11), "CMP:pav_bhaji": (520, 12, 70, 21)}
MY = {"MY:1": ("Ghar ki dal", 90, 5.0, 12.0, 2.5, None, 2.0, None)}


def food(code):
    if code in MY:
        return MY[code]
    r = db.execute("select name,energy_kcal,protein_g,carb_g,fat_g,freesugar_g,fibre_g,cholesterol_mg "
                   "from foods where food_code=?", (code,)).fetchone()
    assert r, code
    return r


CHAI, BISCUIT, SAMOSA = ("ASC001", 1, "cup", 150), ("ASC448", 2, "piece", 20), ("ASC361", 1, "piece", 60)
RICE, CURD, ACHAR = ("ASC113", 1, "katori", 150), ("USDA:171284", 1, "katori", 100), ("ASC507", 1, "teaspoon", 8)
def roti(n): return ("ASC096", n, "piece", 40 * n)
def katori(code, g=150): return (code, 1, "katori", g)


BREAKFAST = [([katori("BFP045")], 3), ([katori("BFP039")], 2), ([("ASC144", 3, "piece", 120), katori("ASC167")], 1.5),
             ([("ASC097", 2, "piece", 160), CURD], 1.5), ([("OSR100", 2, "piece", 150)], 1), ([("OSR104", 2, "piece", 80)], 1)]
WEEKEND_BREAKFAST = [[("ASC146", 1, "piece", 160)], [("ASC105", 2, "piece", 180), CURD], [katori("BFP045")]]
DALS = ["BFP172", "ASC151", "ASC155", "OSR142", "ASC157", "MY:1"]
SABZIS = ["BFP269", "ASC171", "ASC173", "ASC190", "ASC177", "BFP284", "ASC178"]
WEEKEND_LUNCH = [[("CMP:rajma_chawal", 1, "plate", 400)], [("CMP:chole_bhature", 1, "plate", 330)],
                 [("CMP:kadhi_chawal", 1, "plate", 400)], [("CMP:pav_bhaji", 1, "plate", 330)],
                 [("ASC123", 1, "plate", 250), katori("ASC277", 100)]]
# (main, how it's eaten, weight)
DINNER = [("ASC215", "roti", 2), ("ASC195", "roti", 1.5), ("ASC165", "rice", 1.5), ("ASC162", "roti", 1.5),
          ("ASC487", "curd", 1), ("ASC214", "roti", 1), ("ASC221", "roti", 1), ("ASC187", "roti", 1),
          ("ASC168", "rice", 1), ("BFP205", "roti", 1)]

BATCH_DAYS = {dt.date(2026, 10, 3), dt.date(2026, 10, 17), dt.date(2026, 11, 5)}
PIZZA_DAY = dt.date(2026, 10, 10)


def pick(weighted):
    return random.choices([x for x, _ in weighted], [w for _, w in weighted])[0]


def at(d, h0, h1):
    m = random.randint(h0 * 60, h1 * 60)
    return dt.datetime.combine(d, dt.time(m // 60, m % 60))


def meal_name(t):
    return "breakfast" if 4 <= t.hour < 12 else "lunch" if t.hour < 16 else "dinner"


def num(x):
    return "" if x is None else f"{x:.2f}".rstrip("0").rstrip(".")


rows, last_dinner = [], None
d = dt.date(2026, 9, 15)
while d <= dt.date(2026, 11, 12):
    weekend = d.weekday() >= 5
    if random.random() < 0.07:                       # unlogged day
        d += dt.timedelta(days=1); last_dinner = None; continue
    meals = []                                       # (time, items)
    b = random.choice(WEEKEND_BREAKFAST) if weekend else pick(BREAKFAST)
    meals.append((at(d, 8, 9), ([CHAI] if random.random() < 0.9 else []) + b))
    if random.random() > 0.08:                       # lunch skipped / not logged
        if weekend:
            lunch = list(random.choice(WEEKEND_LUNCH))
        else:
            sabzi = last_dinner if last_dinner and random.random() < 0.25 else random.choice(SABZIS)
            lunch = [roti(3), katori(random.choice(DALS)), katori(sabzi, 100)]
            if random.random() < 0.4: lunch.append(RICE)
            if random.random() < 0.3: lunch.append(CURD)
            if random.random() < 0.3: lunch.append(ACHAR)
        t = at(d, 16, 16) + dt.timedelta(minutes=random.randint(5, 50)) if random.random() < 0.06 else at(d, 13, 14)
        meals.append((t, lunch))
    if random.random() < 0.7:
        meals.append((at(d, 17, 17), [CHAI, BISCUIT]))
    elif random.random() < 0.3:
        meals.append((at(d, 17, 17), [CHAI, SAMOSA]))
    if d == PIZZA_DAY:
        dinner, last_dinner = [("BFP122", 2, "slice", 250)], None
    else:
        main, how = pick([((m, h), w) for m, h, w in DINNER])
        dinner = [katori(main)] + {"roti": [roti(random.choice([2, 3]))], "rice": [RICE], "curd": [CURD]}[how]
        if random.random() < 0.2: dinner.append(katori(random.choice(DALS)))
        last_dinner = main
    meals.append((at(d, 20, 21), dinner))

    for i, (t, items) in enumerate(meals):
        if d in BATCH_DAYS:
            t = dt.datetime.combine(d, dt.time(22, 40 + i))
        typed = ", ".join(f"{q} {food(c)[0].split('(')[0].strip().lower()}" for c, q, _, _ in items)
        for code, q, unit, g in items:
            if code in PLATES:
                name = db.execute("select name from foods where food_code=?", (code,)).fetchone()[0]
                kcal, p, c, f = PLATES[code]; sug = fib = chol = None
            else:
                name, *n = food(code)
                k = g / 100
                kcal, p, c, f, sug, fib, chol = [None if x is None else x * k for x in n]
            rows.append([d.isoformat(), t.time().isoformat(timespec="seconds"), meal_name(t), name, num(q), unit,
                         num(g), num(kcal), num(p), num(c), num(f), num(sug), num(fib), num(chol), code,
                         name.split("(")[0].strip().lower(), typed])
    d += dt.timedelta(days=1)

with open(out, "w", newline="") as fh:
    w = csv.writer(fh, lineterminator="\r\n")
    w.writerow(["date", "time", "meal", "food", "quantity", "unit", "grams", "kcal", "protein_g", "carbs_g", "fat_g",
                "free_sugar_g", "fibre_g", "cholesterol_mg", "food_code", "said", "typed"])
    w.writerows(rows)
print(len(rows), "entries")
