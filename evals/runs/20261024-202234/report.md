# Eval run 20261024-202234

prompt `c1-conventions` · model `openai/gpt-oss-120b` · cloud (JVM on Mac) · golden `golden.jsonl` (277 rows)

> ⚠️ **Partial run: 56 of 277 rows scored.** Blocked, not scored: 221 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 20.2% (56/277) |
| **Exact rows** (everything right) | **94.6%** (53/56) |
| Item precision / recall / **F1** | 0.989 / 0.989 / **0.989** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 100.0% (90/90) |
| Unit accuracy (matched items) | 97.8% (88/90) |
| Basis accuracy (stated/assumed/vague) | 100.0% (93/93) |
| Sugar modifier | n/a (0/0) |
| False logs (non-food input → items) | n/a (0/0) |
| Model errors (bad/empty structured output) | 0 of 56 |
| Latency p50 / p95 / max | 927.5 / 1450 / 2455 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 5/39 | 80.0% | 0.800 | 100.0% | 100.0% |
| holdout (198) | 51/198 | 96.1% | 1.000 | 97.7% | 100.0% |
| **fresh (40)** | 0/40 | n/a | 0.000 | - | - |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 25/25 | 92.0% | 1.00 |
| hinglish | 31/40 | 96.8% | 0.98 |
| hindi | 0/20 | — | — |
| fractions | 0/20 | — | — |
| measures | 0/15 | — | — |
| implicit | 0/15 | — | — |
| multi | 0/20 | — | — |
| combos | 0/12 | — | — |
| noise | 0/12 | — | — |
| typos | 0/12 | — | — |
| counts | 0/10 | — | — |
| negation | 0/10 | — | — |
| staples | 0/10 | — | — |
| junk | 0/10 | — | — |
| packaged | 0/6 | — | — |
| fresh | 0/40 | — | — |

## Failures (3)

- `english-001` **I had 2 rotis and a bowl of dal**
  - expected: roti × 2 piece · dal × 1 bowl
  - got: roti × 2 piece · dal × 1 katori
  - why: dal: unit katori ≠ bowl
- `english-013` **a small bowl of curd rice**
  - expected: curd rice × 1 katori
  - got: curd rice × 1 bowl
  - why: curd rice: unit bowl ≠ katori
- `hinglish-011` **ek glass doodh haldi wala**
  - expected: haldi doodh × 1 glass
  - got: doodh × 1 glass
  - why: missing haldi doodh; extra doodh
