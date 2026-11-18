"""Build the bundled food database from the INDB recipe sheet.

    python3 -I tools/build_db.py data/raw/Anuvaad_INDB_2024.11.xlsx app/src/main/assets/thali-foods.db \
        --usda data/raw/FoodData_Central_sr_legacy_food_csv_2018-04.zip

Sources (neither is committed - download to data/raw/):
  INDB  https://www.anuvaad.org.in/wp-content/uploads/2020/07/Anuvaad_INDB_2024.11.xlsx
        Licence unstated - see STATUS.md.
  USDA  https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_sr_legacy_food_csv_2018-04.zip
        Public domain (CC0). Only the foods named in the tools/*.csv files are read.

Every nutrition number in the output comes from one of the two sheets. The curated CSVs pick
foods, names, roles and which correction applies; they never carry a nutrient value:
  manual_synonyms.csv  extra names for existing foods
  usda_staples.csv     plain foods INDB lacks
  row_fixes.csv        per-row decisions about INDB data (roles, renames, corrections)
  fried_classes.csv    the USDA analog whose measured fat replaces counted frying oil
  portions.csv         per-food unit overrides (a handful of nuts, one coconut's water)
  composites.csv       plates and drinks made of other foods (chole bhature...)
  cholesterol_gaps.csv INDB rows whose cholesterol leaves out milk, paneer or mutton: stored NULL
  watch_tags.csv       foods tagged salty or fried for the health conditions (chunk 44); names only, no numbers
Corrections keep INDB's original values in food_corrections. Each build writes
evals/db-audit.md (generated; don't edit) and fails on any implausible row nobody decided on.
"""
import csv, datetime, io, os, re, sqlite3, sys, zipfile
from xml.etree.ElementTree import iterparse

NS = '{http://schemas.openxmlformats.org/spreadsheetml/2006/main}'
HEADLINE = ['energy_kcal', 'protein_g', 'carb_g', 'fat_g', 'fibre_g', 'freesugar_g', 'cholesterol_mg']
META = {'food_code', 'food_name', 'primarysource', 'servings_unit', 'energy_kj'}
TOOLS = os.path.dirname(os.path.abspath(__file__))
AUDIT = os.path.join(TOOLS, '..', 'evals', 'db-audit.md')

# An INDB dish at or above this fat % needs a decision in row_fixes.csv (fried / fat_ok / role).
FAT_GATE = 25
# Energy vs 4P + 4C + 9F. INDB's own energy follows Atwater closely; >25% apart means bad data.
ATWATER_GATE = 0.25
# Nutrients that come with the frying oil, so they scale with the fat when it's corrected.
FAT_BORNE = {'sfa_mg', 'mufa_mg', 'pufa_mg', 'vite_mg', 'vitk1_ug'}
ROLES = {'dish', 'component', 'infant', 'hidden'}
# Units a composite part may use: the parser's vocabulary (evals/CONVENTIONS.md).
# Dishes whose name says dairy or meat. Under CHOL_GATE mg/100 g, INDB has usually left that part
# out of the cholesterol (tools/cholesterol_gaps.csv), so each one needs a decision.
DAIRY_MEAT = re.compile(r'paneer|milk|\bkheer\b|payas|rabri|rabdi|shake|kulfi|malai|kho[y]?a|mawa|basundi|rasmalai|'
                        r'rasgulla|sandesh|\bpeda|barfi|burfi|kalakand|halwa|mutton|lamb|goat|gosht|rog[h]?an|\bchops?\b|'
                        r'\bboti\b|chh?enn?a|cottage|doodh|custard|porridge|cocoa|chocolate|thandai|coffee|\btea\b|'
                        r'\bchai\b|\bmeat\b|jamun|tukr|phirni|firni', re.I)
CHOL_GATE = 15
CHOL_DECISIONS = {'unknown', 'ok'}
PART_UNITS = {'piece', 'katori', 'bowl', 'plate', 'glass', 'cup', 'slice', 'tablespoon', 'teaspoon',
              'gram', 'millilitre', 'handful', 'egg'}


def read_xlsx(path):
    z = zipfile.ZipFile(path)
    shared = []
    if 'xl/sharedStrings.xml' in z.namelist():
        for _, el in iterparse(z.open('xl/sharedStrings.xml')):
            if el.tag == NS + 'si':
                shared.append(''.join(t.text or '' for t in el.iter(NS + 't')))
                el.clear()
    rows = []
    for _, el in iterparse(z.open('xl/worksheets/sheet1.xml')):
        if el.tag != NS + 'row':
            continue
        cells = {}
        for c in el.iter(NS + 'c'):
            v = c.find(NS + 'v')
            if v is None or v.text is None:
                continue
            col = 0
            for ch in re.match(r'[A-Z]+', c.get('r')).group():
                col = col * 26 + ord(ch) - 64
            cells[col - 1] = shared[int(v.text)] if c.get('t') == 's' else v.text
        if cells:
            rows.append([cells.get(i, '') for i in range(max(cells) + 1)])
        el.clear()
    header = rows[0]
    return [dict(zip(header, r + [''] * (len(header) - len(r)))) for r in rows[1:]]


