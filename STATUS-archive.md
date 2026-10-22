# Status archive

Log entries moved out of `STATUS.md` on 2026-10-16 to keep the per-session handoff short.
Verbatim; newest first. The current state and the lessons that still apply are in `STATUS.md`.

## Verified in chunk 1

- Full toolchain builds: AGP 8.13.2, Kotlin 2.2.21, Gradle 8.14.5, KSP 2.3.12, JBR from
  Android Studio (via `org.gradle.java.home`).
- KSP schema compiler generates `NanoMeal_GeneratedProvider` / `NanoItem_GeneratedProvider`.
- **Debug APK is 14MB** with no model bundled — consistent with the ~40MB finished-app estimate.
- API shape decompiled and recorded in `API-NOTES.md`.

## Log

### 2026-10-15 — chunk 7 DONE: final full run (20261015-111409, p6-final, 277 rows)
Yaksh reviewed all 40 fresh rows: all ticked, no corrections.
- **Overall 90.6% exact (251/277)** (p0 baseline 48.9%), F1 0.966, quantity 98.9%, unit 97.9%,
  basis 98.5%, sugar 5/5, false logs 1/17, 0 model errors.
- **dev 97.4% · holdout 90.9% · fresh 82.5% (F1 0.918).** The holdout→fresh gap (~8 pts) is the
  honest measure of how far the rules fit the golden set. **82.5% is the number to quote.**
- Latency p50 7.35 s on this run (heat state mixed). Cool-phone figure from p5: ~5.3 s for 1 item.
- **Bugs found and fixed after the run (the fresh set caught the first):**
  1. `JunkRules.dropNonFood` dropped anything containing "pani": **pani puri ×2, nariyal pani ×2,
     nimbu pani ×1 were silently lost** in p3–p6. Now it drops only names that are wholly water,
     and medicine by word. This fixes the app's behaviour; the run above predates the fix. **No
     fresh number is claimed for the fix.**
  2. The 'cutting chai' alias was never added (an edit script with no assertion missed the line).
     A scorer error, not a model one: re-scoring took fresh from 80.0% to 82.5%. Edits now assert
     their anchor.
- Fresh failures that remain (diagnosed only, **not tuned on**): unknown foods with no
  default-unit entry (chunda, chokha); combos the model kept whole (dal baati, rajma chawal);
  "aaj kuch nahi khaya" → an item "nothing"; "half kg grapes" → 0.5 katori.
- Tests: tuned thresholds now exclude fresh rows (basis 404/412 including fresh: 48/50 fresh
  items right). JVM tests 26, scorer self-test 16.

### 2026-10-15 — p5-short dev run → 36/39; p6-final + fresh test set
- **p5-short dev (20261015-103618): 36/39**, F1 0.949, unit/quantity/basis/sugar 100%, false logs
  0/5. **Cool-phone latency: 1 item 5.3 s (p4 5.9 s), 2+ items 6.9 s (p4 7.9 s).** The shorter
  descriptions cost no accuracy.
- Failures: name fillers ("doodh haldi wala", a separate "ande ka" next to the omelette) and
  "actually it was tofu" (now loses tofu; a known limitation, a single row, needs meaning not a
  rule).
- **p6-final** = p5 + `TextRules.cleanName` (strips wala/wali/ka/ki/ke). **Set as
  `NanoVariants.DEFAULT`**, so the app now uses it. No separate dev run: the final full run
  measures it.
- **Scorer:** `norm_name` drops Hindi fillers and ignores word order ("doodh haldi wala" ==
  "haldi doodh"). Self-test: 16 checks.
- **Fresh test set: 40 rows (`fresh-001…040`)** — new foods (thepla, misal pav, dhokla, vada pav,
  sabudana khichdi, pongal, litti chokha, khakhra, dal baati, nimbu pani, chowmein, cutting
  chai…), new phrasings, numbers, corrections and junk. **Expected answers written before any
  variant ran on them; never tune on them.** Excluded from dev. Separate review sheet:
  `evals/fresh-review.md`. Full-run reports now split dev / holdout / fresh.
