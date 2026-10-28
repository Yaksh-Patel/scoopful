# Eval run cloud-gemini-3.1-flash-lite-c2-supplements

prompt `c2-supplements` · model `gemini-3.1-flash-lite` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

> ⚠️ **Partial run: 6 of 279 rows scored.** Blocked, not scored: 273 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 2.2% (6/279) |
| **Exact rows** (everything right) | **83.3%** (5/6) |
| Item precision / recall / **F1** | 1.000 / 1.000 / **1.000** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 100.0% (8/8) |
| Unit accuracy (matched items) | 87.5% (7/8) |
| Basis accuracy (stated/assumed/vague) | 100.0% (8/8) |
| Sugar modifier | 100.0% (1/1) |
| False logs (non-food input → items) | n/a (0/0) |
| Model errors (bad/empty structured output) | 0 of 6 |
| Latency p50 / p95 / max | 34898.0 / 87049 / 87049 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 0/39 | n/a | 0.000 | - | - |
| holdout (200) | 0/200 | n/a | 0.000 | - | - |
| **fresh (40)** | 6/40 | 83.3% | 1.000 | 87.5% | 100.0% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| fresh | 6/40 | 83.3% | 1.00 |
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

## Failures (1)

- `fresh-001` **2 thepla aur chunda**
  - expected: thepla × 2 piece · chunda × 1 teaspoon
  - got: thepla × 2 piece · chunda × 1 katori
  - why: chunda: unit katori ≠ teaspoon
