# Eval run 20261015-095653

prompt `p4-rules` · model `nano-v3` · Pixel 9 · golden `golden.jsonl` (39 rows)

| Metric | Value |
|---|---|
| Coverage (rows that actually ran) | 100.0% (39/39) |
| **Exact rows** (everything right) | **89.7%** (35/39) |
| Item precision / recall / **F1** | 0.922 / 0.959 / **0.940** |
| Names matched only as spelling variants | 0 |
| Quantity accuracy (matched items) | 97.8% (44/45) |
| Unit accuracy (matched items) | 100.0% (46/46) |
| Basis accuracy (stated/assumed/vague) | 100.0% (47/47) |
| Sugar modifier | 100.0% (3/3) |
| False logs (non-food input → items) | 0.0% (0/5) |
| Model errors (bad/empty structured output) | 0 of 39 |
| Latency p50 / p95 / max | 7366 / 9596 / 9728 ms |

## By category

| Category | Scored | Exact | Item F1 |
|---|---|---|---|
| english | 2/2 | 100.0% | 1.00 |
| hinglish | 5/5 | 80.0% | 0.84 |
| hindi | 2/2 | 50.0% | 1.00 |
| fractions | 4/4 | 75.0% | 0.80 |
| measures | 2/2 | 100.0% | 1.00 |
| implicit | 2/2 | 100.0% | 1.00 |
| multi | 2/2 | 100.0% | 1.00 |
| combos | 2/2 | 100.0% | 1.00 |
| noise | 2/2 | 100.0% | 1.00 |
| typos | 2/2 | 100.0% | 1.00 |
| counts | 2/2 | 100.0% | 1.00 |
| negation | 4/4 | 75.0% | 0.86 |
| staples | 2/2 | 100.0% | 1.00 |
| junk | 4/4 | 100.0% | 1.00 |
| packaged | 2/2 | 100.0% | 1.00 |

## Failures (4)

- `hinglish-011` **ek glass doodh haldi wala**
  - expected: haldi doodh × 1 glass
  - got: doodh × 1 glass · haldi × 1 gram
  - why: missing haldi doodh; extra doodh; extra haldi
- `hindi-007` **do kele khaye**
  - expected: banana × 2 piece
  - got: kele × 1 piece
  - why: banana: quantity 1 ≠ 2
- `fractions-018` **double roti 2 slice**
  - expected: bread × 2 slice
  - got: roti × 2 slice
  - why: missing bread; extra roti
- `negation-007` **had paneer, actually it was tofu**
  - expected: tofu × 1 katori
  - got: paneer × 1 katori · tofu × 1 katori
  - why: extra paneer