- golden.jsonl: 277 rows. JVM tests: 25.

### 2026-10-15 — p4-rules dev run → 35/39; p5-short
- **p4-rules dev (20261015-095653): 35/39 exact**, F1 0.940, **unit 100%, quantity 98%, basis
  100%, sugar 100%, false logs 0/5.** Remaining: "do kele" → 1 banana (the model doesn't read
  Hindi integers), "double roti" → roti, haldi doodh split, "actually it was tofu".
- **Latency vs heat (p4):** 1 item takes 5.9 s at thermal status 0 vs 8.4 s at status 1. Even
  cool, p4 is slower than p2-lean (~4.1 s), because it carries p1's long field descriptions.
- **Insight:** those descriptions are now redundant. Code owns default units (when unstated) and
  number words, so the model only copies stated units. **p5-short** = p4 rules + short
  descriptions + `normalizeHindiIntegers` (ek…das → digits; skips "do you/not…") +
  `normalizePhrases` (double roti → bread). These are separate functions so p4 stays
  reproducible.
- **Methodology caveat:** BasisRules and DefaultUnits were developed against all 237 golden
  rows, so full-run holdout rows are not truly unseen by them. Out-of-sample evidence so far:
  basis 26/26 on new phrasings; **default units 15/15 on foods absent from golden** (passed
  first time). Plan: a fresh unseen test set (golden-2) before the final full run.
- JVM tests: 24 (adds Hindi integers/phrases, unseen-food default units, basis parity on
  p5-normalised text).

### 2026-10-15 — p3-rules dev run → 25/39; p4-rules
- **p3-rules dev (20261015-092702): exact 25/39 (all fields) vs p1 4/39, p2 12/39.** F1 0.922
  (best), unit 80%, **basis 98%, sugar 100%, false logs 0/5** (every earlier variant: 5/5).
  Phone thermal status 1 throughout (battery 37–40 °C), latency p50 7.9 s — warm-phone figure.
- The 14 failures: 8 default units (rice → katori, curd/pickle → piece, green tea → glass…),
  dhai → an item and paune do → 2, 1 litre → 1 ml, corrections logged both versions, haldi doodh
  split, omelette egg count, and **"do kele khaye" → nothing: my bug.** JunkRules treated "do"
  (Hindi for two) as an English question opener. Fixed: only unambiguous openers + "?".
- **p4-rules** = p3 + code for conventions:
  - `TextRules.normalizeNumbers` before the model: aadha/paune/sawa/dedh/dhai/teen chauthai →
    digits (paune N = N−0.25, sawa N = N+0.25).
  - `DefaultUnits` table when the user named no unit (`BasisRules.hasExplicitUnit`).
    **261/261 on golden**, 261/262 coverage. Longest keyword wins (masala dosa > masala).
  - `TextRules.fixMeasures` (litre → ml, kg → g), `fixOmelette` (eggs = stated count or 2 per
    omelette; drops a separate "ande" item), `applyCorrections` (with sorry/actually/I mean…, a
    repeated food keeps its last version).
- Left for 7d few-shot (semantic, not convention): haldi doodh kept whole; "actually it was tofu".
- JVM tests: 21, including golden-measured tests for basis and default units.

### 2026-10-15 — p2-lean dev run → units regress; basis to code; p3-rules
- p2-lean dev run (20261015-034212). **Phone was warm throughout** (thermal status 2 → 1,
  headroom ~0.8, battery 37–40 °C), so its 8.4 s median latency is a warm-phone figure, not the
  design's. Cooldown pacing can't cool a phone that starts warm.
