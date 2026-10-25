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

### Chunk 20 — Free providers · `sonnet`, prompt checks on `opus`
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

### Chunk 21 — Today, faster to use · `sonnet`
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

### Chunk 25 — Home-screen widget · `sonnet`
- Glance widget: today's ring and total; buttons for speak / type / usuals that open the app there.
- **Done when:** widget placed on the AVD home screen, updates after a save.

### Chunk 26 — Photo logging · `opus`
- Camera or gallery → a vision model (Gemini, free tier) **names the dishes and amounts only**
  → the same chips → numbers from the food DB. The rule holds: no number from the model.
- Says what is sent (the photo) before first use; nothing is stored off the phone.
- **Done when:** eval on a small set of real thali photos Yaksh provides; AVD with a sample image.

### Chunk 27 — Water and reminders · `haiku` → `sonnet`
- Water: glasses counter on Today (tap to add, long-press to undo), daily total in History.
- Optional reminders at meal times if nothing is logged yet (POST_NOTIFICATIONS on first use).

### Chunk 28 — Backup and export · `sonnet`
- Export the log as CSV (share sheet). Full backup / restore to a file the user picks (log DB +
  My foods + settings; keys excluded).
- **Done when:** round trip on the AVD: backup, wipe, restore, same numbers.

### Chunk 29 — Health Connect · `sonnet`
- Write each meal's nutrition to Health Connect; read weight into the weight log. Permissions
  asked when switched on in Settings.

### Chunk 30 — Home recipes · `sonnet`
- Build a My food from ingredients (search the food list, amounts, servings), saved per 100 g and
  per serving; uses the same arithmetic as composites.

---

## Per-session ritual

**Start:** read `STATUS.md` → read only the current chunk here → set the model → work.
**End:** update `STATUS.md` (what shipped, what's next, anything surprising) → commit → `/clear`.
