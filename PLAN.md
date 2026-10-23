# Work plan

Each chunk is one session. Start it, finish it, update `STATUS.md`, `/clear`.

---

## Why it's chunked this way

**Context size costs more than model choice.** Every turn re-sends the whole conversation, so a
four-hour session that has accumulated 200k tokens of context is paying that on *every message*.
A fresh session with a 50-line `CLAUDE.md` starts at nearly nothing.

So the ranked levers, most effective first:

1. **One chunk per session, then `/clear`.** Biggest win by a wide margin.
2. **Don't read what you don't need.** The brainstorming docs are ~900 lines; `CLAUDE.md` already
   carries the conclusions. Only open them when a chunk says to.
3. **Model choice.** Real, but secondary to the two above.
4. **`/compact` when a session genuinely must run long** — better than letting it grow unbounded.

Rough ordering risk-first: chunks 1 and 2 can each kill the project, so they come before any app
code. Find out cheaply.

## Model policy

Current models (API prices per million tokens, input / output — checked 2026-10-13):

| Model | Price | Use for |
|---|---|---|
| **Haiku 5.5** | $0.10 / $0.50 | Mechanical work — ETL scripts, data cleaning, boilerplate, file reorganisation, formatting. |
| **Sonnet 5.5** | $2 / $10 | **Default.** Almost all implementation: Compose screens, repositories, tests, integration. |
| **Opus 5.5** | $4 / $20 | Design decisions, prompt engineering, tricky debugging, reviewing something important. |
| ~~Opus 5~~ | $5 / $25 | Superseded — Opus 5.5 is the same tier, same feature set, 20% cheaper. Don't pick it. |
| Fable 5.1 | $10 / $50 | Not needed for this project. |

On a Claude subscription you aren't billed per token, but these ratios are still the best guide
to how fast each model burns the 5-hour window.

Two rules that matter more than the table:

- **Start cheap, escalate on friction.** Begin a chunk on its listed model; if you're 20 minutes
  in and going in circles, `/model opus` and re-state the problem. Escalating after a failure is
  cheaper than running everything on Opus in case.
- **Drop back down after.** Easy to escalate for one hard bug and then burn Opus on boilerplate
  for the next two hours.

---

# Phase A — Kill the project cheaply (do these first)

### Chunk 1 — Device + API spike · `sonnet` · ~1h
**Goal:** prove the Prompt API works on *your* phone before anything else is built.

- Bare Compose app, one hardcoded string: `"2 roti, dal tadka, aadha katori sabzi"`.
- `@Generable` Kotlin data class → parsed items, printed to screen.
- Confirm supported-device check passes and pin the `genai-prompt` beta version that works.

**Done when:** parsed structured output renders on the device.
**Risks:** 9a instead of 9 (unsupported); beta API shape differs from docs; no emulator path, so
this must run on hardware.
**Record in STATUS:** exact library version, API shape that worked, measured latency.

### Chunk 2 — Food data acquisition · `sonnet` · ~1.5h
**Goal:** find out whether usable Indian food data actually exists.

- Source **INDB** (Indian Nutrient Databank — ~1,095 items + ~1,014 recipes). Check licence.
- Fall back to IFCT 2017 (`ifct2017` npm package wraps it) — but note IFCT has **no composite
  dishes**, so alone it's insufficient.
- Assess: does it cover roti, dal tadka, sabzi, idli, poha, biryani? Per-100g or per-serving?

**Done when:** a raw data file is on disk and you can state coverage honestly.
**Risk:** this is the single most likely project-killer. If coverage is poor, stop and rethink
before building anything.

---

# Phase B — Foundations

### Chunk 3 — Food database build · `haiku` → `sonnet` · ~2h
Schema design on Sonnet, ETL on Haiku.

- SQLite schema: `foods`, `recipes`, `nutrients`, `synonyms`, `household_measures`.
- ETL script from the raw INDB file.
- **Synonym table** — curd/dahi/yoghurt, brinjal/baingan/aubergine. This replaces a 200MB
  embedding model; it's the cheapest high-value thing in the project.
