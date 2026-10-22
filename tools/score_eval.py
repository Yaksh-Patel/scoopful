"""Score an on-device eval run against the golden set.

    python3 -I tools/score_eval.py <thali-eval-RUN.jsonl>   # writes evals/runs/<RUN>/, prints summary
    python3 -I tools/score_eval.py --selftest               # proves the scorer itself is right

Rules come from evals/CONVENTIONS.md. Metrics are reported separately, never blended into one
score, so a change that helps one thing and hurts another stays visible.
"""
import copy, json, os, re, shutil, statistics, sys, tempfile

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
GOLDEN = os.path.join(ROOT, 'evals', 'golden.jsonl')
RUNS = os.path.join(ROOT, 'evals', 'runs')


# --- matching --------------------------------------------------------------------------------

FILLERS = {'wala', 'wali', 'wale', 'vala', 'vali', 'ka', 'ki', 'ke'}


def norm_name(text):
    """Lowercase, strip punctuation and Hindi fillers, singularise the last word, ignore word order.

    'Idlis' -> 'idli'; 'doodh haldi wala' == 'haldi doodh'; 'mirchi ka salan' == 'mirchi salan'.
    Fillers and order don't change the dish (CONVENTIONS: name variants are a scorer problem).
    """
    words = [w for w in re.sub(r'[^a-z0-9 ]', '', (text or '').lower()).split() if w not in FILLERS]
    if not words:
        return ''
    w = words[-1]
    if len(w) > 3 and w.endswith('es') and w[:-2].endswith(('ch', 'sh', 'ss', 'x')):
        w = w[:-2]
    elif len(w) > 3 and w.endswith('oes'):
        w = w[:-2]
    elif len(w) > 3 and w.endswith('s') and not w.endswith('ss'):
        w = w[:-1]
    return ' '.join(sorted(words[:-1] + [w]))


def names_for(expected):
    return {norm_name(n) for n in [expected['name']] + expected.get('accept', [])}


def edit_distance(a, b):
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb)))
        prev = cur
    return prev[-1]


def close(a, b):
    """Spelling variants: 'panner' ~ 'paneer', 'kele' ~ 'kela', 'omlet' ~ 'omelet'.

    CONVENTIONS.md: spelling variants are a scorer problem, not a model error. Only ever compared
    against the names expected in the SAME row, so 'dahi' can't stand in for an expected 'dal'
    unless they're this close. Names of 5 letters or fewer must match exactly; Hindi plurals
    (kele, samose) are explicit accept-list entries in the golden set instead.
    """
    n = max(len(a), len(b))
    if n <= 5:
        # Short words are too close to each other: 'dahi' is one letter from 'dahl'.
        return False
    return edit_distance(a, b) <= (1 if n <= 9 else 2)


def match(expect, got):
    """Pair expected items with predicted ones by acceptable name. Order doesn't matter.

    Exact (normalised) names are paired first, spelling variants second, so a typo can never
    steal a pairing from an exact match.
    """
    pairs = {i: None for i in range(len(expect))}
    used, fuzzy = set(), 0
    for exact in (True, False):
        for i, e in enumerate(expect):
            if pairs[i] is not None:
                continue
            ok = names_for(e)
            for j, g in enumerate(got):
                if j in used:
                    continue
                name = norm_name(g.get('name'))
                if name in ok if exact else any(close(name, n) for n in ok):
                    pairs[i] = j
                    used.add(j)
                    fuzzy += not exact
                    break
    result = [(e, None if pairs[i] is None else got[pairs[i]]) for i, e in enumerate(expect)]
    extras = [g for j, g in enumerate(got) if j not in used]
    match.fuzzy = fuzzy
    return result, extras


def qty_ok(expected, got):
    return isinstance(got, (int, float)) and abs(got - expected) <= 1e-6 + 0.01 * abs(expected)


