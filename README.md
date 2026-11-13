# Scoopful

(Developed as **Thali**: the folder, package `com.yaksh.thali` and code names keep that name.)

A diet tracker for Indian food that you talk to. Type or say *"2 roti, dal tadka, aadha katori
sabzi"*, or take a photo of the plate, and it logs each item with real nutrition numbers. Built and
tuned on a Pixel 9; runs on any Android 8+ phone (64- and 32-bit ARM).

## How it works

```
sentence ─┬─ a free cloud model (Gemini / Groq), paid ones if switched on ─┐
          └─ Gemini Nano on the phone, when offline ───────────────────────┴→ items → food database (SQLite) → arithmetic → screen
```

**The language model is a translator, not a knowledge base.** It turns words into fields (name,
amount, unit) and never supplies a nutrition number. Every number comes from a database: the bundled
[INDB](https://www.anuvaad.org.in/) recipe sheet plus some USDA SR Legacy foods (fried-food oil,
portion sizes and implausible rows corrected by documented rules in `tools/*.csv`), your own foods,
or a packet's label. A figure nobody knows shows as "–", never a guess.

**Who reads a meal.** Each meal goes to the next usable model in a rotation: free ones first (Gemini
3.6 Flash and 3.5 Flash-Lite on one free Gemini key, GPT-OSS 120B on a free Groq key), paid ones
(Claude, ChatGPT) only if switched on. A model at its daily limit rests and the next takes over.
Offline, Gemini Nano reads it on the phone where the phone has it (Pixel 9). With no key and no
Nano, typing searches the food list instead, so logging always works. Keys are entered in You →
Models, with steps for getting a free one, and stored encrypted on the phone. Only the sentence is
sent, never the log.

## The app

**Today** (any day: swipe or tap the week strip)
- What you typed becomes chips to confirm; anything assumed is highlighted. Every item can be
  corrected in two taps (amount, unit, the food itself, the meal).
- Calories against your target in a ring; protein, carbs and fat; fibre and cholesterol, with how
  many items have no figure.
- Water: + and − by the glass. Your usual foods for this meal sit above the input as one-tap chips.
- **What's for the next meal:** a card suggests a meal you've had before and not for the longest, counted per
  dish (roti and chai don't count), so everything comes round before anything repeats. Ate this puts it on the strip;
  Another, Not today, and Don't suggest (back in You → Meal suggestions). History only, no model.

**The + button** opens the ways to add: say it, type it, scan a barcode, a photo of the plate, search
the food list, copy a meal from another day, your usual meal, My foods.
- **Photo of a meal:** Gemini names what's on the plate and guesses amounts; every chip comes back
  highlighted to confirm. Asks once before sending photos.
- **Barcode:** Google's scanner (no camera permission) → Open Food Facts, then USDA's branded foods.
- **Search:** the food list first, generic words asking with the usual dish first ("chutney" → green
  chutney). Not there? Search online (USDA FoodData Central and Open Food Facts), or add it yourself.

**My foods:** your own foods and packets, filled by hand, from an online result, or from a photo of the
nutrition label (read on the phone; a figure it isn't sure of is left empty, never guessed). Home
recipes: build a dish from ingredients and servings. A saved food's full name in a sentence ("ghar ki
dal") picks it.

**History:** week, month or year; tap a day to open it. Averages use only days with at least two
meals and say how many were left out. Weight chart from weigh-ins. No streaks, no red days.

**You:** goals (calorie target worked out or typed, protein, fibre, a cholesterol limit), weight,
your katori/bowl/glass/cup sizes, My foods, models and keys, meal reminders (only when that meal has
nothing logged), backup to a file and CSV export, Health Connect (meals out, weigh-ins in), theme,
food data credits and licences.

**Also:** a home-screen widget (today's ring, plus say, type, scan and photo buttons, as many as fit, and +) and first-run setup
(target → portions → keys).

## Build

Android Studio's JDK 17 and SDK 36. Kotlin and Compose, AGP 8.13 (see `STATUS.md` for why
versions are capped). minSdk 26.

```sh
./gradlew :app:assembleDebug        # debug APK, includes "Scoopful Eval" (no icon: adb shell am start -n com.yaksh.thali/.eval.EvalActivity)
./gradlew :app:assembleRelease      # minified; signed if a key is set up (below)
./gradlew :app:testDebugUnitTest    # JVM tests, including food matching on the real database
./eval selftest                     # the eval scorer's own tests
```

**Release signing:** the build reads `~/.thali/keystore.properties` (or the path in
`THALI_KEYSTORE_PROPERTIES`) with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.
Without it, release APKs come out unsigned. Keys never go in this folder.

**Devices:** checked on emulators `Pixel_9` (Android 17; everything except Nano), `Thali_API30`
(Android 11) and `Thali_API26` (Android 8). `tools/seed_emulator.py` fills one with three months of
sample log for screenshots.

## Food database

`app/src/main/assets/thali-foods.db` is generated from the two source files in `data/raw/` (INDB and
USDA SR Legacy) by the command at the top of `tools/build_db.py`. The build stops on any implausible
row, or any dairy/meat dish with unknown cholesterol, that has no recorded decision, and it writes
`evals/db-audit.md`. After a rebuild, bump `FoodDatabase.VERSION`.

## Data licensing

INDB states no licence. This is fine for personal use, but **contact the authors before any public
release** (and keep this repository private until then). USDA SR Legacy and FoodData Central are
public domain. The IFCT 2017 npm package is AGPL and deliberately not used. Open Food Facts (searched
online, never bundled) is ODbL: credited in You → Food data. Foods the user saves from online sources
stay on the phone. The bundled fonts (Bricolage Grotesque, Plus Jakarta Sans) are SIL OFL 1.1; their
licences ship in `assets/licenses/`.

## Project notes

| File | What it is |
|---|---|
| `CLAUDE.md` | Short project context, where things are, the rules that never bend |
| `PLAN.md` | Plan 2: the chunked work plan and the backlog |
| `STATUS.md` | Where things stand and what's been learned (read this first) |
| `docs/archive/` | Earlier plans and their full logs (Plan 1: chunks 1–17) |
| `UI-PLAN.md` | Screens, colour tokens, the no-red rule |
| `API-NOTES.md` | Verified ML Kit GenAI signatures |
| `evals/` | Golden set, food-matching answer key, label and meal photos, eval runs, review sheets |
