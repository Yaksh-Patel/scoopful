# Eval run cloud-gemini-3.6-flash-c2-supplements

prompt `c2-supplements` · model `gemini-3.6-flash` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

> ⚠️ **Partial run: 32 of 279 rows scored.** Blocked, not scored: 247 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 11.5% (32/279) |
| **Exact rows** (everything right) | **87.5%** (28/32) |
| Item precision / recall / **F1** | 0.972 / 0.946 / **0.959** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 100.0% (33/33) |
| Unit accuracy (matched items) | 93.9% (31/33) |
| Basis accuracy (stated/assumed/vague) | 97.1% (34/35) |
| Sugar modifier | 100.0% (2/2) |
| False logs (non-food input → items) | 0.0% (0/5) |
| Model errors (bad/empty structured output) | 0 of 32 |
| Latency p50 / p95 / max | 11429.0 / 31325 / 35020 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 0/39 | n/a | 0.000 | - | - |
| holdout (200) | 0/200 | n/a | 0.000 | - | - |
| **fresh (40)** | 32/40 | 87.5% | 0.959 | 93.9% | 97.1% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| fresh | 32/40 | 87.5% | 0.96 |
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

## Failures (4)

- `fresh-001` **2 thepla aur chunda**
  - expected: thepla × 2 piece · chunda × 1 teaspoon
  - got: thepla × 2 piece · chunda × 1 tablespoon
  - why: chunda: unit tablespoon ≠ teaspoon
- `fresh-009` **litti chokha**
  - expected: litti × ? piece · chokha × 1 katori
  - got: litti × 1 piece · chokha × 1 katori
  - why: litti: basis assumed ≠ vague
- `fresh-017` **dal baati 2**
  - expected: dal × 1 katori · baati × 2 piece
  - got: dal baati × 2 katori
  - why: missing dal; missing baati; extra dal baati
- `fresh-026` **1.5 cup rice**
  - expected: rice × 1.5 cup
  - got: rice × 1.5 plate
  - why: rice: unit plate ≠ cup
