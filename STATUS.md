# Status — Plan 2

**Current chunk:** none planned. Health conditions (chunks 44–45) are done: You → About you ticks diabetes, high BP or high
cholesterol, and Today marks foods to watch and adds their figures. Released in 1.3.
**Bug fixes (2026-12-22, from a code review; no version bump, not yet on a release):**
- **Widget day roll-over:** it kept showing yesterday after 04:00 in a living process (`provideGlance` loaded only once).
  `DayWidget.Day` now carries its log day and reloads when stale. `widget/DayRollover.kt` is an inexact alarm just after
  04:00, armed only while a widget is placed. `MainActivity.onResume` refreshes the widget, except in the 10 s cold-start window.
- **API keys:** `CloudKey.load` deleted the key on any decrypt error. Now it deletes only on a tag mismatch, a missing or
  invalidated Keystore key, or a corrupt blob. Other errors retry once and keep the key.
- **Rotation and network errors:** one provider's network error no longer ends the rotation. `online()` is asked: no
  network stops at once; otherwise that provider's models are skipped and the meal moves on ("couldn't connect" rest,
  1 min, only if another provider got through).
- **Parse time:** the rotation is capped at 20 s, and Nano's whole parse at 25 s. HTTP is cancellable (`CancellableHttp`,
  `Http.call`), so leaving the screen drops the request.
- **Checked:** JVM tests 323 (0 failed, 3 skipped). On the AVD: the type-to-search fallback (no keys, no Nano there);
  the widget placed and showing the log; the alarm armed for 04:01 and cancelled when the widget was removed.
- **Not checked:** a real cloud parse (no keys on the AVD), and the alarm actually firing at 04:00.
**Medium fixes (2026-12-22, same review; no version bump, not yet on a release):**
- **Build:** main didn't compile: the widget commit (11311c9) had dropped `online = ::online` from `FallbackMealParser`. Put back.
- **Restore is atomic:** `log/LogRestore.kt` copies the backup beside the log, checks it (read-only open, user_version
  1..7, quick_check, the tables its version needs), moves the live log and sidecars to `.bak`, renames the copy in and
  opens it (migrating). A failed open or a changed entry count puts the old log back; a `.bak` left by a cut-off restore
  is put back on the next open. A read-write lock in `MealLog` keeps queries out while files move.
- **Shared queries:** `log/KeyedShare.kt` runs one query per day/range for all its watchers (Today held ~8), collapses
  bursts of writes, and never hands a `first()` a list from before a finished save (the widget). Explicit columns.
- **Today typing:** the input text is its own `StateFlow`, read only by the bar; a keystroke no longer recomposes the
  three day pages (`DayPage` is skippable in the Compose report; `app/compose-stability.conf` makes `LocalDate` stable).
- **Food lookups:** `FoodLoader` caches up to 512 foods by code (the bundled DB is read-only).
- **Baseline profile:** `:baselineprofile` module; the profile is generated on the AVD and committed in
  `app/src/release/generated/`. Regenerate (AVD up, keeps app data): `./gradlew :app:generateReleaseBaselineProfile
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`. Takes ~10 min; it fails if another session drives the AVD at the same time.
- **Checked:** JVM tests 342 (0 failed, 3 skipped); assembleDebug and assembleRelease (profile packed). On the AVD: typed
  a meal, the search fallback, logged it; swiped days; History; backed up 522 entries, restored an Oct 29 (443 entries,
  older schema, migrated to v7, Today re-read), then the new backup back.
- **Not checked:** startup timing with the profile on a real phone; the rollback path on a device (JVM-tested only).
**Small polish (2026-12-22, same review; no version bump, not yet on a release):**
- **Screen reader:** every tracker style speaks one line from `dayFigures()` (macro styles add `macroWords`); charts, week
  strip, entry rows (with a Delete action), the widget and its buttons speak their figures; titles are headings
  (`SectionTitle` sets it); switch rows are one toggleable element; choosers are selectable groups.
- **Touch targets:** 48 dp on the input bar, quick chips, header round buttons, steppers, links and the add hub pills.
  Still under 48 dp (left to keep the look): `Segmented` and the tab bar (44), EmptyPlate's suggestion pills, NextMealCard's
  meal bubbles (34), the widget's buttons (44), year-chart bars and month cells.
