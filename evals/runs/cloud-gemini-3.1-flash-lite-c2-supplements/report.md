# Eval run cloud-gemini-3.1-flash-lite-c2-supplements

prompt `c2-supplements` · model `gemini-3.1-flash-lite` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

> ⚠️ **Partial run: 47 of 279 rows scored.** Blocked, not scored: 232 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 16.8% (47/279) |
| **Exact rows** (everything right) | **89.4%** (42/47) |
| Item precision / recall / **F1** | 1.000 / 0.984 / **0.992** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 98.2% (56/57) |
| Unit accuracy (matched items) | 96.5% (55/57) |
| Basis accuracy (stated/assumed/vague) | 96.7% (58/60) |
| Sugar modifier | 100.0% (3/3) |
| False logs (non-food input → items) | 0.0% (0/5) |
| Model errors (bad/empty structured output) | 0 of 47 |
| Latency p50 / p95 / max | 2879 / 36635 / 87049 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 7/39 | 85.7% | 1.000 | 90.9% | 100.0% |
| holdout (200) | 0/200 | n/a | 0.000 | - | - |
| **fresh (40)** | 40/40 | 90.0% | 0.990 | 97.8% | 95.9% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 2/25 | 50.0% | 1.00 |
| hinglish | 5/40 | 100.0% | 1.00 |
| fresh | 40/40 | 90.0% | 0.99 |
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

## Failures (5)

- `english-007` **a bowl of poha**
  - expected: poha × 1 bowl
  - got: poha × 1 plate
  - why: poha: unit plate ≠ bowl
- `fresh-001` **2 thepla aur chunda**
  - expected: thepla × 2 piece · chunda × 1 teaspoon
  - got: thepla × 2 piece · chunda × 1 katori
  - why: chunda: unit katori ≠ teaspoon
- `fresh-009` **litti chokha**
  - expected: litti × ? piece · chokha × 1 katori
  - got: litti × 1 piece · chokha × 1 katori
  - why: litti: basis assumed ≠ vague
- `fresh-017` **dal baati 2**
  - expected: dal × 1 katori · baati × 2 piece
  - got: dal × 2 katori · baati × 2 piece
  - why: dal: quantity 2 ≠ 1; baati: basis assumed ≠ stated
- `fresh-018` **skipped dinner, just had green tea**
  - expected: green tea × 1 cup
  - got: ∅
  - why: missing green tea
