"""Fake log for screenshots on the Pixel_9 AVD: Aug 1 to Oct 22 2026, real foods from the food DB,
some unlogged and partial (breakfast-only) days, weekends heavier, and a target change on 1 Oct.
Never for the phone: it replaces the user's log.

    python3 -I tools/seed_emulator.py app/src/main/assets/thali-foods.db /tmp/x/thali-log.db
    adb push /tmp/x/thali-log.db /tmp/x/settings.xml /data/local/tmp/
    adb shell am force-stop com.yaksh.thali
    adb shell "run-as com.yaksh.thali sh -c 'mkdir -p databases shared_prefs && \
      cp /data/local/tmp/thali-log.db databases/ && cp /data/local/tmp/settings.xml shared_prefs/'"

Writes settings.xml next to the log. Wait for `adb shell pm list packages` to answer before installing:
right after boot the install reports Success and then vanishes.
"""
import sqlite3, random, re, sys, datetime as dt
foods_db, log_db = sys.argv[1], sys.argv[2]
f = sqlite3.connect(foods_db)
def food(pat):
    r = f.execute("select food_code,name,energy_kcal,protein_g,carb_g,fat_g,freesugar_g from foods where role='dish' and food_code not like 'CMP:%' and energy_kcal is not null and name like ? order by length(name) limit 1", (pat,)).fetchone()
    assert r, pat
    return r
# (pattern, quantity, unit, grams)
MORNING = [("Hot tea%", 1, "cup", 150), ("Vegetable poha", 1, "katori", 120), ("Idli", 3, "piece", 120),
           ("Potato parantha%", 1, "piece", 120), ("Masala dosa", 1, "piece", 160)]
LUNCH = [("Chapati/Roti", 3, "piece", 120), ("%dal%tadka%", 1, "katori", 150), ("Boiled rice%", 1, "katori", 150),
         ("Stuffed okra%", 1, "katori", 100), ("Kidney bean curry%", 1, "katori", 150)]
EVENING = [("Hot tea%", 1, "cup", 150), ("%samosa%", 1, "piece", 60), ("Paneer in butter sauce", 1, "katori", 150),
           ("Chapati/Roti", 2, "piece", 80), ("Mixed vegetable pulao", 1, "plate", 250), ("Banana", 1, "piece", 118)]
def label(n): return re.sub(r"(\w+)/\w+", r"\1", n).strip()
random.seed(7)
log = sqlite3.connect(log_db)
# Log schema VERSION 1 on purpose (app is at 2, log/LogSchema.kt): the app then runs its upgrade on
# the seeded log, which exercises the migration. user_version stops SQLiteOpenHelper re-creating it.
log.executescript("""
DROP TABLE IF EXISTS entries;
CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, logged_at TEXT NOT NULL,
  food_code TEXT NOT NULL, food_name TEXT NOT NULL, said TEXT NOT NULL, quantity REAL NOT NULL, unit TEXT NOT NULL,
  sugar TEXT, grams REAL NOT NULL, kcal REAL NOT NULL, protein_g REAL NOT NULL, carb_g REAL NOT NULL,
  fat_g REAL NOT NULL, free_sugar_g REAL, input TEXT NOT NULL);
CREATE INDEX entries_day ON entries(day);
PRAGMA user_version = 1;
""")
d = dt.date(2026, 8, 1); end = dt.date(2026, 10, 22)
rows = 0
while d <= end:
    r = random.random()
    if r < 0.12: d += dt.timedelta(days=1); continue          # unlogged
    partial = r < 0.24
    slots = [("08:30", MORNING, 2)] + ([] if partial else [("13:30", LUNCH, 2), ("20:00", EVENING, 2)])
    if d == end: slots = [("08:30", MORNING, 2), ("13:30", LUNCH, 2)]
    if d.weekday() >= 5 and not partial: slots[-1] = ("20:00", EVENING, 3)   # weekends run higher
    for time, menu, n in slots:
        for pat, q, unit, g in random.sample(menu, n):
            code, name, kcal, p, c, fat, sug = food(pat)
            k = g / 100
            log.execute("insert into entries(day,logged_at,food_code,food_name,said,quantity,unit,sugar,grams,kcal,protein_g,carb_g,fat_g,free_sugar_g,input) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                (d.isoformat(), f"{d.isoformat()}T{time}", code, label(name), label(name).lower(), q, unit, None, g,
                 kcal*k, p*k, c*k, fat*k, None if sug is None else sug*k, "[seed]"))
            rows += 1
    d += dt.timedelta(days=1)
log.commit(); print(rows, "entries")
import os
open(os.path.join(os.path.dirname(os.path.abspath(log_db)), "settings.xml"), "w").write(
    "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
    '    <int name="target_kcal" value="2000" />\n'
    '    <string name="target_history">1970-01-01=2200,2026-10-01=2000</string>\n'
    '    <string name="theme">SYSTEM</string>\n</map>\n')
