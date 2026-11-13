# Next-meal suggestions: scope

> Draft, 2026-11-13. Not in PLAN.md yet. Open decisions are at the bottom.

## The idea

A card that answers "what should I make for the next meal?" from Scoopful's own log. It suggests a whole
combination (rajma + chawal + salad), not a single food. It rotates: the suggestion is whatever you haven't
had for the longest, so you get through your whole repertoire before anything comes back. Nothing you
ate in the last few days ever shows up.

It suggests, it doesn't count. No LLM is involved, so the "translator, not a knowledge base" rule isn't touched.
Every number on the card comes from the entries' saved figures.

## What the log already has

- `entries`: day, `logged_at`, food code and name, amount, saved nutrients, and the sentence typed (`input`).
- Meal slot is **inferred from time** (`Days.meal`: before 12 is morning, 12 to 16 is afternoon, 16 onwards
  is evening). There is no meal column.
- Today already shows the daily numbers (hero ring, macros, fibre/cholesterol, water) and the quick chips
  ("Same as yesterday's lunch" plus usual foods). Usuals rank by **frequency**, which is the opposite of
  this feature. Both can stay: usuals help you log fast, and suggestions help you decide what to cook.

## Settled by the dry run (chunk 36a, 2026-11-13, on a made-up log)

`tools/suggest_dryrun.py` is now the reference: the Kotlin engine copies its constants and rules. Report:
`suggestions-dryrun-fake.md` (made up by `tools/fake_log.py`, since no real log exists yet). These replace the draft
rules below wherever they differ:

- **Staple = on ≥ 40% of logged days *and* eaten with ≥ 5 different foods.** With days alone, poha (40% of days, eaten
  alone) sat right on the cutoff and would have stopped rotating. Roti, chai, rice and curd are each eaten with 14 to 26
  different foods, so they stay staples.
- **Pool: each dish eaten ≥ 2×, the combination ≥ 1×** (rule B). The draft rule, the same combination ≥ 2×, kept only 15 of
  31 lunches, because dal and sabzi get picked independently. Rule B still drops the one-off pizza and biryani.
- **Order by exact time since last eaten, oldest first.** Whole-day buckets with "eaten more often" as a tie-break picked
  thepla again before chilla had come round, which broke the rotation. Nutrition fit only decides when the top two are
  within 12 h of each other: 13 of 63 picks in the simulation. On an exact tie, such as two lunches with the same
  dal, the next-newest dish decides. That took lunch from 8 to 14 different meals in 21 days.
- **The 3 suggestions share no dish.** Before, dinner #2 and #3 were both chole.
- **A plate counts as its parts** (`composite_parts`), so the Rajma chawal plate and rajma + rice are the same rajma.
- **A late lunch goes back to lunch.** A meal logged 16:00–16:59 on a day with no lunch counts as lunch, not dinner.
- **Batch-logged days** (≥ 7 items in one sitting) count toward freshness but are never suggested.
- **Result:** following every pick for 21 days, no slot repeated a meal within 7 meals (breakfast, the full pool of 8,
  went through all of them first). No dish came back within 3 days, across all slots. Lunch and dinner come back to a dish sooner
  than their pool size suggests, because dishes are shared across meals (chole at lunch blocks chole at dinner). That
  is the per-dish rule working as intended.

**Still open, real log only:** whether you batch-log, where the staple and blob cutoffs should sit, and how many weeks
of real logging it takes before the card has enough to show. When there's a real export, re-run the script on it.

**Idea for later:** lunch combinations only come from pairs you've already had. A "build a lunch" option could pair the
stalest dal with the stalest sabzi, even if you've never eaten them together.

## The engine, draft (pure Kotlin, `log/Suggestions.kt`, JVM-tested like `Recents`/`Repeats`)

**1. Split the log into meals.** Within a slot, entries less than about 60 min apart count as one eating
occasion. The evening slot holds both 5 p.m. chai and the 9 p.m. dinner, and this gap splits them. A slot's
main meal is its biggest occasion by kcal. Anything under about 250 kcal, or drinks alone, is a snack and
never becomes a suggestion.

