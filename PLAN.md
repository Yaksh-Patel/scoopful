# Thali — Plan 2

> **Read only the current chunk** (STATUS.md names it), not the whole file.
> Plan 1 (chunks 1–17: spike → food data → parser → logging → history → online foods → cloud
> models → redesign) is kept as it was in `docs/archive/v1/`, with its full status log.

Plan 2 starts from a working app (v1, chunk 17) and asked for, on 2026-10-24 (Yaksh):

1. **Free models first.** Claude and ChatGPT aren't free. Add free APIs (Groq, Mistral, more
   Gemini models on the one key) and let each model be switched in or out of the rotation
   without losing its key.
2. **Settings as pages.** A short list of categories; each opens its own page. Everything about
   models lives under one "Models" page.
3. **The improvements listed on 2026-10-24**, UI and features, in chunks.
4. Keep every plan and status file in the repo (archived, not deleted) and the `.gitignore` minimal.
5. **Added 2026-10-25:** barcode gaps for Indian packets, one easy place to add a meal (barcode
   and photo included), more tabs if they declutter, Settings from every tab, a smooth tab
   switch, a simpler Models page, finer portion sizes, more nutrients, a new name and a brighter
   icon. Chunks 25–35 below.

The rules in CLAUDE.md don't change: the model is a translator, never a source of a number; every
model call behind `MealParser`; no red; colour pairs through the dataviz validator.

## Model policy

Same as Plan 1: **Haiku** for mechanical work, **Sonnet** for most implementation, **Opus** for
design calls, prompts and hard debugging. Start cheap, escalate on friction, drop back down.

## Working mode

One chunk per session, then `/clear`. Verify on the AVD (`Pixel_9`); Yaksh checks on the phone
rarely, in batches. Each chunk ends with STATUS.md updated and a local commit by explicit paths.

---

### Chunk 18 — Repo organisation + Plan 2 · `sonnet` · ✅ DONE 2026-10-24
- Plan 1 docs moved to `docs/archive/v1/` (PLAN-v1, STATUS-v1, STATUS-archive), nothing deleted.
- `.gitignore` trimmed to secrets, build output and IDE files: the raw food sources (`data/raw/`,
  private repo only: INDB licence unstated) and raw device eval files are now tracked.

### Chunk 19 — Settings as pages + per-model switches · `sonnet` (layout calls on `opus`) · ✅ DONE 2026-10-24
- **Settings home** = a list: icon, title, one-line summary of the current state, chevron.
  Rows: *Appearance* (theme) · *Goals* (daily target; later protein, calculator) · *Your portions*
  (katori/bowl/glass/cup) · *My foods* · *Models* · *Food data & licences* · *About*.
- Each row opens its own page (slide in, system back and the back button both return; tapping
  the Today tab returns to Today). No navigation library: one sealed `SettingsPage` state.
- **Models page:** a card per provider: Free/Paid badge, model id, key (paste / test / remove),
  a **"Use in rotation" switch** (key kept when off), status ("taking turns", "sitting out until
  …"), meals read today. Rotation mode: **Free first** (default: paid models only when every
  free one is resting) or **Take turns**. Gemini Nano status at the bottom.
- Switch state per provider in `Settings` (DataStore/prefs); `CloudRotation` asks
  `enabled(p) && hasKey(p)`. Paid providers start **off** when a key is pasted.
- **Done when:** JVM tests for enabled/disabled and free-first ordering; AVD both themes, every
  page opened and backed out of; a switched-off model is never called.

### Chunk 20 — Free providers · `sonnet`, prompt checks on `opus` · ✅ DONE 2026-10-24 (`6826171`)
> Changed 2026-10-24 (Yaksh): **no Mistral** (its API now needs a paid plan). Groq plus **three
> Gemini models**; Claude and ChatGPT kept but **off by default**.
- `GroqMealParser` (Chat Completions + `response_format: json_schema`, strict) for **Groq**
  (`openai/gpt-oss-120b`).
- **Gemini on more models with the one key** (each has its own 20/day): re-measure latency of the
  current Flash/Flash-Lite models first (on 2026-10-22 the cheap ones took 6–95 s); add only those
  under ~4 s. Rotation counts each Gemini model as its own slot, one key.