- Household measures: katori, glass, ladle, piece, with gram weights.

**Done when:** `.db` file queryable; a test query for "dal" returns sensible rows.

### Chunk 3b — Plain foods top-up · `haiku` → `sonnet` · ~2h
INDB's recipe table has almost no plain foods: no milk, banana, apple, or plain curd. People log
those constantly.

- ~~IFCT 2017 via the `ifct2017` npm package~~ — checked: **AGPL-3.0**. Not used; see STATUS.
- **USDA FoodData Central SR Legacy** — public domain. Used for 26 curated staples.
- Add a `source` column so every number stays traceable to where it came from.
- **Not now:** Open Food Facts (packaged goods) is ODbL **share-alike** — a public release would
  have to publish the derived database under ODbL. Decide that deliberately, later.
- **Not ever:** HealthifyMe's database. Proprietary; nothing usable is published.

**Done when:** "1 banana", "glass of milk", "bowl of curd" all resolve to real rows.

### Chunk 4 — Golden set · `sonnet` · ~2h
**Goal:** 200+ real meal strings with hand-checked expected parses. The project's measuring stick.

- Cover: pure English, pure Hindi, Hinglish, quantities as words and digits, fractions
  (*aadha*, *paune*), plurals, implicit units, multi-dish meals, junk input.
- Format: JSONL, input → expected item list.
- **You must eyeball these yourself** — a generated golden set that encodes the model's own
  mistakes is worse than none.

**Done when:** `evals/golden.jsonl` exists and you've personally reviewed every row.

### Chunk 5 — Eval harness · `sonnet` · ~1.5h
- Runner: golden set → parser → score.
- Metrics: parse-success rate, item-level precision/recall, quantity accuracy, unit accuracy,
  p50/p95 latency.
- Output a one-screen report; store each run so they're comparable.

**Done when:** `./eval` prints a scored report. Baseline will be bad — that's the point.

---

# Phase C — The actual parser

### Chunk 6 — `MealParser` interface + Nano implementation · `sonnet` · ~2h
- `interface MealParser { suspend fun parse(input: String): Result<List<ParsedItem>> }`
- `GeminiNanoMealParser` — structured output, defensive fallback parser, retry-once on
  malformed output, timeout.
- Wire into the eval harness.

**Done when:** eval runs end-to-end against the real model and prints a baseline score.

### Chunk 7 — Prompt and schema iteration · `opus` · ✅ DONE 2026-10-15 (fresh 82.5% exact, overall 90.6%)
Reshaped by the p1 result (2026-10-14). Every full device run costs ~30 min of Yaksh's time, so
**harness first**, then one variable at a time, with the full set only to confirm.

**7a — Faster iteration (harness).** ✅ Done 2026-10-14.
- A **dev subset**: ~40 rows stratified across categories, so a run takes ~5 min.
- A **latency bench** mode: the same 5 inputs × N repeats per variant, so speed experiments don't
  need the full set.
- Variants selectable on device, so one install can compare several prompts.

**7b — Latency.** ✅ Heat was the main confound; FAST has no structured output; prefix caching no gain; shorter descriptions 5.9 → 5.3 s. It's fixed overhead, not
per-item. Test separately: trimmed field descriptions; instructions moved to `SystemInstruction`;
`CachedContext` prefix caching; shorter JSON keys. Target ≤ 3 s for a one-item meal.

**7c — Move judgement out of the model where code is more reliable.** ✅ Basis, sugar, junk, default units, numbers in code: dev 4/39 → 36/39.
- **Sugar:** drop the schema field and detect no/less/extra sugar from a small word list in code
  (no sugar, without sugar, bina cheeni, sugar free, kam cheeni, extra sugar…). Deterministic,
  zero tokens.
- **Junk:** try a leading `isFoodLog` boolean, so the model decides before listing.
- **Basis:** try few-shot examples first. If it stays a constant, derive it in code (does an amount
  appear next to the item in the text?) or extract the amount *words* rather than classifying.

