# Thali — project context

> Under git since 2026-10-22 (local `main`). Stage explicit paths, never `git add -A`.

Natural-language diet tracker built on a **Pixel 9** (any Android 8+ phone runs it since 2026-10-29: without Gemini Nano,
typing searches the food list until a free key is added), shown to people as **Scoopful** (chunk 26); the project,
package `com.yaksh.thali` (never change it: a new id is a new app, the log is lost) and code names stay Thali.
Launcher icon: adaptive vectors in `res/drawable/ic_launcher_*` (source + rejected options: `docs/icon-options/`); the
same katori in-app is `ui/KatoriDrawing.kt` (same path strings: change both together). You type or say
*"2 roti, dal tadka, aadha katori sabzi"* and it logs it with real nutrition numbers.

## The one architectural rule

**The LLM is a translator, not a knowledge base.**

```
NL input → a cloud LLM (Gemini / Groq, Claude / ChatGPT if on, in turn) or Nano parses to items → SQLite lookup → arithmetic → display
```

The model **never** supplies a nutrition number. It only converts language to fields and back.
If you ever find yourself asking the model for a calorie count, the design has gone wrong.

## Stack

- **Android, Kotlin, Compose.** Pixel 9 / 9 Pro only (**not 9a** — unsupported).
- **ML Kit GenAI Prompt API** (`com.google.mlkit:genai-prompt`, beta) → on-device Gemini Nano.
  Structured output via `@Generable` / `@param:Guide` on Kotlin data classes.
- Prompt/schema/model-setting combinations are **variants** (`parse/NanoVariants.kt`). Never
  change one in place: add a new id, compare it in Scoopful Eval (debug only, no icon: `adb shell am start -n com.yaksh.thali/.eval.EvalActivity`), then switch `DEFAULT`.
- **Cloud parsers** (`parse/CloudParser.kt`): Gemini, Groq (`openai/gpt-oss-120b`), Claude (`claude-opus-5-5`),
  OpenAI (`gpt-6-luna`), plain HTTPS via `net/Http`, one prompt (`CloudVariants`, c2 since 2026-10-28) and `MealRules` for all.
  A key is per `CloudProvider`; a rotation seat is a `CloudModel` (3 Gemini models on one key, each its own
  20/day). `CloudRotation` gives each meal to the next usable seat, free seats always before paid (no setting since
  chunk 25; free and paid each keep their own turn); one that's limited/out of credit/refusing its key rests (Yaksh, 2026-10-23: "rotate so it never hits the limit"). Free seats start on (except Gemini 3.1 Flash-Lite: slow, refused meals; `CloudModel.startsOn`, 2026-10-29), paid (Claude,
  ChatGPT) start **off** (Yaksh, 2026-10-24). `FallbackMealParser`: rotation when online, else Nano. Keys
  encrypted per provider (`CloudKey`); on the Mac `~/.thali/<provider>-key`. Groq free: 1,000 req/day but 200k tokens/day ≈ 150 meals, 8k tokens/min.
- **No bundled model.** APK size is not a constraint for UI (Yaksh, 2026-10-23): fonts, the full
  icon set and animation are fine.
- **SQLite** for the food database (INDB) and the user's log.
- ABIs arm64-v8a + armeabi-v7a (32-bit phones, 2026-10-29). Old-Android AVDs: `Thali_API26`, `Thali_API30`. Release key in `~/.thali/` (never in this folder); see README.

## Non-negotiables

1. Every model call sits behind an interface (`MealParser`) — never call ML Kit from UI or
   domain code. Keeps a llama.cpp fallback a day's work rather than a rewrite.
2. Structured-output compliance is **not** guaranteed by ML Kit. Always keep a defensive
   parser and a retry path.
3. Prompt input caps at **~4,000 tokens**. Food matching happens in SQLite *after* parsing —
   never stuff a food list into the prompt.
4. No nutrition number comes from the model. Ever.
5. Every parse result must be correctable in ≤2 taps.
6. No secrets, keys or keystores in this folder. See `.gitignore`.
7. `GeminiNanoMealParser` and `FoodDatabase` are **main-safe** — they switch to IO themselves.
   Keep it that way, and never call either from composition. (Main-thread model work caused an
   ANR on device in chunk 3.)

## Where things are