def score_parse(expect, got, fields):
    """One candidate parse against the prediction. Returns a dict of counts plus problems."""
    pairs, extras = match(expect, got)
    r = {'tp': 0, 'fn': 0, 'fp': len(extras), 'checks': {}, 'problems': [], 'fuzzy': match.fuzzy}
    for name in ('quantity', 'unit', 'basis', 'sugar'):
        r['checks'][name] = [0, 0]  # [correct, scored]
    for e, g in pairs:
        if g is None:
            r['fn'] += 1
            r['problems'].append(f"missing {e['name']}")
            continue
        r['tp'] += 1
        if e['quantity'] is not None:
            c = r['checks']['quantity']; c[1] += 1
            if qty_ok(e['quantity'], g.get('quantity')):
                c[0] += 1
            else:
                r['problems'].append(f"{e['name']}: quantity {g.get('quantity')} ≠ {e['quantity']:g}")
        if e['unit'] is not None:
            c = r['checks']['unit']; c[1] += 1
            if (g.get('unit') or '').lower() == e['unit']:
                c[0] += 1
            else:
                r['problems'].append(f"{e['name']}: unit {g.get('unit')} ≠ {e['unit']}")
        # Only score fields this parser build says it reports.
        if 'basis' in fields:
            c = r['checks']['basis']; c[1] += 1
            if g.get('basis') == e['basis']:
                c[0] += 1
            else:
                r['problems'].append(f"{e['name']}: basis {g.get('basis')} ≠ {e['basis']}")
        if 'sugar' in fields and (e.get('sugar') or g.get('sugar')):
            c = r['checks']['sugar']; c[1] += 1
            if e.get('sugar') == g.get('sugar'):
                c[0] += 1
            else:
                r['problems'].append(f"{e['name']}: sugar {g.get('sugar')} ≠ {e.get('sugar')}")
    for g in extras:
        r['problems'].append(f"extra {g.get('name')}")
    r['exact'] = (r['fn'] == 0 and r['fp'] == 0
                  and all(c[0] == c[1] for c in r['checks'].values()))
    return r


def score_row(golden_row, pred_row, fields):
    if pred_row is None or pred_row.get('error'):
        expect = golden_row['expect']
        reason = 'not run' if pred_row is None else f"error: {pred_row['error']}"
        # An error is never a correct answer, even for input that should log nothing.
        return {'tp': 0, 'fn': len(expect), 'fp': 0, 'exact': False, 'fuzzy': 0,
                'checks': {k: [0, 0] for k in ('quantity', 'unit', 'basis', 'sugar')},
                'problems': [reason]}
    got = pred_row.get('items') or []
    candidates = [golden_row['expect']] + golden_row.get('alt', [])
    scored = [score_parse(c, got, fields) for c in candidates]
    # Best alternative: exact first, then fewest mistakes.
    return max(scored, key=lambda r: (r['exact'], r['tp'] - r['fp'] - r['fn']))


# --- aggregation -----------------------------------------------------------------------------

# AICore refusals and timeouts say nothing about parse quality. They count against coverage,
# never against accuracy. Codes: GenAiException.ErrorCode (see API-NOTES.md).
BLOCKED = {9: 'quota (BUSY)', 30: 'background', 27: 'battery quota'}


def blocked_reason(pred):
    if not pred or not pred.get('error'):
        return None
    if pred['error'] == 'timeout':
        return 'timeout'
    code = pred.get('error_code')
    if code is None:  # runner v1 didn't record the code; recover it from the message
        m = re.search(r'ErrorCode (-?\d+)', pred['error'])
        code = int(m.group(1)) if m else None
    return BLOCKED.get(code)

def pct(n, d):
    return f"{100 * n / d:.1f}%" if d else 'n/a'


def fmt_items(items):
    if not items:
        return '∅'
    out = []
    for i in items:
        q = '?' if i.get('quantity') is None else f"{i['quantity']:g}"
        out.append(f"{i.get('name')} × {q} {i.get('unit') or '?'}")
    return ' · '.join(out)


