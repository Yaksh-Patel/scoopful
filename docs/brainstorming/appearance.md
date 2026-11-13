# Appearance: making Scoopful look the way you like (scoping, 2026-11-13)

Asked 2026-11-13: "instead of just light, dark and system something to tune around colors and looks of buttons
etc or how the home tracker is shown (circle, digital minimal, bars …), I need more ideas here from you too."

Status: **decided 2026-11-13** (see the end). Chunks 38–43 in PLAN.md.

## Where things stand

- **The only setting is the theme.** You → Appearance has one switch with three choices: System, Light or Dark.
- **One colour set per theme**, defined in `ui/theme/Theme.kt` (`ThaliColors`). Every saffron shade and macro colour there was checked with the dataviz validator for contrast and colour-blind safety. Any new palette needs the same check.
- **The hero card on Today has one fixed layout** (`DayHero` in `ui/today/Hero.kt`):
  - the saffron ring,
  - the kcal number counting up inside it,
  - a "left" pill,
  - then three macro tiles, the protein-goal track, and fibre and cholesterol.
- **Shapes are typed out by hand at 34 places** (`RoundedCornerShape(…)`). Cards are 24 dp everywhere and buttons are pills. There are no shape tokens.
- **Colours outside the theme file:**
  - 4 hard-coded shadows.
  - The katori illustration's own colours, which can stay because it's artwork.
  - The widget, which keeps its own copies of the colours.
- **Backups include SharedPreferences**, so new appearance settings are backed up and restored for free.

## The ideas

### A. How the day is shown: tracker styles

All styles show the same numbers: kcal eaten out of the target, what's left, and the three macros. Only the
picture changes. Each one keeps these rules:

- **No red past the target:** the graphic shows full, and "over" is plain text.
- **Screen readers hear the same words** whatever the style.
- **It animates in** like the ring does today.

```
1. Ring (today)           2. Big number              3. Bars
   ╭──────╮                 1,240                     kcal ███████████░░░░  1,240 / 2,000
  ╱ 1,240  ╲                of 2,000 kcal             P    ████████░░░░░░░   48 g
 │ of 2,000 │               ─────────────             C    ██████████░░░░░  160 g
  ╲760 left╱                760 left                  F    █████░░░░░░░░░░   38 g
   ╰──────╯
```

```
4. Thali plate            5. Half gauge              6. Meal timeline
   ╭─────────╮              ╭───────╮                 ▕██B██▏▕████L████▏▕S▏▕  D? ░░░░▏
  │ (P) (C)  │             ╱  1,240  ╲                 8am     1pm       5pm   8pm
  │   1,240  │            ╱  760 left ╲               1,240 of 2,000 kcal · 760 left
  │   (F)    │            ▔▔▔▔▔▔▔▔▔▔▔▔▔
   ╰─────────╯
```

```
7. Dots (1 dot = 100 kcal)  8. Concentric rings       9. Compact strip
   ● ● ● ● ● ● ● ● ● ●        ╭──────╮                 1,240 / 2,000 kcal  ▕███████░░░▏
   ● ● ◐ ○ ○ ○ ○ ○ ○ ○       ╱╭────╮╲                  P 48 · C 160 · F 38
   1,240 of 2,000 kcal       ││ ◯  ││  kcal · protein
                              ╲╰────╯╱ · fibre
```

1. **Ring.** Today's design, unchanged.
2. **Big number (digital, minimal).** A huge figure, a hairline and plain text, with no graphic at all. It could have a "digital" font option, with tabular monospace numbers like a clock face. It's for people who want the number and nothing else.
3. **Bars.** Four horizontal bars in a column: kcal, then P, C and F. Each has its value at the end. It's the most "data" style and is easy to compare at a glance.
4. **Thali plate.** A plate seen from above. The rim fills as kcal goes in, and three katoris fill with protein, carbs and fat. Only this app could have it, since the app is named after the plate. It can reuse the katori drawing we already have. It's the most work to build.
5. **Half gauge.** A semicircle like a speedometer. It shows what the ring shows but takes half the height, so more of the log fits on screen.
6. **Meal timeline.** One long bar split into meals (breakfast, lunch, snack, dinner), each sized by its kcal and placed at the time it was eaten, with the space still left to eat at the end. It's the only style that shows *when* you ate, not just how much. It fits well with the next-meal card.
7. **Dots.** 20 dots, each worth 100 kcal, that fill one by one. It's easy to count ("about 7 dots left"), and kind to people who don't like exact numbers.
8. **Concentric rings.** One ring each for kcal, protein and fibre, inside each other. It looks good when goals are set, but turns into three empty circles when they aren't.
9. **Compact strip.** One line and a thin bar. The log comes first and the tracker takes almost no space.