def read_csv(name):
    path = os.path.join(TOOLS, name)
    if not os.path.exists(path):
        return []
    with open(path, newline='') as f:
        return list(csv.DictReader(line for line in f if not line.startswith('#')))


def num(v):
    # The sheet stores float32 artefacts (202.311111450195). Two decimals is beyond the
    # precision of the underlying measurements anyway.
    try:
        return round(float(v), 2)
    except (TypeError, ValueError):
        return None


def r2(v):
    return None if v is None else round(v, 2)


def norm(term):
    """Matching key: lowercase, ascii letters/digits only. 'Lady's-fingers' -> 'ladysfingers'."""
    return re.sub(r'[^a-z0-9]', '', term.lower())


def alternatives(text):
    """Expand INDB's slash shorthand into whole names.

    'Potato parantha/paratha' -> 'Potato parantha', 'Potato paratha' (a one-word part replaces
    the last word, so no bare 'paratha' pointing at 13 dishes). 'Suji/Rava upma' -> 'Suji',
    'Rava upma', 'Suji upma'. 'Chapati/Roti' -> both halves.
    """
    parts = [p.strip() for p in text.split('/') if p.strip()]
    if len(parts) < 2:
        return parts
    first = parts[0].split()
    out = [parts[0]]
    for p in parts[1:]:
        words = p.split()
        if len(words) == 1 and len(first) > 1:
            out.append(' '.join(first[:-1] + words))
        else:
            out.append(p)
            if len(first) == 1 and len(words) > 1:
                out.append(' '.join(first + words[1:]))
    return out


# Parenthesised notes that qualify a dish rather than name it: 'Lassi (salted)', '(toasted)',
# 'Minced meat pancake (with chicken)'. As aliases they made 'chicken' or 'juice' a dish name.
QUALIFIERS = {'toasted', 'dry', 'wet', 'thin', 'thick', 'stirred', 'steamed', 'salted', 'medium',
              'grilled', 'baked', 'vegetarian', 'curry', 'tadka'}


def is_qualifier(term):
    t = term.lower().strip()
    return t.startswith(('with ', 'without ')) or t.endswith(' style') or t in QUALIFIERS


def synonyms(name):
    """'Pea curry (Matar ki sabzi)' -> canonical + aliases. 'Chapati/Roti' -> both halves.

    Still imperfect: 'Okra/Lady's fingers fry' yields 'Okra' and 'Okra fingers fry'. The matcher
    (chunk 8) never trusts a name alone: a food's full name must add nothing material.
    """
    out = [(name.strip(), 'canonical')]
    outside = re.sub(r'\([^)]*\)', '', name).strip()
    for part in alternatives(outside):
        out.append((part, 'slash_alias'))
    for inner in re.findall(r'\(([^)]*)\)', name):
        for part in alternatives(inner):
            if not is_qualifier(part):
                out.append((part, 'paren_alias'))
    seen, result = set(), []
    for term, kind in out:
        key = norm(term)
        if len(key) >= 3 and key not in seen:
            seen.add(key)
            result.append((term, key, kind))
    return result


def add_terms(db, code, terms, kind):
    seen = set()
    for t in terms:
        key = norm(t)
        if len(key) >= 3 and key not in seen:
            seen.add(key)
            db.execute('INSERT INTO food_synonyms VALUES (?,?,?,?)', (code, t.strip(), key, kind))


USDA_ROOT = 'FoodData_Central_sr_legacy_food_csv_2018-04/'
# SR Legacy nutrient ids. Fibre, sugar and cholesterol may be absent for some foods; energy and macros may not.
USDA_NUTRIENTS = {'1008': 'energy_kcal', '1003': 'protein_g', '1005': 'carb_g', '1004': 'fat_g',
                  '1079': 'fibre_g', '2000': 'totalsugar_g', '1253': 'cholesterol_mg', '1258': 'sfa_g'}


