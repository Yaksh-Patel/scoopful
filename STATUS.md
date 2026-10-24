# Status — Plan 2

**Current chunk:** 21 — Today, faster to use (PLAN.md). Chunks 18–20 done.
**Cloud eval, only when Yaksh asks:** `./eval cloud next` (Gemini free tier: 20 calls/day/model).
Gemini run progress 2026-10-22: 18/277 (17/18 exact). Gate: fresh ≥ Nano's 82.5%.
Groq run 2026-10-24: 79/277 (fresh 40/40 = **87.5%**, passes; dev 94.9%). Continue the 198 holdout rows
(~150/day): `CLOUD_PROVIDER=groq CLOUD_PACE_MS=11000 CLOUD_BATCH=140 ./eval cloud next`.
**Waiting on Yaksh:** phone test of `thali-chunk20-debug.apk` (supersedes chunk 17's); `evals/data-review.md` (not blocking).
**Push pending:** `gh` is logged in to the *work* account; he makes a **private** personal repo
(INDB licence), then `git remote add origin git@github.com:Yaksh-Patel/<repo>.git && git push -u origin main`.
**Phone-only, still unseen:** Nano parsing, real latency, IME on a real keyboard, a real barcode scan.
**Last updated:** 2026-10-24

---

Plan 1's full log (chunks 1–17) is in `docs/archive/v1/STATUS-v1.md`, older detail in
`docs/archive/v1/STATUS-archive.md`. **Don't read them unless a chunk needs that history**; the
decisions and lessons that still apply are carried below.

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
  INDB's licence is unstated. Still ignored: secrets, build output, APKs (attach to GitHub Releases).
- Free-API research (2026-10-24): Groq (free plan, strict JSON schema, gpt-oss-120b), Mistral
  (free plan, trains on free requests), Gemini per-model 20/day; DeepSeek and Kimi APIs are paid
  (cheap), OpenRouter's free list has neither. Claude Haiku 5.5 ≈ $0.0002/meal if a paid backup is wanted.