def evaluate(golden, preds, meta):
    fields = set(meta.get('fields', ['name', 'quantity', 'unit']))
    by_id = {p['id']: p for p in preds}
    results, cats, blocked = [], {}, {}
    totals = {'tp': 0, 'fn': 0, 'fp': 0}
    checks = {k: [0, 0] for k in ('quantity', 'unit', 'basis', 'sugar')}
    for g in golden:
        p = by_id.get(g['id'])
        reason = 'not run' if p is None else blocked_reason(p)
        if reason:
            blocked[reason] = blocked.get(reason, 0) + 1
            continue
        r = score_row(g, p, fields)
        results.append((g, p, r))
        for k in totals:
            totals[k] += r[k]
        for k, (c, n) in r['checks'].items():
            checks[k][0] += c; checks[k][1] += n
        cat = cats.setdefault(g['category'], {'rows': 0, 'exact': 0, 'tp': 0, 'fn': 0, 'fp': 0, 'of': 0})
        cat['rows'] += 1; cat['exact'] += r['exact']
        cat['tp'] += r['tp']; cat['fn'] += r['fn']; cat['fp'] += r['fp']
    for g in golden:
        cats.setdefault(g['category'], {'rows': 0, 'exact': 0, 'tp': 0, 'fn': 0, 'fp': 0, 'of': 0})['of'] += 1

    scored = len(results)
    model_errors = sum(1 for _, p, _ in results if p.get('error'))
    ok = [p for _, p, _ in results if not p.get('error')]
    junk = [(g, p) for g, p, _ in results if not g['expect'] and not p.get('error')]
    false_logs = sum(1 for g, p in junk if p.get('items'))
    lat = sorted(p['latency_ms'] for p in ok if 'latency_ms' in p)
    by_time = [p['latency_ms'] for p in sorted(ok, key=lambda p: p.get('started_ms', 0))]

    precision = totals['tp'] / (totals['tp'] + totals['fp']) if totals['tp'] + totals['fp'] else 0
    recall = totals['tp'] / (totals['tp'] + totals['fn']) if totals['tp'] + totals['fn'] else 0
    f1 = 2 * precision * recall / (precision + recall) if precision + recall else 0
    summary = {
        'run_id': meta.get('run_id'), 'prompt_version': meta.get('prompt_version'),
        'model': meta.get('model'), 'device': meta.get('device'),
        'rows': len(golden), 'scored': scored, 'blocked': blocked, 'model_errors': model_errors,
        'exact_rows': sum(r['exact'] for _, _, r in results),
        'fuzzy_matches': sum(r['fuzzy'] for _, _, r in results),
        'item_precision': precision, 'item_recall': recall, 'item_f1': f1,
        'quantity': checks['quantity'], 'unit': checks['unit'],
        'basis': checks['basis'] if 'basis' in fields else None,
        'sugar': checks['sugar'] if 'sugar' in fields else None,
        'false_logs': [false_logs, len(junk)],
        'latency_p50': statistics.median(lat) if lat else None,
        'latency_p95': lat[min(len(lat) - 1, int(0.95 * len(lat)))] if lat else None,
        'latency_max': lat[-1] if lat else None,
        'drift_first50': statistics.median(by_time[:50]) if len(by_time) >= 100 else None,
        'drift_last50': statistics.median(by_time[-50:]) if len(by_time) >= 100 else None,
    }
    return summary, cats, results


def render(summary, cats, results, golden_path):
    s = summary
    c = lambda k: (pct(*s[k]) + f" ({s[k][0]}/{s[k][1]})") if s[k] else 'not reported by this parser build'
    blocked = ', '.join(f"{n} {k}" for k, n in sorted(s['blocked'].items(), key=lambda kv: -kv[1]))
    partial = s['scored'] < s['rows']
    lines = [
        f"# Eval run {s['run_id']}", '',
        f"prompt `{s['prompt_version']}` · model `{s['model']}` · {s['device']} · "
        f"golden `{os.path.basename(golden_path)}` ({s['rows']} rows)", '',
    ]
    if partial:
        lines += [f"> ⚠️ **Partial run: {s['scored']} of {s['rows']} rows scored.** Blocked, not scored: {blocked}.",
                  '> Accuracy below is over the scored rows only, so treat it as indicative.', '']
    lines += [
        '| Metric | Value |', '|---|---|',
        f"| Coverage (rows that actually ran) | {pct(s['scored'], s['rows'])} ({s['scored']}/{s['rows']}) |",
        f"| **Exact rows** (everything right) | **{pct(s['exact_rows'], s['scored'])}** ({s['exact_rows']}/{s['scored']}) |",
        f"| Item precision / recall / **F1** | {s['item_precision']:.3f} / {s['item_recall']:.3f} / **{s['item_f1']:.3f}** |",
        f"| Names matched only as spelling variants | {s['fuzzy_matches']} |",
        f"| Quantity accuracy (matched items) | {c('quantity')} |",
        f"| Unit accuracy (matched items) | {c('unit')} |",
        f"| Basis accuracy (stated/assumed/vague) | {c('basis')} |",
        f"| Sugar modifier | {c('sugar')} |",
        f"| False logs (non-food input → items) | {pct(*s['false_logs'])} ({s['false_logs'][0]}/{s['false_logs'][1]}) |",
        f"| Model errors (bad/empty structured output) | {s['model_errors']} of {s['scored']} |",
        f"| Latency p50 / p95 / max | {s['latency_p50']} / {s['latency_p95']} / {s['latency_max']} ms |",
    ]
    if s['drift_first50'] is not None:
        lines.append(f"| Thermal drift: median first 50 → last 50 | {s['drift_first50']} → {s['drift_last50']} ms |")
    lines += ['', '## By category', '', '| Category | Scored | Exact | Item F1 |', '|---|---|---|---|']
    for cat, v in cats.items():
        if not v['rows']:
            lines.append(f"| {cat} | 0/{v['of']} | — | — |")
            continue
        p = v['tp'] / (v['tp'] + v['fp']) if v['tp'] + v['fp'] else 0
        r = v['tp'] / (v['tp'] + v['fn']) if v['tp'] + v['fn'] else 0
        f = 2 * p * r / (p + r) if p + r else (1.0 if v['tp'] + v['fn'] + v['fp'] == 0 else 0)
        lines.append(f"| {cat} | {v['rows']}/{v['of']} | {pct(v['exact'], v['rows'])} | {f:.2f} |")
    fails = [(g, p, r) for g, p, r in results if not r['exact']]
    lines += ['', f"## Failures ({len(fails)})", '']
    for g, p, r in fails:
        got = 'error' if not p or p.get('error') else fmt_items(p.get('items'))
        lines.append(f"- `{g['id']}` **{g['input']}**")
        lines.append(f"  - expected: {fmt_items(g['expect'])}")
        lines.append(f"  - got: {got}")
        lines.append(f"  - why: {'; '.join(r['problems'])}")
    return '\n'.join(lines) + '\n'


