# Eval run cloud-gemini-3.5-flash-lite-c2-supplements

prompt `c2-supplements` · model `gemini-3.5-flash-lite` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

> ⚠️ **Partial run: 20 of 279 rows scored.** Blocked, not scored: 259 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 7.2% (20/279) |
| **Exact rows** (everything right) | **85.0%** (17/20) |
| Item precision / recall / **F1** | 0.962 / 1.000 / **0.980** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 95.7% (22/23) |
| Unit accuracy (matched items) | 100.0% (25/25) |
| Basis accuracy (stated/assumed/vague) | 92.0% (23/25) |
| Sugar modifier | 100.0% (2/2) |
| False logs (non-food input → items) | 0.0% (0/2) |
| Model errors (bad/empty structured output) | 0 of 20 |
| Latency p50 / p95 / max | 19706.0 / 54317 / 54317 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 0/39 | n/a | 0.000 | - | - |
| holdout (200) | 0/200 | n/a | 0.000 | - | - |
| **fresh (40)** | 20/40 | 85.0% | 0.980 | 100.0% | 92.0% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| fresh | 20/40 | 85.0% | 0.98 |
| english | 0/25 | — | — |
| hinglish | 0/40 | — | — |
| hindi | 0/20 | — | — |
| fractions | 0/20 | — | — |
| measures | 0/15 | — | — |
| implicit | 0/15 | — | — |
| multi | 0/20 | — | — |
| combos | 0/12 | — | — |
| noise | 0/14 | — | — |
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
