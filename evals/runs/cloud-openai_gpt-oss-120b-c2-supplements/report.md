# Eval run cloud-openai_gpt-oss-120b-c2-supplements

prompt `c2-supplements` · model `openai/gpt-oss-120b` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

> ⚠️ **Partial run: 139 of 279 rows scored.** Blocked, not scored: 140 not run.
> Accuracy below is over the scored rows only, so treat it as indicative.

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 49.8% (139/279) |
| **Exact rows** (everything right) | **95.0%** (132/139) |
| Item precision / recall / **F1** | 0.990 / 0.995 / **0.993** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 100.0% (194/194) |
| Unit accuracy (matched items) | 97.9% (190/194) |
| Basis accuracy (stated/assumed/vague) | 99.0% (199/201) |
| Sugar modifier | 100.0% (4/4) |
| False logs (non-food input → items) | 0.0% (0/10) |
| Model errors (bad/empty structured output) | 0 of 139 |
| Latency p50 / p95 / max | 983 / 2390 / 11366 ms |
| Thermal drift: median first 50 → last 50 | 843.5 → 1159.0 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 38/39 | 100.0% | 1.000 | 100.0% | 100.0% |
| holdout (200) | 61/200 | 93.4% | 0.986 | 97.0% | 100.0% |
| **fresh (40)** | 40/40 | 92.5% | 1.000 | 97.9% | 96.0% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 25/25 | 92.0% | 1.00 |
| hinglish | 39/40 | 94.9% | 0.98 |
| hindi | 5/20 | 100.0% | 1.00 |
| fractions | 4/20 | 100.0% | 1.00 |
| measures | 2/15 | 100.0% | 1.00 |
| implicit | 2/15 | 100.0% | 1.00 |
| multi | 2/20 | 100.0% | 1.00 |
| combos | 2/12 | 100.0% | 1.00 |
| noise | 2/14 | 100.0% | 1.00 |
| typos | 2/12 | 100.0% | 1.00 |
| counts | 2/10 | 100.0% | 1.00 |
| negation | 4/10 | 100.0% | 1.00 |
| staples | 2/10 | 100.0% | 1.00 |
| junk | 4/10 | 100.0% | 1.00 |
| packaged | 2/6 | 100.0% | 1.00 |
| fresh | 40/40 | 92.5% | 1.00 |

## Failures (7)

- `english-001` **I had 2 rotis and a bowl of dal**
  - expected: roti × 2 piece · dal × 1 bowl
  - got: roti × 2 piece · dal × 1 katori
  - why: dal: unit katori ≠ bowl
- `english-013` **a small bowl of curd rice**
  - expected: curd rice × 1 katori
  - got: curd rice × 1 bowl
  - why: curd rice: unit bowl ≠ katori
- `hinglish-028` **fish curry rice**
  - expected: fish curry × 1 katori · rice × 1 plate
  - got: fish × 1 piece · curry × 1 katori · rice × 1 plate
  - why: missing fish curry; extra fish; extra curry
- `hinglish-037` **sambar rice ek plate**
  - expected: sambar rice × 1 plate
  - got: sambar × 1 plate · rice × 1 plate
  - why: sambar: unit plate ≠ katori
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
  - got: dal × 1 katori · baati × 2 piece
  - why: baati: basis assumed ≠ stated
