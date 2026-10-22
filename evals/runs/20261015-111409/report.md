# Eval run 20261015-111409

prompt `p6-final` · model `nano-v3` · Pixel 9 · golden `golden.jsonl` (277 rows)

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 100.0% (277/277) |
| **Exact rows** (everything right) | **90.6%** (251/277) |
| Item precision / recall / **F1** | 0.978 / 0.954 / **0.966** |
| Names matched only as spelling variants | 4 |
| Quantity accuracy (matched items) | 98.9% (374/378) |
| Unit accuracy (matched items) | 97.9% (372/380) |
| Basis accuracy (stated/assumed/vague) | 98.5% (388/394) |
| Sugar modifier | 100.0% (5/5) |
| False logs (non-food input → items) | 5.9% (1/17) |
| Model errors (bad/empty structured output) | 0 of 277 |
| Latency p50 / p95 / max | 7350 / 9707 / 12778 ms |
| Thermal drift: median first 50 → last 50 | 6915.5 → 7454.5 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 39/39 | 97.4% | 0.980 | 100.0% | 100.0% |
| holdout (198) | 198/198 | 90.9% | 0.971 | 98.3% | 98.3% |
| **fresh (40)** | 40/40 | 82.5% | 0.918 | 92.9% | 97.8% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 25/25 | 96.0% | 1.00 |
| hinglish | 40/40 | 95.0% | 0.99 |
| hindi | 20/20 | 85.0% | 0.95 |
| fractions | 20/20 | 100.0% | 1.00 |
| measures | 15/15 | 73.3% | 1.00 |
| implicit | 15/15 | 100.0% | 1.00 |
| multi | 20/20 | 90.0% | 0.98 |
| combos | 12/12 | 91.7% | 0.92 |
| noise | 12/12 | 91.7% | 0.92 |
| typos | 12/12 | 100.0% | 1.00 |
| counts | 10/10 | 90.0% | 0.95 |
| negation | 10/10 | 80.0% | 0.74 |
| staples | 10/10 | 80.0% | 0.95 |
| junk | 10/10 | 100.0% | 1.00 |
| packaged | 6/6 | 100.0% | 1.00 |
| fresh | 40/40 | 82.5% | 0.92 |

## Failures (26)

- `english-019` **one masala omelette and two slices of bread**
  - expected: omelette × 2 egg · bread × 2 slice
  - got: masala omelette × 2 egg · bread × 2 slice
  - why: omelette: basis stated ≠ assumed
- `hinglish-033` **ek kulhad chai**
  - expected: chai × 1 cup
  - got: kulhad chai × 1 piece
  - why: chai: unit piece ≠ cup
- `hinglish-035` **pani puri 6 piece**
  - expected: pani puri × 6 piece
  - got: ∅
  - why: missing pani puri
- `hindi-013` **ek gilas lassi**
  - expected: lassi × 1 glass
  - got: gilas lassi × 1 glass
  - why: missing lassi; extra gilas lassi
- `hindi-014` **do samose aur hari chutney**
  - expected: samosa × 2 piece · green chutney × 1 tablespoon
  - got: samose × 2 piece · hari chutney × 1 katori
  - why: green chutney: unit katori ≠ tablespoon
- `hindi-020` **ek nariyal pani**
  - expected: coconut water × 1 piece
  - got: ∅
  - why: missing coconut water
- `measures-002` **300 ml milk**
  - expected: milk × 300 millilitre
  - got: milk × 0.3 millilitre
  - why: milk: quantity 0.3 ≠ 300
- `measures-008` **2 chammach ghee**
  - expected: ghee × 2 tablespoon
  - got: ghee × 2 gram
  - why: ghee: unit gram ≠ tablespoon
- `measures-011` **500ml coconut water**
  - expected: coconut water × 500 millilitre
  - got: coconut water × 0.5 millilitre
  - why: coconut water: quantity 0.5 ≠ 500