- **Contrast** (`palette_check.py` now also checks surface on accentText, accentText on edge, inverse accent on
  textPrimary; 50/50 pass, `Palettes.kt` unchanged): dark `outline` was the edge colour (fields had no border, an off
  switch's thumb vanished) → textSecondary; snackbar Undo was the fill (fails in 42 of 50 combinations) → inversePrimary;
  the reminder time picker, the add hub field border and the katori slider's tick dots fixed too.
- **Bar gap and no red (Yaksh, same day):** every fill sits a `BAR_GAP` (2 dp of card, `ui/Kit.kt`; `ringTrack` for rings,
  the widget too) clear of its track, so it reads against the card: the pairs that were 2.04–2.87:1 on the track are now
  3.00–3.87:1. Invalid number fields use the palette's accentText (`error` slot, 4.54–17.34:1), with words saying what's
  wrong. Left: the katori slider's thumb (accentFill) is 1.5–2.1:1 on raised in light.
- **Empty and error states:** History for a new user, no weigh-ins, My foods with none, recipe search with no results,
  Health Connect missing; backup/restore/CSV failures say what happened and whether the log changed (no raw exception);
  a failed parse offers "Search the food list"; failed or empty online search offers "Add it yourself". No red anywhere.
- **Per-call work:** DateTimeFormatters in History, Charts, the widget and four Settings pages, and Regexes in the parser,
  matcher, label parser, `Amounts.foodLabel` and Open Food Facts, are constants now.
- **Checked:** JVM tests 342 (0 failed, 3 skipped); assembleDebug. On the AVD (shared with other sessions): Today, the add
  hub, History, You in Saffron light; Today (Bars), You, Reminders, Appearance in Neel dark. `uiautomator dump` shows the new
  labels ("263 of 2,000 kcal, 1,737 left", "…Protein 12 of 60 grams, carbs 33 grams, fat 8.7 grams", "Previous month",
  "December 2026: no full days yet, 1 of 22 days logged", "Breakfast reminder") and 48 dp (126 px) targets; dark off
  switches now have a visible outline and thumb.
- **Not checked:** TalkBack itself (headings and roles don't show in a dump); the other tracker styles, Haldi/Geru/Mono,
  high contrast and the widget on the AVD; the backup/restore failure messages (no failing file tried).
**Phone check to add:** the marks on the confirmation chips. Yaksh may ask for them to be removed (2026-11-18). Health conditions were scoped 2026-11-18 as chunks 44–45 in PLAN.md; decisions in
`docs/brainstorming/health-conditions.md`. Appearance scoped and decided 2026-11-13: chunks 38–43 in PLAN.md, with scope and
decisions in `docs/brainstorming/appearance.md`.
- **Chunk 38 (done 2026-11-13):** You → Appearance has a pinned live preview, plus corners, cards, buttons, font, density, motion and haptics.
- **Defaults** are pixel-identical to 1.1, compared on the AVD across 5 screens in light and dark.
- **Hero number:** it now shrinks to fit its ring. At 1.3× font it overlapped the stroke even before this chunk.
- **Chunk 39 (done 2026-11-13):** five palettes, Cool white, True black, Dim, high contrast, Match wallpaper, and the widget following the palette.
  - **Generated colours:** they come from `tools/palette_check.py --write`. Never edit `Palettes.kt` by hand.
  - **Default look** is unchanged: `PalettesTest` pins it to the old hand-written values, and the AVD screenshots match.
  - **Shadow tint:** `SHADOW_TINT` stays warm brown in every palette. It's subtle enough not to matter.
- **Chunk 40 (done 2026-11-14):** tracker styles Ring, Big number, Bars and Calculator; headline Eaten/Left; macros as tiles, one bar, or hidden; protein-track and fibre-row switches.
  - **Default look** is unchanged: Today, History and You are pixel-identical to chunk 39 on the AVD (only a 2 px swipe difference when scrolled).
  - **Checked on the AVD:** every style in light and dark, on an empty day, an over-target day and at 1.3× font; Plain and Digital fonts; Calm with Compact; digits rolling (10× animator scale).
  - **Screen reader:** every style says "1,380 of 2,000 kcal, 620 left" and offers "Change the daily target".
  - **Lesson:** the AVD had been up a day and was swapping (ANR on start). Restart it before a long screenshot session.
- **Chunk 41 (done 2026-11-14):** Rings (concentric) and Timeline trackers; see PLAN for what the rings show and what a sitting is.
  - **Checked on the AVD:** light and dark, an empty day, an over-target day, 1.3× font, one sitting and six; the picker at 3 + 3.
  - **AVD gotcha:** a blind tap once set the app's own Theme to Dark. If shots come out dark with night mode off, check the `theme` pref.
- **Chunk 42 (done 2026-11-14):** the Thali plate tracker. Checked in light and dark, Mono, high contrast (Saffron light, Neel dark), over target, empty, 1.3× and Compact.
- **Chunk 43 (done 2026-11-14):** looks (Thali, Minimal, Data, Night, Plate) with Custom detection, and reorder or hide Today's cards. See PLAN for the decisions.
- **AVD helper:** set look prefs on the AVD with a small script that edits `shared_prefs/settings.xml` through `run-as`. It's not in the repo; rewrite it if needed.
- **Phone check to add:** that the haptics switch silences everything.
Next-meal suggestions (36a, 36, 37) were done 2026-11-13:
- **Engine:** `log/Suggestions.kt`. `SuggestionsParityTest` holds it to `tools/suggest_dryrun.py`, so a rule changes in the script first.
- **Card:** `ui/today/NextMealCard.kt`, plus You → Meal suggestions.
- **Rules** were settled on a made-up log. Re-run the script on a real export once Yaksh has a few weeks of meals.
- **Checked** on the Pixel_9 AVD in light and dark mode, seeded with `tools/seed_from_csv.py`.
**Phone check to add to the batch:** the card with his real log, once there's enough of it (hidden until then).
Plan 2's chunks 18–35 are done; Backlog still open.
**Decided 2026-10-25:** name **Scoopful** (26); nutrients **fibre + cholesterol** only (28).
**Waiting on Yaksh (not blocking):** a few of his own packet labels to add to `evals/labels/` (29 was built on 19 Open Food
Facts photos); 5–10 of his own meals with what was in them, to score chunk 30.
**Cloud eval, only when Yaksh asks:** `./eval cloud next` (Gemini free tier: 20 calls/day/model).
**Prompt c2 eval, 2026-11-14 (Yaksh asked):**
- **Groq** (GPT-OSS 120B): **all 279 rows, 95.7% exact** (fresh 92.5%, dev 100%, holdout 95.5%), 0 false logs of 17, 0 model errors. Finished 2026-11-18.
- **Gemini, as of 2026-11-20** (all 40 fresh rows done on every model):
  - 3.5 Flash-Lite: 83/279 rows, **96.4% exact**, fresh 92.5%, dev 100% (39/39).
  - 3.6 Flash: 70/279, **91.4%**, fresh 87.5%.
  - 3.1 Flash-Lite: 47/279, **89.4%**, fresh 90.0%.
  - About 10–12 more days of free quota per model would finish the holdout rows. Only when Yaksh asks.
- **All of them pass Nano's 82.5% gate**, with no false logs.
- **Gemini latency:** often over the app's 10 s timeout (p50 8–11 s on the Flash models; p95 30–50 s). The rotation and its timeout absorb this.
- **Gemini's first pass** answered 1 row per model; Google was likely refusing under load. A second pass minutes later got 19–20 rows each.
Gemini run progress 2026-10-22: 18/277 (17/18 exact). Gate: fresh ≥ Nano's 82.5%.
Groq run 2026-10-24: 79/277 (fresh 40/40 = **87.5%**, passes; dev 94.9%). Continue the 198 holdout rows
(~150/day): `CLOUD_PROVIDER=groq CLOUD_PACE_MS=11000 CLOUD_BATCH=140 ./eval cloud next`.
**Release 1.3 (2026-11-18):** `scoopful-1.3.apk` (tracked in git since 54bc158), versionCode 5, the same certificate as 1.0–1.2. Adds health
conditions (About you, the marks, the figures row) and saturated fat (log DB v7). Upgrade rehearsed on the AVD: 1.2 with the
520-entry backup restored, then 1.3 installed over it. History was pixel-identical afterwards, and About you and Today worked.
**Release 1.2 (2026-11-14):** `scoopful-1.2.apk` (tracked in git since 54bc158), versionCode 4, the same certificate as 1.0 and 1.1 (checked
with apksigner). Adds appearance: 7 tracker styles, 5 palettes, light and dark variants, high contrast, Match wallpaper, shape,
font, density, motion and haptics, looks, and Today's layout. The minified build was smoke-tested on the AVD.
**Phone check to add:** the haptics switch, and dragging a Today card on a real touch screen.
**Release 1.1 (2026-11-13):** `scoopful-1.1.apk` (tracked in git since 54bc158), versionCode 3, same key as 1.0 (certificate checked): adds
next-meal suggestions. Installs over 1.0 and keeps the log.
**Release 1.0 (2026-10-29):** `scoopful-1.0.apk` in this folder (tracked in git since 54bc158), signed with `~/.thali/thali-release.jks`,
versionCode 2, for friends' testing only. Every later APK must be signed with the same key or it won't install over it:
**back up `~/.thali/` somewhere safe** (not this repo). Moving from the debug build: back up in You → Backup & export,
uninstall the debug app, install 1.0, restore the file, re-enter keys (never in backups), re-add the widget. Rehearsed on
the Pixel 9 AVD: 443 entries, My foods, water, goals all came back.
**Waiting on Yaksh (not blocking):** `evals/data-review.md`; a look at `tools/cholesterol_gaps.csv` (105 dishes left
unknown; my calls, see chunk 28).
**Phone check for chunks 25–35:** the Add sheet with the real keyboard; the portion slider; the tab switch; the + hub's Say it
and Scan; Today's fibre/cholesterol row; the widget on his launcher; a reminder actually arriving (Pixel battery rules
differ from the AVD); Health Connect with Fit; cold start time of the **release** build (debug is 7–13 s on the AVD).
**Next session's candidates:** 29 and 30 once his own photos arrive; later a hand-built Indian dish database.
**Remote:** `git@github.com:Yaksh-Patel/scoopful.git` (private, pushed 2026-10-29). Keep it private until the INDB
licence is answered.
**Phone-only, still unseen:** Nano parsing, real latency, IME on a real keyboard, a real barcode scan, inline speech
recognising words (the AVD can't), the row→sheet morph at full speed.
**Last updated:** 2026-10-29 (backlog 0–1, other phones, 3.1 Flash-Lite off)

---

Plan 1's full log (chunks 1–17) is in `docs/archive/v1/STATUS-v1.md`, older detail in
`docs/archive/v1/STATUS-archive.md`. **Don't read them unless a chunk needs that history**; the
decisions and lessons that still apply are carried below.

## Decisions locked

- Target: **Pixel 9** (confirmed, not a 9a).
- No bundled model; system Gemini Nano via ML Kit GenAI Prompt API.
- LLM parses language only; all nutrition numbers come from SQLite.
- arm64-v8a + armeabi-v7a, minSdk 26, compileSdk 36 (any phone since 2026-10-29; built and tested on Pixel 9).
- Cloud parser (chunk 14): one free Gemini key, used whenever online, no toggle; Nano otherwise.

## Version ceiling
AGP 8.13.2 caps the dependency versions. Hit and resolved:
- `compose-bom` **2025.10.01** (compose ui 1.9.4). 2026.09.00 needs AGP 9.1 + compileSdk 37.
- `lifecycle` **2.9.4**. 2.11.0 needs AGP 9.1.
Upgrading AGP later means installing SDK 37 — a deliberate choice, not a drive-by.

## Lessons that still apply

- **Generators never overwrite a reviewed sheet** (golden-review.md was clobbered once, recovered
  from VS Code local history). They write `*.new.md` instead. Same for `match-review.md`.
- **Edit scripts assert their anchor**: an unasserted edit silently dropped an alias in chunk 7.
- **Fresh and unseen rows are never tuned on.** Fixes they reveal go in, but no new number is
  claimed for them.
- **Heat dominates device latency** (Tensor G4 throttles after ~3 min of load). Quote cool-phone
  figures: ~5.3 s for 1 item.
- **AICore limits:** ~13 calls/min free, then ~1 per 6 s; calls fail when the app isn't in the
  foreground. The eval runner (v4) paces for both. Details in `API-NOTES.md`.
- **Release builds need ProGuard keep rules** for `@Generable` classes, or structured output
  silently returns nulls (`API-NOTES.md`).
- Every food row carries `dataset` (INDB-2024.11 / USDA-SR-Legacy-2018). USDA rows leave free
  sugar NULL (USDA reports total sugar). Rebuild command: top of `tools/build_db.py`.
- **INDB numbers can be recipe artefacts:** frying oil, boiling water, a whole pot as "1 bowl".
  Judge data by what a screen would show (FoodDataTest ranges), not by whether the match is right.

## Blocked / open

- ⚠️ **IFCT 2017 via the `ifct2017` npm package is AGPL-3.0-or-later.** Using it would arguably
  make the whole app AGPL. Not used. A deliberate decision for Yaksh if raw Indian ingredients
  (atta, raw dals, paneer) are ever needed.
- ⚠️ **INDB licence is unstated.** The site calls it "open-access" with no licence file and a
  "© 2021 Anuvaad Solutions" footer. Fine for personal use; **email the authors before any
  public release.** Not a blocker for building. *(2026-12-23, Yaksh: the GitHub repo may go public as a
  portfolio piece; the app itself isn't being distributed. This replaces "the repo must stay private" below.)*
- Raw-food table (stage 1, n=1095) not yet obtained — the download is the **recipes** table only.
  Relevant to the 8b coverage gap (raw paneer, raw dals).
- Device readings from chunk 1 were not recorded numerically (status/latency/token limit).
  Capture them opportunistically when next on the phone.


## Log

### 2026-10-29 — release 1.0 for friends
- versionName 1.0 / versionCode 2. `assembleRelease` (R8 minified, shrunk): 24 MB, v2-signed with the release key,
  arm64-v8a + armeabi-v7a.
- Checked on the Pixel 9 AVD with the **release** build: cold start 3.6 s (debug was 7–13 s); backup from debug →
  uninstall → install 1.0 → restore (443 entries 2026-08-01…10-29, My foods, goals); Gemini key check; a typed meal
  read by Gemini 3.6 Flash ("ghar ki dal" → the recipe); online search (USDA); label photo OCR (ML Kit: 448 kcal,
  7/78.4/11.8 g, 25 g added sugar, 20 g serving); barcode by hand → Open Food Facts (Parle-G); Health Connect
  permission + sync; the widget and its picker preview. No crash in any of it.
- Licence: friends-only testing is still distribution of INDB data; told Yaksh the practical risk is low and to email
  the authors anyway; required before anything public.

### 2026-10-29 — widget redesign
- Yaksh: "very weird and randomly placed visuals… sizes not good… not all markers". The old widget had two layouts
  (110 dp and 250 dp wide) at fixed sizes, so bigger placements left holes, and showed only calories.
- New `DayWidget`: `SizeMode.Exact`, parts measured from the real size. 2×2: ring + "left". Tall narrow: + protein/carbs/fat
  rows with bars and an Add button. 3×2: ring + compact macro lines + 4 buttons. 4×2: ring + "left" + macro tiles (bars =
  share of energy, as on Today) + 5 buttons. 4×3/4×4: header, macro rows, fibre/cholesterol/water, labelled buttons,
  spare height shared between sections. Buttons share the row by weight (the last one was clipped by rounding).
  Water writes now redraw it (`MealLog.waterChanges`). Real picker preview. Checked light and dark on the Pixel 9 AVD at
  2×2, 2×4, 3×2, 4×2, 4×3, 4×4, and on Android 11 (rounded, tinted). + opens the hub.
- "Can't load widget" seen on the AVD = the launcher still pointing at the APK path from before `adb install -r` ("Failed
  to open APK … I/O error"); restarting the launcher fixes it. If Yaksh sees it after installing a new APK: remove and
  re-add the widget (or restart the phone).
- Lint caught `remember { vm.open(day) }` returning Unit (yesterday's History fix): now returns the day; same behaviour,
  rechecked (26 → 27 → 25 open correctly).

### 2026-10-29 — backlog 0–1, other phones, 3.1 Flash-Lite off by default
- **Own recipes by full name** (backlog 1): `food/OwnNames.kt`. When the typed sentence holds a My food's whole name
  (2+ words, in order) and the parser returned a shorter name inside it ("ghar ki dal" → "dal"), that item is the My
  food. "1 katori dal" alone never pulls it in. 7 JVM tests; on the Pixel 9 AVD "1 katori ghar ki dal and 2 roti" →
  *1 katori Ghar ki dal* (Gemini 3.6 Flash, one call). Text only; the photo path is unchanged.
- **Chutneys** (backlog 0): named chutneys already matched exactly; the bug was a bare "chutney" (what that photo
  run returned) offering whatever sorted first: Plum. Now a bare generic word still asks but puts the usual dish
  first, in the chips and the search box: chutney → Green, red chutney → Tomato, dal → Mixed dal (was *Dal chawal*),
  sabzi → Aloo ki sabzi, raita → Cucumber, pickle/achar → Mango, kheer → Rice kheer, halwa → Suji. `FoodMatcher.USUAL`
  (INDB codes, names only). Also: a food INDB serves by the "jar" (Green chutney 24 g, pickles) now opens in
  tablespoon/teaspoon from search, not "1 glass jar".
- **Other phones**: armeabi-v7a added (APK 46 → 47 MB debug); reminder `notify` guarded against a withdrawn
  permission (lint MissingPermission gone). AVDs `Thali_API26` (Android 8.0, google_apis) and `Thali_API30`
  (Android 11, Play) created (cmdline-tools installed into the SDK). Checked on both: onboarding, search → log, History,
  You, reminders (Android 8: armed, fired via `am broadcast` as root, notification shows and opens Today), Health
  Connect (Android 8: "isn't available", switch stays off). No crashes. Found and fixed on the way: You → Models said
  "meals are read on this phone" where there's no Nano: now "add a free key to type meals"; onboarding's last page
  says "Search a food…" instead of "Try 2 roti, dal tadka" on such phones.
- **Gemini 3.1 Flash-Lite starts off** (`CloudModel.startsOn`); a switch the user flipped is kept.
- Tests: 254 JVM, all green.
- **History → a past day bounced back to the last day opened** (Yaksh, on the phone): the past-day screen is one
  shared view model; its day pager was created on the old day and its first "settled page" report swiped the screen
  back there right after `open(new day)`. Fixed both ends: `open` runs before the screen first reads it
  (`ThaliApp`), and the pager reports only pages it moved to (`drop(1)`). Reproduced on the old build (26 → 27 → 25 all
  showed 26), gone on the new one, including after deleting a day's every entry.

### 2026-10-28 — USDA FoodData Central as a second online source
- Yaksh asked whether Google's nutrition box could be scraped: no (terms, captchas, no API, unreliable for Indian
  dishes). Its plain-food data is mostly USDA FoodData Central, which has a free official API, so that was added.
- `online/UsdaFoods.kt`: search = one POST to `/fdc/v1/foods/search` over Foundation, SR Legacy and FNDDS (foods as
  eaten: it even has "Dal", 145 kcal), per 100 g, every figure incl. fibre and cholesterol (energy falls back to the
  Atwater ids Foundation foods use); barcode = Branded, exact UPC match only. `OnlineSources` asks Open Food Facts and
  USDA together (one failing still shows the other) and scans OFF then USDA. Results grouped "General foods · USDA"
  then "Packets · Open Food Facts". Saved foods: source `usda:<fdcId>[@<barcode>]`, link to the FDC page, rescans find it.
- Key: `DEMO_KEY` by default (**10 calls an hour**, shared per IP), or the user's own free key (1,000/hour) in You →
  Food data, with how-to steps (api.data.gov/signup); stored encrypted in the `cloud` prefs, so never backed up.
- AVD: "avocado" → USDA list → "Avocado, raw" 160 kcal, P 2 C 8.53 F 14.66, fibre 6.7, chol 0 → saved `usda:2709223`.
  JVM 248 (+7 `UsdaFoodsTest` on responses recorded 2026-10-28).
- Later (Yaksh): a hand-built Indian dish database. Not started.

### 2026-10-28 — phone feedback: protein powder, screen sizes, key help, water −
- **"I had 30 g of leanfit company protien powder and 1 cup of 2% fat milk" → nothing logged** (Yaksh's phone).
  Reproduced on the JVM: Gemini 3.6 Flash read it, but **3.5 and 3.1 Flash-Lite returned nothing** (protein powder read
  as a "supplement", then the whole sentence judged not food) and Groq dropped the powder. Rotation hands meals to
  every seat, so it depended on which one's turn it was. **Prompt C2** (`CloudVariants.C2`, now DEFAULT): supplements =
  pills/tablets/capsules/vitamins only; protein powder, whey, shakes and bars are food; one food eaten makes it a log.
  Targeted check (`C2Check`, 18 sentences × 3 seats × both prompts): not-food rows unchanged (12/13 Lite, 13/13 Groq;
  the 1 miss, "slept at 11", errors in both); food sentences **3–4/5 under C1 → 5/5 under C2 on every seat**.
  **Eval on the day's free quota (2026-10-28, Yaksh asked):** Groq 139/279 rows (all 40 fresh, 38/39 dev, 61 holdout):
  **95.0% exact**, F1 0.993, 0 false logs of 10 not-food rows; fresh 92.5% (c1: 87.5%). On the 78 rows both prompts
  answered, **c1 70 exact → c2 75, no row worse** (kam cheeni chai, haldi doodh, 1 litre buttermilk, chai twice, "skipped
  dinner, just had green tea"). Gemini: 3.6 Flash 12 rows (quota mostly spent on testing) 83%, 3.5 Flash-Lite 20 rows
  85%, 3.1 Flash-Lite 6 rows (14 refused by Google, "high demand") 83%: all fresh rows, small samples. Continue with
  `./eval cloud next <model> c2-supplements` (Groq: `CLOUD_PROVIDER=groq CLOUD_PACE_MS=11000 CLOUD_BATCH=140`). Golden rows noise-013
  (this sentence) and noise-014 ("vitamin D tablet and 2 roti") added; BasisRulesTest now 359/365 (all 3 new items right).
  AVD: the exact sentence → 2 chips: Milk 2% fat ✓, "leanfit protein powder · not in the food list" → Search → Open Food
  Facts → "Plant-based protein powder - Leanfit" → 30 g = 118 kcal, 22.5 g protein → saved.
- **"Didn't read as food" is no longer a dead end:** the message has Search the food list for it, and a ×. It now sits
  on its own card (in the screenshot it was bare text drawn over the hero), and a short fade sits behind the chips and
  bar so the scrolling day doesn't show through.
- **Screen sizes:** at Display size Large the tab bar kept its full width and squeezed the + into a sliver. The bar now
  takes what the + leaves, and when three labels don't fit only the selected tab shows its label (icons keep their
  names for TalkBack). Checked on the AVD at Display size Large, at 1.3× font, and as a 720×1600 phone (360 dp) at 1.3×
  font: Today, the hub, History, You, Models all fit; AVD restored to normal afterwards.
- **Getting a key, for first-timers:** each provider card now has "How to get a (free) key": 1. Open <site> ↗ (opens
  the browser; URLs checked 2026-10-28; Claude's moved to platform.claude.com), then 3 plain steps, then "paste it
  below". `CloudProvider.keyUrl/steps`.
- **Water:** a − button beside + (the long-press nobody found is gone).

### 2026-10-26 — chunk 30 DONE: photo logging
- **Parser:** `parse/PhotoMealParser.kt`, Gemini with the photo inline (base64), the same response schema as text,
  variant `ph1-plate` (name what's on the plate, count what can be counted, a bowl = 1 katori, skip garnish; never
  numbers of nutrition). Every item comes back **ASSUMED**, so every chip is highlighted for the user to confirm. Tries
  each Gemini model that's on, in turn (quota/busy → next). The photo is shrunk on the phone first (`photo/MealPhoto.kt`:
  ≤1024 px, JPEG 82, upright via ImageDecoder): ~150 kB.
- **Eval on 10 Wikimedia Commons photos** (CC BY/BY-SA, `evals/photos/ATTRIBUTION.md`, key by eye in `key.tsv`):
  `./gradlew :app:testDebugUnitTest --tests '*PhotoEvalRun*' -PphotoEval` (10 calls of free quota) →
  **27 of 28 dishes found, 2 extras among 44 named** (`evals/runs/photos-ph1-plate-2026-10-26T16-51-46.md`). The miss: fried rice named "veg biryani". Counts looked
  right (3 idli, 2 bhature, 4 puri). Amounts aren't scored on web photos (unknown): **Yaksh's own meals will score those.**
- **App:** the add hub's Photo (was "soon"): Take a photo (camera app, no permission) or Choose one (photo picker).
  First use explains what's sent: the shrunk photo to Google with the user's key; Scoopful keeps no copy; on the free
  tier Google may use it to improve products (stated plainly: the plan's "nothing stored off the phone" can't be
  promised on the free tier). No Gemini key → a message pointing to You → Models. The widget gained a Photo button and
  now shows as many buttons as fit its width, More always last.
- AVD: Gemini key re-entered (wiped by chunk 33's restore test) → hub → Photo → consent → idli plate → "Got it: 5 items ·
  Read by Gemini, from the photo": 3 idli, 1 vada, 2 katori sambar, coconut chutney, and green + tomato chutney landed on
  one "Plum chutney" chip (ambiguous match, 9 other candidates) → saved, entries carry `[photo]`.
- JVM 240 (+3 `PhotoParserTest`; `PhotoEvalRun` skipped unless asked).
- Release APK is now 17.5 MB (was 4.9): chunk 29's bundled on-device text model. Size isn't a constraint (2026-10-23).

### 2026-10-26 — chunk 29 DONE: Indian packets, label photos
- **Test set without waiting on photos:** 19 nutrition-table photos of Indian packets from Open Food Facts (CC BY-SA,
  `evals/labels/ATTRIBUTION.md`), from clean tables to glare, crumpled packs, 300 px thumbnails, US-style panels, run-on
  prose and two Balaji layouts that print every figure half a row above its name. Answer key read by eye
  (`evals/labels/key.tsv`), not from OFF's typed numbers.
- **Reading:** ML Kit text recognition, bundled Latin model (`label/LabelReader.kt`, offline, nothing sent). The real
  phone readings are recorded for JVM tests: `tools/label_ocr.sh` pushes the photos into the debug `LabelOcrActivity`
  and pulls `app/src/test/resources/labels/*.json` (pushes into Android/data aren't visible to the app on 11+).
- **Parsing** (`label/LabelParser.kt`, pure): table mode (name column, figure columns, per-100 column from its header,
  kcal and mg figures as anchors so a shifted or gappy table can't silently mis-pair) and inline mode ("Protein-4.7g",
  "4.2g of Protein", "includes Og Added Sugars"). Checks turn figures into **doubts**, never guesses: range, leading zero
  ("079"), a 9 where a g should be, letters glued on ("8Ag"), added sugar > carbs, P+C+F > 100, Atwater ±25%, and an
  unclean table makes all its figures doubts (a dropped digit, "45kcal" for 445, looks fine alone).
  `LabelParserTest` (+ `build/reports/labels.md`): **58 of 114 figures filled, 56 left for the user, 0 wrong**. The gate
  is 0 wrong. Clean tables, US panels and prose fill fully; glare/crumpled/thumbnail photos mostly fall to doubts.
- **App:** the add-a-food form has "Fill from a photo of the label" (camera via TakePicture into the cache, or the photo
  picker; no permissions). Trusted figures fill in; doubts leave the field empty with "Photo: "4.T", check it" (or
  "Couldn't read this row"). An unknown barcode now offers **Photograph the label** (camera opens at once) or Type it in;
  saved with `barcode:<code>`, so a rescan finds it.
- AVD: unknown code 8909999991233 → Photograph → (camera app opened; the AVD camera can't see a packet) → Choose one →
  Parle-G label → 6 figures filled, 20 g serving, per 100 g → saved → rescanned → straight to "Parle-G biscuits, 90 kcal".
  Bourbon label: protein shown as a doubt, Save waits for it. Barcode sources researched: none usable (PLAN.md).
- JVM 236 (+3 label tests; LabelTraceTest writes a tuning trace).

### 2026-10-26 — chunk 35 DONE: home recipes
- `food/Recipe.kt`: ingredients (food code, amount, unit), servings, optional cooked weight. `make()` = `Nutrition.whole`,
  the composite arithmetic moved out of `FoodLoader` so plates and recipes share one rule (an unknown part → the whole's
  fibre/cholesterol unknown). Per 100 g uses the cooked weight when given; a serving is total ÷ servings.
- Saved as a My food (`source = recipe`, log DB **v6** `my_foods.recipe` JSON), so it matches by name, logs in its
  serving unit or katori, and reopens in the recipe editor. You → My foods → "Add a home recipe": search ingredients,
  −/+ amount, unit chips, servings, cooked weight, live "1 plate = 121 g · 88 kcal" with fibre and cholesterol.
- AVD: "Ghar ki dal" = 2 katori mixed dal + 1 tbsp ghee + 1 tomato, 4 servings → logged "1 plate Ghar ki dal",
  121.5 g, 87.8 kcal, fibre 1.79 g, cholesterol 8.19 mg. **Gap seen:** typed "1 katori ghar ki dal", Groq returned
  the name as "dal" and the matcher offered Dal chawal; searching the list found it. The prompt drops what it reads as
  a qualifier; worth a parser look (a chunk of its own; prompts change only as new variants).
- JVM `RecipeTest` on the real DB: a recipe of dal chawal's parts equals the composite; cooked weight; unknown part.

### 2026-10-26 — chunk 34 DONE: Health Connect
- `health/HealthSync.kt` (connect-client 1.1.0, signatures checked with javap): each entry → one `NutritionRecord`
  (energy, protein, carbs, fat, fibre, cholesterol, name, meal type; free sugar left out: HC's "sugar" is total
  sugar), client id `scoopful-entry-<id>`, version = hash of what it says. `HealthPlan.diff` (JVM-tested): new →
  written, edited → replaced, deleted → removed, other apps' records never touched, an item timed later today waits.
  Weigh-ins from other apps come in for days without one typed here (last reading of the log day).
- Last 30 days kept in step after every log change (2 s debounce) and on launch. You → Health Connect: one switch →
  HC's own permission sheet; refused or revoked → shown Off. Manifest: WRITE_NUTRITION, READ_WEIGHT, the rationale
  intent and the Android 14 `VIEW_PERMISSION_USAGE` alias.
- **AVD (API 37, HC built in):** two bugs found and fixed: (1) reading nutrition without a filter needs READ permission
  for other apps' data → now `dataOriginFilter` = our package only; (2) the evening paneer curry (20:30) was "in the
  future" at noon → skipped until its time. Then 142 of 143 entries in HC; editing the banana → "wrote 1, removed 1".

### 2026-10-26 — chunk 33 DONE: backup and export
- `backup/Backup.kt` (pure, JVM-tested): a zip of `backup.json` (format, created, log schema, entries), the log DB
  (`VACUUM INTO` snapshot) and `settings` + `food-choices` prefs as typed JSON. The keys file (`cloud`) can't be
  written (asserted). Refuses a non-Scoopful file or one from a newer app, with a sentence.
- `BackupService`: back up / check / restore via the system file picker (no storage permission); restore shows what's
  in the file first and asks; `MealLog.replaceWith` closes, swaps, reopens (upgrading an older backup), re-queries;
  `Settings.load()` reruns. CSV: log (every nutrient a column, unknown = blank, RFC 4180), weigh-ins, water, through the
  share sheet (`ExportFileProvider`: its own class, or it merges with the debug eval provider).
- **AVD round trip:** backed up 436 entries (10.9 kB zip, no keys) → `pm clear` → onboarding → Skip → restore →
  "Restored 436 entries"; every entries and my_foods row identical by hash; goals, reminder, glass size back. Health
  Connect's switch came back on but its permission didn't (wiped), so the page showed it Off: correct.

### 2026-10-26 — chunk 32 DONE: water and reminders
- **Water:** log DB **v5** `water(day, ml)`, ml not glasses, so a glass size changed later doesn't rewrite past
  days. `MealLog.water/waterRange/addWater` (never below 0; a day back at 0 loses its row). Today: `WaterCard` under
  the hero: + adds one of the user's glasses (Your portions → glass), long-press anywhere on the card takes one off
  (also a TalkBack action), eight drops fill in saffron (no new colour), "3 glasses · 750 ml". Past days editable too.
  History: "500 ml · water · 1 day", averaged over the days with any water (an unlogged day isn't a dry one).
- **Reminders:** You → Reminders: breakfast 10:30, lunch 14:30, dinner 21:30, all off until switched on; times via a
  Material time picker. `ReminderReceiver`: inexact `setWindow` (15 min; no exact-alarm permission), fires → notifies
  only if that meal has nothing logged on that log day (`Reminders.due`, JVM-tested incl. the 04:00 boundary) → arms
  the next day. Re-armed on BOOT_COMPLETED, MY_PACKAGE_REPLACED and every launch. POST_NOTIFICATIONS asked on the first
  switch-on; refused → switch stays off and the page says where to allow it. Tap → Today ready to type; "Say it" action.
- **Bug found on the AVD and fixed:** re-arming inside a reminder's own window (an app update or launch at 11:21 for
  an 11:20 reminder not yet fired) pushed it to tomorrow, so today's never came. `nextAt` now keeps today while inside
  the 15-min grace unless it already fired today (`reminder-state` prefs, device state, not backed up). AVD: lunch at
  11:20 → fired 11:31 "Nothing logged for lunch yet" + "Say it"; tap → Today; re-armed for 27 Oct 11:20.
- **ANR found and fixed:** cold launches on the AVD showed "Scoopful isn't responding": a Glance widget update is a
  WorkManager job, and one landing in the 7–13 s debug cold start went unanswered. The launch-time widget refresh now
  waits 10 s and skips when its numbers haven't changed; reminder arming moved to IO. Three cold launches after: no ANR.

### 2026-10-26 — chunk 31 DONE: home-screen widget
- `widget/DayWidget.kt` (Glance 1.1.1): 4×2 "Scoopful today": ring + kcal, "of 2,000 kcal", "1,332 left", buttons Say ·
  Type · Scan · More (the add hub; Photo waits for chunk 30). Small (2×2) size: ring only, a tap opens the hub.
- Glance can't draw: the ring is two white bitmap masks tinted with day/night `ColorProvider`s from the theme tokens,
  so it follows the phone's dark theme with no redraw (checked). Icons are vector drawables (Material paths).
- Buttons start MainActivity (now `singleTop`) with an extra (`WidgetAction`); ThaliApp acts on it once: Say =
  `requestListen`, Type = new `requestType` (input bar focused, keyboard up), Scan = Add sheet scanning, More = hub.
- Freshness: AppGraph redraws it on every log write and target change (debounced 400 ms; skipped when none placed),
  plus `updatePeriodMillis` 30 min for the 04:00 roll-over. `Settings.awaitLoaded()` so a cold widget never shows defaults.
- AVD: placed from the widget picker; Type → Today with the keyboard; logged a banana → widget 563 → 668 kcal; dark;
  More → hub. A "Can't load widget" tile already on the AVD home page isn't ours. JVM 212.

### 2026-10-26 — chunk 28 DONE: fibre and cholesterol
- **Data check (the finding):** INDB's cholesterol counts egg, chicken, fish, curd, butter, ghee and cheese but **not
  milk, paneer, chhena, khoa, and some mutton** (other recipes in the same sheet do count mutton/khoa: mutton do piaza
  77.9 mg, plain burfi 38.1). 25 of 30 paneer dishes were < 10 mg/100 g, 32 of 42 milk dishes < 3. The 2026-10-25
  coverage note ("0 on 367, the plant dishes") was wrong: many of those zeros mean "not counted". An undercount that
  looks real is the worst failure for a "stay under" limit, so: `tools/cholesterol_gaps.csv`, 126 decisions,
  **105 unknown** (stored NULL → "–"), 21 ok (tea/instant coffee: a splash of milk ≈ 3 mg a cup; savoury porridges;
  broths). Rule: unknown when the missing part adds ≥ 10 mg to a usual portion; in doubt, unknown. Gate: a dish whose
  name says dairy/meat (`DAIRY_MEAT`) with < 15 mg and no row fails the build (checked: 112 undecided without the file).
  Unnamed ones found by calcium (cereal-in-milk ASC051–055, rasgulla family, likely-paneer koftas/seekh kebab).
  Fibre: sound (INDB carbs exclude fibre, so fibre > carbs on some vegetables is expected). USDA staples: all 38 have both.
- **Food DB:** `cholesterol_mg` is now a headline column (INDB sheet + USDA 1253); fried corrections scale it with the
  non-fat part, as before. Diffed against the old DB: every other number identical, cholesterol identical to the mg
  on every kept row. `FoodDatabase.VERSION` 5. A composite with an unknown part is unknown (none today).
- **Log DB v4:** `fibre_g`, `cholesterol_mg` on entries and my_foods, NULL for everything before. AVD: 431 seeded
  entries migrated, all "–". An old entry's sheet shows its snapshot ("fibre – · cholesterol –"); editing it rewrites
  the snapshot from the food, as kcal always did.
- **Screens:** Today's hero row under the macros (value, "N items unknown", with a goal a grey track and "18 g to go" /
  "295 mg to spare" / "40 mg over"; contrast 5:1 on the track both themes). Item sheet line. History: fibre/cholesterol
  tiles average **only counted days where every item has the figure** ("9.8 g · 1 of 20 days"); a first version
  averaged known items over all days and showed 0.5 g, an undercount, so it was changed. Free sugar keeps "% known".
  My foods form + Open Food Facts (`fiber_100g`; `cholesterol_100g` is grams → ×1000). Label hint above 1,200 mg/100 g.
- **Goals:** `goal/Goal.kt` (protein, fibre, cholesterol limit), each a `TargetHistory` (protein's prefs key kept).
  You → Goals "Other goals" card; one `GoalDialog` (was `ProteinDialog`). Suggestions: fibre 14 g/1,000 kcal of the
  target (US AI), cholesterol 300 mg ("the long-used daily limit": US guidelines until 2015).
- AVD: "2 roti, dal tadka, paneer curry" via Groq → fibre 9.8 g, cholesterol 5 mg, "1 item unknown"; goals set; old
  day "–"; History; dark mode; form. AVD now has those 3 entries today and both goals on (test data; backup of the
  log before this chunk is not kept).
- JVM 212 (+10).

### 2026-10-26 — chunk 27 DONE: navigation and the add hub
- **Design first:** three layouts mocked in the app's palette (`docs/nav-options/preview.html` → `options.png`);
  Yaksh picked **C: Today · History · You + a + beside the bar**, and kept Today's type bar.
- **You tab** = the old Settings home, retitled, no back arrow at its root, regrouped (Goals, Weight, Your portions,
  My foods | Models | Appearance, Food data, About). Weight is a row with the last weigh-in that opens History (the
  chart and card live there; not duplicated). Today's gear is gone; onboarding text now says "the You tab".
- **Add hub** (`ui/add/AddHub.kt`, a sheet from the + on every tab): type field (sent like the bar), Say it (Today's
  bar starts listening: `TodayUi.listen`), Scan (the Add sheet opens with the scanner already started,
  `Sheet.Add.scan`), Photo ("soon", chunk 30), Search, copy yesterday's meal, **Pick a day…** (History; a past day's
  meal headers now have a copy button → today's strip, numbers recomputed), usual foods, My foods. Everything
  switches to Today so the strip shows. The barcode button left the search box (the item sheet's search too).
  AVD: every way walked from Today/History/You (2 taps each); type → Groq read it; copy from 22 Oct → 2 items.
- **Tab-switch stutter, measured:** baseline (old bar) 3.2% janky. The first new bar was 20–40% janky: (1) a capsule
  drawn into the shadowed pill redrew the pill and shadow every frame of the spring (snapping it: 3.9%, which proved
  it); now the capsule is its own layer, placed in a layout lambda → **3.2–3.9% janky, p50 17–19 ms** on all three
  pairs, same as the old bar. The remaining ~1–2 janky frames per switch are the incoming screen's first
  composition; zero would need all three screens kept composed (memory/start-up cost): not done. (2) A write-if-
  changed guard on the tabs' bounds (an equal write re-placed the bar). The screen transition is a plain 180 ms fade.
- **Found on the way: idle CPU.** Today's empty day kept a debug build's main thread at ~90% forever: the katori's
  endless steam (the old thali's too). Now it plays 3 cycles and settles, at most once a minute → idle 0%.
- AVD cold start of a debug build is 4.5–12 s (same on the previous commit; not a regression; check release on the phone).
- The AVD's prefs changing between sessions (katori 200, glass 195, Groq off) was Yaksh trying the app on the AVD,
  not a bug. Restored to katori 175, glass 250, Groq on for testing.
- JVM 202 (no new tests: all UI wiring). The + lost its coloured shadow while bisecting (cheaper; looks fine).

### 2026-10-25 — chunk 26 DONE: Scoopful, and a brighter icon
- **Name:** everything a person sees says Scoopful: launcher label, onboarding welcome, About, messages that named
  the app, Open Food Facts User-Agent (`Scoopful/<version> (personal)`), the debug eval screen. Package id, folder,
  code names (`ThaliCard`, `Theme.Thali`, logcat tag `Thali`) unchanged on purpose.
- **Icon:** three options drawn as SVG and previewed under launcher masks, light/dark wallpapers and themed mono
  (`docs/icon-options/preview.html` → `options.png`). Yaksh picked **A · heaped katori**: a dark katori heaped with
  rice and a coriander leaf on a saffron→marigold gradient. Adaptive vectors: background (gradient), foreground,
  and its own monochrome layer (heap, leaf and bowl with a gap at the rim). Rejected: B spoonful (first draft read
  as a magnifier, redrawn side-on), C bright thali.
- AVD: drawer shows "Scoopful" + icon in light and dark; themed ("Minimal" in Wallpaper & style → Icons) applies on
  the home screen only on this launcher: checked there, light and dark. Launcher set back to Default icons; a
  Scoopful shortcut stays on the AVD home screen.
- Follow-up (Yaksh, 2026-10-26: yes): the in-app thali drawings became the icon's katori, `ui/KatoriDrawing.kt`
  (icon's own path strings on a saffron disc, steam + a swaying leaf, still under Remove animations), on Today's empty
  day and the onboarding welcome. `ThaliDrawing` removed. AVD: light, dark, welcome.
- JVM 202.

### 2026-10-25 — chunk 25 DONE: fixes and settings cleanup
- **Barcode not-found glitch, reproduced on the AVD** (scanner's manual entry, code 8909999991233; 10× animator
  scale, back-to-back `screencap`): "Add it from the label" opens the form in the Add sheet; the form is taller than
  the space above the keyboard, so the sheet sat full-height while the keyboard left, then **re-anchored and dropped
  ~40 dp** once it had gone. Fix: the form fills the sheet's height (`MyFoodForm(modifier = fillMaxHeight)`), so the
  sheet never changes size; the keyboard only shrinks the form's scroll area. Same fix covers "Not in the list? Add it".
- **Second glitch found** checking the other views: search → Open Food Facts (or Scan) with the keyboard up flashed a
  different keyboard layout (number row) as it hid: the focused field left the screen and the IME restarted on
  nothing. Clearing focus wasn't enough; now the sheet hides the keyboard, waits for the IME inset to reach 0 (≤ 1 s),
  then switches view. Search itself rides down with the keyboard: fine.
- **System back** inside the Add/item sheet's search now steps back one view (form → search, results → search,
  barcode → search) instead of closing the sheet and losing what was typed.
- **Models page: switches only.** `RotationMode` gone; `CloudRotation` always asks free seats first, with separate
  turns for free and paid (the old stable sort gave free seats uneven turns once paid ones were on: g1,g2,g1,g1).
  The old `rotation` pref is removed on load (checked on the AVD: seeded `TAKE_TURNS` → gone). Home summary is
  "Gemini ×3 · Groq". AVD: Groq key saved through the app, a meal → "GROQ answered". Paid keys not saved (would
  spend); free → paid → Nano is covered by `CloudRotationTest` (rewritten for free-first, +1 test).
- **Portion slider** (`ui/portions/VesselSlider.kt`), in Settings → Your portions, onboarding's katori step (large) and
  the item sheet's "change": vessel drawn to scale (katori, bowl, glass of lassi, cup with handle; all against one
  1 l reference so a 300 ml bowl never looks smaller than a 200 ml katori), Medium as a dashed outline, ml readout
  with −/+ (a drag moves 5 ml in ~13 px), Small/Medium/Large as tick dots and tappable labels (spread apart when they'd
  touch: the bowl's), haptic tick when passing one. Ranges katori/cup 50–400, glass 100–600, bowl 100–1000; snaps to
  5 ml under 200, 10 under 500, 25 above. Saved when a drag ends, not per frame (a size change rewrites the open entry).
  AVD: katori 175 ml via −/+ → "1 katori Mixed dal" logged as **175 g**, 108 kcal. Light and dark.
- **AVD lessons:** (1) DNS on the emulator died after long uptime (`ping` → unknown host; Open Food Facts timed out
  while the Mac reached it). Restart with `emulator -avd Pixel_9 -dns-server 8.8.8.8,1.1.1.1`. That cold start came
  back without Thali (chunk-19 lesson) and the first `adb push` after boot left a **0-byte** file on the device, so the
  "seeded" log was empty: check sizes on the device before copying. AVD now: seeded log (431 entries), Groq key, katori 175.
- JVM 202 (+5: snapping/nudge, label spreading ×3, free/paid turns).

### 2026-10-25 — chunk 24 DONE: motion and voice
- **Row → sheet morph** (`ui/Morph.kt`). A ModalBottomSheet is its own window, out of a shared element's reach, so
  a logged entry's sheet is now a `MorphSheet` drawn in an overlay above everything in ThaliApp (one
  `SharedTransitionLayout`); scrim tap, back, or a drag down on the handle (> 120 dp or a fling) close it. The row
  (`MorphSource`) keeps its height while hidden, so the list doesn't close up underneath. Chips and Add keep their
  ModalBottomSheet. `ItemSheetBody` is the shared content of both containers.
- **Lessons (AVD, at 8–20× animator scale, raw `screencap` frames):** (1) a composable lambda handed to another
  composition through State never looks changed (Compose keeps one wrapper, swaps its body) → the sheet stuck
  on its spinner; `InOverlay(value) { }` passes data instead. Casting composable lambdas crashes (ClassCastException).
  (2) An `AnimatedVisibility` first composed visible doesn't animate → the first open popped; `MutableTransitionState(false)`.
  (3) Both sides at the default fade looked see-through mid-way (dark); arriving side 120 ms, leaving 380 ms, the
  sheet's own exit 160 ms, and the row's swipe box filled with `surfaceRaised`. (4) Damping 0.9 overshot; now 1.
  Name/kcal travelling on their own (nested shared bounds) lagged then popped: dropped. Making the sheet opaque with
  `EnterTransition.None` broke the close geometry (bounds shot to the top): reverted.
- **Seen, not fixed:** slowed 12×, the closing sheet's contents trail faintly outside the shrinking bounds for ~1
  frame (~200 ms real). Worth a look on the phone.
- **Inline speech** (`speech/SpeechInput.kt`): bar becomes "Listening…" / the words so far (start-ellipsised), a
  28-bar waveform from `onRmsChanged`, Cancel, Stop with a halo that swells with the voice. Final result (or the last
  partial) is sent, as the dialog's was. RECORD_AUDIO on first tap; refused → system dialog. Errors: nothing heard →
  "Didn't catch that"; network → "Speech needs a connection right now"; anything else → system dialog. Cancelled on
  ON_STOP. Manifest: `<queries>` for `RecognitionService` (Android 11+ can't see it otherwise).
- AVD: permission prompt on first tap; bar + waveform in light and dark, bars rising with `say` through the host mic
  (`adb emu avd hostmicon`); recognition itself fails there (network recogniser error, no offline en-IN pack) →
  fallback dialog / connection message. Morph open/close in light and dark, drag-to-close, delete from the sheet
  (fades, no row to return to).
- **Reduce motion** (`ui/ReduceMotion.kt`, provided in MainActivity, follows the setting live): Compose already reads
  the animator scale (checked in ui 1.9.4's `WindowRecomposer`), so springs and the morph snap. Shimmer → still
  wash, steam → still, onboarding demo → finished example, draft chips → already in place. AVD at scale 0: sheet
  snaps open/shut, steam still, no crash.
- AVD data: a test delete was re-added by hand (Chapati ×3, yesterday evening): same numbers, new id and time.
- JVM 197 (no new tests: all of it is UI and framework callbacks).

### 2026-10-24 — chunk 23 DONE: first-run onboarding
- `ui/onboarding/OnboardingScreen.kt`: Welcome (thali drawing, a sentence typing itself into three food
  names, **no numbers**: none were looked up; three points) → **target** (typed, or `TargetCalculatorCard`)
  → **katori** (three bowls drawn to scale by cube root of volume; glass/bowl/cup as Settings' rows) →
  **models** (Nano status, free providers' cards, paid folded away) → **done** (summary). Progress dots,
  Back, Skip on every step but the last. Everything saves as tapped via `SettingsViewModel`, so Skip keeps it.
- `Settings.onboarding` (null until loaded; `MainActivity` shows a plain surface meanwhile, then crossfades).
  Stage in prefs: `pending` / `done` / `skipped` / **`existing`** = a prefs file with settings but no stage,
  decided in `load()` **before** its first write (an empty file is the only sign of a fresh install).
  Killed halfway: still `pending`, shown again. Restored from backup: settings present, so not shown.
- Settings shares `ModelCard`, `SizeRow`, `OnPhoneCard`, `modelsSummary` (now internal); `ThaliDrawing` too.
- AVD: chunk-22 install upgraded → Today, stage `existing`. `pm clear` → full walk (light): 34/172/73.5,
  Lose 0.5 → 1,600 (by hand: 1,562 × 1.375 − 550), weight 73.5 logged, large katori 200 ml saved, Groq key
  saved from onboarding, done → relaunch → Today. Dark: all five steps. Skip → `skipped` → Today on
  relaunch. Killed on step 2 → welcome again. AVD data restored from a backup afterwards (keys gone: re-enter).
- **Caught on the AVD:** outside `ThaliApp`'s Scaffold nothing sets the content colour, so unstyled text was
  black on dark. The onboarding root is a `Surface(contentColor = textPrimary)`. Any new top-level screen needs the same.
- JVM 197 (+1: onboarding stage).

### 2026-10-24 — chunk 22 DONE: goals and weight
- **Target calculator** (`goal/TargetCalculator.kt`, pure Kotlin): Mifflin–St Jeor (10·kg + 6.25·cm − 5·age
  + 5 / −161; "Average" = −78 for anyone neither fits) × activity (1.2–1.9) ± pace (7,700 kcal/kg: 0.5 kg a
  week = 550 a day), rounded to 10. **Never below resting burn**: raised to it, and the working says why.
  Settings → Goals shows each step of the sum; "Use" saves the inputs (`Profile` in prefs), the target, and
  today's weight if it differs from the last weigh-in. "Type your own" still opens the plain dialog.
- **Protein goal** (optional): a second `TargetHistory` (past days keep theirs; 0 = off). Dialog offers 1.2 g
  per kg from the last weigh-in. Hero: a row under the macros, "Protein goal · 90 g … 73 g to go" / "Goal met".
- **Weight log:** `weights` table (log DB **v3**, `day` primary key, a second weigh-in the same day replaces
  it). History → Weight card: 7-day trailing mean as the headline and the line, weigh-ins as dim dots (year:
  line only, dots buried it), whole-kilo gridlines (≥ 2 kg range), tap or drag to read a day, Edit / Remove,
  "+ Log weight" (dialog opens focused with the number selected; Done saves). One hue, existing tokens.
- `inSpan` for a past week now reads "in the week of 12 Oct", not "this week".
- AVD (light + dark): calculator (34 y, 172 cm, 73.5 kg, light, −0.5 kg → 1,645 / 2,262 / 1,712 → 1,710,
  matches by hand), Use, profile kept across restart, weight-only change → "Log 73.0 kg · target stays 1,710"
  → weigh-in on History; protein 90 g → hero row; week/month/year charts; tap + drag; edit, remove, re-log.
- **AVD lesson:** after ~3 h up the emulator was out of memory (186 MB free, 900 MB swapped): a 5 s GC
  and an ANR "waiting for KeyEvent" on the Goals page, gone after `adb reboot` (no frame drops on the same
  steps). Main thread was idle in the trace. If an ANR shows on the AVD, check `/proc/meminfo` first.
- JVM 196 (+14: formula ×9 on worked examples, weights ×4, v2→v3 migration).

### 2026-10-24 — chunk 21 DONE: Today, faster to use
- **Rows swipe** (`SwipeToDismissBox`): left = delete + "Deleted X · Undo" (neutral grey, no red); right =
  "Edit" on saffron wash, opens the item sheet, row springs back. A tick haptic at the threshold.
- **Days swipe:** fixed header (greeting + **week strip**: shown day filled, today's number saffron, dot per
  logged day, later days greyed and not tappable) over a `HorizontalPager` of days (10 years back, today
  last; each page collects its own `log.day`). A "Today" pill on other days; tapping the Today tab again (or
  today in History) goes back. History's day screen swipes too.
- **Day model:** `TodayViewModel` keeps `today` and the shown `day`. `swipeTo` keeps unsaved chips (they save
  to the day on screen; the button says "Save to yesterday" / "Save to 22 Oct"); `open` (calendar) clears them.
  On resume after 04:00 a screen on today moves to the new today. Save on today uses `logDay(now)` (fixes a
  save just past 04:00 with the app open landing on the old day).
- **Quick chips** above the input bar (draft empty, input empty): "Same as yesterday's dinner"
  (`log/Repeats.kt`: the meal a save would land in now, from the day before the shown day; hidden once that
  meal already has all its foods) and **usuals** (`Recents.usuals`: this meal's usual foods first, 6).
  Copies are `DraftItem.copied` (same food/amount/sugar, numbers recomputed, input `[copied]`).
- **Misses fixed:** "dal tadka" asks like "dal" with **Mixed dal preselected, sabut moong second**
  (`FoodMatcher.tempered`: tadka/baghar = a tempering; "tarka" spelling). Failed read → search queries
  `TextRules.searchQuery` ("ek glass lassi" → "lassi"). Matching report unchanged (golden 254/264, 0 silent).
- AVD (light + dark): every gesture, Undo (new id in the DB), day swipe, week-boundary swipe, strip taps,
  copy chip → 3 items incl. a 01:30 snack → saved as `[copied]`, usual chip, offline search on "lassi".
  **04:00:** clock set via Settings (no root on this image): 02:00 still Sat 24, a save landed on day 24;
  04:30 resume → Sun 25, morning chips. `auto_time` restored.
- **Seen, not fixed:** plain "dal" preselects **Dal chawal** (composite) because ranking prefers the shortest
  synonym ("dal rice"). Global ranking change → measure on its own. Row swipes and day swipes share the
  horizontal axis: rows win where the finger lands on one; worth feeling on the phone.
- JVM 182 (+9: tempering ×2, search query, repeats ×6).

### 2026-10-24 — chunk 20 DONE: Groq + three Gemini models; paid off by default
- Yaksh's changes: **no Mistral** (its API needs a paid plan now), Groq + 3 Gemini models, Claude and
  ChatGPT kept but **off unless switched on**.
- `CloudModel` = a rotation seat (provider + model id + label); `CloudProvider` = who holds the key.
  Gemini 3.6 Flash, 3.5 Flash-Lite, 3.1 Flash-Lite share one key, each its own 20/day; Groq
  `openai/gpt-oss-120b`. Rests, switches, counts and "answered by" are per seat; a refused key rests
  every seat on it. The turn now counts usable seats only (equal shares when some are off).
- `Settings`: `model_choices` (flipped switches); unflipped = on if free, **off if paid**. Chunk 19's
  `models_off` is read once and carried over.
- `GroqMealParser` (Chat Completions, strict json_schema with bounds, reasoning low). Groq limits
  (headers + rate-limit page): 1,000 req/day but **200k tokens/day ≈ 150 meals**, 8k tokens/min.
  Groq's firewall blocks Python's User-Agent (1010), not Java's/Android's.
- Latency on 2026-10-24 (app's request): Groq ~0.9 s (p95 1.8 s); gemini-3.6-flash **7–9 s** (was ~2 s
  on 10-22); 3.5/3.1-flash-lite ~5 s. Not added: 3.5-flash 8–12 s, 3.7-flash (no minimal thinking,
  timed out at low), 2.5-* (closed to new keys). None under the plan's 4 s; Yaksh asked for three.
- Eval: Groq fresh 87.5% (35/40), dev 94.9%, 0 bad outputs, 0 false logs; first 56 rows of a full run 94.6%.
- AVD (dark + light): Models page = card per provider, a switch row per model; Groq key saved through the
  app; 4 meals → 3.6 Flash, 3.5 Flash-Lite, 3.1 Flash-Lite timed out → Groq answered, 3.6 Flash.
  Home row "Gemini ×3 · Groq · free first". Claude/ChatGPT switches off.
- JVM 173 (+11: Groq on recorded responses, seats, key-refused rest, paid-off defaults, migration).

### 2026-10-24 — chunk 19 DONE: Settings as pages + per-model switches
- **Settings home** = three cards of rows (icon, title, a summary of the current state, chevron):
  Appearance · Goals · Your portions · My foods | Models | Food data & licences · About. Each opens a
  page that slides in; back (gesture or button) returns to the list, then Today. One `Page` enum in
  `SettingsScreen.kt`, no navigation library. About and Food data list fonts/icons licences too.
- **Models page:** "Sharing meals out" = **Free first** (default) / Take turns; a card per model
  with Free/Paid pill, model id, **Use in rotation** switch (off keeps the key, disabled without a
  key), status ("Taking turns · read 3 meals today", "Off · key kept", "Sitting out until …"),
  key paste/test/remove; Gemini Nano at the bottom. A paid key is saved **switched off**.
- `Settings`: `modelsOff`, `rotation`, `usesToday` (log-day, prefs). `CloudRotation` gets `enabled`,
  `freeFirst` (stable sort, so each group keeps its turns) and `onAnswered` (the counter).
  `CloudProvider.free`.
- AVD (light + dark): every page; key saved → on; switched off → "None on" on the home row and a
  sent meal made **0 cloud calls** (logcat); back on → "Taking turns".
- **AVD lesson:** started with `-no-snapshot-save`, the emulator comes back from an old snapshot
  without Thali: reinstall, reseed (`tools/seed_emulator.py`), re-enter the key each cold start.
- JVM 162 (+4: switched-off model, free-first, answer counter, uses encoding).

### 2026-10-24 — chunk 18 DONE: repo organisation + Plan 2
- Yaksh asked for free models, Settings as pages, the listed improvements, every plan file kept
  and a minimal `.gitignore`. Plan 1 docs moved (git mv, nothing deleted) to `docs/archive/v1/`;
  `PLAN.md` is now Plan 2 (chunks 18–30).
- `.gitignore`: `data/raw/` (INDB xlsx + USDA zip, 7 MB: the DB build's inputs) and
  `evals/runs/incoming/` (raw device runs) are tracked now. **The repo must stay private** while
  INDB's licence is unstated. Still ignored: secrets, build output, APKs (attach to GitHub Releases). *(2026-12-22: 1.0–1.3 APKs
  have been tracked since 54bc158; later builds stay ignored unless force-added.)*
- Free-API research (2026-10-24): Groq (free plan, strict JSON schema, gpt-oss-120b), Mistral
  (free plan, trains on free requests), Gemini per-model 20/day; DeepSeek and Kimi APIs are paid
  (cheap), OpenRouter's free list has neither. Claude Haiku 5.5 ≈ $0.0002/meal if a paid backup is wanted.
