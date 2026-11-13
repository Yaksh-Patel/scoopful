"""A log DB for the Pixel_9 AVD from a CSV export (backup/LogCsv.kt) or tools/fake_log.py's output, so screens that
need weeks of meals (the next-meal card, chunk 37) can be looked at. The days are shifted so the log ends yesterday.
Never for the phone: it replaces the user's log. My foods aren't in a CSV, so MY: rows become INDB moong dal.

    python3 -I tools/seed_from_csv.py app/src/test/resources/suggest/fake-log.csv OUT_DIR
    then push OUT_DIR/thali-log.db and OUT_DIR/settings.xml as in tools/seed_emulator.py's header.

Schema version 1 on purpose, like seed_emulator.py: the app runs every upgrade on it.
"""
import csv, os, sqlite3, sys, datetime as dt

src, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)
rows = list(csv.DictReader(open(src, newline="")))
last = max(dt.date.fromisoformat(r["date"]) for r in rows)
shift = (dt.date.today() - dt.timedelta(days=1)) - last

path = os.path.join(out, "thali-log.db")
if os.path.exists(path):
    os.remove(path)
db = sqlite3.connect(path)
db.executescript("""
CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, logged_at TEXT NOT NULL,
  food_code TEXT NOT NULL, food_name TEXT NOT NULL, said TEXT NOT NULL, quantity REAL NOT NULL, unit TEXT NOT NULL,
  sugar TEXT, grams REAL NOT NULL, kcal REAL NOT NULL, protein_g REAL NOT NULL, carb_g REAL NOT NULL,
  fat_g REAL NOT NULL, free_sugar_g REAL, input TEXT NOT NULL);
CREATE INDEX entries_day ON entries(day);
PRAGMA user_version = 1;
""")
num = lambda s: float(s) if s else None
for r in rows:
    day = dt.date.fromisoformat(r["date"]) + shift
    t = dt.time.fromisoformat(r["time"])
    at = dt.datetime.combine(day + dt.timedelta(days=1) if t.hour < 4 else day, t)
    code, name = r["food_code"], r["food"]
    if code.startswith("MY:"):
        code, name = "ASC151", "Washed moong dal (Dhuli moong ki dal)"
    db.execute("insert into entries(day,logged_at,food_code,food_name,said,quantity,unit,sugar,grams,kcal,protein_g,"
               "carb_g,fat_g,free_sugar_g,input) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
               (day.isoformat(), at.isoformat(timespec="minutes"), code, name, r["said"], float(r["quantity"]), r["unit"],
                None, float(r["grams"]), num(r["kcal"]) or 0, num(r["protein_g"]) or 0, num(r["carbs_g"]) or 0,
                num(r["fat_g"]) or 0, num(r["free_sugar_g"]), r["typed"] or "[seed]"))
db.commit()
open(os.path.join(out, "settings.xml"), "w").write(
    "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
    '    <int name="target_kcal" value="2000" />\n'
    '    <string name="target_history">1970-01-01=2000</string>\n'
    '    <string name="protein_history">1970-01-01=60</string>\n'
    '    <string name="theme">SYSTEM</string>\n</map>\n')
print(len(rows), "entries, shifted", shift.days, "days, to", path)
