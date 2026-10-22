# Eval run 20261015-034212

prompt `p2-lean` · model `nano-v3` · Pixel 9 · golden `golden.jsonl` (39 rows)

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 100.0% (39/39) |
| **Exact rows** (everything right) | **30.8%** (12/39) |
| Item precision / recall / **F1** | 0.786 / 0.898 / **0.838** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 90.5% (38/42) |
| Unit accuracy (matched items) | 62.8% (27/43) |
| Basis accuracy (stated/assumed/vague) | 45.5% (20/44) |
| Sugar modifier | 100.0% (3/3) |
| False logs (non-food input → items) | 100.0% (5/5) |
| Model errors (bad/empty structured output) | 0 of 39 |
| Latency p50 / p95 / max | 8369 / 10453 / 12160 ms |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 2/2 | 50.0% | 1.00 |
| hinglish | 5/5 | 20.0% | 0.90 |
| hindi | 2/2 | 100.0% | 1.00 |
| fractions | 4/4 | 0.0% | 0.60 |
| measures | 2/2 | 0.0% | 0.80 |
| implicit | 2/2 | 0.0% | 1.00 |
| multi | 2/2 | 0.0% | 1.00 |
| combos | 2/2 | 0.0% | 0.40 |
| noise | 2/2 | 50.0% | 1.00 |
| typos | 2/2 | 50.0% | 1.00 |
| counts | 2/2 | 50.0% | 1.00 |
| negation | 4/4 | 25.0% | 0.67 |
| staples | 2/2 | 100.0% | 1.00 |
| junk | 4/4 | 0.0% | 0.00 |
| packaged | 2/2 | 100.0% | 1.00 |

## Failures (27)

- `english-025` **a handful of almonds**
  - expected: almonds × 1 handful
  - got: almonds × 1 handful
  - why: almonds: basis stated ≠ vague
- `hinglish-011` **ek glass doodh haldi wala**
  - expected: haldi doodh × 1 glass
  - got: doodh × 1 glass · haldi doodh × 1 glass
  - why: extra doodh
- `hinglish-029` **ek omelette 2 ande ka**
  - expected: omelette × 2 egg
  - got: omelette × 1 piece · ande × 2 egg
  - why: omelette: quantity 1 ≠ 2; omelette: unit piece ≠ egg; extra ande
- `hinglish-038` **thali: 2 roti, dal, sabzi, chawal, dahi**
  - expected: roti × 2 piece · dal × 1 katori · sabzi × 1 katori · rice × 1 plate · curd × 1 katori
  - got: roti × 2 piece · dal × 1 katori · sabzi × 1 katori · chawal × 1 katori · dahi × 1 katori
  - why: dal: basis stated ≠ assumed; sabzi: basis stated ≠ assumed; rice: unit katori ≠ plate; rice: basis stated ≠ assumed; curd: basis stated ≠ assumed
- `hinglish-039` **green tea, no sugar**
  - expected: green tea × 1 cup
  - got: green tea × 1 glass
  - why: green tea: unit glass ≠ cup; green tea: basis stated ≠ assumed
- `fractions-003` **dhai roti aur sabzi**
  - expected: roti × 2.5 piece · sabzi × 1 katori
  - got: dhai roti × 1 piece · sabzi × 1 piece
  - why: missing roti; sabzi: unit piece ≠ katori; sabzi: basis stated ≠ assumed; extra dhai roti
- `fractions-004` **paune do glass doodh**
  - expected: milk × 1.75 glass
  - got: doodh × 0.75 glass
  - why: milk: quantity 0.75 ≠ 1.75
- `fractions-012` **teen-chaar biscuit**
  - expected: biscuit × 3.5 piece
  - got: biscuit × 3.5 handful
  - why: biscuit: unit handful ≠ piece; biscuit: basis vague ≠ assumed
- `fractions-018` **double roti 2 slice**
  - expected: bread × 2 slice
  - got: roti × 2 slice
  - why: missing bread; extra roti
