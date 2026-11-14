# Eval run cloud-gemini-3.1-flash-lite-c2-supplements

prompt `c2-supplements` · model `gemini-3.1-flash-lite` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

> ⚠️ **Partial run: 27 of 279 rows scored.** Blocked, not scored: 252 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 9.7% (27/279) |
| **Exact rows** (everything right) | **85.2%** (23/27) |
| Item precision / recall / **F1** | 1.000 / 0.967 / **0.983** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 96.3% (26/27) |
| Unit accuracy (matched items) | 96.6% (28/29) |
| Basis accuracy (stated/assumed/vague) | 93.1% (27/29) |
| Sugar modifier | 100.0% (2/2) |
| False logs (non-food input → items) | 0.0% (0/5) |
| Model errors (bad/empty structured output) | 0 of 27 |
| Latency p50 / p95 / max | 2323 / 48559 / 87049 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 0/39 | n/a | 0.000 | - | - |
| holdout (200) | 0/200 | n/a | 0.000 | - | - |
| **fresh (40)** | 27/40 | 85.2% | 0.983 | 96.6% | 93.1% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| fresh | 27/40 | 85.2% | 0.98 |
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
