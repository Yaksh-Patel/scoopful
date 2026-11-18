# Health conditions and medical reports: scoping draft (2026-11-14)

> Yaksh: "can we explore on adding something around existing conditions or illness like diabetes or high or low BP?
> also something around uploading recent blood reports or any kind of medical reports to keep our own data parsed and
> synced and accordingly provide cap or limit some kind of food consumptions (like mark them or highlight them if logged
> in a meal that avoid these in future kinda) or have tally of unhealthy food x times this week kind."

Draft for review. No plan or chunks yet.

## The line we don't cross

Scoopful tracks food and shows how it compares with limits **you** set. It doesn't diagnose or prescribe, and it never
turns a lab value into a limit by itself. In practice:

- **Every limit is the user's.** A condition offers defaults from a named guideline (WHO, ICMR-NIN, AHA), each shown with
  its source. You confirm or change each one.
- **Lab values are your record.** The app shows the range printed on your own report and the trend over time. It never
  says "you have diabetes".
- **One line** on every screen that touches health: "Not medical advice: check limits with your doctor." Keeping it this
  way also keeps the app a wellness tracker rather than a medical device under India's device rules.

This is the same rule as the parser's ("the model never supplies a number"), applied to health.

## Reality check: what the data can support

| Need | Have it? | Notes |
|---|---|---|
| Free sugar | ✅ in the app | Already per food; some unknowns, shown as "–". |
| Carbs per meal | ✅ | Meals and sittings already exist (`Days.byMeal`, `Days.sittings`). |
| Fibre, cholesterol | ✅ | Cholesterol has known INDB gaps (dairy and mutton are unknown by decision). |
| Saturated fat | ⚠️ in INDB, not imported | `sfa_mg` is filled for all 1,014 dishes and looks plausible. It needs adding to the DB, with an audit like chunk 28. |
| **Sodium** | ❌ **not usable from INDB** | INDB leaves out the salt added in cooking: pickle shows 86 mg/100 g (real: ~1,500–3,000), butter chicken 26 mg. A daily sodium total would undercount about tenfold. USDA foods, packets and label photos do have real sodium. |
| Glycaemic index | ❌ | No source. Diabetes support uses carbs, sugar and fibre, never GI claims. |
| Fried foods | ✅ | `tools/fried_classes.csv` already classifies them. |
| Salty foods | ⚠️ needs a list | A curated class list like `fried_classes.csv`: pickles, papad, namkeen, chips, instant noodles, processed meat, sauces. |
| BP and glucose readings | ✅ via Health Connect | `BloodPressureRecord` and `BloodGlucoseRecord`, read the same way as weigh-ins. |
| Report photos | ✅ the tooling exists | ML Kit text recognition on the phone, plus a pure parser with a zero-wrong gate, as with nutrition labels (chunk 29). |

**The consequence for blood pressure:** it can't be "1,840 of 2,000 mg sodium today". It can be "salty foods 5 times
this week" plus real sodium for packets, which is honest and still useful.

## Agreed scope (Yaksh, 2026-11-18)

> "based on the ones checkboxed we just highlight wrong food when logged for the day and also accordingly track some
> macros around that illness if checkboxed"

A tick in About you does exactly two things: it **marks foods to watch** in the day's log, and it **adds that illness's
nutrients** to the day's figures. Weekly tallies, limits and caps, reports and lab values are left for later; they're
the ideas below.

| Ticked | Marked when logged | Tracked for the day | Data |
|---|---|---|---|
| Diabetes / prediabetes | **High sugar**: free sugar > 22.5 g per 100 g (sweets, sugary drinks) | free sugar, carbs, fibre | have all three |
| High BP | **Salty**: a curated list (pickle, papad, namkeen, chips, instant noodles, processed meat, sauces), plus packets with sodium > 600 mg per 100 g | salty items today (a count, not mg) | needs the list; INDB sodium can't be summed |
| High cholesterol | **High sat fat** (> 5 g per 100 g) or **fried** (`fried_classes.csv`) | saturated fat, cholesterol | sat fat needs importing from INDB |