- Claude stays `claude-opus-5-5` (claude-api skill default) unless Yaksh picks Haiku 5.5; Claude
  and ChatGPT default **off**. Verify every model id, limit and term at build time, not from memory.
- Free means the gate can run in full: score Groq on the whole golden set
  (`CLOUD_PROVIDER=groq ./eval cloud full`) against Nano's 82.5% fresh.
- **Needs from Yaksh:** a free Groq key (console.groq.com). ✅ `~/.thali/groq-key`, 2026-10-24.
- **Done when:** the parser JVM-tested on recorded responses, live on the AVD, eval rows recorded.

### Chunk 21 — Today, faster to use · `sonnet` · ✅ DONE 2026-10-24 (`03d637c`)
- Swipe a logged row: left = delete (with Undo), right = open the item sheet.
- Swipe between days on Today, with a week strip under the greeting (dots for logged days).
- **"Your usuals"** chips on Today (from `Recents`): one tap adds the usual amount to the strip.
- "Same as yesterday's lunch": copy a meal from the previous day into the strip.
- Fix the two known misses: "dal tadka" → sabut moong with tadka (matcher); after a failed read,
  search queries the whole sentence (strip amounts and units first).
- **Done when:** AVD: each gesture, Undo, day swipe across the 04:00 boundary; JVM tests for
  the copy-a-meal and query-stripping logic.

### Chunk 22 — Goals and weight · `sonnet`, formula check on `opus` · ✅ DONE 2026-10-24
- Target calculator (Mifflin–St Jeor + activity level, in code, not the model), shown with its
  working; the user can still type their own number.
- Optional protein goal, shown in the hero beside the macros.
- Weight log (quick entry) and a trend chart on History (one hue, dataviz rules).
- **Done when:** JVM tests for the formula against worked examples; AVD both themes.

### Chunk 23 — First-run onboarding · `sonnet` · ✅ DONE 2026-10-24
- Welcome → goal (calculator or typed) → your katori → models (optional keys, free ones first)
  → done. Skippable; never shown again once finished or skipped.
- **Done when:** fresh install on the AVD walks through; existing installs never see it.

### Chunk 24 — Motion and voice · `opus` for the transitions, `sonnet` for the rest · ✅ DONE 2026-10-25
- Shared-element transition: a logged row grows into its item sheet and back.
- Inline speech: `SpeechRecognizer` with a live waveform in the input bar instead of the system
  dialog (RECORD_AUDIO asked on first use; the system dialog stays as the fallback).
- Respect the system "remove animations" setting.
- **Done when:** AVD: transitions in both themes, speech with the emulator's mic or a fallback.

> **Re-planned 2026-10-25** after Yaksh's list (barcode gaps, an easier way in, settings
> everywhere, laggy tab switch, simpler Models page, finer portions, more nutrients, a new name
> and a brighter icon). Order: what he hits every day first, then what other chunks build on
> (name before widget and notifications; nutrients before label scan, backup, Health Connect and
> recipes; the add hub before photo logging and the widget). Chunks 25–30 of the earlier order
> are kept below, renumbered.

### Chunk 25 — Fixes and settings cleanup · `sonnet` · ✅ DONE 2026-10-25
- **Barcode "not found" screen glitches when the keyboard closes** (typing the product's name, then
  dismissing the keyboard). Reproduce on the AVD first, then fix; check every view in the Add sheet
  the same way (search, form, Open Food Facts results).
- **Models page: switches only.** Drop "Free first / Take turns". Every switched-on model takes
  turns, free ones before paid ones; when none can answer (offline, limits, a paid key failing),
  Gemini Nano on the phone, as now. Migrate the old `rotation` setting away silently.
- **Your portions: a slider, not three sizes.** Each vessel (katori, bowl, glass, cup) gets a slider
  in ml over a wide range, snapping to round numbers, with the vessel drawn to scale as it moves
  (the onboarding drawing) and the old Small / Medium / Large as tick marks. Same control in
  onboarding's katori step and the item sheet's "change".