- `PLAN.md` — Plan 2, the chunked work plan. **Read the current chunk only, not the whole file.**
- `STATUS.md` — handoff log. Read this first; it says where we are. Plan 1 (chunks 1–17) and its
  full log are in `docs/archive/v1/`: don't read them unless a chunk needs that history.
- Nothing is deleted from the repo: superseded plans and logs move to `docs/archive/`.
- `evals/` — `CONVENTIONS.md` (what a correct parse is), `golden.jsonl` (generated — edit
  `tools/golden_source.py`), `runs/index.tsv` (every eval run). Score runs with `./eval`.
  `match_key.tsv` — food-matching answer key; unseen rows are never tuned on. Yaksh reviews it
  via `match-review.md` (`python3 -I tools/match_review.py`; never overwrites an edited sheet).
  v1 signed off 2026-10-22 (`match-review.v1-reviewed.md`).
- Food data decisions live in `tools/*.csv` (`row_fixes.csv`: roles/corrections per row;
  `fried_classes.csv`; `portions.csv`; `composites.csv` = plates/drinks). Each build writes
  `evals/db-audit.md` (generated). Yaksh's open questions: `evals/data-review.md`.
- Numbers on screen: `Nutrition.estimate(food, qty, unit, sugar)` → grams via `Portions`
  (household volumes; a source serving only when it's one item) → per-100 g arithmetic.
- Fibre (g) and cholesterol (mg) (chunk 28): nullable in `Nutrients`, null = unknown, shown "–", never 0 or a guess.
  INDB's cholesterol leaves out milk, paneer, khoa and some mutton: those dishes are NULL by decision
  (`tools/cholesterol_gaps.csv`; the build fails on an undecided dairy/meat dish). A day sums the items that have a
  figure and says how many don't (`Days.unknowns`); History averages only days where every item has it.
- Katori/bowl/glass/cup sizes: `ui/portions/VesselSlider.kt` (one control for Settings, onboarding and the item
  sheet: vessel drawn to scale, ml slider + −/+, Small/Medium/Large ticks). Ranges and snapping: `Settings.SIZE_RANGES`/`snapSize`.
- App: `AppGraph` (one of each service per process), `ui/ThaliApp.kt` (Today · History · You tabs + the +
  add hub `ui/add/AddHub.kt`, chunk 27; You = `ui/settings/` home), `ui/today/` (any day's screen + `TodayViewModel`;
  the hub drives it: food added anywhere lands on today's strip), `ui/history/` (week/month/year; numbers in `log/Trends.kt`), `ui/item/` (item sheet), `ui/settings/`, `log/` (`Draft` = chips and sheet edits,
  `MealLog` = the user's log DB with snapshotted numbers, `Days` = 04:00 day boundary + meals).
- Goals: `goal/TargetCalculator.kt` (Mifflin–St Jeor × activity ± pace, never below resting burn; JVM-tested
  on worked examples), UI in `ui/goals/` (calculator card, goal and weight dialogs; reused by onboarding).
  Protein, fibre and a cholesterol limit = `goal/Goal.kt`, one `TargetHistory` each in Settings (0 = off). Weigh-ins: `weights` table (log DB v3, one per
  day), `log/Weights.kt` (7-day trailing mean), History's `WeightCard`.
- First run: `ui/onboarding/` (welcome → target → katori → keys → done), gated in `MainActivity` on
  `Settings.onboarding`; reuses Settings' pieces through `SettingsViewModel`. Pre-chunk-23 installs = "existing", never shown.
- Generic words ("chutney", "dal", "sabzi", "achar") still ask, but the usual dish comes first (`FoodMatcher.USUAL`,
  INDB codes only). A My food's whole name in the typed sentence wins over the parser's shorter name (`food/OwnNames.kt`).
- My foods (`food/MyFood.kt`, codes `MY:<id>`, ids never reused) live in the log DB (`log/LogSchema.kt`:
  plain SQL, migrations JVM-tested); `FoodDatabase` merges them via `FoodCatalog`. Form: `ui/myfoods/`.
- Online foods: `online/OnlineSources` = Open Food Facts + USDA FoodData Central (`UsdaFoods`, DEMO_KEY or the user's key).
- Open Food Facts: `online/` (`OnlineFoods` interface, `OpenFoodFacts` = search-a-licious, no key,
  10 searches/min counted client-side). A pick fills the My foods form; nothing logs from it directly.
  Shared HTTPS seam: `net/Http.kt` (cloud parser uses it too). Tests on recorded JSON in `test/resources/off/`.
- Barcodes: `scan/BarcodeScanner.kt` (Google code scanner via Play services: **no camera permission**,
  no Play type outside that file) → `OnlineFoods.product` (15 reads/min). A saved food remembers its
  barcode in `source` (`openfoodfacts:` or `barcode:` + code), so a rescan skips the network.
- **Colours:** `ui/theme/Theme.kt` (`Thali.*` reads the current set, so never inside draw lambdas).
  - **Source:** the sets come from `ui/theme/Palettes.kt`, generated by `tools/palette_check.py --write`. That script holds the tables, ports the dataviz validator, and checks every palette × surface × contrast combination. Change colours there, never by hand.
  - **Roles:** in light, saffron is only a fill; text uses `accentText` and marks use `accent`.
  - **Constants:** macros and error red are fixed. `Thali.dark` is a field on the colour set, not an identity check.
- Look and motion (chunk 17 redesign): fonts Bricolage Grotesque (display) + Plus Jakarta Sans
  (text), both with tabular figures, OFL licences in `assets/licenses/`. Shared pieces in `ui/Kit.kt`
  (`Motion` springs, `CountUp`, `pressScale`/`springClick`, `ThaliCard`, `IconBubble`, `Segmented`,
  `Track`, `glow`): screens use these, not their own styling. Icons: material-icons-extended (Rounded).
- **Look (chunk 38):** the user's `Appearance` (`Appearance.kt`, one `look_*` pref per knob) is provided by `ThaliTheme`.
  - **Corners:** never write a `RoundedCornerShape` of your own. Use `Thali.shapes.r(<radius as in Round>)`, `.pill`, `.bubble` or `.top()`. Marks (dots, tracks, ring ends) stay round.
  - **Cards and buttons:** `ThaliCard(round = …)` and `ThaliButton` follow the card and button styles.
  - **Shadows:** `Modifier.lift`.
  - **Compact gaps:** `Thali.space(comfortable, compact)`.
  - **Calm motion:** `Motion.calm` drops bounce and count-ups, and also sets `LocalReduceMotion`.
  - **Haptics off:** a no-op `LocalHapticFeedback`.
  - **Looks and Today layout (chunk 43):** `Preset` sets only the tracker, colour and shape knobs; Custom is derived (`Appearance.preset`), never stored. `TodayLayout` is the `look_today` pref; `TodayScreen` draws cards in `shown` order.
  - **Tracker styles (chunk 40+):** each is a composable in `ui/today/Trackers.kt`, shown by `DayTracker`, and takes its words from `dayFigures()` (`DayFigures.kt`) only. Never work out "left", "over" or the spoken words in a style. A style that draws the macros sets `Tracker.macros`.
- Motion (chunk 24): `ui/Morph.kt`: ThaliApp is one `SharedTransitionLayout` with an overlay above the tab bar;
  a logged row (`MorphSource`) grows into its item sheet (`MorphSheet`, in the app's window, not a
  ModalBottomSheet). Hand the overlay data (`InOverlay(value) { }`), never a lambda that captures changing state.
  `LocalReduceMotion` = system "Remove animations": Compose snaps its own animations; loops and `delay` sequences check it.
  No endless loops on screens that can sit open (the katori's steam plays a few cycles, ≤ once a minute); animate
  in a layer or the layout/draw phase, never by re-measuring a shadowed parent (chunk 27 tab-bar lesson).
- Home-screen widget (chunk 31, redesigned 2026-10-29): `widget/DayWidget.kt` (Glance, `SizeMode.Exact`: every part sized
  from the real size; 2×2 ring, tall-narrow macro rows, 4×2 ring + macro tiles + buttons, 4×3+ fibre/cholesterol/water and
  labelled buttons). Ring = tinted bitmap masks; card/bars/buttons = white shape drawables tinted day/night (rounded on
  Android 8). Buttons open MainActivity with a `WidgetAction` extra; AppGraph redraws it after every save and glass of water.
  Picker preview `drawable-nodpi/widget_preview.png` is an AVD screenshot: re-take it when the widget changes. "Can't load
  widget" right after `adb install -r` is the launcher holding the old APK path: `am force-stop` the launcher.
- Health conditions (chunks 44–45): `food/Watch.kt`, pure. A ticked `Condition` shows its `Mark`s (high sugar, salty, fried, high
  sat fat) from fixed per-100 g thresholds and the food DB's `food_tags` (`tools/watch_tags.csv` plus fried corrections), never
  from the model. Saturated fat: `Nutrients.satFatG` (INDB `food_nutrients.sfa_mg`, USDA 1258); log DB v7 snapshots it.
  INDB sodium leaves out cooking salt, so salt is a tag, never a summed figure. UI: You → About you (`health_conditions` pref),
  `ui/today/WatchUi.kt` (tags on chips, rows and meal headers; the figures row under the hero). Nothing ticked draws as before.
- Water (chunk 32): log DB v5 `water(day, ml)`, `ui/today/WaterCard.kt`. Reminders: `remind/` (inexact 15-min alarms,
  only when that meal has nothing logged), You → Reminders.
- Next-meal suggestions (chunks 36–37): `log/Suggestions.kt`, pure; least-recently-eaten **per dish**, staples ignored. Reference
  is `tools/suggest_dryrun.py` (rules change there first; `SuggestionsParityTest` holds the two together). Card
  `ui/today/NextMealCard.kt` (Today only); hidden/skipped meals and the switch in `Settings`, page `ui/settings/SuggestionsPage.kt`.
- Backup (chunk 33): `backup/` zip of log DB + `settings` + `food-choices` prefs, never the `cloud` keys file; CSV export.
- Health Connect (chunk 34): `health/` meals out as NutritionRecords (`HealthPlan.diff`, client id per entry), weigh-ins in.
- Home recipes (chunk 35): `food/Recipe.kt` → a My food (log DB v6 `recipe` JSON); `Nutrition.whole` is the shared
  sum for composites and recipes (an unknown part makes the whole's fibre/cholesterol unknown).
- Label photos (chunk 29): `label/` (ML Kit text recognition → `LabelParser`, pure). A figure it doubts is left empty
  with a hint, never filled: `LabelParserTest` gates on 0 wrong over `evals/labels/` (re-record readings: `tools/label_ocr.sh`).
- Meal photos (chunk 30): `parse/PhotoMealParser.kt` (Gemini, every item ASSUMED), `photo/MealPhoto.kt` (shrink on the
  phone), hub → `ui/add/PhotoChooser.kt` (consent on first use). Eval: `PhotoEvalRun` with `-PphotoEval` (spends quota).
- Speech: `speech/SpeechInput.kt` (SpeechRecognizer, en-IN, partials + RMS waveform in the input bar); RECORD_AUDIO on
  first mic tap; refused, no recogniser, or a service error → the system dialog. The AVD can't recognise (no network
  speech, no offline en-IN pack): it shows the bar and waveform, then falls back.
- `API-NOTES.md` — verified ML Kit GenAI signatures. Read in parser chunks (6, 7) instead of
  re-deriving them; the published docs are incomplete.
- Background research: `../credit-risk-ds-portfolio/personal-projects/on-device-llm-apps/` — **don't load these unless a
  chunk explicitly says to.** They're long and already summarised here.

## Checks

- `./gradlew :app:testDebugUnitTest` — JVM tests (parser rules, food matching on the real DB;
  report at `app/build/reports/food-match.md`; `FoodDataTest` checks logged numbers on the real
  DB). After editing anything in `tools/` that feeds the DB: rebuild it (command at the top of
  `build_db.py`; it fails on any undecided implausible row) and bump `FoodDatabase.VERSION`.
- `./eval selftest` — the scorer's own tests. `./eval` scores a device run. `./eval cloud next`
  adds 20 rows to the cloud run (spends the day's free quota): **only when Yaksh asks.**
  Groq: ~150 meals/day (200k tokens/day), so `CLOUD_PROVIDER=groq CLOUD_PACE_MS=11000 CLOUD_BATCH=79 ./eval cloud next`.
- UI look: AVD `Pixel_9` on this Mac (no Gemini Nano there). Seed it with `tools/seed_emulator.py`
  (usage in its header). Yaksh checks on the phone rarely: verify on the AVD, don't ask for installs.
  Barcodes on the AVD: the scanner's "enter the code manually" (8909999991233 isn't on Open Food Facts).
  Motion/keyboard glitches: animator scales at 10× and back-to-back `screencap` frames.

## Session discipline

One chunk per session, then `/clear`. Context size drives cost far more than model choice.