- Dev rows, like-for-like (name/qty/unit): p0 12/39 · F1 0.783 · unit 68%; **p1 18/39 · 0.874 ·
  82%**; p2-lean 17/39 · 0.838 · **63%**. **Unit guidance works as a field description, not as
  prompt-prefix text.** Sugar from code: 3/3 (model: 5%). Basis ~45–49% everywhere = the
  always-"stated" rate. False logs 5/5 in every variant.
- Google docs (prefix caching page): the prefix *does* reach the model; caching stores its
  processed state. Pixel 9 figures: a 1,000-token prefix takes 2.11 s uncached vs 0.5 s cached.
  Our prompts are under 1k tokens, so most of our time is *writing* the answer, plus heat.
- **BasisRules** (`parse/BasisRules.kt`): attaches each amount to the adjacent food. It handles
  combos, trailing amounts, corrections, ranges, "with <spread/poured addition>" = vague,
  breads in combos = vague, and omelette egg counts. **98.3% on golden (in-sample), 26/26 on
  unseen phrasings (out-of-sample)** vs ~50% from the model. Prototyped in Python first; a JVM
  parity test reads golden.jsonl and must reproduce ≥356/362.
- **JunkRules**: questions return empty with no model call; plain water and medicine items are
  dropped (coconut water kept).
- **p3-rules** variant: p1's name/qty/unit field descriptions, plus a leading `isFoodLog` boolean;
  no basis/sugar fields (less output per item); basis/sugar/junk from code.
- JVM tests: 15 (Basis 5, Junk 2, NanoSchema 4, Sugar 4). Added `org.json` as a test dependency.

### 2026-10-15 — latency bench 1 (run 20261015-031354) → thermal confound found
- **Heat dominates the measurements.** Calls in the first third of the bench had a median of
  6.6 s; later ones ~12 s, *for every variant*. Matches Tensor G4's documented throttling after
  ~3 min of sustained load. p1-schema 1-item calls early on: 5446/5747/5731 ms (tight); later
  10–17 s. **p1's "10.4 s" full-run median was mostly measured on a hot phone.** A user logging
  one meal never sustains load, so real latency ≈ the cool numbers.
- Early/clean 1-item latency: p0-spike ~3.6 s, **p2-lean ~4.1 s**, p1-schema ~5.6 s,
  p1-prefix ~5.6 s. Samples are small (n=1–3); treat as directional.
- **Retired:** `p1-fast` — ModelPreference.FAST has **no structured output** (error -104
  "Structured output feature is not available"). `p1-full` — FULL is the SDK default.
  `p1-prefix` — promptPrefix caching gave no measurable gain. So lean's gain comes from the
  shorter schema, not from caching.
- **Runner v4:** after every call it rests ≥ the call's own latency (`COOLDOWN_FACTOR` 1.0, ≤50%
  duty cycle) and records `thermal` {status, headroom, battery_c} per call. Runs are now longer
  (dev ~10 min, full ~45 min, bench ~20 min).
- **Bench report** now uses clean calls only (no BUSY retry, no warm-up), shows `(n)` per cell,
  and adds battery °C / max thermal status columns when present.

### 2026-10-14 — chunk 7a (iteration harness) — DONE
- **Variants:** `parse/NanoVariants.kt`. Each `NanoVariant` = model preference + schema class +
  prompt layout (inline or `promptPrefix`) + mapping. The parser takes a variant (default
  `NanoVariants.DEFAULT` = p1-schema, unchanged). First set: `p0-spike` (reference), `p1-schema`,
  `p1-fast` (`ModelPreference.FAST`), `p1-full` (`FULL`), `p1-prefix` (instructions as a cacheable
  `promptPrefix`), `p2-lean` (terse schema without sugar, guidance in the prefix, sugar from code).
- **API found:** `ModelPreference.FAST/FULL` (via `Generation.getClient(generationConfig { modelConfig = modelConfig { preference = … } })`),
  `promptPrefix` and named `Caches`, `maxOutputTokens`, `seed`, `enableThinking`, and
  `isSystemPromptAvailable`. Recorded for 7b.
