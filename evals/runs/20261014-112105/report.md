# Eval run 20261014-112105

prompt `p0-spike` · model `nano-v3` · Pixel 9 · golden `golden.jsonl` (237 rows)

> ⚠️ **Partial run: 48 of 237 rows scored.** Blocked, not scored: 134 quota (BUSY), 55 background.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 20.3% (48/237) |
| **Exact rows** (everything right) | **50.0%** (24/48) |
| Item precision / recall / **F1** | 0.932 / 1.000 / **0.965** |
| Names matched only as spelling variants | 1 |
| Quantity accuracy (matched items) | 92.5% (62/67) |
| Unit accuracy (matched items) | 70.6% (48/68) |
| Basis accuracy (stated/assumed/vague) | not reported by this parser build |
| Sugar modifier | not reported by this parser build |
| False logs (non-food input → items) | 100.0% (2/2) |
| Model errors (bad/empty structured output) | 0 of 48 |
| Latency p50 / p95 / max | 3931.0 / 6980 / 8627 ms |


## Dev vs holdout

The dev rows are what prompts get tuned on. If dev improves and holdout doesn't, the change is overfitting.

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 9/39 | 33.3% | 0.957 | 54.5% | - |
| holdout (198) | 39/198 | 53.8% | 0.967 | 73.7% | - |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 16/25 | 43.8% | 1.00 |
| hinglish | 5/40 | 80.0% | 1.00 |
| hindi | 6/20 | 66.7% | 1.00 |
| fractions | 3/20 | 33.3% | 1.00 |
| measures | 2/15 | 50.0% | 1.00 |
| implicit | 3/15 | 66.7% | 1.00 |
| multi | 2/20 | 0.0% | 1.00 |
| combos | 1/12 | 0.0% | 1.00 |
| noise | 2/12 | 50.0% | 1.00 |
| typos | 2/12 | 100.0% | 1.00 |
| counts | 1/10 | 100.0% | 1.00 |
| negation | 1/10 | 0.0% | 1.00 |
| staples | 2/10 | 50.0% | 1.00 |
| junk | 2/10 | 0.0% | 0.00 |
| packaged | 0/6 | — | — |

## Failures (24)

- `english-001` **I had 2 rotis and a bowl of dal**
  - expected: roti × 2 piece · dal × 1 bowl
  - got: roti × 2 piece · dal × 1 katori
  - why: dal: unit katori ≠ bowl
- `english-002` **one plate of rice with dal**
  - expected: rice × 1 plate · dal × 1 katori
  - got: rice × 1 plate · dal × 1 plate
  - why: dal: unit plate ≠ katori
- `english-016` **rajma with rice**
  - expected: rajma × 1 katori · rice × 1 plate
  - got: rajma × 1 katori · rice × 1 katori
  - why: rice: unit katori ≠ plate
- `english-018` **200 grams of paneer tikka**
  - expected: paneer tikka × 200 gram
  - got: paneer tikka × 20 gram
  - why: paneer tikka: quantity 20 ≠ 200
- `english-019` **one masala omelette and two slices of bread**
  - expected: omelette × 2 egg · bread × 2 slice
  - got: masala omelette × 1 piece · bread × 2 piece
  - why: omelette: quantity 1 ≠ 2; omelette: unit piece ≠ egg; bread: unit piece ≠ slice
- `english-022` **a cup of black coffee**
  - expected: black coffee × 1 cup
  - got: black coffee × 1 glass
  - why: black coffee: unit glass ≠ cup
- `english-023` **dal makhani and two butter naan**
  - expected: dal makhani × 1 katori · butter naan × 2 piece
  - got: dal makhani × 1 piece · butter naan × 2 piece
  - why: dal makhani: unit piece ≠ katori
- `english-024` **grilled chicken breast 150 g**
  - expected: grilled chicken × 150 gram
  - got: grilled chicken breast × 1 gram
  - why: grilled chicken: quantity 1 ≠ 150
- `english-025` **a handful of almonds**
  - expected: almonds × 1 handful
  - got: almonds × 1 bowl
  - why: almonds: unit bowl ≠ handful
- `hinglish-002` **ek plate chawal aur rajma**
  - expected: rice × 1 plate · rajma × 1 katori
  - got: chawal × 1 plate · rajma × 1 plate
  - why: rajma: unit plate ≠ katori
- `hindi-012` **teen puri aur halwa**
  - expected: puri × 3 piece · halwa × 1 katori
  - got: puri × 3 piece · halwa × 1 piece
  - why: halwa: unit piece ≠ katori
- `hindi-014` **do samose aur hari chutney**
  - expected: samosa × 2 piece · green chutney × 1 tablespoon
  - got: samose × 2 piece · hari chutney × 1 piece
  - why: green chutney: unit piece ≠ tablespoon
- `fractions-004` **paune do glass doodh**
  - expected: milk × 1.75 glass
  - got: doodh × 0.75 glass
  - why: milk: quantity 0.75 ≠ 1.75
- `fractions-010` **1/2 cup oats**
  - expected: oats × 0.5 cup
  - got: oats × 0.5 bowl
  - why: oats: unit bowl ≠ cup
- `measures-010` **150 g chicken breast**
  - expected: chicken breast × 150 gram
  - got: chicken breast × 1.5 gram
  - why: chicken breast: quantity 1.5 ≠ 150
- `implicit-007` **rajma chawal**
  - expected: rajma × 1 katori · rice × 1 plate
  - got: rajma × 1 katori · chawal × 1 katori
  - why: rice: unit katori ≠ plate
- `multi-007` **2 paratha, achar, dahi, chai**
  - expected: paratha × 2 piece · pickle × 1 teaspoon · curd × 1 katori · chai × 1 cup
  - got: paratha × 2 piece · achar × 1 piece · dahi × 1 katori · chai × 1 glass
  - why: pickle: unit piece ≠ teaspoon; chai: unit glass ≠ cup
- `multi-018` **2 aloo paratha, 1 katori dahi, achar, 1 glass lassi**
  - expected: aloo paratha × 2 piece · curd × 1 katori · pickle × 1 teaspoon · lassi × 1 glass
  - got: aloo paratha × 2 piece · dahi × 1 katori · achar × 1 piece · lassi × 1 glass
  - why: pickle: unit piece ≠ teaspoon
- `combos-008` **sambar rice**
  - expected: sambar rice × 1 plate
  - got: sambar × 1 katori · rice × 1 katori
  - why: rice: unit katori ≠ plate
- `noise-011` **around 4pm ate some bhel puri**
  - expected: bhel puri × ? plate
  - got: bhel puri × 1 piece
  - why: bhel puri: unit piece ≠ plate
- `negation-004` **chai without sugar**
  - expected: chai × 1 cup
  - got: chai × 1 glass
  - why: chai: unit glass ≠ cup
- `staples-007` **ek slice tarbooz**
  - expected: watermelon × 1 slice
  - got: tarbooz × 1 piece
  - why: watermelon: unit piece ≠ slice
- `junk-003` **1 glass water**
  - expected: ∅
  - got: water × 1 glass
  - why: extra water
- `junk-010` **slept at 11**
  - expected: ∅
  - got: roti × 2 piece · dal tadka × 1 katori · curd × 1 katori · poha × 1 plate
  - why: extra roti; extra dal tadka; extra curd; extra poha