- **Done when:** AVD: barcode-not-found walked with the keyboard opened and closed, no glitch; a
  meal with Free first gone still goes free → paid → Nano; a 175 ml katori logs 175 ml.

### Chunk 26 — New name (Scoopful) and icon · `opus` · ✅ DONE 2026-10-25
- **Name: Scoopful** (Yaksh, 2026-10-25). No app by that exact name on the stores (searched 2026-10-25);
  close ones: "Spoonful: Diet & Food Scanner", "Scoop: Protein Tracker". Fine for personal use; a
  trademark check before any public release.
- Rename everywhere a person sees it (launcher label, screens, About, licences page, notifications
  later). **The package id `com.yaksh.thali` stays**: changing it makes a new app and loses the log.
- A brighter adaptive icon (foreground + background layers, monochrome layer for themed icons),
  drawn as vectors in the app's own palette; two or three options shown as previews first.
- **Done when:** AVD launcher shows the new name and icon in light, dark and themed-icon mode.

### Chunk 27 — Navigation and the add hub · `opus` for the design, `sonnet` to build · ✅ DONE 2026-10-26
- **One place to add anything:** a prominent add button opening every way in at once: say, type,
  scan a barcode, photo (placeholder until chunk 30), search the food list, usual foods, copy a
  meal. The barcode moves out of the search box to here.
- **Tabs to declutter:** propose 3–4 destinations (e.g. Today · History · My foods · Settings, or
  Settings as a page reachable from every tab) with mockups for Yaksh **before** building.
- **Settings reachable from every tab**, not just Today.
- **Tab switch lag:** the Today ↔ History switch stutters (the pill's size animation and the
  screen crossfade together). Measure it (frame timings), fix it in the rebuilt bar.
- **Done when:** AVD: every way in reachable in ≤ 2 taps from any tab; tab switch with no dropped
  frames in `gfxinfo`; both themes.

### Chunk 28 — Fibre and cholesterol · `sonnet`, data check on `opus` · ✅ DONE 2026-10-26
- **Fibre and cholesterol only, for now** (Yaksh, 2026-10-25). Coverage checked 2026-10-25: INDB has both
  for all 1,014 rows (cholesterol 0 on 367, the plant dishes); USDA SR Legacy fibre 7,231 / cholesterol
  7,394 of 7,793 foods. Fibre is already in the food DB, not shown; cholesterol needs adding.
  Packets: FSSAI labels list cholesterol, fibre often missing ("–" then, never a guess).
  Food DB rebuild with the new columns; log DB **v4** snapshots them per entry (old entries show
  "–", never a guess); My foods form and Open Food Facts mapping gain the same fields.
- Shown where they help: the item sheet, a "more" row on Today's hero, History's averages.
  Optional goals: fibre to reach, cholesterol to stay under.
- **Done when:** JVM: numbers for the new fields checked on real rows (FoodDataTest ranges); AVD:
  a logged meal shows them; old entries show "–".

### Chunk 29 — Indian packets: label scan and more barcode sources · `opus` · ✅ DONE 2026-10-26
- Open Food Facts knows few Indian packets. **Every Indian packet prints a nutrition table**
  (FSSAI rules), so: barcode not found → photograph the label → on-device text recognition (ML Kit,
  free, offline) → the numbers read off the label fill the My foods form → Yaksh checks → saved
  with its barcode, so the next scan finds it. The rule holds: numbers come from the label, never
  from a model's memory; if a model helps map label text to fields, every number must appear
  verbatim in the OCR text or it's rejected.
- Look for further barcode sources first and note the findings here: product-name lookups (UPC
  databases, a web search API) can fill the **name** when Open Food Facts can't; scraping search
  pages is off the table (terms of use, breaks often). Offer to send a new product back to Open
  Food Facts (optional, needs an account), so the next person finds it.
- **Done when:** AVD with sample label photos (Yaksh to provide 3–5 real Indian packets): numbers
  read correctly or flagged; a saved packet found on its next scan.
