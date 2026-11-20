# Eval run cloud-gemini-3.5-flash-lite-c2-supplements

prompt `c2-supplements` · model `gemini-3.5-flash-lite` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

> ⚠️ **Partial run: 63 of 279 rows scored.** Blocked, not scored: 216 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 22.6% (63/279) |
| **Exact rows** (everything right) | **95.2%** (60/63) |
| Item precision / recall / **F1** | 0.989 / 1.000 / **0.994** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 98.8% (83/84) |
| Unit accuracy (matched items) | 100.0% (84/84) |
| Basis accuracy (stated/assumed/vague) | 97.7% (85/87) |
| Sugar modifier | 100.0% (4/4) |
| False logs (non-food input → items) | 0.0% (0/5) |
| Model errors (bad/empty structured output) | 0 of 63 |
| Latency p50 / p95 / max | 7823 / 38149 / 54317 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 23/39 | 100.0% | 1.000 | 100.0% | 100.0% |
| holdout (200) | 0/200 | n/a | 0.000 | - | - |
| **fresh (40)** | 40/40 | 92.5% | 0.990 | 100.0% | 96.0% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 2/25 | 100.0% | 1.00 |
| hinglish | 5/40 | 100.0% | 1.00 |
| hindi | 2/20 | 100.0% | 1.00 |
| fractions | 4/20 | 100.0% | 1.00 |
| measures | 2/15 | 100.0% | 1.00 |
| implicit | 2/15 | 100.0% | 1.00 |
| multi | 2/20 | 100.0% | 1.00 |
| combos | 2/12 | 100.0% | 1.00 |
| noise | 2/14 | 100.0% | 1.00 |
| fresh | 40/40 | 92.5% | 0.99 |
| typos | 0/12 | — | — |
| counts | 0/10 | — | — |
| negation | 0/10 | — | — |
| staples | 0/10 | — | — |
| junk | 0/10 | — | — |
| packaged | 0/6 | — | — |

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