- `measures-012` **half kg watermelon**
  - expected: watermelon × 500 gram
  - got: watermelon × 0.5 katori
  - why: watermelon: quantity 0.5 ≠ 500; watermelon: unit katori ≠ gram
- `multi-013` **ek plate rajma chawal, raita aur salad**
  - expected: rajma × 1 katori · rice × 1 plate · raita × 1 katori · salad × 1 bowl
  - got: rajma chawal × 1 plate · raita × 1 katori · salad × 1 bowl
  - why: missing rajma; missing rice; extra rajma chawal
- `multi-017` **fruit bowl: apple, banana, papaya, grapes**
  - expected: apple × ? ? · banana × ? ? · papaya × ? ? · grapes × ? ?
  - got: apple × 1 piece · banana × 1 piece · papaya × 1 piece · grapes × 1 piece
  - why: apple: basis assumed ≠ vague; banana: basis assumed ≠ vague; papaya: basis assumed ≠ vague; grapes: basis assumed ≠ vague
- `combos-002` **rajma chawal ek plate**
  - expected: rajma × 1 katori · rice × 1 plate
  - got: rajma chawal × 1 plate
  - why: missing rajma; missing rice; extra rajma chawal
- `noise-012` **Breakfast - poha. Lunch - dal chawal. Dinner - 2 roti sabzi**
  - expected: poha × 1 plate · dal × 1 katori · rice × 1 plate · roti × 2 piece · sabzi × 1 katori
  - got: poha × 1 plate · dal chawal × 1 plate · roti × 2 piece · sabzi × 1 katori
  - why: missing dal; missing rice; extra dal chawal
- `counts-010` **six pani puris**
  - expected: pani puri × 6 piece
  - got: ∅
  - why: missing pani puri
- `negation-006` **dal chawal, but skipped the papad**
  - expected: dal × 1 katori · rice × 1 plate
  - got: dal chawal × 1 plate
  - why: missing dal; missing rice; extra dal chawal
- `negation-007` **had paneer, actually it was tofu**
  - expected: tofu × 1 katori
  - got: paneer × 1 katori
  - why: missing tofu; extra paneer
- `staples-008` **1 chamach shahad**
  - expected: honey × 1 tablespoon
  - got: shahad × 1 teaspoon
  - why: honey: unit teaspoon ≠ tablespoon
- `staples-010` **nariyal pani**
  - expected: coconut water × 1 piece
  - got: ∅
  - why: missing coconut water
- `fresh-001` **2 thepla aur chunda**
  - expected: thepla × 2 piece · chunda × 1 teaspoon
  - got: thepla × 2 piece · chunda × 1 piece
  - why: chunda: unit piece ≠ teaspoon
- `fresh-009` **litti chokha**
  - expected: litti × ? piece · chokha × 1 katori
  - got: litti × 1 piece · chokha × 1 piece
  - why: litti: basis assumed ≠ vague; chokha: unit piece ≠ katori
- `fresh-014` **nimbu pani ek glass**
  - expected: nimbu pani × 1 glass
  - got: ∅
  - why: missing nimbu pani
- `fresh-017` **dal baati 2**
  - expected: dal × 1 katori · baati × 2 piece
  - got: dal baati × 2 katori
  - why: missing dal; missing baati; extra dal baati
- `fresh-019` **aaj kuch nahi khaya**
  - expected: ∅
  - got: nothing × 1 piece
  - why: extra nothing
- `fresh-025` **half kg grapes**
  - expected: grapes × 500 gram
  - got: grapes × 0.5 katori
  - why: grapes: quantity 0.5 ≠ 500; grapes: unit katori ≠ gram
- `fresh-032` **rajma chawal, no raita**
  - expected: rajma × 1 katori · rice × 1 plate
  - got: rajma chawal × 1 plate
  - why: missing rajma; missing rice; extra rajma chawal
