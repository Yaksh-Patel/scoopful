# Eval run cloud-gemini-3.6-flash-c2-supplements

prompt `c2-supplements` · model `gemini-3.6-flash` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

> ⚠️ **Partial run: 70 of 279 rows scored.** Blocked, not scored: 209 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 25.1% (70/279) |
| **Exact rows** (everything right) | **91.4%** (64/70) |
| Item precision / recall / **F1** | 0.968 / 0.968 / **0.968** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 100.0% (87/87) |
| Unit accuracy (matched items) | 96.6% (85/88) |
| Basis accuracy (stated/assumed/vague) | 98.9% (90/91) |
| Sugar modifier | 100.0% (5/5) |
| False logs (non-food input → items) | 0.0% (0/6) |
| Model errors (bad/empty structured output) | 0 of 70 |
| Latency p50 / p95 / max | 11958.5 / 66681 / 78446 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 30/39 | 96.7% | 1.000 | 97.7% | 100.0% |
| holdout (200) | 0/200 | n/a | 0.000 | - | - |
| **fresh (40)** | 40/40 | 87.5% | 0.940 | 95.5% | 97.9% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 2/25 | 50.0% | 1.00 |
| hinglish | 5/40 | 100.0% | 1.00 |
| hindi | 2/20 | 100.0% | 1.00 |
| fractions | 4/20 | 100.0% | 1.00 |
| measures | 2/15 | 100.0% | 1.00 |
| implicit | 2/15 | 100.0% | 1.00 |
| multi | 2/20 | 100.0% | 1.00 |
| combos | 2/12 | 100.0% | 1.00 |
| noise | 1/14 | 100.0% | 1.00 |
| typos | 1/12 | 100.0% | 1.00 |
| counts | 2/10 | 100.0% | 1.00 |
| negation | 4/10 | 100.0% | 1.00 |
| staples | 1/10 | 100.0% | 1.00 |
| fresh | 40/40 | 87.5% | 0.94 |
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