**Decided 2026-11-18:**
- **Low BP is out.** No food rule applies to it.
- **Marks show on the confirmation chips too,** before saving. Yaksh will judge it in the UI and may ask for it to be removed.

- **Thresholds** are the UK front-of-pack "high" levels (verify at build time). They're fixed numbers in code, never
  the model's judgement.
- **Mark the food, not the amount.** It's per 100 g, so a spoon of pickle is still marked salty: it's the kind of food
  the tick is about.
- **Where it shows:** on the confirmation chips before saving, a small tag on the logged row ("High sugar"), the meal header ("2 to watch"), and the hero's
  extra rows (e.g. "Free sugar 34 g", "Salty items 3"). In the app's quiet ink and accent, never red, like everything
  past a target.
- **Wording:** "to watch", not "wrong". The food isn't wrong; it's worth noticing.
- **Not on the list:** thyroid, PCOS, kidney disease. No food rule we could apply honestly, and a box that does nothing
  would mislead.
- **Size:** about 2 chunks. (1) Data: import sat fat with an audit, the salty list, the threshold rules, tested on the
  real DB. (2) About you page, tags on rows and meals, the day's extra figures, AVD checks.

## Ideas

### Start here: a checklist in About you (Yaksh, 2026-11-18)
- **One page, You → About you.** It holds the body details the target calculator already stores (sex, age, height,
  now inside Goals) and checkboxes for existing illnesses. It's optional, and onboarding can offer it as a skippable step.
- **Each tick says in one line what it turns on:**
  - **Diabetes or prediabetes:** sugar and carb flags, a weekly sweets count.
  - **High BP:** salty flags, a weekly salty count.
  - **High cholesterol:** saturated-fat and fried flags.
  - **Low BP:** the water card nudge only.
  - **Thyroid, PCOS, kidney disease:** noted only, with "No food limits set by the app, check with your doctor".
- **A tick that changes nothing is pointless,** so each condition's flags and tally (B–D below) come with it. Suggested
  limits are shown to accept or change, never applied silently.
- **No reports, Health Connect or sodium research needed** for this step. Reports and lab values (E–F) become optional
  later phases.

### A. Conditions (You → Health)
Pick any of: **diabetes or prediabetes**, **high BP**, **high cholesterol**, and possibly **low BP** (see the open
questions). Each condition only switches on its watch-list and suggested limits; nothing else changes.

| Condition | Watches | Suggested starting limits (verify at build time) |
|---|---|---|
| Diabetes / prediabetes | free sugar, carbs per meal, fibre | free sugar < 5–10% of kcal (WHO); carbs per meal: you set it (often 45–60 g); fibre ≥ 25–30 g |
| High BP | salty-food count, packet sodium, fried count | salty foods ≤ N a week (you set N); WHO salt < 5 g a day, shown as a note, not tracked |
| High cholesterol | saturated fat, cholesterol, fried count, fibre | saturated fat < 6–10% of kcal (AHA / WHO); cholesterol limit (already exists) |
| Low BP | water, skipped meals | Few food rules apply; mostly fluids and regular meals. Maybe only the water card. |

### B. Limits on Today
New limit rows beside the existing fibre and cholesterol row, in the same quiet style (no red): "free sugar 18 of 25 g",
"saturated fat 9 of 16 g", "carbs this meal 62 g (your cap 50)". They're built on the existing `Goal` machinery, which
already handles a cholesterol limit.

### C. Flags on foods and meals
- **Computed from numbers, never by the model.** A food is "high sugar", "high saturated fat" or "salty" by fixed
  per-100 g thresholds (UK front-of-pack traffic lights: sugars > 22.5 g, saturated fat > 5 g, salt > 1.5 g, or the
  salty class list).