**Knobs that work with any style:**
- **Headline:** count *up* ("1,240 eaten") or *down* ("760 left") as the big number.
- **Macros:** tiles (today's design), one stacked bar split three ways, or hidden.
- **Extra rows:** show or hide fibre and cholesterol, and show or hide the protein-goal track.

### B. Colour

- **Accent palette.** The accent is the colour used for the ring, buttons and highlights. A curated set:

  | Palette | Colour | Notes |
  |---|---|---|
  | **Saffron** | orange | today's default |
  | **Haldi** | turmeric gold | |
  | **Neel** | indigo-teal | |
  | **Geru** | terracotta clay | |
  | **Mono** | no colour | the accent is ink; pairs with Big number for a fully minimal look |

  Each palette needs a light and a dark set, checked the same way as today: text 4.5:1, marks 3:1, and the ring's two ends must still read as low-to-high.

  **Catch:** the macros already own violet (protein), green (carbs) and pink (fat). A green or purple accent would look like a macro. That's why the list skips green and purple. Unlimited colours are possible, but they would also mean re-deriving the macro colours, so I'd rather not.
- **Match wallpaper (Material You).** Read the phone's wallpaper colour and **snap it to the nearest curated palette**, not use it raw. A raw wallpaper colour can fail contrast or clash with a macro, which is why `Theme.kt` says "no dynamic colour" today.
- **Darker and lighter variants:**

  | Variant | Description |
  |---|---|
  | **Dark** | today's |
  | **True black** | AMOLED; saves battery and looks good at night |
  | **Dim** | softer warm grey |
  | **Warm paper** | light: today's |
  | **Cool white** | light |

- **High contrast.** Stronger text and borders, and no tinted washes behind text.

### C. Shape and surfaces: "looks of buttons etc."

- **Corners:**

  | Option | Size |
  |---|---|
  | **Round** | 24 dp cards, pill buttons (today's) |
  | **Soft** | 16 dp |
  | **Sharp** | 6 dp, square-ish buttons |

  This means replacing the 34 hand-typed shapes with tokens first.
- **Cards:** **Raised** (soft shadow, as today in light), **Outlined** (hairline border, no shadow) or **Flat** (tonal fill only).
- **Buttons:** **Filled** saffron (today's), **Tonal** (soft wash with accent text) or **Outlined**.
- **Density:** **Comfortable** (today's) or **Compact**, with tighter padding so more of the log fits.

### D. Type, motion and feel

- **Fonts:**

  | Option | Typefaces |
  |---|---|
  | **Expressive** | Bricolage titles and Jakarta text (today's) |
  | **Plain** | Jakarta for everything, quieter |
  | **Digital** | a monospace face for numbers, e.g. JetBrains Mono (OFL), next to Jakarta |

  These are bundled fonts, no downloads, and APK size isn't a concern.
- **Motion:** **Full** (springs, count-ups, glows) or **Calm** (fades only). Calm is already forced when the phone's "remove animations" setting is on; this adds an in-app switch.
- **Haptics:** on or off.

### E. Looks: presets that set everything at once

You pick a look, then tweak anything. Once you change something, the look shows as **Custom**.

| Look | Tracker | Colour | Shape | Font |
|---|---|---|---|---|
| **Thali** (default) | Ring | Saffron | Round, raised | Expressive |
| **Minimal** | Big number | Mono | Sharp, flat | Plain |
| **Data** | Bars | Neel | Soft, outlined, compact | Digital |
| **Night** | Half gauge | Haldi on true black | Round, flat | Expressive |
| **Plate** | Thali plate | Geru on warm paper | Round, raised | Expressive |

### F. Today's layout

- **Reorder and hide Today's cards:** hero, next-meal suggestion, water, and the meal list. For example: water off, suggestion above the hero.

### G. The Appearance page itself

- **A live preview at the top:** a small Today card drawn with sample numbers that changes as you tap options. It uses the same composables as the real hero, so it can't drift from it. This is what makes all the options above usable instead of a wall of switches.
- **Sections:** Look, Tracker, Colour, Shape, Type and motion, Today layout.

### H. Later, probably not now

- **Matching launcher icons** per palette. Android swaps them via activity-alias, which drops home-screen shortcuts and briefly closes the app, so it's clunky.
- **A widget that follows the tracker style.** Glance can't draw, and the ring is already a bitmap workaround. The widget *can* follow the accent palette cheaply.
- **Custom accent colour picker.** It would need live contrast checking and macro clash checks. The curated palettes cover the need.
- **Glass or blur cards.** They need Android 12+ RenderEffect, look poor on Android 8–11, and cost battery.

## How it would be built

- **Settings.** A single `Appearance` value in `Settings`, exposed as a StateFlow:
  - look, tracker, headline, macro style, extra rows,
  - palette, dark variant, light variant, contrast,
  - corners, card style, button style, density, font, motion, haptics, Today order.

  Each part is a pref key, so backups carry them.
- **Theme.**
  - `ThaliColors` gets built from the palette and variant tables instead of two constants.
  - New `LocalThaliShapes` and `LocalThaliType`, plus a density scale, are provided next to `LocalThali`.
  - Everything reads tokens. The 34 shapes and 4 shadows move onto tokens.
- **Colour checks.** A `tools/palette_check.py` checks every palette × variant combination against the contrast rules and the macro colours, the same validator method as chunk 11. Any palette that fails doesn't ship.
- **Tracker styles.**
  - `DayHero` splits into a **tracker slot** (the picture and the headline) and the **details** under it (macros, protein goal, fibre and cholesterol).
  - Each style is a composable with the same inputs: total, target, goals, meals for the timeline, and the headline mode.
  - Switching styles crossfades.
- **Preview.** The Appearance page reuses the same composables with fixed sample numbers.
- **Testing.** Each chunk ends with screenshots on the AVD in light and dark mode, plus the extremes: an empty day, an over-target day, and a large font scale.

## Decided 2026-11-13

Yaksh chose everything offered in sections A–G, and added two more tracker styles: **concentric rings** and a
**calculator style**. Section H stays out.

**Tracker styles: 7 in all**
1. Ring (today's)
2. Big number
3. Bars
4. Calculator
5. Concentric rings
6. Meal timeline
7. Thali plate

All of them come with the headline, macros and extra-rows knobs from section A. Half gauge, Dots and Compact strip are
out.

**Calculator style (my reading of it; Yaksh to correct):**
- A recessed display panel with seven-segment digits (DSEG7, OFL).
- It shows the day as a sum: `2,000 − 1,240 = 760`.
- The macros show as memory lines: `P 48  C 160  F 38`.
- The digits roll when something is logged.
- It's the "gadget" style, where Big number is the "clean typography" one.

**Concentric rings: decided in chunk 41**
- The kcal ring is always the outer one.
- The question is what the inner rings show when no protein or fibre goal is set. Hiding them would leave a plain ring, which copies Ring. I lean to the macros' shares of the kcal eaten in that case, and their goals once those are set.

**Colour**
- All five accent palettes: Saffron, Haldi, Neel, Geru, Mono.
- True black and Dim dark variants; Cool white light variant.
- Match wallpaper, snapped to the nearest palette.
- High contrast.

**Shape and feel**
- Corners, cards and buttons.
- Fonts: Expressive, Plain or Digital. Digital is JetBrains Mono, and the calculator uses DSEG7.
- Density.
- Motion and haptics switches.

**The rest**
- Looks (presets).
- Reorder and hide Today's cards.
- The live preview.
- A widget that follows the accent.
