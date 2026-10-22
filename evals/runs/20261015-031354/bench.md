# Latency bench 20261015-031354

model `nano-v3` · Pixel 9 · runner `v3-variants` · 3 repeats, round-robin across variants.

Median ms over **clean calls only** (no BUSY retry, no warm-up); `(n)` = calls behind the number. Calls made under rate-limit or heat pressure run ~2x slower whatever the variant, so they are excluded here and counted under _retried_.

| Variant | 1 item | 2 items | 5 items | junk | per extra item | items returned (want 1/2/5/0) | retried | errors |
|---|---|---|---|---|---|---|---|---|
| `p0-spike` | 3571 (1) | 5064 (2) | 7607 (1) | — | 1009 | 1/1/1 · 2/2/2 · 5/5/5 · 4/4/4 | 8 | 0 |
| `p1-schema` | 5731 (3) | 7120 (1) | 10743 (1) | — | 1253 | 1/1/1 · 2/2/2 · 5/5/5 · 1/1/1 | 7 | 0 |
| `p1-fast` | — | — | — | — | — | - · - · - · - | 0 | 13 |
| `p1-full` | 9844 (3) | 13013 (3) | 16544 (2) | 10081 (3) | 1675 | 1/1/1 · 2/2/2 · 5/5/5 · 1/1/1 | 1 | 0 |
| `p1-prefix` | 5596 (2) | 6794 (2) | — | 5743 (2) | — | 1/1/1 · 2/2/2 · 5/5/5 · 1/1/1 | 6 | 0 |
| `p2-lean` | 4060 (1) | 5827 (1) | — | 4284 (1) | — | 1/1/1 · 2/2/2 · 5/5/5 · 1/1/1 | 9 | 0 |

**Errors:** `p1-fast`: com.yaksh.thali.parse.ParseException$Failed: Structured output feature is not available.

_Per extra item_ = (5 items − 1 item) / 4. The 1-item column is mostly fixed overhead (reading prompt and schema).
