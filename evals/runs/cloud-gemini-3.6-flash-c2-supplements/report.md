# Eval run cloud-gemini-3.6-flash-c2-supplements

prompt `c2-supplements` · model `gemini-3.6-flash` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

> ⚠️ **Partial run: 52 of 279 rows scored.** Blocked, not scored: 227 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 18.6% (52/279) |
| **Exact rows** (everything right) | **88.5%** (46/52) |
| Item precision / recall / **F1** | 0.955 / 0.955 / **0.955** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 100.0% (61/61) |
| Unit accuracy (matched items) | 95.1% (58/61) |
| Basis accuracy (stated/assumed/vague) | 98.4% (63/64) |
| Sugar modifier | 100.0% (3/3) |
| False logs (non-food input → items) | 0.0% (0/5) |
| Model errors (bad/empty structured output) | 0 of 52 |
| Latency p50 / p95 / max | 10234.0 / 29745 / 35020 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 12/39 | 91.7% | 1.000 | 94.1% | 100.0% |
| holdout (200) | 0/200 | n/a | 0.000 | - | - |
| **fresh (40)** | 40/40 | 87.5% | 0.940 | 95.5% | 97.9% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 2/25 | 50.0% | 1.00 |
| hinglish | 5/40 | 100.0% | 1.00 |
| hindi | 2/20 | 100.0% | 1.00 |
| fractions | 3/20 | 100.0% | 1.00 |
| fresh | 40/40 | 87.5% | 0.94 |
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

## Failures (6)

- `english-007` **a bowl of poha**
  - expected: poha × 1 bowl
  - got: poha × 1 plate
  - why: poha: unit plate ≠ bowl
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
- `fresh-040` **dahi chawal ek plate**
  - expected: curd rice × 1 plate
  - got: dahi × 1 plate · rice × 1 plate
  - why: missing curd rice; extra dahi; extra rice