class Usda:
    """The SR Legacy foods named anywhere in tools/*.csv: descriptions, nutrients, portions."""

    def __init__(self, zip_path, ids):
        z = zipfile.ZipFile(zip_path)

        def rows(name):
            return csv.DictReader(io.TextIOWrapper(z.open(USDA_ROOT + name), encoding='utf-8'))

        self.desc = {r['fdc_id']: r['description'] for r in rows('food.csv') if r['fdc_id'] in ids}
        self.nutrients = {}
        for r in rows('food_nutrient.csv'):
            if r['fdc_id'] in ids and r['nutrient_id'] in USDA_NUTRIENTS:
                self.nutrients.setdefault(r['fdc_id'], {})[USDA_NUTRIENTS[r['nutrient_id']]] = float(r['amount'])
        self.portions = {}
        for r in rows('food_portion.csv'):
            if r['fdc_id'] in ids:
                # first occurrence wins - SR Legacy repeats some labels (white bread has two "1 slice")
                self.portions.setdefault((r['fdc_id'], f"{r['amount']} {r['modifier']}".strip()), float(r['gram_weight']))
        missing = ids - set(self.desc)
        if missing:
            sys.exit(f'fdc_id(s) not in SR Legacy: {sorted(missing)}')

    def grams(self, fdc, portion, where):
        g = self.portions.get((fdc, portion))
        if g is None:
            sys.exit(f'{where}: portion {portion!r} not found for {fdc} ({self.desc[fdc]})')
        return g


def insert_food(db, code, name, dataset, source, unit, grams, per100, serving, role='dish'):
    values = [code, name, dataset, source, unit, grams, *per100, *serving, role, None]
    db.execute(f'INSERT INTO foods VALUES ({",".join("?" * len(values))})', values)


def ingest_usda(db, usda, staples):
    for s in staples:
        fdc = s['fdc_id']
        count = float(s['count'] or 1)
        grams = usda.grams(fdc, s['portion'], 'usda_staples.csv') / count
        n = usda.nutrients.get(fdc, {})
        missing = [k for k in ('energy_kcal', 'protein_g', 'carb_g', 'fat_g') if k not in n]
        if missing:
            sys.exit(f'usda_staples.csv: {fdc} ({s["name"]}) lacks {missing}')
        # Free sugar stays NULL unless all the food's sugar is added: USDA reports TOTAL sugars,
        # and fruit's or milk's sugar is not free sugar.
        free = n.get('totalsugar_g') if s['freesugar'] == 'total' else None
        per100 = [n.get(h) for h in ('energy_kcal', 'protein_g', 'carb_g', 'fat_g', 'fibre_g')] + [free, n.get('cholesterol_mg')]
        serving = [None if v is None else round(v * grams / 100, 2) for v in per100]
        code = 'USDA:' + fdc
        insert_food(db, code, s['name'], 'USDA-SR-Legacy-2018', None, s['unit'], round(grams, 1),
                    [r2(v) for v in per100], serving, s['role'] or 'dish')
        if 'totalsugar_g' in n:
            db.execute('INSERT INTO food_nutrients VALUES (?,?,?,?)',
                       (code, 'totalsugar_g', round(n['totalsugar_g'], 2),
                        round(n['totalsugar_g'] * grams / 100, 2)))
        # Saturated fat in INDB's unit (mg), so the app reads one nutrient for both sources (chunk 44).
        if 'sfa_g' in n:
            mg = n['sfa_g'] * 1000
            db.execute('INSERT INTO food_nutrients VALUES (?,?,?,?)', (code, 'sfa_mg', round(mg, 1), round(mg * grams / 100, 1)))
        add_terms(db, code, [s['name']] + s['synonyms'].split(';'), 'usda')
    return len(staples)


def headline(db, code):
    row = db.execute('SELECT ' + ', '.join(HEADLINE) + ', serving_grams, serving_energy_kcal, name '
                     'FROM foods WHERE food_code = ?', (code,)).fetchone()
    return dict(zip(HEADLINE + ['serving_grams', 'serving_energy_kcal', 'name'], row))


def save_correction(db, code, method, detail, before):
    db.execute(f'INSERT INTO food_corrections VALUES ({",".join("?" * (len(HEADLINE) + 5))})',
               (code, method, detail, *[before[h] for h in HEADLINE],
                before['serving_grams'], before['serving_energy_kcal']))
    db.execute('UPDATE foods SET correction = ? WHERE food_code = ?', (method, code))


def rewrite(db, code, per100, grams, scale_micro):
    """New per-100 g headline values and serving size; servings follow from them.

    scale_micro(nutrient) -> factor for that food_nutrients row's per-100 g value."""
    sets = ', '.join(f'{h} = ?' for h in HEADLINE)
    serving = [None if v is None or grams is None else round(v * grams / 100, 2) for v in per100]
    db.execute(f'UPDATE foods SET {sets}, serving_grams = ?, '
               + ', '.join(f'serving_{h} = ?' for h in HEADLINE) + ' WHERE food_code = ?',
               [r2(v) for v in per100] + [None if grams is None else round(grams, 1)] + serving + [code])
    for nutrient, a in db.execute('SELECT nutrient, per_100g FROM food_nutrients WHERE food_code = ?', (code,)).fetchall():
        a2 = None if a is None else a * scale_micro(nutrient)
        b2 = None if a2 is None or grams is None else a2 * grams / 100
        db.execute('UPDATE food_nutrients SET per_100g = ?, per_serving = ? WHERE food_code = ? AND nutrient = ?',
                   (r2(a2), r2(b2), code, nutrient))


