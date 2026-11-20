# Eval run cloud-openai_gpt-oss-120b-c2-supplements

prompt `c2-supplements` · model `openai/gpt-oss-120b` · cloud (JVM on Mac) · golden `golden.jsonl` (279 rows)

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 100.0% (279/279) |
| **Exact rows** (everything right) | **95.7%** (267/279) |
| Item precision / recall / **F1** | 0.995 / 0.998 / **0.996** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 100.0% (400/400) |
| Unit accuracy (matched items) | 98.0% (394/402) |
| Basis accuracy (stated/assumed/vague) | 98.1% (408/416) |
| Sugar modifier | 100.0% (5/5) |
| False logs (non-food input → items) | 0.0% (0/17) |
| Model errors (bad/empty structured output) | 0 of 279 |
| Latency p50 / p95 / max | 1029 / 3633 / 11366 ms |
| Thermal drift: median first 50 → last 50 | 977.5 → 1159.0 ms |


## Dev vs holdout vs fresh

- **dev**: what prompts were tuned on. Deliberately the hardest rows.
- **holdout**: never tuned on by prompt changes — but the code rules (basis, default units) were developed against all golden rows, so not fully unseen by them.
- **fresh**: written before any variant ran on them, never tuned on. **The honest estimate of how the parser does on what real users type.**

| Rows | Scored | Exact | Item F1 | Unit | Basis |
|---|---|---|---|---|---|
| dev (39) | 39/39 | 100.0% | 1.000 | 100.0% | 100.0% |
| holdout (200) | 200/200 | 95.5% | 0.995 | 97.7% | 98.1% |
| **fresh (40)** | 40/40 | 92.5% | 1.000 | 97.9% | 96.0% |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 25/25 | 92.0% | 1.00 |
| hinglish | 40/40 | 95.0% | 0.98 |
| hindi | 20/20 | 90.0% | 1.00 |
| fractions | 20/20 | 100.0% | 1.00 |
| measures | 15/15 | 100.0% | 1.00 |
| implicit | 15/15 | 100.0% | 1.00 |
| multi | 20/20 | 90.0% | 1.00 |
| combos | 12/12 | 100.0% | 1.00 |
| noise | 14/14 | 100.0% | 1.00 |
| typos | 12/12 | 100.0% | 1.00 |
| counts | 10/10 | 100.0% | 1.00 |
| negation | 10/10 | 100.0% | 1.00 |
| staples | 10/10 | 90.0% | 1.00 |
| junk | 10/10 | 100.0% | 1.00 |
| packaged | 6/6 | 100.0% | 1.00 |
| fresh | 40/40 | 92.5% | 1.00 |

## Failures (12)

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
- `hindi-014` **do samose aur hari chutney**
  - expected: samosa × 2 piece · green chutney × 1 tablespoon
  - got: samosa × 2 piece · chutney × 1 katori
  - why: green chutney: unit katori ≠ tablespoon
- `hindi-020` **ek nariyal pani**
  - expected: coconut water × 1 piece
  - got: nariyal pani × 1 glass
  - why: coconut water: unit glass ≠ piece
- `multi-013` **ek plate rajma chawal, raita aur salad**
  - expected: rajma × 1 katori · rice × 1 plate · raita × 1 katori · salad × 1 bowl
  - got: rajma × 1 plate · rice × 1 plate · raita × 1 katori · salad × 1 bowl
  - why: rajma: unit plate ≠ katori; rajma: basis stated ≠ assumed
- `multi-017` **fruit bowl: apple, banana, papaya, grapes**
  - expected: apple × ? ? · banana × ? ? · papaya × ? ? · grapes × ? ?
  - got: apple × 1 piece · banana × 1 piece · papaya × 1 piece · grapes × 1 piece
  - why: apple: basis assumed ≠ vague; banana: basis assumed ≠ vague; papaya: basis assumed ≠ vague; grapes: basis assumed ≠ vague
- `staples-010` **nariyal pani**
  - expected: coconut water × 1 piece
  - got: nariyal pani × 1 cup
  - why: coconut water: unit cup ≠ piece; coconut water: basis assumed ≠ vague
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