**7d — Few-shot for what descriptions didn't fix:** named dishes kept whole, corrections and
negations, *dhai*/*double roti*, katori/plate defaults. Few-shot examples cost prefill, so measure
them against 7b.

**Done when:** accuracy plateaus at acceptable latency. Record the best variant and its numbers.

## Working mode from chunk 8 (decided 2026-10-15)

Yaksh's call: **minimise phone round-trips; get the app layer into good shape; fix parser
issues later.** So:
- **Chunks 8 and 8b are Mac-only.** Test them with JVM tests against golden.jsonl and the food DB.
  No device runs.
- **Chunks 9–11 are built as one batch.** Yaksh installs once at the end and uses it as a real app.
  At most one more install for fixes.
- The parser stays behind `MealParser`; screens never touch its internals, so later parser fixes
  don't touch the UI.
- **Parser backlog** (fix later, with the eval harness; don't tune on fresh rows): unknown foods
  missing from the default-unit table (chunda, chokha); combos the model keeps whole (dal baati,
  rajma chawal) — candidate: a code-side combo-split table; "aaj kuch nahi khaya" → item
  "nothing"; "half kg grapes" → 0.5 katori; "actually it was tofu"; latency (~5.3 s cool, 1 item).
- **Matcher backlog** (STATUS chunk 8 entry lists the misses): fresh-row misses were left unfixed
  so the fresh number stays honest. Fix them before the app ships; claim no new fresh number.

### Chunk 8 — Food matching · `sonnet` · ✅ DONE 2026-10-15 (unseen 95.8%, 0 silent errors on golden)
Parsed `"dal tadka"` → the right `foods` row.

- Normalise, synonym lookup, fuzzy match (trigram / Levenshtein), rank candidates.
- Ambiguity → return candidates for the UI to ask about, never silently pick.
- Remember per-user choices so the second time is automatic.

**Done when:** matching accuracy measured on the golden set, ambiguous cases surfaced not guessed.

---

### Chunk 8b — Data quality and portions · `sonnet`, design calls on `opus` · ✅ DONE 2026-10-22 (Yaksh's review of `evals/data-review.md` pending)
**Must land before any screen shows calorie numbers** (decided 2026-10-14).

- **Fried-food correction.** INDB recipes appear to count all frying oil as eaten: Bhatura is
  793 kcal/100g, so one bhatura logs as 1,155 kcal (realistic: ~300–350/100g). 81 dishes sit at
  600–900 kcal/100g. The INDB paper says cooking losses aren't corrected yet. Identify deep-fried
  recipes, then apply a published oil-absorption correction or substitute sourced values. Keep
  provenance per row. Add an automated plausibility audit to `build_db.py`: energy density, plus
  the Atwater check (4P + 4C + 9F ≈ kcal; 34 rows are already >25% off).
- **Plate definitions** for composite dishes (chole bhature, pav bhaji, momos, thali…). **Draft
  for Yaksh to review**, e.g. 1 plate chole bhature = 2 bhatura + 1 katori chole. Half a plate =
  half of each. INDB has no chole bhature, and its "Pav bhaji" (581 g, no unit) looks like the
  bhaji alone.
- **Household measures**: the reference sizes from `evals/CONVENTIONS.md` (katori 150 ml…), plus
  per-food overrides: handful of nuts 28 g (USDA 1 oz), one coconut's water 206 g (USDA),
  omelette 2 eggs.
- Sugar adjustment for drinks ("no sugar"): INDB chai is only 34 kcal/cup.
- **From chunk 8:** mark non-dish rows (premixes, infant foods, spice powders, stocks) so the matcher
  never offers them ("mix veg" → *Vegetable mix* premix is the one known silent error). Medu vada
  is 588 kcal per vada (fried-food list). **Coverage gap:** ~35 golden names have no row at all:
  raw paneer, whole egg, tofu, walnuts, chicken breast, peanut butter, green/black tea and coffee,
  cola (USDA-able, CC0); jalebi, momos, papad, pani puri, pongal, aloo tikki (potato patty), chaas
  (buttermilk drink), badam milk (almond-flavoured milk), haldi doodh (turmeric milk), manchow
  soup, chaats (sev puri, chole chaat, samosa chaat) (need a source); vada pav, chole bhature,
  dal baati, litti chokha (plate definitions). Descriptions from Yaksh's key review. Re-run `FoodMatcherGoldenTest` after:
  labels in `evals/match_key.tsv` change from `none` to `match`.

# Phase D — The app

### Chunk 9 — Core logging flow · `sonnet` · ✅ DONE 2026-10-22 (not installed; batch 9–11)
Input screen → parse → **editable confirmation chips** → save → daily total. The confirmation
step is not optional; it's how a wrong parse stays harmless. **Follow `UI-PLAN.md`.**

### Chunk 10 — Correction + portion UX · `sonnet`, design calls on `opus` · ✅ DONE 2026-10-22 (not installed; batch 9–11)
Per `UI-PLAN.md`: item bottom sheet, 2-tap correction, units from INDB's `servings_unit`.
Two-tap correction. Portion picker with real references (katori sizes, not grams). Learn this
user's "bowl". This chunk is where the app becomes usable rather than demo-able.

### Chunk 11 — History and trends · `haiku` → `sonnet` · ✅ DONE 2026-10-22 (emulator-checked; batch 9–11 install next)
Calendar grid, day view, macro strip. **Load the `dataviz` skill before choosing chart colours**
— `UI-PLAN.md` defers that decision here on purpose.

### Chunk 11b — Settings + light mode · `sonnet` · ✅ DONE 2026-10-22 (emulator-checked, both themes)
Yaksh's feedback 2026-10-22 (after the chunk 11 build). Decided with him:
- **Settings is a gear icon** top-right of the Today header, opening a full screen inside the Today
  tab (back returns). **Not a third tab**: UI-PLAN's two tabs stand.
- Settings holds: **Theme** (System, the default / Light / Dark), daily target (the header tap
  stays too), katori/bowl/glass/cup Small/Medium/Large (`Settings.SIZE_CHOICES`), Gemini Nano
  status (read-only, `AppGraph.parserAvailability`). Persist theme in `Settings` as a StateFlow.
- **Light palette**: UI-PLAN gives surface `#FAF8F4` + the same saffron. Derive the rest
  (raised, edge, text ×2, accentDim, accentWash, error). Saffron `#FFA424` is ~1.9:1 on light:
  fine as a fill, **not as text or a thin ring alone**. Check every text/mark pair with the dataviz
  validator's `contrast()`. Calendar ring lerp needs a light-mode pair.
- **Macro colours in light**: load `dataviz` and re-run the validator `--mode light --pairs all` on the
  light surface *and* the raised one. Start from the light steps of the same hues (violet
  `#6250d6`, green `#008300`, magenta `#e87ba4`); snap if one fails. Sub-3:1 is legal only
  because labels sit beside the swatches (relief rule).
- `Thali` tokens become theme-dependent (a CompositionLocal). Watch the non-composable
  `drawBehind` in `CalendarScreen`: read colours before it. Status-bar icons follow the theme
  (`enableEdgeToEdge(SystemBarStyle…)`).
- **Done when:** both themes screenshotted on the `Pixel_9` AVD (Today, Calendar, past day, sheet,
  Settings); validator passes for both macro sets; JVM tests green.

### Chunk 11c — Search and add from the food list · `sonnet` · ✅ DONE 2026-10-22 (emulator-checked, no Nano)
The traditional tracker path; chat stays the fast layer on top. Works with Nano unavailable.
- A **search icon in the input bar** beside the mic. Opens a search sheet: `FoodMatcher.search` (the
  item sheet's search, reused). Pick a food → it becomes a **draft chip** (default amount from
  `Portions.unitsFor`), with the item sheet open on it to set the amount → Save on the strip as usual.
  **One save path** (snackbar Undo, memory, past days all keep working).
- Empty query shows **recent foods** (distinct `food_code` from `MealLog`, by frequency over ~30
  days), so a usual item is ≤3 taps.
- **Done when:** a food added on the emulator (no Nano) on Today and on a past day; tests for the
  recent-foods ranking.

### Chunk 11d — Trends: week, month, year · `sonnet` · ✅ DONE 2026-10-22 (emulator-checked, both themes)
Yaksh's idea 2026-10-22, shape agreed with him. **Calendar tab becomes "History"** with a
**Week / Month / Year** switch. Still two tabs, and nothing added to Today.
- Week: 7 bars (kcal per day) + target line. Month: the current calendar grid. Year: 12 bars
  (average per month). Prev/next arrows per period, never past the current one. Load `dataviz`
  before choosing chart colours, and validate in both themes.
- Below the chart, for the selected period:
  1. Average kcal per **counted** day, against target.
  2. Days logged ("18 of 22 days"), and how many of them were left out of the averages.
  3. Average macros: grams + energy share (`MacroStrip`).
  4. Change vs the previous period ("↑120 kcal/day vs last month"): neutral grey + arrow, no colour.
  5. Most-logged foods and biggest kcal sources ("Masala chai ×42 · 3,990 kcal").
  6. Meal split: Morning / Afternoon / Evening share of kcal.
  7. Weekday pattern: average by day of the week (Month and Year only).
  8. Free sugar per day, labelled "where known" (USDA rows have none).
- **Counted day = at least 2 of the 3 meals logged.** Half-logged days stay in "days logged" but
  not in the averages; say so in words ("Average of 15 days · 3 partial days left out"). Unlogged
  days are missing, never zero.
- **Target history:** a small table of (date, target) written on every target change; each day is
  measured against the target in force that day. Days before the first record use the earliest one.
- **Decided against:** streaks (guilt), and near/under/over-target counts (a pass/fail score).
- Stats are pure functions in `log/` with JVM tests (period bounds with the 04:00 boundary and
  locale week start, counted-day rule, change vs previous, top foods, weekday averages).
- **Done when:** all three periods screenshotted on the AVD in both themes; JVM tests green.

### Chunk 12 — Polish, then git · `sonnet` · ✅ DONE 2026-10-22 (committed locally; push waits on a personal-account repo)
Empty/error/offline states, icon, release build (arm64-only), README.
**Then** `git init`, verify `.gitignore` before the first `git add`, push.

---

## Online sources — decided with Yaksh 2026-10-22

His answers: meal text may go to the cloud whenever online (no toggle); **no API keys or account
setup**, only open or freely accessible services; packaged food "sometimes"; **My foods first, then
the cloud parser.** Rule unchanged: online makes the translator better and the food list bigger,
never an AI the source of a number.

Checked 2026-10-22: **Open Food Facts needs no key** (custom User-Agent; 10 searches/min and 15
product reads/min per IP; no search-as-you-type; ODbL, so attribution). **There's no reliable keyless
LLM:** Pollinations now needs a key for text (its APIDOCS), and the keyless tiers left (LLM7,
OVHcloud anonymous) are rate-limited to near-useless or return 429. Keyless web search doesn't
exist either, and numbers scraped from search results are the rejected "AI supplies a number" path.
So the cloud parser takes one free key (chunk 14, Yaksh's pick); the food side needs none.

### Chunk 13 — My foods · `sonnet` · ✅ DONE 2026-10-22 (emulator-checked; parsed-name path JVM only, no Nano on the AVD)
Foods the user adds, kept on the phone, offline. The base the online chunks save into.
- A `my_foods` table in the **log DB** (user data, so not the bundled food DB; `MealLog` VERSION 2
  with an `onUpgrade` step that never drops data). Fields: name, per-100 g kcal/protein/carbs/fat/
  free sugar (nullable), serving unit + grams, **source** (`label` / `openfoodfacts:<barcode>`),
  created date. Codes `MY:<id>`, so entries and memory treat them like any other food.
- `FoodDatabase` merges them: matcher terms (parsed sentences find them), `food()`, `search()`,
  recents. Matching rules unchanged, never confident on a partial hit.
- Add sheet: "Not in the list? Add it" → a form from a nutrition label (per 100 g or per serving,
  converted to per 100 g), with Atwater sanity hint (kcal vs 4P+4C+9F, the same check `build_db.py`
  gates on) shown, not enforced. Edit/delete in Settings → My foods. Deleting keeps logged entries
  (they're snapshots).
- **Done when:** a food created on the AVD, found by search and by a parsed name, logged, edited;
  JVM tests for the merge, the per-serving conversion and the migration.

### Chunk 14 — Cloud parser (Gemini, one free key) · `opus` for the prompt, `sonnet` for the rest · ✅ DONE 2026-10-22 (shipped on gemini-3.6-flash; free tier 20/day, so the gate eval runs 20 rows a day when Yaksh asks: `./eval cloud next`)
Yaksh's pick 2026-10-22 over "improve Nano" and "experimental keyless": **one free Google AI Studio
key, entered once.** Used whenever online (his call, no toggle); Nano when offline or on any error.
- `GeminiCloudMealParser : MealParser`, plain HTTPS + JSON (no SDK, no Firebase project), structured
  output via the API's response schema mirroring `ParsedItem`. Same defensive parsing and the same
  code-side rules (`BasisRules`, `SugarRules`, `JunkRules`) as Nano. A `FallbackMealParser` picks
  cloud or Nano per call; UI unchanged.
- Settings → "Cloud parsing": paste key, test it, remove it. Stored encrypted with an Android
  Keystore AES key; never logged, never in the repo or backups (`allowBackup` rules exclude it).
- Model: the cheapest current Flash/Flash-Lite with structured output. **Check the model name, free
  tier limits and terms at build time**, not from memory.
- **Tell Yaksh before he pastes the key:** on the free tier Google may use prompts to improve its
  products, and human reviewers may read them. That's meal sentences only, nothing else from the log.
- **Gate:** score it on the golden set with the eval harness, plus fresh rows untouched since chunk 7,
  against Nano's 82.5% exact / ~5.3 s. It becomes the online default only if it's at least as accurate.
- **Done when:** eval numbers recorded in `evals/runs/`; on the AVD (no Nano) a sentence parses in
  the cloud, and with the network off it falls back to search with no error.

### Chunk 15 — Open Food Facts search · `sonnet` · ✅ DONE 2026-10-22 (AVD: real search saved and logged; offline checked)
- In the add sheet, after local results: "Search Open Food Facts" (a button, not as-you-type: the
  10/min limit). Results show name, brand, kcal/100 g and whether macros are complete. Picking one
  shows its numbers with "from Open Food Facts" and a link, the user confirms, and it's saved to
  My foods (`source = openfoodfacts:<code>`), so it works offline from then on.
- Behind an interface (`OnlineFoods`), like `MealParser`; no network type reaches the UI. Timeouts,
  offline and 429 become a plain message, never a crash. User-Agent `Thali/<version> (personal)`.
- Rows missing kcal or all three macros aren't offered. Attribution line in Settings (ODbL).
- Only permission added: `INTERNET`. **Done when:** a real search on the AVD saved and logged;
  JVM tests on recorded OFF JSON (parsing, missing fields, units in kJ).

### Chunk 17 — Three cloud models + redesign · `opus` · ✅ DONE 2026-10-24 (Yaksh, 2026-10-23, "single go")
- Claude and ChatGPT beside Gemini, meals rotating between every provider with a key; a limited or
  failing one rests. Each provider's accuracy gate (fresh ≥ Nano's 82.5%) still to run, on request:
  `CLOUD_PROVIDER=claude ./eval cloud next` (paid).
- UI revamp: bundled fonts, calorie ring + count-ups, grouped meal lists with item animations,
  illustrated empty day, floating input and nav, animated charts. APK size no longer a constraint.

### Chunk 16 — Barcode scan · `sonnet` · ✅ DONE 2026-10-22 (Yaksh said go ahead; AVD via the scanner's manual entry)
ML Kit barcode scanning, unbundled (Play services, keeps the APK small) → OFF product by code →
the same confirm-and-save. Camera permission asked on first use only.


---

## Per-session ritual

**Start:** read `STATUS.md` → read only the current chunk here → set the model → work.
**End:** update `STATUS.md` (what shipped, what's next, anything surprising) → `/clear`.

Keep the STATUS entry short. It's read at the start of every future session, so it's one of the
few things that genuinely must stay tight.