def correct_fried(db, code, cls, fat_fraction, analog):
    """Keep the non-fat part of the recipe; set fat to the analog's measured fraction."""
    b = headline(db, code)
    F, f = b['fat_g'], fat_fraction
    if F <= 100 * f:
        sys.exit(f'row_fixes.csv: {code} {b["name"]} has {F}% fat, not above {cls} ({100 * f:.1f}%)')
    s = (1 - f) * 100 / (100 - F)          # non-fat part, per 100 g of the corrected food
    k = 100 * f / F                        # what's left of the fat
    # Energy from the corrected macros (4P + 4C + 9F), as INDB's own energy is: subtracting 9 x the
    # removed fat from INDB's figure goes negative on rows where it already sits below Atwater.
    protein, carb = b['protein_g'] * s, b['carb_g'] * s
    per100 = [4 * protein + 4 * carb + 9 * 100 * f, protein, carb, 100 * f] + \
             [None if b[h] is None else b[h] * s for h in ('fibre_g', 'freesugar_g', 'cholesterol_mg')]
    grams = None if b['serving_grams'] is None else b['serving_grams'] * (100 - F) / 100 / (1 - f)
    rewrite(db, code, per100, grams, lambda n: k if n in FAT_BORNE else s)
    save_correction(db, code, 'fried:' + cls, f'fat {F:.1f}% -> {100 * f:.1f}% (USDA {analog})', b)


def correct_atwater(db, code, how):
    b = headline(db, code)
    atw = 4 * b['protein_g'] + 4 * b['carb_g'] + 9 * b['fat_g']
    if how == 'energy':
        r = b['energy_kcal'] / atw
        per100 = [b['energy_kcal']] + [None if b[h] is None else b[h] * r for h in HEADLINE[1:]]
        rewrite(db, code, per100, b['serving_grams'], lambda n: r)
        detail = f'macros x{r:.2f} to match {b["energy_kcal"]:.0f} kcal'
    elif how == 'macros':
        per100 = [atw] + [b[h] for h in HEADLINE[1:]]
        rewrite(db, code, per100, b['serving_grams'], lambda n: 1)
        detail = f'energy {b["energy_kcal"]:.0f} -> {atw:.0f} kcal (4P+4C+9F)'
    else:
        sys.exit(f'row_fixes.csv: {code}: atwater must be energy or macros, not {how!r}')
    save_correction(db, code, 'atwater:' + how, detail, b)


def apply_row_fixes(db, fixes, classes, usda, original_fat):
    for f in fixes:
        code, fix, arg = f['food_code'], f['fix'], f['arg']
        if fix == 'role':
            if arg not in ROLES:
                sys.exit(f'row_fixes.csv: {code}: unknown role {arg!r}')
            db.execute('UPDATE foods SET role = ? WHERE food_code = ?', (arg, code))
        elif fix == 'atwater':
            correct_atwater(db, code, arg)
        elif fix == 'fried':
            if arg not in classes:
                sys.exit(f'row_fixes.csv: {code}: unknown fried class {arg!r}')
            fdc = classes[arg]['fdc_id']
            fat = usda.nutrients[fdc]['fat_g'] / 100
            correct_fried(db, code, arg, fat, f'{fdc} "{usda.desc[fdc]}"')
        elif fix not in ('fat_ok', 'rename'):
            sys.exit(f'row_fixes.csv: {code}: unknown fix {fix!r}')

    decided = {f['food_code'] for f in fixes if f['fix'] in ('fried', 'fat_ok', 'role')}
    undecided = [(c, fat) for c, fat in original_fat.items() if fat is not None and fat >= FAT_GATE and c not in decided]
    if undecided:
        sys.exit(f'{len(undecided)} INDB row(s) have >= {FAT_GATE}% fat and no decision in row_fixes.csv: '
                 + ', '.join(f'{c} ({fat}%)' for c, fat in undecided))
    off = []
    for code, name, e, p, c, fat in db.execute(
            "SELECT food_code, name, energy_kcal, protein_g, carb_g, fat_g FROM foods "
            "WHERE role = 'dish' AND dataset != 'composite' AND energy_kcal >= 10"):  # under 10: rounding noise
        if abs((4 * p + 4 * c + 9 * fat) / e - 1) > ATWATER_GATE:
            off.append(f'{code} {name}')
    if off:
        sys.exit(f'{len(off)} dish(es) miss Atwater by >{ATWATER_GATE:.0%}; decide in row_fixes.csv: {off}')