- **Barcode sources checked 2026-10-26:** UPCitemdb's free trial (100 lookups/day, no key) returns names only,
  mostly US/EU retail; GS1 India's DataKart has the Indian names but no public API (a web portal for brand owners
  and retailers). Neither gives nutrition, so none was added: the label photo is the path. Sending a new packet back
  to Open Food Facts needs an account and its write API: not built (backlog if wanted).

### Chunk 30 — Photo logging · `opus` · ✅ DONE 2026-10-26
- Camera or gallery, from the add hub → a vision model (Gemini, free tier) **names the dishes and
  amounts only** → the same chips → numbers from the food DB. The rule holds: no number from the model.
- Says what is sent (the photo) before first use; nothing is stored off the phone.
- **Done when:** eval on a small set of real thali photos Yaksh provides; AVD with a sample image.

### Chunk 31 — Home-screen widget · `sonnet` · ✅ DONE 2026-10-26
- Glance widget: today's ring and total; buttons for the add hub's ways in (speak / type / scan /
  photo / usuals) that open the app there. Uses the new name and icon.
- **Done when:** widget placed on the AVD home screen, updates after a save.

### Chunk 32 — Water and reminders · `haiku` → `sonnet` · ✅ DONE 2026-10-26
- Water: glasses counter on Today (tap to add, long-press to undo), daily total in History.
- Optional reminders at meal times if nothing is logged yet (POST_NOTIFICATIONS on first use).

### Chunk 33 — Backup and export · `sonnet` · ✅ DONE 2026-10-26
- Export the log as CSV (share sheet), every tracked nutrient a column. Full backup / restore to a
  file the user picks (log DB + My foods + settings; keys excluded).
- **Done when:** round trip on the AVD: backup, wipe, restore, same numbers.

### Chunk 34 — Health Connect · `sonnet` · ✅ DONE 2026-10-26
- Write each meal's nutrition (all tracked nutrients Health Connect has fields for) to Health
  Connect; read weight into the weight log. Permissions asked when switched on in Settings.

### Chunk 35 — Home recipes · `sonnet` · ✅ DONE 2026-10-26
- Build a My food from ingredients (search the food list, amounts, servings), saved per 100 g and
  per serving, every tracked nutrient; uses the same arithmetic as composites.