# --- latency bench ---------------------------------------------------------------------------

BENCH_EXPECTED_ITEMS = {'one': 1, 'two': 2, 'five': 5, 'junk': 0}


def render_bench(meta, bench):
    """Latency per variant × input. Only clean calls count: no BUSY retry before them.

    The 2026-10-15 bench showed calls made under rate-limit pressure / sustained load running
    ~2x slower regardless of variant, which drowned the differences between variants.
    """
    inputs = [i for i in ('one', 'two', 'five', 'junk') if any(b['input_id'] == i for b in bench)]
    variants = meta.get('variants') or sorted({b['variant'] for b in bench})
    has_heat = any(b.get('thermal') for b in bench)
    head = ['Variant'] + [{'one': '1 item', 'two': '2 items', 'five': '5 items', 'junk': 'junk'}[i] for i in inputs]
    head += ['per extra item', 'items returned (want 1/2/5/0)', 'retried', 'errors']
    if has_heat:
        head += ['battery °C', 'max thermal status']
    lines = [f"# Latency bench {meta.get('run_id')}", '',
             f"model `{meta.get('model')}` · {meta.get('device')} · runner `{meta.get('runner')}` · "
             f"{meta.get('repeats')} repeats, round-robin across variants.", '',
             'Median ms over **clean calls only** (no BUSY retry, no warm-up); `(n)` = calls behind '
             'the number. Calls made under rate-limit or heat pressure run ~2x slower whatever the '
             'variant, so they are excluded here and counted under _retried_.', '',
             '| ' + ' | '.join(head) + ' |', '|' + '---|' * len(head)]
    for v in variants:
        rows = [b for b in bench if b['variant'] == v]
        timed = [b for b in rows if not b.get('warmup') and not b.get('error')]
        clean = [b for b in timed if b.get('attempts', 1) == 1]
        med, cells = {}, []
        for i in inputs:
            vals = sorted(b['latency_ms'] for b in clean if b['input_id'] == i)
            med[i] = statistics.median(vals) if vals else None
            cells.append('—' if not vals else f"{med[i]:.0f} ({len(vals)})")
        slope = ((med['five'] - med['one']) / 4) if med.get('five') and med.get('one') else None
        got = ' · '.join('/'.join(str(len(b.get('items') or [])) for b in timed if b['input_id'] == i) or '-'
                         for i in inputs)
        row = [f"`{v}`"] + cells + ['—' if slope is None else f"{slope:.0f}", got,
                                     str(sum(1 for b in timed if b.get('attempts', 1) > 1)),
                                     str(sum(1 for b in rows if b.get('error')))]
        if has_heat:
            temps = [b['thermal']['battery_c'] for b in rows if b.get('thermal', {}).get('battery_c') is not None]
            stats = [b['thermal']['status'] for b in rows if b.get('thermal', {}).get('status') is not None]
            row += [f"{statistics.median(temps):.1f}" if temps else '—', str(max(stats)) if stats else '—']
        lines.append('| ' + ' | '.join(row) + ' |')
    errors = {b['variant']: b['error'] for b in bench if b.get('error')}
    if errors:
        lines += ['', '**Errors:** ' + '; '.join(f"`{v}`: {e[:120]}" for v, e in errors.items())]
    lines += ['', '_Per extra item_ = (5 items − 1 item) / 4. The 1-item column is mostly fixed '
              'overhead (reading prompt and schema).']
    return '\n'.join(lines) + '\n'


