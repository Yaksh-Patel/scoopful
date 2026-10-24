# Eval run cloud-openai_gpt-oss-120b-c1-conventions

prompt `c1-conventions` · model `openai/gpt-oss-120b` · cloud (JVM on Mac) · golden `golden.jsonl` (277 rows)

> ⚠️ **Partial run: 79 of 277 rows scored.** Blocked, not scored: 198 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 28.5% (79/277) |
| **Exact rows** (everything right) | **91.1%** (72/79) |
| Item precision / recall / **F1** | 0.980 / 0.980 / **0.980** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 97.8% (90/92) |
| Unit accuracy (matched items) | 97.8% (91/93) |
| Basis accuracy (stated/assumed/vague) | 97.9% (95/97) |
| Sugar modifier | 100.0% (5/5) |
| False logs (non-food input → items) | 0.0% (0/10) |
| Model errors (bad/empty structured output) | 0 of 79 |
| Latency p50 / p95 / max | 860 / 1840 / 2112 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 39/39 | 94.9% | 0.980 | 97.9% | 100.0% |
| holdout (198) | 0/198 | n/a | 0.000 | - | - |
| **fresh (40)** | 40/40 | 87.5% | 0.980 | 97.8% | 95.9% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 2/25 | 100.0% | 1.00 |
| hinglish | 5/40 | 80.0% | 0.89 |
| hindi | 2/20 | 100.0% | 1.00 |
| fractions | 4/20 | 100.0% | 1.00 |
| measures | 2/15 | 50.0% | 1.00 |
| implicit | 2/15 | 100.0% | 1.00 |
| multi | 2/20 | 100.0% | 1.00 |
| combos | 2/12 | 100.0% | 1.00 |
| noise | 2/12 | 100.0% | 1.00 |
| typos | 2/12 | 100.0% | 1.00 |
| counts | 2/10 | 100.0% | 1.00 |
| negation | 4/10 | 100.0% | 1.00 |
| staples | 2/10 | 100.0% | 1.00 |
| junk | 4/10 | 100.0% | 1.00 |
| packaged | 2/6 | 100.0% | 1.00 |
| fresh | 40/40 | 87.5% | 0.98 |

## Failures (7)

- `hinglish-011` **ek glass doodh haldi wala**
  - expected: haldi doodh × 1 glass
  - got: doodh × 1 glass
  - why: missing haldi doodh; extra doodh
- `measures-013` **1 litre buttermilk**
  - expected: chaas × 1000 millilitre
  - got: buttermilk × 1 glass
  - why: chaas: quantity 1 ≠ 1000; chaas: unit glass ≠ millilitre
- `fresh-001` **2 thepla aur chunda**
  - expected: thepla × 2 piece · chunda × 1 teaspoon
  - got: thepla × 2 piece · chunda × 1 katori
  - why: chunda: unit katori ≠ teaspoon
- `fresh-009` **litti chokha**
  - expected: litti × ? piece · chokha × 1 katori
  - got: litti × 1 piece · chokha × 1 katori
  - why: litti: basis assumed ≠ vague
- `fresh-016` **kam cheeni wali chai**
  - expected: chai × 1 cup
  - got: chai × 1 cup · sugar × 1 teaspoon
  - why: extra sugar
- `fresh-017` **dal baati 2**
  - expected: dal × 1 katori · baati × 2 piece
  - got: dal × 2 katori · baati × 2 piece
  - why: dal: quantity 2 ≠ 1; baati: basis assumed ≠ stated
- `fresh-018` **skipped dinner, just had green tea**
  - expected: green tea × 1 cup
  - got: ∅
  - why: missing green tea