def apply_cholesterol_gaps(db, gaps):
    """Unknown where INDB left the dairy or meat out; fails on a gated dish nobody decided on."""
    for g in gaps:
        code = g['food_code']
        row = db.execute('SELECT name, dataset FROM foods WHERE food_code = ?', (code,)).fetchone()
        if row is None or row[1] != 'INDB-2024.11':
            sys.exit(f'cholesterol_gaps.csv: {code!r} is not an INDB food')
        if row[0] != g['name']:
            sys.exit(f'cholesterol_gaps.csv: {code} is {row[0]!r}, not {g["name"]!r}')
        if g['decision'] not in CHOL_DECISIONS:
            sys.exit(f'cholesterol_gaps.csv: {code}: decision must be one of {sorted(CHOL_DECISIONS)}')
        if g['decision'] == 'unknown':
            db.execute('UPDATE foods SET cholesterol_mg = NULL, serving_cholesterol_mg = NULL WHERE food_code = ?', (code,))
    decided = {g['food_code'] for g in gaps}
    undecided = [f'{c} {n} ({v} mg)' for c, n, v in db.execute(
        "SELECT food_code, name, cholesterol_mg FROM foods WHERE dataset = 'INDB-2024.11' AND role = 'dish' "
        "AND cholesterol_mg < ?", (CHOL_GATE,)) if DAIRY_MEAT.search(n) and c not in decided]
    if undecided:
        sys.exit(f'{len(undecided)} dairy or meat dish(es) under {CHOL_GATE} mg cholesterol and no decision in '
                 f'cholesterol_gaps.csv: {undecided}')


def add_portions(db, portions, usda):
    for p in portions:
        code, unit = p['food_code'], p['unit']
        food = db.execute('SELECT serving_grams FROM foods WHERE food_code = ?', (code,)).fetchone()
        if food is None:
            sys.exit(f'portions.csv: unknown food_code {code!r}')
        if bool(p['usda_portion']) == bool(p['servings']):
            sys.exit(f'portions.csv: {code} {unit}: give exactly one of usda_portion, servings')
        if p['usda_portion']:
            if not code.startswith('USDA:'):
                sys.exit(f'portions.csv: {code}: usda_portion needs a USDA food')
            grams = usda.grams(code[5:], p['usda_portion'], 'portions.csv')
        else:
            if food[0] is None:
                sys.exit(f'portions.csv: {code} has no serving to multiply')
            grams = food[0] * float(p['servings'])
        db.execute('INSERT INTO food_portions VALUES (?,?,?,?)', (code, unit, round(grams, 1), p['note'] or None))


def add_composites(db, rows):
    current = None
    for r in rows:
        code = 'CMP:' + r['id']
        if r['name']:
            if db.execute('SELECT 1 FROM foods WHERE food_code = ?', (code,)).fetchone():
                sys.exit(f'composites.csv: {code} defined twice')
            insert_food(db, code, r['name'], 'composite', None, r['unit'], None, [None] * len(HEADLINE), [None] * len(HEADLINE))
            add_terms(db, code, [r['name']] + r['synonyms'].split(';'), 'composite')
            current, seq = code, 0
        elif code != current:
            sys.exit(f'composites.csv: {code}: the first line of a composite must carry its name')
        part = db.execute('SELECT role FROM foods WHERE food_code = ?', (r['part_code'],)).fetchone()
        if part is None or part[0] in ('hidden', 'infant'):
            sys.exit(f'composites.csv: {code}: part {r["part_code"]!r} is missing or {part and part[0]}')
        if r['part_unit'] not in PART_UNITS:
            sys.exit(f'composites.csv: {code}: unit {r["part_unit"]!r} not in {sorted(PART_UNITS)}')
        seq += 1
        db.execute('INSERT INTO composite_parts VALUES (?,?,?,?,?)',
                   (code, seq, r['part_code'], float(r['quantity']), r['part_unit']))
    return len({r['id'] for r in rows})