### Next-meal suggestions (asked 2026-11-13). Scope and rules: `docs/brainstorming/next-meal-suggestions.md`
A card on Today suggests a whole combination for the next meal from the user's own log. It is ordered least-recently-eaten
**per dish** (staples like roti and chai don't count), so the whole repertoire rotates before anything repeats. No LLM is
involved. Nutrition fit only breaks ties.

### Chunk 36a — Suggestions dry run · `sonnet` · ✅ DONE 2026-11-13 on a made-up log (no real log yet)
Rules settled: see "Settled by the dry run" in the scope doc. Re-run `tools/suggest_dryrun.py` on a real export later.
For chunk 36: plates come from `composite_parts`. A home recipe is a My food with a `recipe`; the script's `MY:` prefix
only stands in for that.
- A Python script over a CSV export of Yaksh's log prints the meals it found, the staples, the pool and a week of suggestions.
  Yaksh reads it. **Done when** he says the picks feel right, and the time-gap split, staple cutoff and pool size are
  settled on real data. Main risk: batch logging at night puts everything in the evening slot.

### Chunk 36 — Suggestions engine · `sonnet`, rules check on `opus` · ✅ DONE 2026-11-13
`log/Suggestions.kt` (`next`, `nextMeal`); `SuggestionsTest` (12 rules) + `SuggestionsParityTest` (same picks as the script
on the made-up log, today and 21 days on). For 37: pass plate parts from `composite_parts` and home-recipe codes
(My foods with a `recipe`); `fit` = protein left today.
- `log/Suggestions.kt`, pure and JVM-tested like `Recents`/`Repeats`: occasions, staples, signatures, pool, freshness,
  the 3-day floor, tie-breaks (count, then nutrition fit). Tests use hand-built logs plus the exported real log from 36a.

### Chunk 37 — Suggestion card on Today · `opus` for the design, `sonnet` to build · ✅ DONE 2026-11-13
`ui/today/NextMealCard.kt`; You → Meal suggestions (`ui/settings/SuggestionsPage.kt`: on/off, hidden meals back).
"Ate this" on an earlier meal saves into that meal (`Draft.meal`). AVD seed: `tools/seed_from_csv.py`.
- A card below the hero, today only: the main pick plus 2 alternatives, a reason ("last had 23 days ago"), and a
  Breakfast · Lunch · Dinner switch. Ate this (one tap, last time's amounts, the same path as the meal copy), Another,
  Not today, and Don't suggest (undo in You). Checked on the AVD with a seed that has weeks of varied meals.

### Appearance (asked 2026-11-13). Scope and decisions: `docs/brainstorming/appearance.md`
More than a light/dark switch. You'll be able to choose:
- **Tracker style:** how Today's tracker looks, out of 7 styles.
- **Colour:** accent palette, dark and light variants, high contrast, and match wallpaper.
- **Shape and feel:** corners, cards, buttons, density, fonts, motion and haptics.
- **Looks:** presets that set all of these at once.
- **Today's card order.**

A live preview on You → Appearance shows each change. Defaults stay exactly as today, so nobody's app changes until they
choose something.

### Chunk 38 — Appearance foundation · `opus` for the design, `sonnet` to build · ✅ DONE 2026-11-13
`Appearance.kt` (knobs, one `look_*` pref each) → `ThaliTheme(dark, appearance)`; `Thali.shapes` (`r(round)`, `pill`,
`bubble`, `top`), `Thali.space(comfortable, compact)`, `ThaliCard(round = …)`, `ThaliButton`, `Modifier.lift`, `Motion.calm`.
Page: `ui/settings/AppearancePage.kt` (pinned preview). Defaults pixel-identical on the AVD (light and dark, 5 screens).
The hero number now fits its ring (`CountUp(fit = …)`): it overlapped at 1.3× font before this chunk too.
- **Settings:** an `Appearance` value in `Settings`, one pref key per knob (backups carry prefs already).
- **Theme locals:** `LocalThaliShapes`, `LocalThaliType` and a density scale, next to `LocalThali`.
- **Tokens:**
  - The 34 hand-typed `RoundedCornerShape` sites and the 4 hard-coded shadows move onto tokens.
  - Corners: Round, Soft or Sharp.
  - Cards: Raised, Outlined or Flat.
  - Buttons: Filled, Tonal or Outlined, through `Thali.buttonColors` and a shared button.
  - Density: Comfortable or Compact.
- **Fonts:** Expressive, Plain, or Digital (JetBrains Mono for numbers, OFL licence in `assets/licenses`).
- **Motion:** Full or Calm, an in-app override of `LocalReduceMotion`.
- **Haptics:** on or off, a wrapper over `LocalHapticFeedback`.
- **You → Appearance:** rebuilt with sections and a **live preview** card at the top, drawn by the real hero composables with fixed sample numbers.

**Done when:**
- Every knob changes the app on the AVD.
- The defaults give pixel-for-pixel today's screens (screenshots before and after).
- Light and dark both checked.

### Chunk 39 — Colour · `opus` for the palette numbers, `sonnet` to build · ✅ DONE 2026-11-13
`tools/palette_check.py` holds the tables, checks all 50 combinations, and writes `ui/theme/Palettes.kt` (generated).
The non-Saffron accents are solved, not picked by eye, and the port is pinned to the Node validator's numbers (`--selftest`).
- **Clash rule:** in light mode it allows only amber, mustard, blue or deep brick, so Geru is brick in light and clay in dark.
- **High contrast** keeps each palette's marks and ring, with text at 7:1, deep buttons and no tinted washes. A deeper accent at 4.5:1 would sit on carbs' green for colour-blind readers.
- **Match wallpaper** works on Android 8.1+ (not only 12+): `Wallpaper.snap`.
- **The widget** wears the palette.
- **Palettes:** Saffron (today's), Haldi, Neel, Geru and Mono, each with a light and a dark set.
- **Variants:**
  - Dark: Dark, True black or Dim.
  - Light: Warm paper or Cool white.
  - High contrast on or off.
- **`ThaliColors`** is built from these tables instead of two constants. The macro colours stay fixed.
- **`tools/palette_check.py`** checks every palette × variant × contrast combination with the dataviz validator:
  - text 4.5:1, marks 3:1,
  - the ring's two ends still read in order,
  - no clash with protein, carbs or fat.

  Any combination that fails doesn't ship.
- **Match wallpaper:** Android 12+ only. It takes the wallpaper's seed colour and snaps it to the nearest palette, and is hidden on older phones.
- **The widget follows the accent:** the Glance colours and the tinted ring masks.

**Done when:**
- The script passes for every combination.
- AVD screenshots of each palette in light and dark.
- The widget is re-checked.

### Chunk 40 — Tracker styles I · `opus` for the design, `sonnet` to build · ✅ DONE 2026-11-14
Built as below. `ui/today/DayFigures.kt` (pure, tested) holds every figure, so the styles and the screen reader can't
disagree; `ui/today/Trackers.kt` holds the styles and `MacroBar`.
- **Bars** draw all four bars on one scale, the target in kcal, so the macros add up to the kcal bar.
- **Bars and Calculator** draw the macros themselves, so the Macros rows under them are left out (`Tracker.macros`).
- **Calculator:** DSEG7 has no comma or `=`, so its figures have no thousands comma (as on a calculator) and the
  operators are in the text font. Counting down past the target it shows `−649` with an OVER label, in ink.
- **Big number** is trimmed to its digits by `Modifier.figureBox()`; the text engine ignored a shorter line height.
- **The preview's** picker and small calculator are sized in dp (pictures); Today's text scales with the phone.

- **Split `DayHero`** into a **tracker slot** (the picture and the headline) and the **details** under it:
  - the macros: tiles, a stacked bar, or hidden,
  - the protein-goal track: shown or hidden,
  - fibre and cholesterol: shown or hidden.

  Headline: count up ("eaten") or down ("left").
- **Styles:** Ring (as today), **Big number**, **Bars** and **Calculator**. Calculator uses DSEG7 digits and shows `2,000 − 1,240 = 760` with memory-line macros; see the scope doc.
- **Switching styles** crossfades, and the preview uses the same composables.
- **Every style:**
  - shows no red past the target,
  - gives the same screen-reader words,
  - follows Calm motion.

**Done when:** each style is checked on the AVD in light and dark mode, on an empty day, an over-target day, and at 1.3× font.

### Chunk 41 — Tracker styles II · `opus` for the design, `sonnet` to build · ✅ DONE 2026-11-14
- **Concentric rings** ("Rings"): kcal outside; protein, carbs and fat inside, each its share of the kcal eaten
  (`innerRings`). With a protein goal, protein's ring is progress to the goal. A legend beside the rings gives the figures.
- **Meal timeline:** `Days.meal` has only three meals, so a segment is a **sitting** (`Days.sittings`: items within
  45 min of each other in the same meal). Sittings never cross meals; a day can have one or six. Segments go dim to
  bright through the day, with a 2 dp gap; past the target a tick marks where it fell. Labels sit under their segments
  when they fit in one row, and otherwise form a grid in time order (rows that zig-zag read out of order).

- **Concentric rings:** kcal on the outside. Decide what the inner rings show without goals; see the scope doc.
- **Meal timeline:**
  - One bar of the day split into meals, sized by kcal and placed by time, from Today's entries with the same meal grouping as `Days.meal`.
  - The space still left to eat at the end.
  - Readable with one meal and with six.

**Done when:** the same checks as chunk 40 pass.

### Chunk 42 — Thali plate tracker · `opus` · ✅ DONE 2026-11-14
Built as `ui/today/PlateTracker.kt` ("Plate" in the picker since chunk 43). It's a top-down plate in the icon's flat style:
- **Plate:** the page tone, a lip line and a steel shine.
- **Rim:** fills with kcal, dim to bright like the Ring.
- **Katoris:** three, whose contents spread by area, using the same fractions as Rings (`innerRings`). The contents are flat: a shine made them look like marbles.
- **Number:** in the plate's open lower half, with the "left" pill and a three-column macro legend under it (`macroLegend`, shared with Rings).
- **Checked:** it reads in Mono (an ink rim) and in high contrast, light and dark.
- **Picker:** with 7 styles, the column count picks the fewest rows, then the fewest empty places (4 + 3; 3 + 3 + 1 at 1.3×).

- A plate seen from above:
  - the rim fills with kcal,
  - three katoris fill with protein, carbs and fat,
  - in the style of `KatoriDrawing.kt`, recoloured per palette and theme.

  This is the most work of the styles, so it gets a chunk of its own.

**Done when:**
- The same checks as chunk 40 pass.
- It still reads in Mono and in high contrast.

### Chunk 43 — Looks and Today layout · `sonnet`, preset picks on `opus` · then release 1.2 · ✅ DONE 2026-11-14
Built as planned, plus these decisions:
- **Night look:** uses **Rings** (Half gauge was dropped in chunk 40). Picking it also sets the app's theme to Dark.
- **What a look sets:** only the tracker, colour and shape knobs (`Preset.applyTo`). High contrast, motion, haptics, what the tracker shows, and Today's layout stay as they are.
- **Custom:** derived, not stored. `Appearance.preset` is the look whose knobs match, or null.
- **Tracker renamed:** the plate tracker is now "Plate", because "Thali" is the default look's name.
- **Today layout:** stored as one string pref, `look_today` (`TodayLayout`). The meal list can move but never hides, because it's where an item is corrected.
- **Checked on the AVD:** every look; a drag on the handle; the new order surviving a restart and a real backup and restore; the minified release APK on the AVD.
- **Release 1.2:** versionCode 4, the same certificate as 1.1.

- **Looks:** Thali, Minimal, Data, Night and Plate, as listed in the scope doc. One tap sets every knob. Any change after that shows the look as **Custom**.
- **Today layout:** reorder (drag) and hide Today's cards: the hero, the next-meal suggestion, water and the meal list.
- **Release 1.2:** versionCode 4, the same key.

**Done when:**
- Each look is screenshotted on the AVD.
- A new card order survives a restart and a backup restore.
- The APK is built.

---

## Health conditions (scoped 2026-11-18)

Scope and decisions: `docs/brainstorming/health-conditions.md` ("Agreed scope"). A tick in You → About you (diabetes
or prediabetes, high BP, high cholesterol) **marks foods to watch** when logged, on the confirmation chips, the logged
rows and the meal headers. It also **adds that condition's figures** to the day. The marks come from fixed rules in
code, never from the model. Not medical advice: the app never sets limits by itself.

| Ticked | Marked | Day figures |
|---|---|---|
| Diabetes / prediabetes | High sugar: free sugar > 22.5 g per 100 g (drinks > 11.25 g per 100 ml) | free sugar (carbs and fibre already show) |
| High BP | Salty: a curated name list (`tools/watch_tags.csv`) | salty items today |
| High cholesterol | High sat fat (> 5 g per 100 g; drinks > 2.5) or fried (fried-corrected rows plus the list) | saturated fat (cholesterol already shows) |

### Chunk 44 — Watch data · `opus` · ✅ DONE 2026-11-18
Built as below, plus these decisions:
- **Sugary drinks:** marked from 5 g free sugar per 100 ml, the UK Soft Drinks Industry Levy line. The traffic light's 11.25 g would leave cola (9.9) unmarked.
- **Tags:** 128 fried (125 corrections plus French fries, fried egg, fried chicken) and 35 salty. "Bhujia" only matches the snack, not mooli or bathua bhujia.
- **My foods and online foods:** saturated fat is unknown for now.

- **Saturated fat end to end:**
  - `Nutrients.satFatG`, nullable: null means unknown, shown as "–", never 0.
  - Read from the food database's `food_nutrients.sfa_mg` (INDB has it for every dish, already scaled by the fried-food
    correction).
  - USDA staples get nutrient 1258 in `build_db.py`.
  - Composites and recipes sum their parts, and are unknown if any part is.
  - Log DB v7: entries and My foods snapshot it. Older entries stay unknown.
- **Tags:** a new `food_tags(food_code, tag)` table in the food database (`fried`, `salty`):
  - fried: the fried-corrected rows, plus name patterns.
  - salty: name patterns in `tools/watch_tags.csv` (with exceptions).
  - Listed in `evals/db-audit.md` for Yaksh to review.
  - Bump `FoodDatabase.VERSION`.
- **`food/Watch.kt`, pure:** `Condition`, `Mark`, and `Watch.marks(per100g, tags, liquid)`, plus the per-day figures.
  - Thresholds: UK front-of-pack "high" levels, checked at build time.
  - Drinks: decided by the unit (glass, cup, ml, litre, bottle, can).
- **Done when:**
  - JVM tests on the real DB: gulab jamun high sugar, samosa fried, achar salty, roti and dal unmarked, a cola high sugar.
  - The log migration is tested.
  - The audit lists every tagged food.

### Chunk 45 — About you and the marks · `sonnet`, wording on `opus` · ✅ DONE 2026-11-18
- **Built as below.** The pieces: `ui/settings/AboutYouPage.kt`, `ui/today/WatchUi.kt` (`DayWatch`, `WatchTags`, `WatchFigures`), and the chips in `ConfirmationStrip`.
- **Checked on the AVD:** a seeded day with every mark, one condition ticked, none ticked (draws as before), dark mode at 1.3×, an empty day, and a search-picked gulab jamun chip marked before saving.

- **You → About you:**
  - Three checkboxes, each with a line on what it turns on.
  - "Not medical advice: check limits with your doctor."
  - Stored as the `health_conditions` pref, so backups carry it.
- **Marks for the ticked conditions only:**
  - On the confirmation chips before saving.
  - A tag on each logged row, and "N to watch" on the meal header.
  - Screen readers hear them.
  - Quiet ink and accent, never red. Wording: "to watch".
- **Day figures:** a row under the hero, shown whenever a condition is ticked (whatever the Appearance extras switch
  says): Free sugar, Salty items, Sat fat.
- **Done when:** the AVD shows each condition in light and dark mode, on an empty day and a day with marked foods, and
  at 1.3× font. Yaksh judges the chip marks on the phone and may ask for them to be removed.

---

## Backlog (after chunk 30; Yaksh, 2026-10-26: "look at them after you finish")

Ordered roughly by value. Each is small unless marked.

0. ✅ (2026-10-29) **Photo chutneys** (chunk 30): "green chutney" and "tomato chutney" from a photo both landed on Plum chutney
   (ambiguous match). Look at how chutney names match, for text too. Small.
1. ✅ (2026-10-29, `food/OwnNames.kt`) **"ghar ki dal" matched as "dal"** (seen in chunk 35): Groq returned only "dal", so the user's own recipe wasn't
   offered. Fix in matching, not the prompt: when the typed sentence contains a My food's whole name, that food wins
   (whole-name match only; "dal" alone must not pull it in). ~1–1.5 h with tests.
2. **Prompt variant keeping qualifiers** ("ghar ki", "mummy wali") only if 1 isn't enough. Needs the full cloud eval
   before switching (2+ days of Groq quota). Probably not needed.
3. **Phone checks** batched for Yaksh (list in STATUS.md): widget, reminders under Pixel battery rules, Health Connect
   with Fit, release cold start, keyboard/slider/tab-switch items from chunks 25–28.
3b. **Finish prompt c2's eval** (Groq 139/279 done 2026-10-28, 95% exact, better than c1 on every shared row). Only when Yaksh asks.
4. **Groq holdout eval**: 198 of 277 rows left; only when Yaksh asks (spends the day's quota).
5. **Reviews for Yaksh:** `tools/cholesterol_gaps.csv` (105 unknown calls), `evals/data-review.md`.
5b. ✅ (2026-10-29) **Other phones:** 32-bit ARM, reminder permission guard, Android 8 and 11 AVD checks.
6. **Open decisions (STATUS "Blocked / open"):** INDB licence email before any public release; IFCT/AGPL;
   the raw-food table. (Private repo + push: done 2026-10-29.)

---

## Per-session ritual

**Start:** read `STATUS.md` → read only the current chunk here → set the model → work.
**End:** update `STATUS.md` (what shipped, what's next, anything surprising) → commit → `/clear`.
