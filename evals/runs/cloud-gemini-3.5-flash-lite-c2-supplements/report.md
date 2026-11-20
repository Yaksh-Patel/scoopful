# Eval run cloud-gemini-3.5-flash-lite-c2-supplements

prompt `c2-supplements` · model `gemini-3.5-flash-lite` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

> ⚠️ **Partial run: 83 of 279 rows scored.** Blocked, not scored: 196 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 29.7% (83/279) |
| **Exact rows** (everything right) | **96.4%** (80/83) |
| Item precision / recall / **F1** | 0.991 / 1.000 / **0.995** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 99.0% (101/102) |
| Unit accuracy (matched items) | 100.0% (102/102) |
| Basis accuracy (stated/assumed/vague) | 98.1% (104/106) |
| Sugar modifier | 100.0% (5/5) |
| False logs (non-food input → items) | 0.0% (0/10) |
| Model errors (bad/empty structured output) | 0 of 83 |
| Latency p50 / p95 / max | 7074 / 33738 / 54317 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 39/39 | 100.0% | 1.000 | 100.0% | 100.0% |
| holdout (200) | 4/200 | 100.0% | 1.000 | 100.0% | 100.0% |
| **fresh (40)** | 40/40 | 92.5% | 0.990 | 100.0% | 96.0% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 6/25 | 100.0% | 1.00 |
| hinglish | 5/40 | 100.0% | 1.00 |
| hindi | 2/20 | 100.0% | 1.00 |
| fractions | 4/20 | 100.0% | 1.00 |
| measures | 2/15 | 100.0% | 1.00 |
| implicit | 2/15 | 100.0% | 1.00 |
| multi | 2/20 | 100.0% | 1.00 |
| combos | 2/12 | 100.0% | 1.00 |
| noise | 2/14 | 100.0% | 1.00 |
| typos | 2/12 | 100.0% | 1.00 |
| counts | 2/10 | 100.0% | 1.00 |
| negation | 4/10 | 100.0% | 1.00 |
| staples | 2/10 | 100.0% | 1.00 |
| junk | 4/10 | 100.0% | 1.00 |
| packaged | 2/6 | 100.0% | 1.00 |
| fresh | 40/40 | 92.5% | 0.99 |

## Failures (3)

- `fresh-009` **litti chokha**
  - expected: litti × ? piece · chokha × 1 katori
  - got: litti × 1 piece · chokha × 1 katori
  - why: litti: basis assumed ≠ vague
- `fresh-016` **kam cheeni wali chai**
  - expected: chai × 1 cup
  - got: chai × 1 cup · sugar × 0.5 teaspoon
  - why: extra sugar
- `fresh-017` **dal baati 2**
  - expected: dal × 1 katori · baati × 2 piece
  - got: dal × 2 katori · baati × 2 piece
  - why: dal: quantity 2 ≠ 1; baati: basis assumed ≠ stated
