# Parse conventions

What a *correct* parse is. The golden set follows these rules, the prompt (chunk 7) teaches
them, and the scorer (chunk 5) checks against them. **Change a rule here first, then
regenerate the golden set — never edit expected outputs ad hoc.**

The parser's only job is extracting **what was eaten, how much, in what unit**. Matching names
to the food database is chunk 8, so the parse is judged on extraction alone.

## Names
- Lowercase, singular, no quantity or unit words: `2 rotis` → `roti`.
- Keep the Indian dish name as people write it in English letters: `dal tadka`, `rajma`, `poha`,
  `sabzi`. Don't translate dishes into descriptions.
- A canonical name has an **accept list** of equally correct variants (roti / chapati / phulka,
  curd / dahi / yogurt). Spelling variants are a scorer problem, not a model error.
- Keep the dish as specific as the user said: `aloo paratha` is not `paratha`, `masala dosa` is
  not `dosa`, `cold coffee` is not `coffee`.

## Quantity basis — stated, assumed, vague
Every item records **how the portion was known**, because the app treats them differently
(decided 2026-10-14):

| Basis | Meaning | What the app does |
|---|---|---|
| `stated` | The user gave the amount: "2 roti", "a bowl of dal", "ek glass doodh" | Logs it as said |
| `assumed` | No amount given; a default applied: "dal", "chai", "kadhi chawal" | Highlighted chip — tap to change, or accept by saving. Learns this user's usual portion |
| `vague` | Amount too imprecise to default safely: "a handful", "few", "some", "with milk" | Shows a default **and asks a question** |

The basis is scored separately from the value. Detecting *whether* the user stated an amount
is a cleaner task than guessing a default, and it drives the confirmation UI.

## Quantities
- Unspecified → **1**, basis `assumed`.
- **Ranges take the midpoint**, basis `assumed`: teen-chaar → 3.5, ek-do → 1.5.
- Hindi fractions: aadha 0.5 · paune 0.75 (as a prefix, "paune do" = 1.75) · sawa 1.25 (as a
  prefix, "sawa do" = 2.25) · dedh 1.5 · dhai 2.5 · teen chauthai 0.75.
- Hindi numbers: ek 1 · do 2 · teen 3 · char 4 · paanch 5 · chhe 6 …
- English: a couple 2 · a pair 2 · a dozen 12 · twice 2 · half 0.5 · quarter 0.25.
- **Genuinely vague** amounts (some, few, "with milk") have no right number: quantity `null`
  = value not scored, basis `vague`. Name, unit (if known) and basis are still scored.
- "A handful" is a stated count of an imprecise unit: quantity 1, unit `handful`, basis `vague`.
- Grams and millilitres are kept as stated: `half kg` → 500 gram, `1 litre` → 1000 millilitre.

## Units
Allowed: `piece` `katori` `bowl` `plate` `glass` `cup` `slice` `tablespoon` `teaspoon` `gram`
`millilitre` `handful` `packet` `egg`. An explicit unit always wins. The parser records **what was
said**; converting units to grams is the food database's job, never the parser's.

Language mappings (these are what the words mean, not conversions):
- chammach / chamach / spoon → `tablespoon`
- small bowl → `katori`
- packet → `packet` (pack size is resolved later from data, smallest common pack, confirmed by
  the user)

When no unit is given, the default is:

| Default | Foods |
|---|---|
| piece | roti, paratha, puri, naan, bhatura, dosa, idli, vada, egg, omelette, samosa, tikki, sweets (ladoo, gulab jamun, jalebi), whole fruit, biscuit, rusk, nuts counted individually, papad, sandwich |
| katori | dal, sabzi and all curries (paneer dishes, chicken curry, rajma, chole, kadhi), sambar, rasam, raita, curd, kheer, halwa |
| plate | rice, biryani, pulao, khichdi, poha, upma, pav bhaji, chole bhature, momos, bhel puri, fried rice, curd rice, french fries |
| bowl | soup, salad, sprouts, maggi/noodles, oats, cornflakes |
| glass | milk, lassi, chaas, juice, shakes, cold coffee, protein shake |
| cup | chai, coffee, green tea |
| slice | bread, toast, pizza, cake, watermelon |
| tablespoon / teaspoon | ghee, butter, honey, peanut butter, green chutney / sugar, pickle |
| katori | coconut chutney, chutney served with idli/dosa |
| piece | coconut water ("ek nariyal pani" = one coconut's worth) |
| egg | **omelette is counted in eggs**: "omelette" → 2 egg (assumed); "2 ande ka omelette" → 2 egg (stated) |

- Units with no allowed equivalent (can, bar) are `null` = unit not scored.

## Modifiers
- **Sugar** on drinks (chai, coffee, lassi, juice, shakes): `sugar: none | less | extra`, omitted
  when unspecified. "chai without sugar" → `sugar: none`.
- When an amount of sugar is stated separately ("2 teaspoon sugar in chai"), log the sugar as its
  own item **and** mark the drink `sugar: none`, so the drink's recipe sugar isn't counted twice.

## Combos
- **Separately cooked things eaten together are split:** dal chawal → dal + rice, rajma chawal
  → rajma + rice, puri sabzi → puri + sabzi. The food database has the components, not the
  pair.
- **Named single dishes stay single:** curd rice, chole bhature, pav bhaji, masala dosa,
  egg fried rice, khichdi.
- When genuinely either reading is fine (sambar rice), the row lists an `alt` parse.

## Things that are not logged → empty result
- Plain water. Medicines and supplements.
- Questions ("how many calories in roti?"), plans, greetings, non-food activity.
- Negated items ("no rice", "roti nahi khayi") are dropped. Corrections keep only the final
  version ("3 roti, sorry 2 roti" → 2). Additions are kept ("oh and 2 biscuits").

## Reference sizes (used by the food database in a later chunk, not by the parser)
Decided 2026-10-14; editable in settings later. katori 150 ml · bowl 300 ml · glass 250 ml ·
chai/coffee cup 150 ml · tablespoon 15 ml · teaspoon 5 ml. **Plate is not a volume** — a plate of
rice is nothing like a plate of momos — so plate sizes come per dish from the database, and
composite plates (chole bhature, pav bhaji, momos, thali) get an explicit definition table.

## Order
Items are listed in order of mention, but the scorer treats each meal as an unordered set.
