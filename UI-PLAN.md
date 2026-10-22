# UI plan

Read in chunks 9–11. Decisions here, not improvised at build time.

---

## The central call: chat for input, not for output

A chat UI is the right *entry* affordance — fast, no form, no taxonomy to learn. It is the
wrong *review* affordance. Nobody wants to scroll a transcript to find what they ate at lunch,
and a food log is read far more often than it's written.

So:

- **Input is chat-like:** a persistent bar at the bottom of Today, text or mic.
- **Output is not a transcript.** Parsed items land as **editable rows in the day's list**.
  The "conversation" is ephemeral — a confirmation strip appears, you accept or fix it, and it
  settles into the list. Nothing is kept as chat history.

This also keeps the model's fallibility contained: a wrong parse is a row you tap and fix, not
a message you have to argue with.

## Screens

### 1. Today — the home surface
- **Header:** calories so far against target. One number, large, tabular figures.
- **Macro strip:** protein / carbs / fat. Compact, secondary.
- **The log:** cards grouped by meal (morning / afternoon / evening, inferred from timestamp —
  never ask the user to pick "lunch").
- **Input bar:** pinned bottom. Text field + mic. Always reachable with a thumb.

### 2. Confirmation strip (transient, in place)
After a parse, items appear as chips *above the input bar* before committing:
`2 × roti` `1 katori dal tadka` `0.5 katori sabzi`
Tap a chip to fix it; tap Save to commit. **Two taps maximum to correct anything.** The parse is
never silently trusted.

### 3. Calendar
Month grid. Each day shows a **ring** — fraction of the calorie target met. Tap a day → that
day's log, same layout as Today, editable.

**Deliberate choice: no red/green.** A tracker that colours bad days red gets deleted in week
three. The ring uses accent intensity only — a quiet day is a dimmer ring, not a failure state.
Neutrality is a retention feature, not a style preference.

### 4. Item sheet (bottom sheet)
Tapping any logged row opens: quantity stepper, unit picker (from INDB's `servings_unit`),
"not this dish?" → alternative matches, delete. Remembers the choice for next time.

## Navigation

Bottom bar, two destinations: **Today** and **Calendar**. Insights arrive later or not at all.
Two tabs is the honest shape of this app — resist the third until something earns it.

---

## Colour

Dark-first. Pixel 9 is OLED, dark reads as premium, and the palette below is built for it.

**Avoiding the cliché:** health apps default to pastel green and white, which reads clinical and
slightly scolding. Food is warm. The accent here is **saffron** — appetite, warmth, and
unmistakably Indian without being a flag.

| Token | Hex | Use |
|---|---|---|
| `surface` | `#0B0B0D` | Base. Near-black rather than `#000` — true black smears on OLED during scroll. |
| `surfaceRaised` | `#16161A` | Cards, sheets. |
| `surfaceEdge` | `#26262C` | Hairlines, dividers. |
| `textPrimary` | `#F2F0EC` | Warm off-white. Pure white is clinical. |
| `textSecondary` | `#9A9790` | Labels, units, secondary numbers. |
| `accent` | `#FFA424` | Saffron. Rings, primary actions, focus. |
| `accentDim` | `#C97A12` | Pressed, partially-filled ring track. |
| `accentWash` | `#2A1E0C` | Accent-tinted fill behind selected chips. |
| `error` | `#FF6B6B` | **Genuine errors only** — never "over your calories". |

**Light theme:** invert to `#FAF8F4` surface with the same saffron, which holds up warm. Build
dark first; light is a later chunk.

**Dynamic colour: no.** FocusFriction used wallpaper-derived colour, which is lovely but makes
the app look like everything else on the phone. A fixed saffron identity is more ownable and
more "powerful" — which is what you asked for.

## Type and motion

- **Geometric sans**, with **tabular lining figures** for every number. Non-tabular digits make
  a running total jitter as it updates, which looks cheap on the one screen people stare at.
- Calorie total is the only large type on the screen. Everything else is quiet.
- **Material 3 Expressive springs** for the confirmation strip and sheet, consistent with
  FocusFriction. Motion carries the "it understood you" feedback.

## Chart colours — deliberately deferred

Macro breakdown colours and the calendar ring are chart decisions, not brand decisions. They
need a palette that survives dark mode and colour-blindness, which is its own exercise.
**Chunk 11 should load the `dataviz` skill before picking those**, rather than guessing three
hues here that look fine in isolation and fail side by side.

Provisional only, to be validated then: protein / carbs / fat differentiated by **lightness as
well as hue**, so the strip still parses in greyscale.
