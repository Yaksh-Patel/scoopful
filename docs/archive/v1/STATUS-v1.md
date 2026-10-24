# Status

**Current chunk:** 17 — **DONE** (Claude + ChatGPT rotation, full UI redesign). **Next: nothing planned.**
**Waiting on keys:** Claude and OpenAI parsers are JVM-tested only (no keys here). Live check once Yaksh
pastes them; then their accuracy gate on request: `CLOUD_PROVIDER=claude ./eval cloud next` (paid per call).
**Cloud eval, only when Yaksh asks:** `./eval cloud next` = next 20 golden rows (free tier: 20
calls/day/model, resets ~midnight Pacific), added to `evals/runs/cloud-gemini-3.6-flash-c1-conventions/`.
Progress 2026-10-22: **18/277** (dev 18/39, fresh 0/40), 17/18 exact. Fresh first, then dev, holdout.
Gate: fresh ≥ Nano's 82.5%. Never run it unasked or on a schedule.
**Waiting on Yaksh:** phone test of `thali-chunk17-debug.apk` (supersedes 13–16; a real packet scan is phone-only);
`evals/data-review.md` (plate definitions, small INDB pieces, caps, missing foods), not blocking.
**Push pending:** `gh` is logged in to the *work* account, so no repo was created; he makes a
**private** personal repo (INDB licence), then
`git remote add origin git@github.com:Yaksh-Patel/<repo>.git && git push -u origin main`.
Yaksh checks on the phone rarely: verify on the AVD. **Phone-only, still unseen:** Nano parsing +
chips in light mode, real latency, IME/insets on a real keyboard, a parsed name → My food.
**Last updated:** 2026-10-22

---

Older log entries (chunks 1–7 detail) are in `STATUS-archive.md`. **Don't read it unless a chunk
needs that history**; the lessons that still apply are below.

## Decisions locked

- Target: **Pixel 9** (confirmed, not a 9a).
- No bundled model; system Gemini Nano via ML Kit GenAI Prompt API.
- LLM parses language only; all nutrition numbers come from SQLite.
- arm64-only, minSdk 26, compileSdk 36.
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
  public release.** Not a blocker for building.
- Raw-food table (stage 1, n=1095) not yet obtained — the download is the **recipes** table only.
  Relevant to the 8b coverage gap (raw paneer, raw dals).
- Device readings from chunk 1 were not recorded numerically (status/latency/token limit).
  Capture them opportunistically when next on the phone.

## Log

### 2026-10-24 — chunk 17 DONE: three cloud models taking turns, UI redesign
- **Providers:** `ClaudeMealParser` (Messages API, `output_config.format` schema without numeric bounds,
  effort low, `fallbacks: "default"` dropped for the process if ever refused) and `OpenAiMealParser`
  (Responses API, strict schema, effort `none`, `store: false`) on a shared `JsonCloudParser`; Gemini
  unchanged behind the same `CloudParser` interface. Models: Claude per the claude-api skill's default
  (`claude-opus-5-5`, ~40× Haiku 5.5's cost per meal — Yaksh's call to switch), OpenAI `gpt-6-luna`
  (their high-volume pick, $0.10/$0.50). `Http` now returns headers (`retry-after`).
- **Rotation** (`CloudRotation`): round-robin over providers with a key; failure passes the meal on;
  rests: busy → retry-after (≥5 s, ≤10 min, default 1 min), limit/credits 1 h, key refused 6 h, slow
  1 min, error 5 min; offline stops at once; 14 s budget, then Nano. Settings: one row per provider
  ("taking turns" / "sitting out until 3:40 pm (busy)"), wrong-provider key caught by prefix. The
  strip says who read the meal ("Read by Gemini"). Gemini's saved key kept (same pref name).
- **Redesign:** Bricolage Grotesque + Plus Jakarta Sans (Fraunces rejected: no tabular figures),
  calorie ring (dim→bright saffron sweep, glowing end, count-up total, "N left"/"N over" pill, no red),
  macro tiles with share tracks, meal groups with icon bubbles and amount badges (each row a lazy item:
  inserts/deletes animate), drawn thali empty state with steam + tappable sentences, floating input with
  saffron focus edge, mic→send morph and a shimmer while reading, strip with staggered chips + state
  icons + placeholders, floating pill nav, screen cross-fade, sliding Week/Month/Year control, bars and
  rings that grow in, rank badges, Settings section icons + segmented theme, item-sheet stepper with
  sliding amount. Haptic on save. Today no longer scrolls under the status bar. Release 3.7 MB.