- **SugarRules** (`parse/SugarRules.kt`): no/less/extra sugar from a word list
  (English + Hinglish), applied to drinks only; "2 tsp sugar in chai" → chai gets none. 4 tests.
- **Dev subset:** 39 rows (`dev: true` in golden.jsonl), stratified with known failure modes
  forced in. Deliberately harder than average (p1: dev F1 0.874 vs holdout 0.978). Full runs now
  report **dev vs holdout**, so overfitting to dev rows shows.
- **Eval screen:** pick a variant; Dev run / Full run / **Latency bench** (all variants × 4
  inputs — chai, 2 roti aur dal, a 5-item meal, hello — × 3 repeats, round-robin, plus a
  warm-up per variant). `./eval` renders bench files as a latency table (median per cell,
  per-extra-item cost, warm-up, items returned).
- Scorer self-test: 15 checks. JVM tests: 8.

### 2026-10-14 — p1 result (run 20261014-191249, prompt p1-schema)
Headline exact 9.3% is misleading — it's dominated by the sugar field. Separated:
- **Core parse improved:** scored like-for-like on name/qty/unit, **145/237 (61.2%) vs p0 116/237
  (48.9%)**. Item F1 0.926 → **0.963** (precision 0.877 → 0.952). Unit 72.3% → **82.8%**.
  Quantity 93.0% (flat). 0 model errors — **Nano accepted the nullable-enum schema.**
- **Basis is a constant:** the model said `stated` for 350 of 352 matched items (149 should have
  been assumed, 16 vague). A field description doesn't teach this judgement.
- **Sugar fails the same way:** `none` on 304 items (Yaksh spotted it in the smoke test). The model
  won't leave a nullable field null. → Remove from the schema and detect sugar words in code.
- **Junk:** still 12/12 false logs, but now a single invented item, usually **"chai"** ("hello",
  "asdfgh", "slept at 11" → chai). Likely primed by the drink-specific sugar description. An
  empty array isn't being chosen.
- **Latency regressed: p50 4.0 s → 10.4 s.** By item count, 1 item 3.8 → 10.2 s while the
  per-item increment stayed ~1 s, so it's fixed overhead. Prime suspect: the long field
  descriptions (prefill on every call). Untested levers: shorter descriptions, `SystemInstruction`,
  the SDK's `CachedContext` / `Caches` prefix caching.

### 2026-10-14 — chunk 6 (schema + parser hardening) — CODE DONE, p1 run pending
`PROMPT_VERSION` = **p1-schema**.
- **Schema** (`NanoSchema.kt`): 14 units (+cup, slice, handful, packet, egg); per-item `basis`
  (stated/assumed/vague); nullable `sugar` (none/less/extra); **`minItems` dropped**, so an empty
  answer is allowed; **quantity cap 100 → 5000** (a third bug — "1 litre buttermilk" could never
  pass). Field descriptions carry the default-unit table, named-dish/split rules, Hindi fractions
  and range midpoints, because the model reads them as prompt text. Verified in the KSP output:
  sugar `nullable = true` with its enum; items `minItems = null`. *Whether Nano accepts a nullable
  enum at runtime is unproven until the device run.*
- `@Guide` → **`@param:Guide`**: pins the annotation target that worked in p0, since Kotlin 2.2
  warns the default will change.
- **Domain:** `ParsedItem` gains `basis: PortionBasis` and `sugar: Sugar?`. `toDomain()` repairs
  rather than trusts: a non-positive/NaN quantity becomes 1 + ASSUMED; an unknown basis becomes
  ASSUMED (so the app asks). **4 JVM unit tests** in `app/src/test` (`./gradlew :app:testDebugUnitTest`).
