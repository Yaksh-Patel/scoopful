# Scoopful

(Developed as **Thali**: the folder, package `com.yaksh.thali` and code names keep that name.)

A diet tracker for Indian food that you talk to. Type or say *"2 roti, dal tadka, aadha katori
sabzi"*, or take a photo of the plate, and it logs each item with real nutrition numbers. Built and
tuned on a Pixel 9; runs on any Android 8+ phone (64- and 32-bit ARM). Current release: **1.3**.

## Features

### Logging

- **Confirm before it logs.** What you typed becomes chips; anything assumed is highlighted. Every
  item can be corrected in two taps (amount, unit, the food itself, the meal).
- **The + button** opens every way to add: say it, type it, scan a barcode, photo of the plate,
  search the food list, copy a meal from another day, your usual meal, My foods. Your usual foods
  for the current meal also sit above the input as one-tap chips.
- **Photo of a meal:** Gemini names what's on the plate and guesses amounts; every chip comes back
  highlighted to confirm. Asks once before sending photos.
- **Barcode:** Google's scanner (no camera permission) → Open Food Facts, then USDA's branded foods.
- **Search:** the food list first; generic words ask, with the usual dish first ("chutney" → green
  chutney). Not there? Search online (USDA FoodData Central, Open Food Facts) or add it yourself.
- **My foods:** your own foods and packets, filled by hand, from an online result, or from a photo
  of the nutrition label (read on the phone; a figure it isn't sure of is left empty, never
  guessed). Home recipes build a dish from ingredients and servings. A saved food's full name in a
  sentence ("ghar ki dal") picks it.

### Today

Any day: swipe or tap the week strip.

- **The day's tracker:** calories against your target, with protein, carbs and fat; fibre and
  cholesterol below, saying how many items have no figure. Seven styles: Ring, Big number, Bars,
  Calculator, Rings, Timeline, Plate.