- **AVD** (fresh install: the emulator came up from an older snapshot; reseeded, Gemini key re-entered):
  light + dark, Today empty/filled, a live Gemini parse ("2 roti dal tadka aur ek glass lassi" →
  3 chips, read by Gemini; the first try got Busy → search, as designed), History week/month,
  item sheet, Settings. Claude/OpenAI never called live.
- JVM 158 (+14: CloudProvidersTest 7 on documented response shapes, CloudRotationTest 7).

### 2026-10-22 — chunk 16 DONE: barcode scan
- **Scanner:** `play-services-code-scanner:16.1.0` (Google's own scan screen, unbundled). Needs **no camera
  permission** (merged manifest checked), better than PLAN's "ask on first use". EAN-13/8, UPC-A/E,
  `allowManualInput` (creased barcodes; also how the AVD was tested), auto-zoom. Module missing →
  `installModules` + "getting the scanner ready, try again"; manifest `barcode_ui` meta-data covers Play installs.
  Release APK 3.3 MB (was 3.2).
- **Entry:** barcode icon in the search box (add sheet and a chip's "Which food?"). Flow: scan → a My food
  with that barcode → straight onto the strip, **no network**; else `/api/v2/product/<code>` (15 reads/min,
  own counter) → "Check and save" form, now with the product page's serving when it names a unit
  ("1 bar (50 g)" → 1 piece = 50 g; "70" or "30 g" → none). Partial macros still open the form.
  404 or no numbers → "Add it from the label", saved as `barcode:<code>` so the next scan finds it.
- Note: the product API can differ from the search index (Yoga Bar Protein Bar 362 vs 380 kcal).
- **AVD:** scanned (typed) 8904335602385 → form with serving → 181 kcal logged (1,564 → 1,745); same code
  offline → straight to the strip; unknown 8909999999993 → added from label → rescan found it.
  Test food deleted afterwards. A real camera scan is phone-only.
- JVM 144 (+7: product, serving, not found / no numbers, barcode sources, HTTP, read limit).

### 2026-10-22 — chunk 15 DONE: Open Food Facts search
- **API:** search-a-licious (`search.openfoodfacts.org/search?q=…&fields=…`), no key. The legacy
  `/cgi/search.pl` returned 503 today. It gives no serving fields, only per-100 g `nutriments` and pack
  `quantity`. 10 searches/min counted in the client (an 11th says "try again in N s", no call);
  User-Agent `Thali/<versionName> (personal)`. Offline/timeout/429/5xx/bad JSON → a sentence, never a throw.
- **Rules** (`online/OpenFoodFacts.read`): kcal field, else kJ (`energy-kj_100g`, then `energy_100g`) ÷ 4.184;
  >900 kcal or a macro >100 g = missing. Offered only with a name, energy and ≥1 macro (others counted:
  "N more left out"). Dupe codes dropped. Total sugars never become added sugar. Consistent rows
  (Atwater ±25%, same as `LabelForm`) listed first; rows flagged "Carbs missing" / "Numbers don't add up".
- **UI:** "Search Open Food Facts" link beside "Not in the list? Add it", **under the search box**, not
  after the results as PLAN said (chunk 13: with the keyboard up the end of the list is hidden). Results
  replace the search in the same sheet (add sheet and a chip's "Which food?"); Back keeps them (no
  second call). A pick opens the My foods form prefilled per 100 g, titled "Check and save", with
  "View on Open Food Facts"; a missing macro stays empty and blocks Save. Saved with
  `source = openfoodfacts:<code>` (`LabelForm.source`). Settings: "· Open Food Facts" on My foods rows,
  new **Food data** card crediting INDB, USDA and OFF (ODbL). README licensing updated.
- **Changed:** a user's food with no serving now starts on the strip at 100 g, not "1 katori" (seen on
  the AVD: 1 katori of Parle-G = 681 kcal). `Http`/`UrlConnectionHttp` moved out of the cloud parser to `net/`.
- **AVD:** "parle g" searched live, picked, saved, logged (1,110 → 1,564); "amul lassi" → "Carbs missing",
  form asks for carbs; link opens Chrome; network off → offline message; dark theme fine.
- **Seen, not fixed:** OFF relevance is loose and names repeat ("Maggi" ×7, sauces and noodles alike);
  a real Parle-G row has kcal typed into the kJ field (the form's Atwater hint catches it). Today's
  header scrolls under the status bar (History/Settings had this fixed in 11d/13; Today not).
- JVM 137 (+12: OpenFoodFactsTest 11 on recorded hits in `test/resources/off/`, DraftTest 1).

### 2026-10-22 — chunk 14 DONE: cloud parser (gate running over days)
- **`GeminiCloudMealParser`**: plain HTTPS + org.json (runs on the JVM too), `responseJsonSchema` =
  p5 schema, `thinkingLevel` minimal, key in `x-goog-api-key` header only. Prompt `c1-conventions`
  (`CloudVariants`) written from CONVENTIONS.md, not golden rows. p6's post-processing moved
  verbatim to `MealRules`; Nano and cloud share it.
- **Model: `gemini-3.6-flash`**, measured, not assumed: ~2 s/call. 3.1-flash-lite (planned, cheapest)
  took 4–95 s and returned 503 "high demand"; 3.5-flash-lite 6–11 s; 3.8-flash timed out;
  3-flash-preview ~2 s but preview. **Free tier = 20 calls/day/model** for 3.6-flash
  (`GenerateRequestsPerDayPerProjectPerModel-FreeTier`); daily 429 → `QuotaExhausted`, cloud skipped
  until Google's retryDelay. Yaksh chose (2026-10-22): stay free, ship 3.6-flash now, eval 20/day on request.
- **`FallbackMealParser`**: cloud if key saved + online (ConnectivityManager), else/on any error Nano,
  else `Unavailable` → Today opens the add sheet with the sentence (no error). App timeout 10 s.
- **Key**: `CloudKey`, AES-GCM with an Android Keystore key, prefs `cloud.xml` excluded from backup
  and device transfer (`res/xml/`). Settings → Cloud parsing: paste → "Check and save" (GET
  models/<model>, no meal text, no quota), Test, Remove; free-tier privacy note shown. Settings got `imePadding`.
- **AVD**: real key saved (prefs hold ciphertext only); a sentence parsed in the cloud (temp build on
  3-flash-preview, since 3.6-flash's quota was spent; source restored); network off → search; quota spent →
  search. Confirmation chips in light mode seen for the first time: fine.
- Fixed: ambiguous chip with one candidate said "or 0 others". **Seen, not fixed:** "dal tadka" →
  sabut moong dal with tadka (matcher); search fallback queries the whole sentence ("ek glass lassi"
  finds nothing): strip amounts/units from the query.
- JVM 125 (+9: CloudParserTest 8, CloudEvalRun skipped unless asked), `./eval selftest` green.

### 2026-10-22 — chunk 13 DONE: My foods
- **Store:** `my_foods` in the log DB (`MealLog` → `LogSchema.VERSION` 2). `LogSchema` = plain SQL;
  a fresh install runs v1 + every upgrade, so it can't differ from an upgraded phone. Per 100 g
  numbers, serving unit + grams, `source` (`label`), created. AUTOINCREMENT: `MY:<id>` is never
  reused (it sits in entries and choice memory).
- **Merge:** `FoodCatalog` (pure) = user's foods first, then bundled; `FoodDatabase(context, mine = log)`
  rebuilds it when `myFoodsVersion` moves. Matching rules unchanged: confident only on the whole name
  (a user's "Lassi" beats "Lassi (salted)" by the usual no-extra-words rule). Serving goes in
  `unitGrams`, so a big packet isn't refused by the one-item limits meant for INDB recipe yields.
  Serving units: piece/packet/slice/plate only (katori/glass/cup/spoon stay the user's containers).
- **Form** (`ui/myfoods/MyFoodForm.kt`, `food/LabelForm.kt`): per 100 g or per serving (converted;
  "That's N kcal per 100 g" shown), "Added sugar" → free sugar. Hints shown, never enforced:
  Atwater ±25% (same as `build_db.py`), >100 g per 100 g, sugar > carbs. Save needs name + 4 numbers.
- **Entry points:** "Not in the list? Add it" under the search box in the add sheet *and* a
  chip's/entry's "Which food?" (saved → picked; a chip then teaches memory on save). Placed under the
  box, not the results: with the keyboard up the end of the list is hidden. Results mark "Your food".
  Settings → My foods: list, add, edit (keeps id/source/date), delete with confirm. Deleted food:
  entries keep their snapshot; opening one goes to search (existing behaviour).
- **Thali Eval launcher icon removed** (Yaksh asked): activity still in debug builds, exported;
  `adb shell am start -n com.yaksh.thali/.eval.EvalActivity`. README/CLAUDE.md/`eval` say so.
- **Settings scrolled under the status bar** (now long enough to scroll): insets moved outside the scroll.
- AVD: seeded v1 log → upgraded to 2 with all 431 entries; created Yoga bar per serving (38 g packet,
  172 kcal → 453/100 g), logged (938 → 1,110), found by search, edited (Atwater hint seen), deleted
  (entry kept), re-added from the entry's search (relinked to MY:2). Light theme only checked.
  **Parsed name → My food: JVM only** (no Nano on the AVD). JVM 116 (+17: FoodCatalog 6, LabelForm 8,
  LogSchema 3), `./eval selftest` green.

### 2026-10-22 — chunk 12 DONE: polish, release, git
- **Average day card** redone at Yaksh's request: number + "kcal of target", one **days bar**
  (counted / partial / not logged, proportional, counts beside swatches), change and free sugar as
  two small stats, macro strip. No sentences.
- **No model = search:** when the parser isn't Ready (unsupported, downloading), sending text or
  speech opens the add sheet with it as the query (`Sheet.Add.query`). Hints say so (input bar,
  empty day, Settings status). Checked on the AVD, which has no Nano.
- **Icon:** adaptive (`mipmap-anydpi/ic_launcher.xml`): saffron, a thali in ink (rim, roti, three
  katoris; asymmetric on purpose: symmetric dots read as a face or a paw), monochrome layer for
  themed icons.
- **Release:** signed from `~/.thali/keystore.properties` (generated today, RSA 4096, PKCS12,
  outside every repo; `THALI_KEYSTORE_PROPERTIES` overrides). 3.2 MB, arm64 only, R8 on. Installed
  on the AVD and used: search fallback, save, History all work minified. **A release build can't
  update a debug install** (different key): switching means uninstalling, which loses the log.
  So Yaksh keeps using debug builds for now.
- `README.md`; `.gitignore` + `.kotlin/`. `git init -b main`, 136 files staged by explicit path
  after a secrets scan (none) and a check that no keystore/APK/`data/raw`/`local.properties` was
  included. Identity from the Personal includeIf (Yaksh-Patel). Not pushed (see top).
- JVM 99, `./eval selftest` green.

### 2026-10-22 — chunk 11d DONE: History (week / month / year)
- **Calendar tab → History** (`ui/history/`; `ui/calendar/` deleted). Week|Month|Year chips, arrows,
  never past the current period; switching keeps the place. Week and Year are bar charts
  (`Charts.kt`: ≤24 dp, 4 dp tip, one hue, partial days in `accentDim` + legend, each bar's own
  target as a hairline so a target change shows as a step). Tap a bar = select; the caption reads
  it out with "Open day" / "Open month". Month = the old ring grid, now against each day's target.
- **Numbers** (`log/Trends.kt`, pure): a day **counts** with ≥2 of 3 meals; averages over counted
  days, saying "Average of 25 days · 2 partial days left out" and "27 of 30 days logged". Elapsed
  days start at the first day ever logged (`MealLog.firstDay`), so a year doesn't read "73 of 295".
  Change vs previous period (grey arrow; "About the same" under 0.5). Most logged + biggest kcal
  sources (all logged items, partial days too: they were eaten). Meal split, weekday averages
  (Month/Year), free sugar per day "known for N% of items". No streaks, no on-target counts.
- **Target history** (`log/TargetHistory.kt`, in Settings prefs `target_history`): each change is
  recorded on its log day; the first run records the existing target as holding since 1970. Past
  days in Today's layout show their own target, and only today's target is tappable there.
- `percentages()` (largest remainder) extracted from `energySplit` and reused for meal shares.
- `tools/seed_emulator.py`: 3 months of realistic fake log + a target change, for screenshots.
- Emulator, both themes: all three periods, scrolled cards, September with partial days, a week
  across the target change, a past day showing 2,200. JVM 99 (+13: TrendsTest 10, TargetHistory 3).
- History content used to scroll under the status bar (old Calendar too): insets now sit outside
  the scroll.

### 2026-10-22 — chunk 11c DONE: search and add from the food list
- **Search icon** in the input bar (beside mic/send, always shown) opens `AddFoodSheet`
  (`ui/item/ItemSheet.kt`, shares `FoodSearch` with "Not this dish?"). Works with Nano unavailable.
- **Empty query = "Your usual foods"** (`log/Recents.kt`): last 30 days, ranked by days logged, then
  entries, then recency; each with its latest name and amount; foods no longer in the DB dropped;
  top 8. The keyboard opens by itself only when there are none (it would cover them).
- **A usual food** goes straight onto the strip in its usual amount (search → tap → Save = 3 taps).
  **A searched food** goes onto the strip with the item sheet open on it, in its usual amount if it
  has one, else the first unit `Portions.unitsFor` offers (the food's own serving when it's one item;
  poha → 1 bowl). `DraftItem.fromList`: confirmed, never teaches memory, saved with input
  `[food list]` (`Draft.inputFor`) instead of the typed sentence. One save path: Undo, past days,
  meals all unchanged.
- Emulator (no Nano): added on Today (usual + searched) and on yesterday (920 → 1,096). JVM 86 (+6:
  RecentsTest 4, DraftTest 2).
- **AVD quirk:** right after boot, `adb install` can say Success and then vanish ("device is still
  booting"). Loop until `pm list packages` shows it. Re-push seed files after each boot.

### 2026-10-22 — chunk 11b DONE: Settings + light mode
- **Settings** (`ui/settings/`): gear top-right of Today's header (today only, not past days) opens a
  full screen inside the Today tab; back or tapping Today again returns. Theme (System default /
  Light / Dark), daily target (header tap still works; `TargetDialog` shared), katori/bowl/glass/cup
  Small/Medium/Large, Gemini Nano status (read-only). `Choice` chip moved to `ui/Choice.kt`.
- **Theme choice** persists in `Settings.theme` and is also handed to
  `UiModeManager.setApplicationNightMode`, so the launch window and first frame are already right
  (checked: Dark chosen, phone light → dark splash, no flash). The activity handles `uiMode` itself
  (`configChanges`), so switching doesn't recreate. Status/nav-bar icons follow the app theme.
  Window background has light/night `colors.xml`.
- **Tokens** are now per theme (`ThaliColors`, `LocalThali`; `Thali.x` call sites unchanged).
  Saffron split into roles: `accent` (marks), `accentText`, `accentFill`/`onAccentFill` (filled
  buttons: saffron + dark text in both themes). Dark values unchanged. Light: surface `#FAF8F4`,
  raised `#F1EDE6` (darker, Material-style), edge `#E6E1D8`, text `#1C1A17`/`#625D55`, accent
  `#B06900`, accentText `#8F5200`, ring low `#E08C00`, wash `#FBE7C6`, error `#B3261E`. Every pair
  checked with the validator's `contrast()`; ring pair passes the ordinal check in both themes.
  Light M3 `primary` = accentText, so TextButtons and focused fields are text-safe by default.
- **Light macros:** protein `#6250D6`, carbs `#006300`, fat `#D55181`. The plan's start (`#e87ba4`)
  passed but was 2.3–2.5:1; `#008300` sat at violet's lightness. This set: all pairs, both light
  surfaces, CVD ΔE 15.2, normal 25.0, contrast ≥ 3:1, OKLCH L .53/.43/.62. Dark set still passes.
- Emulator screenshots, both themes: Today, Calendar, past day, item sheet, Settings; "System"
  follows the phone both ways. JVM 80, all green. **Not seen:** confirmation-strip chips in light
  (needs Nano to parse; the emulator has none). Their colours use the same checked tokens.
- Seed log note: the emulator seed DB uses fake food code `X:1`, so tapping a seeded row opens
  search. Give rows real codes (e.g. ASC113 boiled rice) to see the editor.

### 2026-10-22 — chunk 11 DONE: history and trends
- **Two tabs** (`ui/ThaliApp.kt`, no navigation library): Today and Calendar. A calendar day opens
  inside the Calendar tab as `TodayScreen` with a back arrow (`TodayViewModel(app, pastDay)`, one
  reused VM, `show(day)` drops unsaved chips). Tapping today goes to the Today tab. Back: day → month → Today.
- **Logging onto a past day** is allowed: `Days.loggedAt` puts it at the current meal's time on that
  day (yesterday's dinner logged at 10 a.m. lands in Morning; one tap in the sheet moves it).
- **`AppGraph`**: one parser/food DB/`MealLog`/memory/`Settings` per process. Needed because
  `MealLog` only re-queries on its own writes, so separate instances would go stale across screens.
  Parser `prepare()` now runs once per process; `Settings` exposes target/sizes as StateFlows.
- **Calendar** (`ui/calendar/`): month grid, locale week start, ring = share of today's target,
  `lerp(accentDim → accent)`, full ring when over, no red. Future days greyed out and not tappable. Below:
  "Average of N logged days" (unlogged days excluded) + macro strip. Uses the current target for
  every day (no target history).
- **Macro colours** (dataviz validator, all pairs, dark, both surfaces): protein `#9085E9` violet,
  carbs `#008300` green, fat `#D55181` magenta. Only 2 of 10 three-hue sets passed; this one also
  differs in lightness. Orange/yellow excluded as saffron's. `MacroStrip`: grams + "Protein · 12%"
  with a swatch, then a 6 dp energy-share bar (`Nutrients.energySplit`, 4/4/9, largest remainder → 100).
- **Bug fixed from chunk 9:** text on `surfaceRaised` (meal cards, strip, item sheet) was secondary grey,
  because M3 maps surfaceVariant → onSurfaceVariant. Those Surfaces now set `contentColor`.
- Tests: JVM 80 (+5: loggedAt, summaries/average, month grid, energy split). Emulator screenshots of
  Today / Calendar / past day / sheet looked right; the parser is unsupported there, as expected.

### 2026-10-22 — chunk 10 DONE: correction + portion UX
- **Item sheet** (`ui/item/ItemSheet.kt`, ModalBottomSheet) opens from a logged row or a chip's
  "More…". Stepper (pieces ±1 above 1, measures ±½, grams ±25), unit picker = `Portions.unitsFor`
  (INDB serving unit when it's one item, portions.csv overrides, household measures, grams) with
  real sizes on each ("poori · 32 g", "katori · 150 ml"); switching unit resets the amount.
  Meal switch for saved entries (sets the time to 08:30/13:30/20:30 on the same log day). Edits
  **apply live**, no save button; entry writes are serialised by a Mutex. Delete → snackbar Undo.
- **"Not this dish?" / "Something else…" / "Search the food list"** → `FoodMatcher.search`: same
  ranking as asks, last word matched as a prefix while typing ("rice khe" → kheer), never
  confident. Not-found chips can now be resolved instead of only removed. Matcher scores unchanged.
- **Learn this user's bowl:** Small/Medium/Large per katori/bowl/glass/cup, set from the sheet
  (`Settings.sizes`, threaded through `Portions`/`Nutrition` as `sizes`). Unsaved chips and the
  open entry recompute; other saved entries keep their snapshot.
- **Memory** now learns overrides too: a chip whose food was changed or was not-found-then-picked
  teaches on save; a saved entry corrected in the sheet teaches immediately.
- Tests: JVM 75 (+9: search, sizes, unitsFor, stepper, unit switch, memory rule, entry edit, meal move).
- **Known rough edges:** opening an old entry after changing a container size shows the new-size
  number in the sheet until an edit writes it (the row keeps the snapshot). No time-of-day editing
  beyond the three meals.

### 2026-10-22 — chunk 9 DONE: core logging flow
- **Today screen** (`ui/today/`): day header (kcal vs target, tap to change; accent bar, no red),
  macro strip as text (colours wait for chunk 11), entries grouped Morning/Afternoon/Evening, input
  bar with mic. `SpikeScreen` deleted; the debug "Thali Eval" launcher is untouched.
- **Flow:** `TodayViewModel` → `MealParser.parse` → `FoodDatabase.match` (+ `PrefsChoiceMemory`) →
  `Draft` chips → `MealLog.add`. New sentences append to an unsaved strip. Snackbar Undo after save.
- **Chips** (`log/Draft.kt`, pure + tested): plain = stated and matched; saffron wash = assumed
  amount or preselected ambiguous food; saffron outline = no food / no grams, **blocks Save**. Chip
  menu = amounts ½–3 (or 50–300 g), "Which one?" candidates, "Log it as" units for unresolvable
  portions, Remove. Every fix is 2 taps. Saving an ambiguous item teaches choice memory.
- **Log store** `log/MealLog.kt`: plain `SQLiteOpenHelper` (`thali-log.db`, v1; no Room = no new
  deps under the AGP ceiling). Entries **snapshot** grams + nutrients at save; a later food-DB fix
  doesn't rewrite history (code/qty/unit kept for a deliberate recompute). Writes one transaction.
- **Decisions:** log day runs **04:00–04:00**; meals morning 4–12, afternoon 12–16, evening 16–4
  (4 p.m. chai is evening). Default target 2,000 kcal (`Settings`). Speech = system recogniser,
  en-IN, auto-sends (chips are the check). Dark theme from UI-PLAN tokens, tabular figures, system
  sans; 3 Material icons drawn in `ui/Icons.kt` instead of adding material-icons.
- `GeminiNanoMealParser.prepare()`: download/wait/warm-up as a flow of `ParserAvailability`, so no
  ML Kit type reaches UI code; a throwing status check shows "unavailable" instead of crashing.
- Tests: JVM 66 (DaysTest, AmountsTest, DraftTest new). Debug APK builds, no warnings in new code.
- **Not yet, by plan:** tapping a logged row (chunk 10 item sheet, delete, edit time/meal);
  "not this dish?" on a confident match; search for NotFound foods (strip can only Remove them).
- **Untested until install:** IME/edge-to-edge insets, recogniser intent, Nano prepare on device.

### 2026-10-22 — chunk 8b DONE: data quality and portions
- **Fried foods: 125 INDB rows corrected.** Recipes counted all frying oil (bhatura 82.6% fat,
  bowl of dum aloo 4,576 kcal). Kept INDB's non-fat part; fat set to a USDA SR Legacy analog's
  *measured* fat (13 classes, `tools/fried_classes.csv`, read from the zip at build). Serving
  shrinks by the oil removed. Poori 83 kcal, samosa 178, aloo bonda 216, katori dum aloo 252.
  Energy recomputed as 4P+4C+9F (INDB's E − 9F went negative on 3 rows).
- **Atwater: 34 rows.** 28 soups had realistic kcal but ~10× macros → macros scaled; 6 rows the
  reverse → kcal recomputed. Originals kept in `food_corrections`.
- **Build gates** (`build_db.py` exits): any INDB dish ≥25% fat without a decision in
  `row_fixes.csv`; any dish >25% off Atwater after fixes; USDA description/portion mismatches.
  Writes `evals/db-audit.md`. Gates caught 4 real issues during the chunk.
- **Roles:** `foods.role` dish | component | infant | hidden; matcher offers dishes only (61 rows
  out, incl. the "mix veg" premix → unseen silent errors now 0). Hidden: INDB boiled egg (boiling
  water counted, 151 g/egg → USDA egg instead), vegetable yakhni, creamed spinach (fat unexplained).
- **USDA added:** egg, tofu, walnuts, peanut butter, chicken breast, black/green tea, black
  coffee, cola, french fries, pav, water (component). Staples CSV gained count/freesugar/role.
- **Composites** (`composites.csv`, `CMP:` codes, `composite_parts`): chole bhature, pav bhaji,
  vada pav, dal/rajma/chole/kadhi chawal, thali, chaas, haldi doodh, badam milk. Computed at load
  from parts with the same portion rules. INDB "Pav bhaji" was the bhaji alone → renamed.
- **Portions** (`food/Portions.kt`): katori/bowl/glass/cup always household volume (INDB "bowl" is
  120–700 g); spoons use the food's measured spoon; piece/slice/plate use the source serving only
  if its unit is one countable item and ≤500 g and ≤1,000 kcal (else the UI asks). Overrides in
  `portions.csv` (handful 28 g, nariyal pani 206 g, omelette = 2 eggs). `Nutrition.estimate` +
  sugar none/less/extra. `FoodLoader` behind a `SqlReader` seam: JVM tests run the app's loader.
- **Matching:** golden 254/264 (96.2%) · model 15/15 · unseen 69/72 · **0 silent errors in every
  set**. Fresh 44/59 (−1: "almond milk" now has a badam milk label; not a matcher change, no fresh
  number claimed). Key labels moved none→match only where the DB gained the food; "rajma rice"
  (unseen) left without a synonym to stay honest. MIN_OK 269, unseen silent must be 0.
- Tests: JVM 53 (PortionsTest 10, FoodDataTest 9 new). DB `VERSION` 4. Debug APK builds; not installed.
- **Open for later:** many INDB pieces are small recipe yields (bhatura 29 g, medu vada 23 g);
  gulab jamun still 370 kcal/piece (syrup counted); some foods still need a source (data-review §4).


### 2026-10-15 — chunk 8 DONE: food matching
- **Rule:** never silently pick between different foods. Confident only when one food's name covers
  every query word *exactly* and its full name adds nothing material ("paratha" → Plain paratha).
  Generic words, typos and partial matches → `Ambiguous` (ranked candidates; first preselected).
  Remembered picks (`ChoiceMemory`, `PrefsChoiceMemory`) make the second time automatic.
- **Answer key `evals/match_key.tsv`** — **reviewed and signed off by Yaksh 2026-10-22**
  (`evals/match-review.v1-reviewed.md`): every ask/match label agreed, all `none` labels confirmed
  (the nearest DB names are not the same foods). His comments widened porridge/soup/chaat options
  and described missing foods (PLAN 8b coverage gap); fresh 74.6% → 76.3% from that label change
  alone, matcher untouched. Tests now declare golden/key/DB as Gradle inputs (editing the key had
  left a stale UP-TO-DATE pass). Hand-labelled from
  the DB *before* the matcher existed: 138 golden names, 15 real model outputs, 69 **unseen** dishes
  (never tuned on). Golden accept aliases inherit their name's label unless an `alias` row
  overrides it. `FoodMatcherGoldenTest` scores it on the real DB via sqlite-jdbc and writes
  `app/build/reports/food-match.md`.
- **Results** (ok = matched right, or asked with the right food offered, or "not found" for foods
  we don't have): golden 253/264 · model 15/15 · **unseen 69/72** (unchanged by golden tuning) ·
  fresh 44/59. Golden asks the user on 101/264 queries (mostly generic words; memory absorbs repeats).
- **First run found 9 golden silent errors, all fixed generally:** `build_db.py` slash expansion
  made bare fragments ("Sweet besan rounds/cookies" → "cookies"; "Bhindi sabzi/sabji" → "sabzi";
  "parantha/paratha" → "paratha" on 13 dishes) and paren qualifiers became names ("(with chicken)"
  → "chicken"). Now "Potato parantha/paratha" → "Potato paratha"; qualifiers skipped. Typo matches
  were confident ("kheer" → cucumber via "kheera"; "makhana" → butter): now never confident.
- **Curation (golden-driven only):** manual synonyms rice/chawal → boiled rice, coffee → instant
  coffee (with milk, 104 kcal), vada → medu vada, jeera rice, parle g, toast → white bread; lassi
  and biscuit map to *two* codes so they ask. Spellings: shake→milkshake, wada, dosai.
- **Known misses — backlog, not fixed (fresh/unseen must stay unseen):** fresh: nimbu pani /
  lemon water / shikanji (→ Lemonade), chow mein / hakka noodles, rasgola / rosogolla, sprouts
  "chat" spelling. Unseen: **"mix veg" → INDB "Vegetable mix" (a premix): the one silent error**;
  "anaar" (USDA has "anar"); jeera aloo.
- **Incident fixed:** a bad manual synonym made `build_db.py` exit after deleting the asset → empty
  DB. Build now writes `.tmp` and swaps on success; manual synonyms load after USDA.
- DB rebuilt, `FoodDatabase.VERSION` 3. `FoodDatabase.match()` / `food()` replace `findExact`; the
  spike screen shows match / ask / not found. JVM tests 34 (FoodMatcherTest 7 + golden 1).
  Debug APK builds (16 MB); not installed (Mac-only chunk).
- **Found for 8b:** Medu vada is 588 kcal per vada (745 kcal/100g), another fried-food overcount.