def write_audit(db):
    q = lambda sql: db.execute(sql).fetchall()
    out = ['# Food database audit', '',
           f'GENERATED by tools/build_db.py on {datetime.date.today().isoformat()}. Do not edit: the next build overwrites it.',
           'Decisions live in tools/row_fixes.csv; this shows their effect.', '']
    out += ['## Rows by role', '', '| role | rows |', '|---|---|']
    out += [f'| {r} | {n} |' for r, n in q("SELECT role, count(*) FROM foods GROUP BY role ORDER BY count(*) DESC")]
    fried = q("""SELECT c.food_code, f.name, c.method, c.fat_g, f.fat_g, c.energy_kcal, f.energy_kcal,
                        f.serving_unit, c.serving_grams, f.serving_grams, c.serving_energy_kcal, f.serving_energy_kcal
                 FROM food_corrections c JOIN foods f USING (food_code)
                 WHERE c.method LIKE 'fried:%' ORDER BY c.method, f.name""")
    out += ['', f'## Fried-food corrections ({len(fried)})', '',
            'Frying oil counted as eaten. Non-fat part kept; fat set to the USDA analog (tools/fried_classes.csv).', '',
            '| code | food | class | fat % | kcal/100 g | serving | grams | kcal per serving |', '|---|---|---|---|---|---|---|---|']

    def fmt(v, d=0):
        return '-' if v is None else f'{v:.{d}f}'
    for c, n, m, f0, f1, e0, e1, u, g0, g1, s0, s1 in fried:
        out.append(f'| {c} | {n} | {m[6:]} | {fmt(f0, 1)} → {fmt(f1, 1)} | {fmt(e0)} → {fmt(e1)} | {u or "-"} | '
                   f'{fmt(g0)} → {fmt(g1)} | {fmt(s0)} → **{fmt(s1)}** |')
    atw = q("""SELECT c.food_code, f.name, c.method, c.detail FROM food_corrections c JOIN foods f USING (food_code)
               WHERE c.method LIKE 'atwater:%' ORDER BY c.method, f.name""")
    out += ['', f'## Atwater corrections ({len(atw)})', '',
            'Energy and 4P + 4C + 9F were >25% apart. `energy`: macros scaled (soups: realistic kcal, ~10x macros). '
            '`macros`: energy recomputed.', '', '| code | food | kept | change |', '|---|---|---|---|']
    out += [f'| {c} | {n} | {m[8:]} | {d} |' for c, n, m, d in atw]
    gaps = q("""SELECT f.food_code, f.name FROM foods f WHERE f.dataset = 'INDB-2024.11' AND f.cholesterol_mg IS NULL
                 ORDER BY f.name""")
    out += ['', f'## Cholesterol left unknown ({len(gaps)})', '',
            'INDB left out the milk, paneer, khoa or mutton (tools/cholesterol_gaps.csv). The app shows "-".', '',
            '| code | food |', '|---|---|']
    out += [f'| {c} | {n} |' for c, n in gaps]
    tagged = q("""SELECT t.tag, f.food_code, f.name, coalesce(f.correction, '') FROM food_tags t JOIN foods f USING (food_code)
                 ORDER BY t.tag, f.name""")
    out += ['', f'## Watch tags ({len(tagged)})', '',
            'Marked for a ticked health condition (chunk 44): salty for high BP, fried for high cholesterol. '
            'From tools/watch_tags.csv and every fried correction.', '',
            '| tag | code | food | from |', '|---|---|---|---|']
    out += [f'| {t} | {c} | {n} | {"fried correction" if k.startswith("fried:") and t == "fried" else "watch_tags.csv"} |'
            for t, c, n, k in tagged]
    out += ['', '## Not offered by the matcher', '', '| code | food | role |', '|---|---|---|']
    out += [f'| {c} | {n} | {r} |' for c, n, r in q("SELECT food_code, name, role FROM foods WHERE role != 'dish' ORDER BY role, name")]
    out += ['', '## Still worth a look (report only, nothing fails)', '',
            'Dishes over 550 kcal/100 g that nobody marked fat_ok, or over 1,000 kcal / 600 g per INDB serving.',
            'Most are INDB recipe yields (one "bowl" of a whole pot), which the app avoids by using household',
            'volumes for katori/bowl/glass/cup (food/Portions.kt).', '',
            '| code | food | kcal/100 g | serving | grams | kcal per serving |', '|---|---|---|---|---|---|']
    flagged = q("""SELECT f.food_code, f.name, f.energy_kcal, f.serving_unit, f.serving_grams, f.serving_energy_kcal
                   FROM foods f WHERE f.role = 'dish' AND f.dataset = 'INDB-2024.11'
                   AND ((f.energy_kcal > 550 AND f.correction IS NULL AND f.fat_g < 25)
                        OR f.serving_energy_kcal > 1000 OR f.serving_grams > 600)
                   ORDER BY f.serving_energy_kcal DESC""")
    out += [f'| {c} | {n} | {fmt(e)} | {u or "-"} | {fmt(g)} | {fmt(s)} |' for c, n, e, u, g, s in flagged]
    with open(AUDIT, 'w') as f:
        f.write('\n'.join(out) + '\n')
    return len(fried), len(atw), len(flagged)


