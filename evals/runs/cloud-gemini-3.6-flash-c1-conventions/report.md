# Eval run cloud-gemini-3.6-flash-c1-conventions

prompt `c1-conventions` · model `gemini-3.6-flash` · cloud (JVM on Mac) · golden `golden.jsonl` (277 rows)

> ⚠️ **Partial run: 18 of 277 rows scored.** Blocked, not scored: 259 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 6.5% (18/277) |
| **Exact rows** (everything right) | **94.4%** (17/18) |
| Item precision / recall / **F1** | 1.000 / 1.000 / **1.000** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 100.0% (28/28) |
| Unit accuracy (matched items) | 96.4% (27/28) |
| Basis accuracy (stated/assumed/vague) | 100.0% (28/28) |
| Sugar modifier | 100.0% (2/2) |
| False logs (non-food input → items) | n/a (0/0) |
| Model errors (bad/empty structured output) | 0 of 18 |
| Latency p50 / p95 / max | 1804.5 / 74256 / 74256 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 18/39 | 94.4% | 1.000 | 96.4% | 100.0% |
| holdout (198) | 0/198 | n/a | 0.000 | - | - |
| **fresh (40)** | 0/40 | n/a | 0.000 | - | - |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 2/25 | 50.0% | 1.00 |
| hinglish | 5/40 | 100.0% | 1.00 |
| hindi | 2/20 | 100.0% | 1.00 |
| fractions | 4/20 | 100.0% | 1.00 |
| measures | 2/15 | 100.0% | 1.00 |
| implicit | 2/15 | 100.0% | 1.00 |
| multi | 1/20 | 100.0% | 1.00 |
| combos | 0/12 | — | — |
| noise | 0/12 | — | — |
| typos | 0/12 | — | — |
| counts | 0/10 | — | — |
| negation | 0/10 | — | — |
| staples | 0/10 | — | — |
| junk | 0/10 | — | — |
| packaged | 0/6 | — | — |
| fresh | 0/40 | — | — |

## Failures (1)

- `english-007` **a bowl of poha**
  - expected: poha × 1 bowl
  - got: poha × 1 plate
  - why: poha: unit plate ≠ bowl