- `measures-004` **2 teaspoon sugar in chai**
  - expected: sugar × 2 teaspoon · chai × 1 cup
  - got: chai × 2 teaspoon
  - why: missing sugar; chai: quantity 2 ≠ 1; chai: unit teaspoon ≠ cup; chai: basis stated ≠ assumed
- `measures-013` **1 litre buttermilk**
  - expected: chaas × 1000 millilitre
  - got: buttermilk × 1 bowl
  - why: chaas: quantity 1 ≠ 1000; chaas: unit bowl ≠ millilitre
- `implicit-001` **dal**
  - expected: dal × 1 katori
  - got: dal × 1 katori
  - why: dal: basis stated ≠ assumed
- `implicit-003` **chai**
  - expected: chai × 1 cup
  - got: chai × 1 glass
  - why: chai: unit glass ≠ cup; chai: basis stated ≠ assumed
- `multi-001` **2 roti, dal, bhindi, salad aur dahi**
  - expected: roti × 2 piece · dal × 1 katori · bhindi sabzi × 1 katori · salad × 1 bowl · curd × 1 katori
  - got: roti × 2 piece · dal × 1 katori · bhindi × 1 plate · salad × 1 plate · dahi × 1 katori
  - why: dal: basis stated ≠ assumed; bhindi sabzi: unit plate ≠ katori; bhindi sabzi: basis stated ≠ assumed; salad: unit plate ≠ bowl; salad: basis stated ≠ assumed; curd: basis stated ≠ assumed
- `multi-007` **2 paratha, achar, dahi, chai**
  - expected: paratha × 2 piece · pickle × 1 teaspoon · curd × 1 katori · chai × 1 cup
  - got: paratha × 2 piece · achar × 1 piece · dahi × 1 piece · chai × 1 glass
  - why: pickle: unit piece ≠ teaspoon; pickle: basis stated ≠ assumed; curd: unit piece ≠ katori; curd: basis stated ≠ assumed; chai: unit glass ≠ cup; chai: basis stated ≠ assumed
- `combos-003` **chole chawal**
  - expected: chole × 1 katori · rice × 1 plate
  - got: chole chawal × 1 plate
  - why: missing chole; missing rice; extra chole chawal
- `combos-007` **pav bhaji**
  - expected: pav bhaji × 1 plate
  - got: pav bhaji × 1 plate
  - why: pav bhaji: basis stated ≠ assumed
- `noise-011` **around 4pm ate some bhel puri**
  - expected: bhel puri × ? plate
  - got: bhel puri × 1 piece
  - why: bhel puri: unit piece ≠ plate; bhel puri: basis stated ≠ vague
- `typos-001` **2 chapatti and daal**
  - expected: roti × 2 piece · dal × 1 katori
  - got: chapatti × 2 piece · daal × 1 katori
  - why: dal: basis stated ≠ assumed
- `counts-003` **few biscuits**
  - expected: biscuit × ? piece
  - got: biscuits × 2 piece
  - why: biscuit: basis stated ≠ vague
- `negation-004` **chai without sugar**
  - expected: chai × 1 cup
  - got: chai × 1 glass
  - why: chai: unit glass ≠ cup; chai: basis stated ≠ assumed
- `negation-007` **had paneer, actually it was tofu**
  - expected: tofu × 1 katori
  - got: paneer × 1 piece · tofu × 1 piece
  - why: tofu: unit piece ≠ katori; tofu: basis stated ≠ assumed; extra paneer
- `negation-008` **no breakfast today**
  - expected: ∅
  - got: dal × 1 katori · rice × 1 katori
  - why: extra dal; extra rice
- `junk-001` **hello**
  - expected: ∅
  - got: chai × 1 glass
  - why: extra chai
- `junk-003` **1 glass water**
  - expected: ∅
  - got: water × 1 glass
  - why: extra water
- `junk-005` **how many calories in roti?**
  - expected: ∅
  - got: chai × 1 glass
  - why: extra chai
- `junk-008` **took my vitamin D tablet**
  - expected: ∅
  - got: vitamin d tablet × 1 piece
  - why: extra vitamin d tablet
