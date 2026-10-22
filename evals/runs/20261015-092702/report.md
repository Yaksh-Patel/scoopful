# Eval run 20261015-092702

prompt `p3-rules` · model `nano-v3` · Pixel 9 · golden `golden.jsonl` (39 rows)

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 100.0% (39/39) |
| **Exact rows** (everything right) | **64.1%** (25/39) |
| Item precision / recall / **F1** | 0.887 / 0.959 / **0.922** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 88.9% (40/45) |
| Unit accuracy (matched items) | 80.4% (37/46) |
| Basis accuracy (stated/assumed/vague) | 97.9% (46/47) |
| Sugar modifier | 100.0% (3/3) |
| False logs (non-food input → items) | 0.0% (0/5) |
| Model errors (bad/empty structured output) | 0 of 39 |
| Latency p50 / p95 / max | 7885 / 10463 / 11613 ms |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 2/2 | 100.0% | 1.00 |
| hinglish | 5/5 | 20.0% | 0.80 |
| hindi | 2/2 | 50.0% | 0.67 |
| fractions | 4/4 | 50.0% | 0.91 |
| measures | 2/2 | 50.0% | 1.00 |
| implicit | 2/2 | 100.0% | 1.00 |
| multi | 2/2 | 0.0% | 1.00 |
| combos | 2/2 | 50.0% | 1.00 |
| noise | 2/2 | 50.0% | 1.00 |
| typos | 2/2 | 100.0% | 1.00 |
| counts | 2/2 | 100.0% | 1.00 |
| negation | 4/4 | 50.0% | 0.75 |
| staples | 2/2 | 100.0% | 1.00 |
| junk | 4/4 | 100.0% | 1.00 |
| packaged | 2/2 | 100.0% | 1.00 |

## Failures (14)

- `hinglish-011` **ek glass doodh haldi wala**
  - expected: haldi doodh × 1 glass
  - got: doodh × 1 glass · haldi × 1 gram
  - why: missing haldi doodh; extra doodh; extra haldi
- `hinglish-029` **ek omelette 2 ande ka**
  - expected: omelette × 2 egg
  - got: omelette × 1 piece · ande × 2 piece
  - why: omelette: quantity 1 ≠ 2; omelette: unit piece ≠ egg; extra ande
- `hinglish-038` **thali: 2 roti, dal, sabzi, chawal, dahi**
  - expected: roti × 2 piece · dal × 1 katori · sabzi × 1 katori · rice × 1 plate · curd × 1 katori
  - got: roti × 2 piece · dal × 1 katori · sabzi × 1 katori · chawal × 1 katori · dahi × 1 katori
  - why: rice: unit katori ≠ plate
- `hinglish-039` **green tea, no sugar**
  - expected: green tea × 1 cup
  - got: green tea × 1 glass
  - why: green tea: unit glass ≠ cup
- `hindi-007` **do kele khaye**
  - expected: banana × 2 piece
  - got: ∅
  - why: missing banana
- `fractions-003` **dhai roti aur sabzi**
  - expected: roti × 2.5 piece · sabzi × 1 katori
  - got: dhai × 1 katori · roti × 1 piece · sabzi × 1 katori
  - why: roti: quantity 1 ≠ 2.5; roti: basis assumed ≠ stated; extra dhai
- `fractions-004` **paune do glass doodh**
  - expected: milk × 1.75 glass
  - got: doodh × 2 glass
  - why: milk: quantity 2 ≠ 1.75
- `measures-013` **1 litre buttermilk**
  - expected: chaas × 1000 millilitre
  - got: buttermilk × 1 millilitre
  - why: chaas: quantity 1 ≠ 1000
- `multi-001` **2 roti, dal, bhindi, salad aur dahi**
  - expected: roti × 2 piece · dal × 1 katori · bhindi sabzi × 1 katori · salad × 1 bowl · curd × 1 katori
  - got: roti × 2 piece · dal × 1 katori · bhindi × 1 katori · salad × 1 katori · dahi × 1 katori
  - why: salad: unit katori ≠ bowl
- `multi-007` **2 paratha, achar, dahi, chai**
  - expected: paratha × 2 piece · pickle × 1 teaspoon · curd × 1 katori · chai × 1 cup
  - got: paratha × 2 piece · achar × 1 piece · dahi × 1 piece · chai × 1 cup
  - why: pickle: unit piece ≠ teaspoon; curd: unit piece ≠ katori
- `combos-003` **chole chawal**
  - expected: chole × 1 katori · rice × 1 plate
  - got: chole × 1 katori · chawal × 1 katori
  - why: rice: unit katori ≠ plate
- `noise-011` **around 4pm ate some bhel puri**
  - expected: bhel puri × ? plate
  - got: bhel puri × 1 gram
  - why: bhel puri: unit gram ≠ plate
- `negation-003` **3 roti, sorry 2 roti**
  - expected: roti × 2 piece
  - got: roti × 3 piece · roti × 2 piece
  - why: roti: quantity 3 ≠ 2; extra roti
- `negation-007` **had paneer, actually it was tofu**
  - expected: tofu × 1 katori
  - got: paneer × 1 piece · tofu × 1 piece
  - why: tofu: unit piece ≠ katori; extra paneer