SCHEMA = '''
    CREATE TABLE foods (
        food_code TEXT PRIMARY KEY,
        name TEXT NOT NULL,
        dataset TEXT NOT NULL,      -- INDB-2024.11 | USDA-SR-Legacy-2018 | composite : where every number came from
        source TEXT,                -- INDB's own primarysource code; NULL otherwise
        serving_unit TEXT,          -- household measure from INDB, e.g. 'bowl'; may be NULL
        serving_grams REAL,         -- derived: serving kcal / per-100g kcal * 100. NULL for composites
        energy_kcal REAL, protein_g REAL, carb_g REAL, fat_g REAL, fibre_g REAL, freesugar_g REAL,
        cholesterol_mg REAL,        -- NULL = unknown (tools/cholesterol_gaps.csv), never a guess
        serving_energy_kcal REAL, serving_protein_g REAL, serving_carb_g REAL,
        serving_fat_g REAL, serving_fibre_g REAL, serving_freesugar_g REAL, serving_cholesterol_mg REAL,
        role TEXT NOT NULL,         -- dish | component | infant | hidden. The matcher offers dishes only
        correction TEXT             -- NULL, or the method in food_corrections
    );
    CREATE TABLE food_nutrients (
        food_code TEXT NOT NULL REFERENCES foods(food_code),
        nutrient TEXT NOT NULL,
        per_100g REAL,
        per_serving REAL,
        PRIMARY KEY (food_code, nutrient)
    );
    CREATE TABLE food_synonyms (
        food_code TEXT NOT NULL REFERENCES foods(food_code),
        term TEXT NOT NULL,
        term_norm TEXT NOT NULL,
        kind TEXT NOT NULL          -- canonical | slash_alias | paren_alias | manual | usda | composite
    );
    CREATE INDEX idx_syn_norm ON food_synonyms(term_norm);
    CREATE TABLE food_corrections (  -- what a corrected row held before; see tools/row_fixes.csv
        food_code TEXT PRIMARY KEY REFERENCES foods(food_code),
        method TEXT NOT NULL,        -- fried:<class> | atwater:energy | atwater:macros
        detail TEXT NOT NULL,
        energy_kcal REAL, protein_g REAL, carb_g REAL, fat_g REAL, fibre_g REAL, freesugar_g REAL,
        cholesterol_mg REAL, serving_grams REAL, serving_energy_kcal REAL
    );
    CREATE TABLE food_portions (     -- per-food unit overrides (tools/portions.csv)
        food_code TEXT NOT NULL REFERENCES foods(food_code),
        unit TEXT NOT NULL,
        grams REAL NOT NULL,         -- grams in ONE unit
        note TEXT,
        PRIMARY KEY (food_code, unit)
    );
    CREATE TABLE food_tags (         -- tools/watch_tags.csv + fried corrections: salty | fried (chunk 44)
        food_code TEXT NOT NULL REFERENCES foods(food_code),
        tag TEXT NOT NULL,
        PRIMARY KEY (food_code, tag)
    );
    CREATE TABLE composite_parts (   -- tools/composites.csv; one serving of the composite
        composite_code TEXT NOT NULL REFERENCES foods(food_code),
        seq INTEGER NOT NULL,
        part_code TEXT NOT NULL REFERENCES foods(food_code),
        quantity REAL NOT NULL,
        unit TEXT NOT NULL,
        PRIMARY KEY (composite_code, seq)
    );
    CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT);
'''


WATCH_TAGS = {'salty', 'fried'}


def add_watch_tags(db, rules):
    """Tag dishes salty or fried (chunk 44): every fried-corrected row, then tools/watch_tags.csv's name patterns."""
    db.execute("INSERT INTO food_tags SELECT food_code, 'fried' FROM foods WHERE correction LIKE 'fried:%'")
    for r in rules:
        if r['tag'] not in WATCH_TAGS:
            sys.exit(f'watch_tags.csv: unknown tag {r["tag"]!r} (one of {sorted(WATCH_TAGS)})')
        excepts = [e for e in r['except'].split(';') if e]
        for (code, name) in db.execute("SELECT food_code, name FROM foods WHERE role = 'dish' AND lower(name) LIKE ?",
                                       (r['pattern'],)).fetchall():
            if any(db.execute('SELECT ? LIKE ?', (name.lower(), e)).fetchone()[0] for e in excepts):
                continue
            db.execute('INSERT OR IGNORE INTO food_tags VALUES (?, ?)', (code, r['tag']))
    return db.execute('SELECT count(*) FROM food_tags').fetchone()[0]