**2. Separate staples from dishes.** A staple is a food logged on ≥ 40% of logged days, such as roti, rice, chai or
curd. The cutoff is worked out from each user's own log, with no hand-written list. Staples appear on the card
but don't count toward variety. Small sides under 10% of the meal's kcal, like achar or chutney, are left out
too. What's left is the meal's **signature**, for example {rajma} or {dal tadka, bhindi}.

**3. The pool.** It holds signatures eaten in that slot in the last 120 days, **at least twice**. A one-off
restaurant meal or a wedding isn't something you'd cook. Home recipes (My foods with a recipe) count from the first time.

**4. Rotation, which is the core rule.** A signature's *freshness* is the number of meals since **any** of its dishes
was last eaten, across every slot. The suggestion is the freshest signature. That is least-recently-eaten order, and
it cycles through the whole pool before repeating ("max meals passed").
- Freshness is counted **per dish**, not per combination. With rajma-chawal at Monday's lunch, "rajma + roti" on Tuesday
  is still stale.
- Hard floor: a dish eaten in the last ~3 days of meals is never suggested. If the whole pool is inside that window,
  the card shows the oldest one anyway and says so.
- Ties go to the dish eaten more often (a favourite before a twice-only), then to nutrition fit (see below).

**5. What it shows.** One main pick plus 2 alternatives, each with a reason ("last had 23 days ago") and its kcal and protein
from last time.

Why not ML or collaborative filtering: there is one user with a few hundred meals. A rule you can explain beats a model at that size. It also
works offline, runs instantly and is easy to test.

## Which meal is "next"

The next slot today with no main meal logged yet. After dinner is logged, it's tomorrow's breakfast. A small
Breakfast · Lunch · Dinner switch on the card lets you plan dinner at noon.

## Actions

- **Ate this:** logs the whole combination at last time's amounts into that slot, using the same path as
  "Same as yesterday's lunch". You can correct it in ≤ 2 taps (non-negotiable 5).
- **Another:** shows the next alternative.
- **Not today:** skips it for this meal only.
- **Don't suggest:** hides that signature for good. Undo lives in You.

## Nutrition fit (optional)

Among fresh candidates, prefer the one that fits what's left of today, for example more protein when protein is behind.
Freshness always comes first, and this only breaks ties.

## Cold start

The pool needs roughly **3 weeks of logged lunches and dinners** before it has ~8 combinations worth rotating. Before that,
the card hides or says "log a couple of weeks of meals and suggestions start here".

## Risks (check before building)

1. **Batch logging.** If meals get logged at night, everything lands in the evening slot and step 1 can't split
   them. This is the biggest unknown, and only your real log can answer it.
2. **One dish, many codes.** "dal tadka", "dal fry" and "ghar ki dal" (a My food) count as three different dishes, so
   rotation could suggest dal fry the day after dal tadka. v1 accepts this. Later, group them by family.
3. **Staple cutoff misfires.** A dal eaten on 45% of days would become a "staple" and drop out of rotation.
   Tune the cutoff on the real log.
4. **How much real history exists.** Unknown. It sets whether the card is useful on day one.

## Proposed chunks (risk-first)

- **36a, dry run (`sonnet`, ~1 h).** A Python script over a CSV export of your real log (You → Backup & export).
  It prints the meals it found, the staples, the pool and a week of suggestions. You read it and say whether
  they feel right. Nothing goes into the app until they do. This settles risks 1, 3 and 4.
- **36, engine (`sonnet`, rules check on `opus`).** `log/Suggestions.kt` with JVM tests on hand-built logs, plus a
  test on the exported real log.
- **37, card (`opus` for the design, `sonnet` to build).** Card, actions, dismiss memory and the slot switch, checked
  on the AVD with `tools/seed_emulator.py` (it needs a seed with a few weeks of varied meals).

## Out of scope for v1

- New dishes you've never logged, whether LLM ideas or composite plates. Ideas from the model would make it the source of what to eat. Revisit later, clearly labelled as ideas.
- Pantry or ingredient awareness, recipes and cooking steps, a weekly planner, and cooking for several people.
- A widget line. It's easy after 37.

## Decided (Yaksh, 2026-11-13)

1. **A card on Today**, below the hero ring, on today only. No new tab.
2. **Variety per dish.** Staples never block.
3. **"Ate this" logs in one tap**, at last time's amounts.
4. **Nutrition fit is on, as a tie-breaker only.**

In PLAN.md as chunks 36a, 36 and 37.