- **Parser:** typed `ParseException` subtypes (Busy(retryAfterMs), QuotaExhausted,
  NotInForeground, Unavailable, BadOutput, TooLong, TimedOut, Failed) mapped from
  `GenAiException` codes. On BUSY it waits AICore's `retryDelay` (capped at 10 s) and retries
  `busyRetries` times (default 1). On bad output it retries once. Blank input → empty list with no
  call; over 600 chars → TooLong with no call. 20 s timeout.
- Prompt: still thin, and adds "drop items they didn't eat; keep only the corrected version;
  non-food → no items".
- **Eval runner:** reports `basis` + `sugar` (`fields` updated, so they're now scored); uses
  `busyRetries = 0` and finds the `GenAiException` through the cause chain; **stops early if the
  first 3 rows all fail**, so a schema Nano rejects can't waste a 30-minute run.
- The spike screen's sample now exercises the new fields: "2 roti, dal, chai without sugar aur ek
  glass doodh".

### 2026-10-14 — full p0 baseline (run 20261014-132010, runner v2)
**100% coverage. Exact 48.9% (116/237), item F1 0.926 (P 0.877 / R 0.981), quantity 93.3%,
unit 72.3%, false logs 12/12, 0 model errors, p50 4.0 s / p95 9.0 s.** The run took 33.7 min
(13.4 min of it pacing/backoff, 22 rows retried, max 3 attempts). Runner v2 works.
- **Latency grows ~1 s per item returned:** 3.8 s (1 item) → 7.8 s (5+). Output tokens dominate,
  so chunk 7 should shorten field names and the output generally.
- **Slowest calls are junk input:** "asdfgh" → 5 invented items in 12.8 s. `minItems = 1`
  costs accuracy *and* latency.
- **Drift is reversed** (first 50 rows 4.8 s → last 50 4.0 s): the unpaced opening burst ran hot,
  while AICore's pacing let the chip cool. The rate limit happens to prevent throttling.
- **Extra items (59), by cause:** 32 junk inventions ("hello" → roti, dal tadka, sabzi, curd) —
  schema. ~20 real: splitting named dishes (chole bhature, pav bhaji, haldi doodh), egg count as an
  item ("2 ande ka" → +ande), *dhai* not understood as 2.5, *double roti* split, corrections and
  negations not applied ("sorry 2 roti", "actually tofu", "no breakfast"). These are chunk 7 prompt
  work.
- **Units (~85 wrong):** glass→cup ×15 (cup missing from the enum), katori↔plate ×24 and
  piece→katori ×10 (default table never taught), slice/packet/teaspoon missing.
- **Scorer fix:** spelling variants now match per CONVENTIONS (edit distance 1 for 6–9 letters,
  2 for 10+; exact only for 5 letters or fewer, because 'dahi'~'dahl'). The count is reported
  ("4" in this run). Hindi plurals (kele, samose, parathe, ande) and *grilled chicken breast*
  were added to golden accept lists. Self-test: 13 checks.

### 2026-10-14 — chunk 5 first device run → baseline + runner v2
Run `20261014-112105` (prompt p0-spike, nano-v3): **189 of 237 rows were blocked by AICore,
not answered wrongly.**
- **134 × BUSY (rate limit).** Free for ~2 min (~13 calls/min), then ~1 call per 6 s. Runner v1
  retried every 0.3 s and burned the quota.
- **55 × BACKGROUND_USE_BLOCKED**, all in the first 2 min — the screen wasn't in front.
- **Baseline on the 48 rows that ran:** exact 47.9%, item F1 0.923, quantity 93.8%, unit 69.2%,
  false logs 2/2, **0 structured-output errors**. Failures: ~23 unit mistakes (mostly units missing
  from the schema: cup→glass, slice→piece; plus katori/plate defaults never taught), 8 extra items
  (junk inventions, unsplit combos), 4 quantities, 3 missed items.
- **Latency 3.4–4.0 s per successful call** (p50 3.9 s), from the very first row. Not throttling.
  A UX problem for chunk 7.
- **Runner v2:** waits for the foreground (activity onStart/onStop), honours
  `GenAiException.getRetryDelay()` on BUSY, then paces at 6.5 s; stops on the battery quota.
  Records `attempts`, `waited_ms` and `error_code` per row. **A full run now takes ~25 min.**
- **Scorer:** blocked rows (BUSY / background / battery / timeout) count against *coverage*, never
  accuracy. Coverage is shown first, with a partial-run warning. Real model errors still count as
  failures. Self-test now 11 checks.
- Error codes and rate limits are recorded in `API-NOTES.md`.

### 2026-10-14 — chunk 5 (eval harness) — BUILT
Split design, because Gemini Nano only runs on the phone:
- **Phone:** debug-only "Thali Eval" launcher entry (`app/src/debug/.../eval/`). It runs all 237
  golden inputs through the real parser and writes `files/eval/thali-eval-<run>.jsonl` (meta
  line + one line per row, flushed per row). Records model name, prompt version, latency and
  run offset. 20s per-row timeout, 250ms pause between rows, keeps the screen on, Share button.
  **No scoring on device.** `golden.jsonl` is copied into *debug* assets at build time (verified
  absent from release).
- **Mac:** `./eval` (newest file in `~/Downloads` or `evals/runs/incoming/`), `./eval <file>`,
  `./eval pull` (USB), `./eval selftest`. `tools/score_eval.py` writes
  `evals/runs/<run>/{report.md, summary.json, predictions.jsonl}` and one line per run to
  `evals/runs/index.tsv` for comparing runs.
- **Metrics, reported separately, never blended:** exact rows, item P/R/F1, quantity, unit, basis
  and sugar accuracy (scored only if the run's `fields` lists them), false-log rate on non-food
  input, errors, latency p50/p95/max, and thermal drift (median of first 50 vs last 50 rows).
  Per-category table. Every failure lists expected vs got and why.
- Matching: accept lists + plural normalisation; `alt` parses; `null` values not scored.
- **Self-test passes** (10 checks: perfect run = 100%, aliases/plurals, missing item, wrong unit,
  false log, wrong basis, alt parse, unscored vague quantity, parser without basis, errors).
- `GeminiNanoMealParser.PROMPT_VERSION` = `p0-spike`; bump it on every prompt/schema change.
- **Expect a poor baseline:** the spike schema still has `minItems = 1` (every junk row will be a
  false log) and lacks cup/slice/handful/packet/egg (those rows can't pass). That's chunk 6.

### 2026-10-14 — chunk 4 signed off
Yaksh reviewed every row and approved ("they seem fine"); 117 are ticked in the file, the rest
approved verbally.

### 2026-10-14 — chunk 4 review round 1
- **Incident:** re-running `golden_source.py` overwrote Yaksh's reviewed `golden-review.md` (127
  ticks plus comments). Recovered in full from VS Code local history
  (`~/Library/Application Support/Code/User/History/-344c186/xizs.md`). **Guard added:** the
  generator never overwrites an edited review sheet. It writes `golden-review.new.md` instead,
  unless run with `--merge-review`, which carries ticks over. The reviewed original is kept at
  `evals/golden-review.v1-reviewed.md`.
- Yaksh's comments, and the decisions taken (all four recommendations accepted):
  - **Unstated quantities → assume, then confirm** with highlighted chips; ask a question only for
    vague items; learn per-user portions. New per-item `basis`: stated / assumed / vague.
  - **Reference unit sizes accepted:** katori 150 ml, bowl 300, glass 250, cup 150, tbsp 15, tsp 5.
    "Small bowl" = katori. Plate sizes are per dish.
  - **Composite plates:** I draft the definitions, Yaksh reviews (chunk 8b).
  - **Fried-food overstatement:** fix before any UI shows numbers (chunk 8b).
  - Adopted from his comments: ranges use the midpoint (teen-chaar 3.5), chammach = tablespoon,
    a handful is its own unit, omelette is counted in eggs (2 by default), nariyal pani = one
    coconut, `sugar` modifier on drinks.
- Golden set regenerated: 187 stated / 159 assumed / 16 vague portions. **114 of 127 ticks
  carried over.** 13 previously ticked rows changed and need a second look. Every row Yaksh
  commented on was revised per his note.

### 2026-10-13 — chunk 4 (golden set) — DRAFTED, REVIEW PENDING
- `evals/CONVENTIONS.md` — the rules for a correct parse: names, Hindi fractions (paune/sawa
  as prefixes), default units per food family, combo splitting (dal chawal → 2 items, curd rice
  → 1), what is never logged (water, supplements, questions, negated items).
- `tools/golden_source.py` → `evals/golden.jsonl` + `evals/golden-review.md`. **237 rows** in 15
  categories: english 25, hinglish 40, hindi 20, fractions 20, measures 15, implicit 15, multi 20,
  combos 12, noise 12, typos 12, counts 10, negation 10, staples 10, junk 10, packaged 6.
- Each expected name has an `accept` list (roti/chapati/phulka…). `null` quantity or unit means
  genuinely vague, not scored. A few rows carry an `alt` parse where both readings are right.
- The generator validates: allowed units, positive quantities, lowercase names, no duplicate
  inputs.
- **Review = ticking `evals/golden-review.md`.** Fixes go into `golden_source.py`, then
  regenerate.

### 2026-10-13 — ANR fix — CONFIRMED on device by Yaksh.

### 2026-10-13 — ANR fix (download button)
Tapping "Download / refresh model" raised "wait or close" (an ANR, not a crash). No device was
attached for a trace, so this is a probable fix, not a confirmed one. Likely cause: ML Kit's
`download()` Flow collected on the main dispatcher, and called even when Nano was already present.
Fix: `GeminiNanoMealParser` and `FoodDatabase` are now **main-safe** (they switch to IO
themselves, `download()` uses `flowOn(IO)`). The button only downloads when the status is
Downloadable; otherwise it refreshes. DB lookups moved out of composition.

### 2026-10-13 — chunk 3b (plain foods) — DONE
- **26 USDA SR Legacy staples** via `tools/usda_staples.csv`: milk, curd/dahi, banana, apple,
  mango, orange, papaya, guava, grapes, watermelon, pomegranate, chikoo, white/brown bread,
  butter, ghee, sugar, honey, peanuts, almonds, cashews, coconut water, cucumber, tomato, oats.
  Hindi synonyms included (kela, doodh, dahi, badam, kaju, tamatar…).
- USDA is **public domain (CC0)**. Zip kept at `data/raw/` (gitignored). Rebuild:
  `python3 -I tools/build_db.py data/raw/Anuvaad_INDB_2024.11.xlsx app/src/main/assets/thali-foods.db --usda data/raw/FoodData_Central_sr_legacy_food_csv_2018-04.zip`
- New `dataset` column on `foods` makes every number traceable (`INDB-2024.11` or
  `USDA-SR-Legacy-2018`). USDA rows leave `freesugar_g` NULL: USDA reports *total* sugar, and
  fruit sugar isn't free sugar. Total sugar is stored separately in `food_nutrients`.
- Units are USDA's own portions (cup, oz, slice, piece). **Katori/glass conversions were
  deliberately not invented here** — chunk 10 handles household measures for all foods at once.
- Values checked against well-known references: medium banana 105 kcal, cup whole milk 149, tbsp
  ghee 112, slice white bread 77, tsp sugar 16. No synonym collisions between the two datasets.
- Not mapped, on purpose: full cream milk (~6% fat in India vs USDA's 3.25%), double-toned milk,
  chaas, paneer. Reasons are in the CSV header.
- `FoodDatabase.VERSION` → 2 so installed apps re-copy the asset. Spike sample string now
  exercises the new foods. APK `thali-chunk3b-debug.apk`, 15MB.

### 2026-10-13 — chunk 3 (food database) — DONE
- `tools/build_db.py` → `app/src/main/assets/thali-foods.db` (2.4MB). Stdlib only; run with
  `python3 -I tools/build_db.py data/raw/Anuvaad_INDB_2024.11.xlsx app/src/main/assets/thali-foods.db`.
- Tables: `foods` (headline macros, per-100g + per-serving, `serving_unit`, derived
  `serving_grams`), `food_nutrients` (32,448 micronutrient rows, long format), `food_synonyms`
  (1,946 auto-extracted + 9 manual), `meta`.
- Synonyms auto-extracted from INDB names (`/` splits + parentheticals). `tools/manual_synonyms.csv`
  adds only **unambiguous** names (phulka, chole, rajma, dosa, upma, chai). It also documents
  what is deliberately not mapped and why.
- Values rounded to 2dp (the sheet has float32 noise). Sanity check: Chapati is 36g and 73 kcal
  per piece.
- App: `food/FoodDatabase.kt` copies the asset to `noBackupFilesDir` with a versioned file name
  and opens it read-only. The spike screen now shows exact-match kcal per parsed item.
  **Debug APK 15MB.** `thali-chunk3-debug.apk` is at the project root.
- **Gap found:** INDB is a *recipe* table. **No plain milk, banana, apple, or curd.** Exact
  lookup also misses generic words (dal, paneer, biryani), which is expected until chunk 8.
- HealthifyMe researched at the user's request: its database is proprietary (100k+ entries, no
  published sources), so it can't be used. Legitimate top-up sources are listed in PLAN chunk 3b.

### 2026-10-13 — chunk 2 (food data) — PASSED
`Anuvaad_INDB_2024.11.xlsx` at `data/raw/` (1.0MB), from
https://www.anuvaad.org.in/wp-content/uploads/2020/07/Anuvaad_INDB_2024.11.xlsx

- **1,014 recipe rows × 82 columns.** Real composite Indian dishes: Chapati/Roti, Masala dosa,
  Idli, Sambar, Rajmah curry, parathas, khichdi, biryani, Matar ki sabzi.
- **Both per-100g and per-serving values**, plus a `servings_unit` column — so portions come
  with the data rather than needing invention.
- `servings_unit` is already household measures: bowl (269), plate (72), piece (57), tall glass,
  tablespoon, cup, slice, parantha, poori… **126 distinct units**, ~97 rows blank.
- **Names carry their own synonyms:** `Chapati/Roti`, `Pea curry (Matar ki sabzi)`,
  `Plain parantha/paratha`. Splitting on `/` and extracting parentheticals yields the synonym
  table nearly for free — chunk 3 should do exactly that rather than hand-curating.
- **Gaps found:** no chaas, no chole, no phulka. Expect a manual top-up list.
- Parsed with a stdlib xlsx reader (no openpyxl/pandas on this machine) — see
  `scratchpad/tools/xlsx_peek.py` if it's needed again.

### 2026-10-13 — chunk 1 (device) — PASSED
Installed on the Pixel 9 and confirmed working by Yaksh. Exact status/latency/token-limit
readings not captured; worth recording next time the phone is to hand.

### 2026-10-13 — chunk 1 (code)
Scaffolded the project. `MealParser` interface + `GeminiNanoMealParser` + `@Generable` schema
+ throwaway spike UI. Builds clean. Prompt is deliberately thin — real prompt work is chunk 7.
Two gotchas recorded in `API-NOTES.md`: `@Generable` classes can't be `internal`, and release
builds need ProGuard keep rules or structured output silently returns nulls.

### 2026-10-13 — scoping
Project framed. Research in `../brainstorming/on-device-llm-apps/`.
