# Scoopful

(Developed as **Thali**: the folder, package `com.yaksh.thali` and code names keep that name.)

A diet tracker for Indian food that you talk to. Type or say *"2 roti, dal tadka, aadha katori
sabzi"* and it logs each item with real nutrition numbers. It runs on a Pixel 9, fully on device.

## How it works

```
sentence → Gemini Nano (on device) → structured items → food database (SQLite) → arithmetic → screen
```

**The language model is a translator, not a knowledge base.** It turns words into fields (name,
amount, unit) and never supplies a nutrition number. Every number comes from the bundled food
database: the [INDB](https://www.anuvaad.org.in/) recipe sheet plus a few USDA SR Legacy foods,
with fried-food oil, portion sizes and implausible rows corrected by documented rules
(`tools/*.csv`). If the on-device model isn't available, typing searches the food list instead.

- **Today:** what you typed becomes chips that you confirm, and anything assumed is highlighted.
  Every item can be corrected in two taps. Search adds foods without the model, and your usual
  foods come first.
- **History:** a week, month or year. Averages use only days with at least two meals logged and
  say how many days were left out. There are no streaks and no red days.
- **Settings:** theme, daily target (with history), and the size of your katori, bowl, glass and cup.

## Build

Android Studio's JDK 17 and SDK 36. Kotlin and Compose, AGP 8.13 (see `STATUS.md` for why
versions are capped).

```sh
./gradlew :app:assembleDebug        # debug APK, includes "Scoopful Eval" (no icon: adb shell am start -n com.yaksh.thali/.eval.EvalActivity)
./gradlew :app:assembleRelease      # minified, arm64 only, signed if a key is set up (below)
./gradlew :app:testDebugUnitTest    # JVM tests, including food matching on the real database
./eval selftest                     # the eval scorer's own tests
```

**Release signing:** the build reads `~/.thali/keystore.properties` (or the path in
`THALI_KEYSTORE_PROPERTIES`) with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.
Without it, release APKs come out unsigned. Keys never go in this folder.

**Device:** Pixel 9 / 9 Pro (not 9a) with AICore and Gemini Nano. Everything except parsing also
runs on the `Pixel_9` emulator. `tools/seed_emulator.py` fills it with three months of sample log
for screenshots.

## Food database

`app/src/main/assets/thali-foods.db` is generated. To rebuild it, download the two source files
into `data/raw/` (not committed, links in `tools/build_db.py`), then run the command at the top of
that file. The build stops on any implausible row that has no recorded decision, and it writes
`evals/db-audit.md`.

## Data licensing

INDB states no licence. This is fine for personal use, but **contact the authors before any public
release**. USDA SR Legacy is public domain. The IFCT 2017 npm package is AGPL and deliberately not
used. Open Food Facts (searched from the add sheet, never bundled) is ODbL: credited in Settings →
Food data. Products the user saves from it are kept on the phone only. The bundled fonts
(Bricolage Grotesque, Plus Jakarta Sans) are SIL OFL 1.1; their licences ship in `assets/licenses/`.

## Project notes

| File | What it is |
|---|---|
| `CLAUDE.md` | Short project context and the rules that never bend |
| `PLAN.md` | Plan 2: the chunked work plan in progress |
| `STATUS.md` | Where things stand and what's been learned |
| `docs/archive/` | Earlier plans and their full logs (Plan 1: chunks 1–17) |
| `UI-PLAN.md` | Screens, colour tokens, the no-red rule |
| `API-NOTES.md` | Verified ML Kit GenAI signatures |
| `evals/` | Golden set, food-matching answer key, eval runs, review sheets |