- **Shown only for your conditions.** Someone tracking diabetes sees sugar flags, not salt flags.
- **Where:** a small tag on the confirmation chip *before* saving ("Gulab jamun · high sugar"), on the logged row, and on
  the meal header ("this meal: 2 flagged").
- **My avoid list:** mark any food "avoid" (doctor's advice, an allergy, your own choice). It's always flagged when you
  log it, whatever the numbers. The most direct answer to "highlight them in future".

### D. Weekly tally
A card on History, and optionally on Today: "This week: fried 4×, sweets 3×, salty 6×, avoid-list 1×", with caps you set
("fried ≤ 2 a week") as tracks that fill, never red. It counts sittings (one sitting with two fried items is one time),
using the chunk 41 grouping. A 4-week trend shows whether it's going down.

### E. Lab values
- **Manual entry:** HbA1c, fasting and post-meal glucose, total cholesterol, LDL, HDL, triglycerides, uric acid,
  creatinine, TSH, vitamin D and B12, haemoglobin. Value, unit, date, and the report's own reference range.
- **Health Connect:** BP and glucose readings from your monitor or glucometer app, read in like weigh-ins.
- **History:** one small chart per test, like the weight chart, marked with the report's own range.
- **Stored** in the log DB, so they go into backup and CSV export. Never anywhere else.

### F. Reports: photo or PDF in, values out
- **How:** photo or PDF → on-phone text recognition → a pure parser that knows the common Indian lab formats (Thyrocare,
  Dr Lal PathLabs, SRL, Metropolis, hospital labs): test-name aliases, units, value, range.
- **Zero-wrong rule, as with labels:** a value it doubts is left empty with a hint, never guessed. You review every value
  before it's saved.
- **Cloud help only by choice:** sending report text to a cloud model for a messy layout is off by default. If you turn
  it on, the model only copies printed numbers into fields (the translator rule) and never interprets them.
- **The eval set has to be real reports, which are medical data.** It lives in `~/.thali/reports/` (outside the repo),
  like the keys. It never goes in git.

### G. Out of scope
- Medicine–food interactions.
- Kidney diets (potassium, phosphorus): too medical.
- Glycaemic index.
- Insulin or carb-ratio dosing.
- Any "risk score".
- Diagnosis from lab values.

## Privacy
- **Everything stays on the phone,** as now. "Synced" means Health Connect and your own backups, not a server.
- **Backups:** they'd now hold health data. I'd add optional password encryption for the backup zip in the same phase.

## Rough phasing (about 5 chunks)
0. **About you:** the page with body details and the illness checklist. It's folded into chunk 2 below if that's simpler.
1. **Data:** import saturated fat with an audit, a curated salty-class list, packet sodium kept where we have it, free
   sugar coverage checked.
2. **Conditions and limits:** You → Health; limit rows on Today; flags on chips, rows and meals; the avoid list.
3. **Weekly tally:** the History card, caps, a 4-week trend.
4. **Lab values:** manual entry, charts, Health Connect BP and glucose, optional backup encryption.
5. **Report reading:** photo or PDF to values, the zero-wrong gate on your real reports kept outside the repo.

Phases 1–3 deliver the "mark it, cap it, count it" part without any reports. Phases 4–5 are separate and can wait.

## Open questions for Yaksh
1. **Conditions:** keep it to diabetes, high BP and high cholesterol to start? Low BP has little food logic. Thyroid and
   PCOS were also on my list but have no clear food limits.
2. **Blood pressure without sodium totals:** is a weekly salty-food count plus real sodium for packets enough?
   Estimating added salt per dish class (like `portions.csv`) is possible but would be our own guess.
3. **Flags before saving:** should the confirmation chip show "high sugar" while you're logging, or only afterwards on the
   row and in the weekly tally? Before is more useful; some people find it naggy.
4. **Reports:** do you have 3–5 of your own reports (any lab) to build and test the parser on? They'd stay on your Mac.
5. **Cloud parsing of reports:** never, or opt-in?
6. **Backup encryption:** worth adding once health data is in backups?
