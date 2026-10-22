# Eval run 20261015-103618

prompt `p5-short` · model `nano-v3` · Pixel 9 · golden `golden.jsonl` (39 rows)

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 100.0% (39/39) |
| **Exact rows** (everything right) | **92.3%** (36/39) |
| Item precision / recall / **F1** | 0.940 / 0.959 / **0.949** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 100.0% (45/45) |
| Unit accuracy (matched items) | 100.0% (46/46) |
| Basis accuracy (stated/assumed/vague) | 100.0% (47/47) |
| Sugar modifier | 100.0% (3/3) |
| False logs (non-food input → items) | 0.0% (0/5) |
| Model errors (bad/empty structured output) | 0 of 39 |
| Latency p50 / p95 / max | 5347 / 8672 / 9877 ms |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 2/2 | 100.0% | 1.00 |
| hinglish | 5/5 | 60.0% | 0.84 |
| hindi | 2/2 | 100.0% | 1.00 |
| fractions | 4/4 | 100.0% | 1.00 |
| measures | 2/2 | 100.0% | 1.00 |
| implicit | 2/2 | 100.0% | 1.00 |
| multi | 2/2 | 100.0% | 1.00 |
| combos | 2/2 | 100.0% | 1.00 |
| noise | 2/2 | 100.0% | 1.00 |
| typos | 2/2 | 100.0% | 1.00 |
| counts | 2/2 | 100.0% | 1.00 |
| negation | 4/4 | 75.0% | 0.67 |
| staples | 2/2 | 100.0% | 1.00 |
| junk | 4/4 | 100.0% | 1.00 |
| packaged | 2/2 | 100.0% | 1.00 |

## Failures (3)

- `hinglish-011` **ek glass doodh haldi wala**
  - expected: haldi doodh × 1 glass
  - got: doodh haldi wala × 1 glass
  - why: missing haldi doodh; extra doodh haldi wala
- `hinglish-029` **ek omelette 2 ande ka**
  - expected: omelette × 2 egg
  - got: omelette × 2 egg · ande ka × 2 piece
  - why: extra ande ka
- `negation-007` **had paneer, actually it was tofu**
  - expected: tofu × 1 katori
  - got: paneer × 1 katori
  - why: missing tofu; extra paneer