# --- io --------------------------------------------------------------------------------------

def load_jsonl(path):
    with open(path, encoding='utf-8') as f:
        return [json.loads(line) for line in f if line.strip()]


def load_run(path):
    rows = load_jsonl(path)
    meta = next((r for r in rows if r.get('type') == 'meta'), {})
    preds = [r for r in rows if r.get('type') == 'row']
    bench = [r for r in rows if r.get('type') == 'bench']
    return meta, preds, bench


def split_line(label, golden, preds, meta):
    s, _, _ = evaluate(golden, preds, meta)
    return (f"| {label} | {s['scored']}/{s['rows']} | {pct(s['exact_rows'], s['scored'])} | "
            f"{s['item_f1']:.3f} | {pct(*s['unit']) if s['unit'][1] else '-'} | "
            f"{pct(*s['basis']) if s['basis'] and s['basis'][1] else '-'} |")


def score_file(path, golden_path=GOLDEN, runs_dir=RUNS, quiet=False):
    golden = load_jsonl(golden_path)
    meta, preds, bench = load_run(path)
    run_id = meta.get('run_id') or os.path.splitext(os.path.basename(path))[0]
    out_dir = os.path.join(runs_dir, run_id)
    os.makedirs(out_dir, exist_ok=True)
    if os.path.abspath(path) != os.path.abspath(os.path.join(out_dir, 'predictions.jsonl')):
        shutil.copyfile(path, os.path.join(out_dir, 'predictions.jsonl'))

    if meta.get('mode') == 'bench':
        report = render_bench(meta, bench)
        with open(os.path.join(out_dir, 'bench.md'), 'w', encoding='utf-8') as f:
            f.write(report)
        if not quiet:
            print(report.rstrip())
            print(f"\nsaved: {os.path.relpath(os.path.join(out_dir, 'bench.md'), ROOT)}")
        return None

    subset = meta.get('subset', 'full')
    if subset == 'dev':
        golden = [g for g in golden if g.get('dev')]
    known = {g['id'] for g in golden}
    stale = [p['id'] for p in preds if p['id'] not in known]
    if stale and not quiet:
        print(f"note: {len(stale)} predicted rows aren't in the current golden set; ignored")
    summary, cats, results = evaluate(golden, preds, meta)
    summary['subset'] = subset
    report = render(summary, cats, results, golden_path)

    # Full runs: is the gain real, or only on the rows we tuned against?
    if subset == 'full' and any('dev' in g for g in golden):
        dev = [g for g in golden if g.get('dev')]
        fresh = [g for g in golden if g.get('fresh')]
        hold = [g for g in golden if not g.get('dev') and not g.get('fresh')]
        split = ['', '## Dev vs holdout vs fresh', '',
                 '- **dev**: what prompts were tuned on. Deliberately the hardest rows.',
                 '- **holdout**: never tuned on by prompt changes — but the code rules (basis, default '
                 'units) were developed against all golden rows, so not fully unseen by them.',
                 '- **fresh**: written before any variant ran on them, never tuned on. **The honest '
                 'estimate of how the parser does on what real users type.**', '',
                 '| Rows | Scored | Exact | Item F1 | Unit | Basis |', '|---|---|---|---|---|---|',
                 split_line(f'dev ({len(dev)})', dev, preds, meta),
                 split_line(f'holdout ({len(hold)})', hold, preds, meta)]
        if fresh:
            split.append(split_line(f'**fresh ({len(fresh)})**', fresh, preds, meta))
        split.append('')
        head, tail = report.split('## By category', 1)
        report = head + '\n'.join(split) + '\n## By category' + tail

    with open(os.path.join(out_dir, 'report.md'), 'w', encoding='utf-8') as f:
        f.write(report)
    with open(os.path.join(out_dir, 'summary.json'), 'w', encoding='utf-8') as f:
        json.dump(summary, f, indent=2)

    # One line per run, re-written on re-score, so runs stay comparable over time.
    index = os.path.join(runs_dir, 'index.tsv')
    header = 'run_id\tsubset\tprompt\tmodel\tcoverage\texact\titem_f1\tquantity\tunit\tbasis\tsugar\tfalse_logs\tp50_ms\tp95_ms\n'
    existing = open(index).read().splitlines(True) if os.path.exists(index) else []
    if not existing or existing[0] != header:
        existing = [header]  # header changed: older lines are re-added as their runs are re-scored
    rows = [l for l in existing if not l.startswith(run_id + '\t')]
    p = lambda k: pct(*summary[k]) if summary[k] and summary[k][1] else '-'
    rows.append(f"{run_id}\t{subset}\t{summary['prompt_version']}\t{summary['model']}\t"
                f"{pct(summary['scored'], summary['rows'])}\t"
                f"{pct(summary['exact_rows'], summary['scored'])}\t{summary['item_f1']:.3f}\t"
                f"{p('quantity')}\t{p('unit')}\t{p('basis')}\t{p('sugar')}\t{p('false_logs')}\t"
                f"{summary['latency_p50']}\t{summary['latency_p95']}\n")
    with open(index, 'w') as f:
        f.writelines(rows)

    if not quiet:
        print(report.split('## By category')[0].rstrip())
        print(f"\nfull report with every failure: {os.path.relpath(os.path.join(out_dir, 'report.md'), ROOT)}")
    return summary


