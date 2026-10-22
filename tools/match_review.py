"""Readable review sheet for the food-matching answer key.

    python3 -I tools/match_review.py            # writes evals/match-review.md

evals/match_key.tsv is the source of truth, but it is written in food codes. This renders it with
food names so it can be reviewed by ticking. It never overwrites a sheet that exists (it may
carry ticks and comments); it writes match-review.new.md instead.
"""
import os, re, sqlite3, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
KEY = os.path.join(ROOT, 'evals', 'match_key.tsv')
DB = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'thali-foods.db')
OUT = os.path.join(ROOT, 'evals', 'match-review.md')
SKIP = {'ka', 'ki', 'ke', 'with', 'and', 'aur', 'veg', 'masala', 'the'}

db = sqlite3.connect(DB)
names = dict(db.execute('SELECT food_code, name FROM foods'))


def near(query):
    """Up to 3 database foods sharing a word with the query, to sanity-check a 'none' label."""
    words = [w.rstrip('s') for w in re.findall('[a-z]+', query.lower()) if len(w) >= 3 and w not in SKIP]
    hits = []
    for code, name in names.items():
        n = name.lower()
        score = sum(1 for w in words if w[:5] in n)
        if score:
            hits.append((-score, len(n), name))
    return [h[2] for h in sorted(hits)[:3]]


rows = [l.rstrip('\n').split('\t') for l in open(KEY) if l.strip() and not l.startswith('#')][1:]
rows = [r + [''] * (5 - len(r)) for r in rows]
TAG = {'golden': '', 'model': ' *(from the phone)*', 'unseen': ' *(unseen)*', 'alias': ' *(alias)*'}


def foods(codes):
    return ' · '.join(names[c] for c in codes.split())


def line(r, body):
    note = f' — _{r[4]}_' if r[4] else ''
    return f'- [ ] **{r[1]}**{TAG[r[0]]} → {body}{note}'


out = [
    '# Food matching — review sheet',
    '',
    f'{len(rows)} names. Rendered from `evals/match_key.tsv` by `tools/match_review.py`. '
    'Tick a line once you agree. If something is wrong, write a comment on the line in plain words '
    '("should just log sweet lassi", "X is a different dish") and I will change the key. '
    'You never need to touch food codes.',
    '',
    '## 1. Asks you to choose — the design calls',
    '',
    'For each: **should the app ask here, or is there one obvious default?** And is the right food '
    'among the options? (Once you pick, the app remembers your choice for that word.)',
    '',
]
out += [line(r, 'asks; right answers include: ' + foods(r[3])) for r in rows if r[2] == 'ask']
out += [
    '',
    '## 2. Not in the database',
    '',
    'For each: do you agree none of our foods is this? The closest names in the database are shown; '
    'if one of them really is the same food, say so.',
    '',
]
out += [line(r, 'not found. Closest: ' + (' · '.join(near(r[1])) or 'nothing')) for r in rows if r[2] == 'none']
out += [
    '',
    '## 3. Logged straight away',
    '',
    'For each: **is this the same food?** Flag any where the listed dish is not what you would mean.',
    '',
]
out += [line(r, foods(r[3])) for r in rows if r[2] == 'match']

path = OUT
if os.path.exists(OUT):
    path = OUT.replace('.md', '.new.md')
    print(f'{OUT} exists (may carry your ticks): wrote {path} instead', file=sys.stderr)
open(path, 'w').write('\n'.join(out) + '\n')
print(f'wrote {path}')
