# Eval run cloud-gemini-3.6-flash-c2-supplements

prompt `c2-supplements` · model `gemini-3.6-flash` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

> ⚠️ **Partial run: 12 of 279 rows scored.** Blocked, not scored: 267 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 4.3% (12/279) |
| **Exact rows** (everything right) | **83.3%** (10/12) |
| Item precision / recall / **F1** | 1.000 / 1.000 / **1.000** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 100.0% (15/15) |
| Unit accuracy (matched items) | 94.1% (16/17) |
| Basis accuracy (stated/assumed/vague) | 94.1% (16/17) |
| Sugar modifier | n/a (0/0) |
| False logs (non-food input → items) | n/a (0/0) |
| Model errors (bad/empty structured output) | 0 of 12 |
| Latency p50 / p95 / max | 14821.0 / 35020 / 35020 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 0/39 | n/a | 0.000 | - | - |
| holdout (200) | 0/200 | n/a | 0.000 | - | - |
| **fresh (40)** | 12/40 | 83.3% | 1.000 | 94.1% | 94.1% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| fresh | 12/40 | 83.3% | 1.00 |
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

## Failures (2)

- `fresh-001` **2 thepla aur chunda**
  - expected: thepla × 2 piece · chunda × 1 teaspoon
  - got: thepla × 2 piece · chunda × 1 tablespoon
  - why: chunda: unit tablespoon ≠ teaspoon
- `fresh-009` **litti chokha**
  - expected: litti × ? piece · chokha × 1 katori
  - got: litti × 1 piece · chokha × 1 katori
  - why: litti: basis assumed ≠ vague