# --- self-test -------------------------------------------------------------------------------

def selftest():
    golden = load_jsonl(GOLDEN)
    fields = ['name', 'quantity', 'unit', 'basis', 'sugar']

    def perfect():
        rows = []
        for g in golden:
            items = []
            for e in g['expect']:
                it = {'name': e['name'], 'quantity': e['quantity'] if e['quantity'] is not None else 1,
                      'unit': e['unit'] or 'piece', 'basis': e['basis']}
                if e.get('sugar'):
                    it['sugar'] = e['sugar']
                items.append(it)
            rows.append({'type': 'row', 'id': g['id'], 'input': g['input'], 'items': items,
                         'latency_ms': 1000, 'started_ms': 0})
        return rows

    meta = {'type': 'meta', 'run_id': 'selftest', 'fields': fields}
    s, _, _ = evaluate(golden, perfect(), meta)
    assert s['exact_rows'] == len(golden), f"perfect run scored {s['exact_rows']}/{len(golden)}"
    assert s['item_f1'] == 1.0 and s['false_logs'][0] == 0

    def mutate(fn):
        rows = perfect()
        fn({r['id']: r for r in rows})
        return evaluate(golden, rows, meta)[0]

    # Accept list + plural normalisation: "Chapatis" must match roti.
    s = mutate(lambda r: r['english-001']['items'][0].update(name='Chapatis'))
    assert s['exact_rows'] == len(golden), 'alias/plural match failed'
    # A missing item, a wrong unit, a false log, a wrong basis: each costs exactly one row.
    s = mutate(lambda r: r['english-001']['items'].pop())
    assert s['exact_rows'] == len(golden) - 1 and s['item_recall'] < 1
    s = mutate(lambda r: r['english-004']['items'][0].update(unit='cup'))
    assert s['exact_rows'] == len(golden) - 1 and s['unit'][0] == s['unit'][1] - 1
    s = mutate(lambda r: r['junk-001'].update(items=[{'name': 'hello', 'quantity': 1, 'unit': 'piece'}]))
    assert s['false_logs'][0] == 1 and s['exact_rows'] == len(golden) - 1
    s = mutate(lambda r: r['hinglish-001']['items'][1].update(basis='stated'))
    assert s['basis'][0] == s['basis'][1] - 1
    # Alternatives: the split reading of "sambar rice" is also exact.
    s = mutate(lambda r: r['combos-008'].update(items=[
        {'name': 'sambar', 'quantity': 1, 'unit': 'katori', 'basis': 'assumed'},
        {'name': 'rice', 'quantity': 1, 'unit': 'plate', 'basis': 'assumed'}]))
    assert s['exact_rows'] == len(golden), 'alt parse not accepted'
    # Word order and Hindi fillers don't change the dish.
    s = mutate(lambda r: r['hinglish-011']['items'][0].update(name='doodh haldi wala'))
    assert s['exact_rows'] == len(golden), 'filler/order variant not matched'
    # Spelling variants of an expected name are fine; a different food is not.
    s = mutate(lambda r: r['typos-002']['items'][0].update(name='panner butter masala'))
    assert s['exact_rows'] == len(golden) and s['fuzzy_matches'] == 1, 'typo not tolerated'
    s = mutate(lambda r: r['hinglish-001']['items'][1].update(name='dahi'))
    assert s['exact_rows'] == len(golden) - 1, "'dahi' wrongly matched 'dal'"
    # Vague quantities aren't scored on value.
    s = mutate(lambda r: r['english-020']['items'][1].update(quantity=7))
    assert s['exact_rows'] == len(golden), 'null quantity was scored'
    # A parser that doesn't report basis isn't penalised for it.
    rows = perfect()
    for r in rows:
        for i in r['items']:
            i.pop('basis')
    s = evaluate(golden, rows, {'fields': ['name', 'quantity', 'unit']})[0]
    assert s['exact_rows'] == len(golden) and s['basis'] is None
    # AICore refusals reduce coverage, not accuracy. Real model errors are failures.
    s = mutate(lambda r: r['english-002'].update(items=None, error='GenAiException: [ErrorCode 9] busy'))
    assert s['scored'] == len(golden) - 1 and s['exact_rows'] == len(golden) - 1 and s['blocked'] == {'quota (BUSY)': 1}
    s = mutate(lambda r: r['english-002'].update(items=None, error='x', error_code=-105))
    assert s['scored'] == len(golden) and s['model_errors'] == 1 and s['exact_rows'] == len(golden) - 1

    # A dev run is scored against the dev rows only.
    dev_rows = [r for r in perfect() if next(g for g in golden if g['id'] == r['id']).get('dev')]
    with tempfile.TemporaryDirectory() as tmp:
        path = os.path.join(tmp, 'dev.jsonl')
        with open(path, 'w') as f:
            f.write(json.dumps({**meta, 'run_id': 'devtest', 'subset': 'dev'}) + '\n')
            for r in dev_rows:
                f.write(json.dumps(r) + '\n')
        s = score_file(path, runs_dir=os.path.join(tmp, 'runs'), quiet=True)
        assert s['rows'] == len(dev_rows) and s['scored'] == len(dev_rows) and s['exact_rows'] == len(dev_rows)
    # A bench file renders a latency table rather than being scored.
    with tempfile.TemporaryDirectory() as tmp:
        path = os.path.join(tmp, 'bench.jsonl')
        with open(path, 'w') as f:
            f.write(json.dumps({'type': 'meta', 'mode': 'bench', 'run_id': 'benchtest', 'variants': ['a'], 'repeats': 1}) + '\n')
            for inp, n, ms in (('one', 1, 3000), ('two', 2, 4000), ('five', 5, 7000), ('junk', 0, 2500)):
                f.write(json.dumps({'type': 'bench', 'variant': 'a', 'input_id': inp, 'round': 1, 'warmup': False,
                                    'latency_ms': ms, 'items': [{'name': 'x'}] * n}) + '\n')
        assert score_file(path, runs_dir=os.path.join(tmp, 'runs'), quiet=True) is None
        table = open(os.path.join(tmp, 'runs', 'benchtest', 'bench.md')).read()
        assert '| `a` | 3000 (1) | 4000 (1) | 7000 (1) | 2500 (1) | 1000 |' in table, table

    # And the file path end to end, into a throwaway directory.
    with tempfile.TemporaryDirectory() as tmp:
        path = os.path.join(tmp, 'thali-eval-selftest.jsonl')
        with open(path, 'w') as f:
            f.write(json.dumps(meta) + '\n')
            for r in perfect():
                f.write(json.dumps(r) + '\n')
        s = score_file(path, runs_dir=os.path.join(tmp, 'runs'), quiet=True)
        assert s['exact_rows'] == len(golden)
        assert os.path.exists(os.path.join(tmp, 'runs', 'selftest', 'report.md'))
    print(f'selftest passed: {len(golden)} rows, 16 checks')


if __name__ == '__main__':
    if sys.argv[1:] == ['--selftest']:
        selftest()
    elif len(sys.argv) == 2:
        score_file(sys.argv[1])
    else:
        sys.exit(__doc__)