- **Water:** + and − by the glass.
- **What's for the next meal:** suggests a meal you've had before and not for the longest, counted
  per dish (roti and chai don't count), so everything comes round before anything repeats. Ate this,
  Another, Not today, or Don't suggest. History only, no model.
- **Layout:** reorder or hide the day, next-meal and water cards; the meal list always stays.

### History and goals

- **History:** week, month or year; tap a day to open it. Averages use only days with at least two
  meals and say how many were left out. Weight chart from weigh-ins. No streaks, no red days.
- **Goals:** a calorie target worked out from you or typed, plus protein, fibre and a cholesterol
  limit. Your katori/bowl/glass/cup sizes set what "a katori" means.

### Health conditions

You → About you ticks **diabetes or prediabetes**, **high blood pressure** or **high cholesterol**.

- Foods to watch are tagged (High sugar, Salty, Fried, High sat fat) on the confirmation chips,
  logged rows and meal headers ("2 to watch"). Said as "to watch", never "wrong".
- A figures row under the tracker adds free sugar, salty items or saturated fat, one per ticked
  condition.
- Tags come from fixed per-100 g thresholds and the food database's tags, never from the model.
  Nothing ticked, nothing changes.

### Appearance

You → Appearance, with a pinned live preview.

| Group | Options |
|---|---|
| Looks | Thali, Minimal, Data, Night, Plate in one tap; any change after shows as Custom |
| Tracker | style (above); headline Eaten or Left; macros as tiles, one bar or hidden; protein track and fibre row on/off |
| Colour | Saffron, Haldi, Neel, Geru, Mono; light surfaces Warm paper or Cool white, dark ones Dark, True black or Dim; high contrast; Match wallpaper |
| Shape and type | corners, cards, buttons; font Expressive, Plain or Digital; Comfortable or Compact |
| Feel | motion Full or Calm; haptics on/off |

### Everything else

- **Widget:** today's ring, plus say, type, scan and photo buttons (as many as fit) and +. Follows
  the palette.
- **Health Connect:** meals out, weigh-ins in.
- **Reminders** for a meal only when it has nothing logged; **backup** to a file and **CSV export**;
  first-run setup (target → portions → keys).

## How a meal is parsed

```
sentence ─┬─ a free cloud model (Gemini / Groq), paid ones if switched on ─┐
          └─ Gemini Nano on the phone, when offline ───────────────────────┴→ items → food database (SQLite) → arithmetic → screen
```

**The language model is a translator, not a knowledge base.** It turns words into fields (name,
amount, unit) and never supplies a nutrition number. A figure nobody knows shows as "–", never a
guess.

**Who reads a meal.** Each meal goes to the next usable model in a rotation, free ones first. A
model at its daily limit rests and the next takes over.

| Model | Key | Default |
|---|---|---|
| Gemini 3.6 Flash, Gemini 3.5 Flash-Lite | one free Gemini key | on |
| Gemini 3.1 Flash-Lite | same key | off (slow, refused meals) |
| GPT-OSS 120B on Groq | free Groq key | on |
| Claude, ChatGPT | paid | off |
| Gemini Nano | none, on the phone (Pixel 9) | offline only |

With no key and no Nano, typing searches the food list instead, so logging always works. Keys are
entered in You → Models, with steps for getting a free one, and stored encrypted on the phone. Only
the sentence is sent, never the log.

## Food database

Every number comes from a database: the bundled [INDB](https://www.anuvaad.org.in/) recipe sheet
plus some USDA SR Legacy foods, your own foods, or a packet's label.

`app/src/main/assets/thali-foods.db` is generated from the two source files in `data/raw/` by the
command at the top of `tools/build_db.py`. Decisions live in `tools/*.csv`: fried-food oil, portion
sizes, plates and drinks, corrections to implausible rows, dishes left with unknown cholesterol,
and the fried and salty tags (`watch_tags.csv` → table `food_tags`). The build stops on any
implausible row, or any dairy/meat dish with unknown cholesterol, that has no recorded decision, and
it writes `evals/db-audit.md`. After a rebuild, bump `FoodDatabase.VERSION`.

## Build and run

Android Studio's JDK 17 and SDK 36. Kotlin and Compose, AGP 8.13.2 (see `STATUS.md` for why
versions are capped). minSdk 26; ABIs arm64-v8a and armeabi-v7a.

```sh
./gradlew :app:assembleDebug        # debug APK, includes "Scoopful Eval"
./gradlew :app:assembleRelease      # minified; signed if a key is set up (below)
./gradlew :app:testDebugUnitTest    # JVM tests, including food matching on the real database
./eval selftest                     # the eval scorer's own tests
adb shell am start -n com.yaksh.thali/.eval.EvalActivity   # open Scoopful Eval (no icon)
```

**Devices:** checked on emulators `Pixel_9` (Android 17; everything except Nano), `Thali_API30`
(Android 11) and `Thali_API26` (Android 8).

## Signing

The release build reads `~/.thali/keystore.properties` (or the path in `THALI_KEYSTORE_PROPERTIES`)
with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Without it, release APKs come out
unsigned. Keys never go in this folder. Every release must use the same key, or it won't install
over the last one.

## Tools

| Script | What it does |
|---|---|
| `tools/build_db.py` | Builds the food database (above) |
| `tools/palette_check.py` | Checks every palette × surface × contrast and, with `--write`, generates `ui/theme/Palettes.kt`. Change colours here; never hand-edit `Palettes.kt` |
| `tools/seed_emulator.py` | Fills an emulator with three months of sample log for screenshots |
| `tools/seed_from_csv.py` | Seeds an emulator from a CSV export (or `fake_log.py`'s output) |
| `tools/suggest_dryrun.py` | Reference for the next-meal rules; `SuggestionsParityTest` keeps the app in step |
| `tools/golden_source.py` | Generates `evals/golden.jsonl` |
| `tools/match_review.py` | Writes the food-matching review sheet |
| `tools/label_ocr.sh` | Re-records label readings for `LabelParserTest` |

## Releases

**Download:** [scoopful-1.3-2026-12-23.apk](scoopful-1.3-2026-12-23.apk) (25 MB), the latest build
of 1.3, with the fixes made since its first release.

APKs are committed at the repo root as `scoopful-<version>.apk`, with the build date added for a
rebuild of the same version. All are signed with the same key.

| Version | Code | Date | Headline |
|---|---|---|---|
| 1.0 | 2 | 2026-10-29 | First signed build, for friends' testing |
| 1.1 | 3 | 2026-11-13 | Next-meal suggestions |
| 1.2 | 4 | 2026-11-14 | Appearance |
| 1.3 | 5 | 2026-11-18 | Health conditions; saturated fat (log DB v7) |

## Project notes

| File | What it is |
|---|---|
| `CLAUDE.md` | Short project context, where things are, the rules that never bend |
| `STATUS.md` | Where things stand and what's been learned (read this first) |
| `PLAN.md` | Plan 2: the chunked work plan and the backlog |
| `docs/brainstorming/` | Scope and decisions for appearance, health conditions and suggestions |
| `docs/archive/` | Earlier plans and their full logs (Plan 1: chunks 1–17) |
| `UI-PLAN.md` | Screens, colour tokens, the no-red rule |
| `API-NOTES.md` | Verified ML Kit GenAI signatures |
| `evals/` | Golden set, food-matching answer key, label and meal photos, eval runs, review sheets |

## Licences

- **INDB** (© Anuvaad Solutions) states no licence. Its data is here only because this personal,
  non-commercial project is built on it; the rights stay with its authors, and nothing here licenses
  it for reuse. **Contact them before any app release.** It will be removed if they ask.
- **USDA** SR Legacy and FoodData Central are public domain. The IFCT 2017 npm package is AGPL and
  deliberately not used.
- **Open Food Facts** (searched online, never bundled) is ODbL, credited in You → Food data. Foods
  saved from online sources stay on the phone.
- **Fonts:** Bricolage Grotesque, Plus Jakarta Sans, JetBrains Mono and DSEG7 are SIL OFL 1.1; their
  licences ship in `assets/licenses/`.