def build(xlsx, db_path, usda_zip):
    rows = read_xlsx(xlsx)
    staples, fixes = read_csv('usda_staples.csv'), read_csv('row_fixes.csv')
    classes = {c['class']: c for c in read_csv('fried_classes.csv')}
    portions, composites = read_csv('portions.csv'), read_csv('composites.csv')

    ids = {s['fdc_id'] for s in staples} | {c['fdc_id'] for c in classes.values()} | \
          {p['food_code'][5:] for p in portions if p['food_code'].startswith('USDA:')}
    usda = Usda(usda_zip, ids)
    for c in classes.values():
        if usda.desc[c['fdc_id']] != c['usda_description']:
            sys.exit(f'fried_classes.csv: {c["fdc_id"]} is {usda.desc[c["fdc_id"]]!r}, not {c["usda_description"]!r}')

    names = {r['food_code'].strip(): r['food_name'].strip() for r in rows}
    renames = {}
    for f in fixes:
        if f['food_code'].startswith('USDA:'):
            continue
        if f['food_code'] not in names:
            sys.exit(f'row_fixes.csv: unknown food_code {f["food_code"]!r}')
        if names[f['food_code']] != f['name']:
            sys.exit(f'row_fixes.csv: {f["food_code"]} is {names[f["food_code"]]!r}, not {f["name"]!r}')
        if f['fix'] == 'rename':
            renames[f['food_code']] = f['arg']

    # Build beside the target and swap in only on success: a failed build must never leave the
    # app's asset empty (it did once, on a bad manual synonym).
    tmp_path = db_path + '.tmp'
    if os.path.exists(tmp_path):
        os.remove(tmp_path)
    db = sqlite3.connect(tmp_path)
    db.executescript(SCHEMA)

    micro = [h for h in rows[0] if h not in META and h not in HEADLINE
             and not h.startswith('unit_serving_')]
    original_fat = {}
    for r in rows:
        code = r['food_code'].strip()
        name = renames.get(code, r['food_name'].strip())
        per100 = [num(r[h]) for h in HEADLINE]
        serv = [num(r.get('unit_serving_' + h)) for h in HEADLINE]
        grams = None
        if per100[0] and serv[0]:
            grams = round(serv[0] / per100[0] * 100, 1)
        insert_food(db, code, name, 'INDB-2024.11', r['primarysource'].strip() or None,
                    r['servings_unit'].strip() or None, grams, per100, serv)
        original_fat[code] = per100[3]
        for h in micro:
            a, b = num(r[h]), num(r.get('unit_serving_' + h))
            if a is not None or b is not None:
                db.execute('INSERT INTO food_nutrients VALUES (?,?,?,?)', (code, h, a, b))
        for term, key, kind in synonyms(name):
            db.execute('INSERT INTO food_synonyms VALUES (?,?,?,?)', (code, term, key, kind))

    usda_n = ingest_usda(db, usda, staples)
    apply_row_fixes(db, fixes, classes, usda, original_fat)
    apply_cholesterol_gaps(db, read_csv('cholesterol_gaps.csv'))
    add_portions(db, portions, usda)
    composite_n = add_composites(db, composites)
    tags_n = add_watch_tags(db, read_csv('watch_tags.csv'))

    # Last, so a manual name can point at a USDA staple or a composite too.
    manual = 0
    codes = {c for (c,) in db.execute('SELECT food_code FROM foods')}
    for row in read_csv('manual_synonyms.csv'):
        code, term = row['food_code'].strip(), row['term'].strip()
        if code not in codes:
            sys.exit(f'manual_synonyms.csv: unknown food_code {code!r} for {term!r}')
        db.execute('INSERT INTO food_synonyms VALUES (?,?,?,?)', (code, term, norm(term), 'manual'))
        manual += 1

    db.executemany('INSERT INTO meta VALUES (?,?)', [
        ('source', os.path.basename(xlsx)),
        ('usda_staples', str(usda_n)),
        ('built', datetime.date.today().isoformat()),
        ('indb_foods', str(len(rows))),
        ('manual_synonyms', str(manual)),
        ('composites', str(composite_n)),
        ('watch_tags', str(tags_n)),
    ])
    db.commit()
    audit = write_audit(db)
    db.execute('VACUUM')
    db.close()
    os.replace(tmp_path, db_path)
    print(f'fried corrections {audit[0]}, atwater corrections {audit[1]}, still worth a look {audit[2]} '
          f'(evals/db-audit.md)')


if __name__ == '__main__':
    args = sys.argv[1:]
    if '--usda' not in args:
        sys.exit(__doc__)
    i = args.index('--usda')
    usda_zip = args[i + 1]
    del args[i:i + 2]
    xlsx, out = args
    build(xlsx, out, usda_zip)
    print(f'wrote {out}')
