package com.yaksh.thali.log

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.database.Cursor
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.yaksh.thali.food.MyFood
import com.yaksh.thali.food.MyFoodSource
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.food.Recipe
import com.yaksh.thali.parse.Sugar
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

/**
 * The user's food log: `thali-log.db`, the one database the app writes. Lives in the normal
 * databases directory, so Android auto-backup covers it (the food database deliberately isn't).
 *
 * Also holds the user's own foods ([MyFood]), which [com.yaksh.thali.food.FoodDatabase] merges in.
 *
 * **Main-safe**, like [com.yaksh.thali.food.FoodDatabase]: every read and write hops to [io].
 * The schema is [LogSchema]; never drop user data.
 *
 * Every DB touch holds [lock]'s read side (SQLite itself orders reads and writes); a restore holds
 * the write side, so nothing reads or writes a file mid-swap. Never held across a suspension.
 *
 * Keyed by explicit log days: nothing here works out "today", so the 04:00 boundary ([Days.logDay])
 * stays with the callers, and a new day is simply a new key.
 */
class MealLog(context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) : MyFoodSource {

    private val app = context.applicationContext

    /** Opened on first use (always on [io]), after putting back a log a cut-off restore left aside. */
    private val helper by lazy {
        LogRestore.recover(app.getDatabasePath(NAME))
        Helper(app)
    }

    private val lock = ReentrantReadWriteLock()

    /** The shared queries' home; MealLog lives as long as the process ([com.yaksh.thali.AppGraph]). */
    private val scope = CoroutineScope(SupervisorJob() + io)

    /** Bumped on every entry write; [day] re-queries on each bump. */
    private val writes = MutableStateFlow(0L)

    /** Changes on every entry write: the home-screen widget redraws on it. */
    val entryWrites: StateFlow<Long> get() = writes

    /** Bumped on every write to the user's foods. */
    private val foodWrites = MutableStateFlow(0L)

    /** Bumped on every weigh-in written or removed. */
    private val weightWrites = MutableStateFlow(0L)

    /** Bumped on every change to water drunk. */
    private val waterWrites = MutableStateFlow(0L)

    /** Changes with every glass added or taken off: the widget shows water too. */
    val waterChanges: StateFlow<Long> get() = waterWrites

    // One query per key for everyone watching it (Today holds the same day several times over).
    private val days = KeyedShare(scope, writes) { d: LocalDate -> query("day = ?", arrayOf(d.toString())) }
    private val ranges = KeyedShare(scope, writes) { r: Pair<LocalDate, LocalDate> ->
        query("day BETWEEN ? AND ?", arrayOf(r.first.toString(), r.second.toString()))
    }
    private val firstDays = KeyedShare(scope, writes) { _: Unit ->
        lock.read {
            helper.readableDatabase.rawQuery("SELECT MIN(day) FROM $TABLE", null).use { c ->
                if (c.moveToFirst() && !c.isNull(0)) LocalDate.parse(c.getString(0)) else null
            }
        }
    }
    private val waterDays = KeyedShare(scope, waterWrites) { d: LocalDate ->
        lock.read {
            helper.readableDatabase.rawQuery("SELECT ml FROM $WATER WHERE day = ?", arrayOf(d.toString())).use { c ->
                if (c.moveToFirst()) c.getDouble(0) else 0.0
            }
        }
    }
    private val waterRanges = KeyedShare(scope, waterWrites) { r: Pair<LocalDate, LocalDate> ->
        lock.read {
            helper.readableDatabase.rawQuery(
                "SELECT day, ml FROM $WATER WHERE day BETWEEN ? AND ?", arrayOf(r.first.toString(), r.second.toString()),
            ).use { c -> buildMap { while (c.moveToNext()) put(LocalDate.parse(c.getString(0)), c.getDouble(1)) } }
        }
    }

    /** Never misses a bump when two writes land together (a plain `value++` can). */
    private fun MutableStateFlow<Long>.bump() = this.update { it + 1 }

    fun day(day: LocalDate): Flow<List<LogEntry>> = days[day]

    /** Every entry from [from] to [to], both included: the calendar's month. ISO dates sort as text. */
    fun range(from: LocalDate, to: LocalDate): Flow<List<LogEntry>> = ranges[from to to]

    /** The first day anything was logged; null on an empty log. Days before it weren't missed. */
    fun firstDay(): Flow<LocalDate?> = firstDays[Unit]

    /** Returns the new ids, in order. One transaction: a meal is saved whole or not at all. */
    suspend fun add(entries: List<LogEntry>): List<Long> = withContext(io) {
        val ids = lock.read {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                entries.map { db.insertOrThrow(TABLE, null, it.values()) }.also { db.setTransactionSuccessful() }
            } finally {
                db.endTransaction()
            }
        }
        writes.bump()
        ids
    }

    /** Rewrites one entry in place (item sheet edits). */
    suspend fun update(entry: LogEntry) = withContext(io) {
        lock.read { helper.writableDatabase.update(TABLE, entry.values(), "id = ?", arrayOf(entry.id.toString())) }
        writes.bump()
    }

    suspend fun delete(ids: List<Long>) = withContext(io) {
        if (ids.isEmpty()) return@withContext
        lock.read { helper.writableDatabase.delete(TABLE, "id IN (${ids.joinToString(",")})", null) }
        writes.bump()
    }

    // ---- Weigh-ins ----

    /** Every weigh-in, oldest first. A few hundred rows at most, so History reads them all. */
    fun weights(): Flow<List<WeightEntry>> = weightWrites.map {
        lock.read {
            helper.readableDatabase.query(WEIGHTS, arrayOf("day", "kg"), null, null, null, null, "day").use { c ->
                buildList { while (c.moveToNext()) add(WeightEntry(LocalDate.parse(c.getString(0)), c.getDouble(1))) }
            }
        }
    }.flowOn(io)

    /** Replaces [day]'s weigh-in, if it had one. */
    suspend fun setWeight(day: LocalDate, kg: Double) = withContext(io) {
        val values = ContentValues().apply {
            put("day", day.toString())
            put("kg", kg)
            put("logged_at", LocalDateTime.now().toString())
        }
        lock.read { helper.writableDatabase.insertWithOnConflict(WEIGHTS, null, values, SQLiteDatabase.CONFLICT_REPLACE) }
        weightWrites.bump()
    }

    suspend fun deleteWeight(day: LocalDate) = withContext(io) {
        lock.read { helper.writableDatabase.delete(WEIGHTS, "day = ?", arrayOf(day.toString())) }
        weightWrites.bump()
    }

    // ---- Backup (chunk 33) ----

    /** Every entry, oldest first: the CSV export. */
    suspend fun allEntries(): List<LogEntry> = withContext(io) { query("1 = 1", emptyArray()) }

    suspend fun allWater(): Map<LocalDate, Double> = withContext(io) {
        lock.read {
            helper.readableDatabase.rawQuery("SELECT day, ml FROM $WATER", null).use { c ->
                buildMap { while (c.moveToNext()) put(LocalDate.parse(c.getString(0)), c.getDouble(1)) }
            }
        }
    }

    /** A consistent copy of the whole log DB at [to] (which must not exist): what a backup carries. */
    suspend fun snapshot(to: File): Int = withContext(io) {
        if (Build.VERSION.SDK_INT >= 30) {
            lock.read {
                val db = helper.writableDatabase
                db.execSQL("VACUUM INTO ?", arrayOf(to.path))
                DatabaseUtils.queryNumEntries(db, TABLE).toInt()
            }
        } else {
            // Older SQLite has no VACUUM INTO, so the file is copied. The write side holds every reader and
            // writer off; the checkpoint first moves saves still in the WAL (Android 9+) into the file.
            lock.write {
                val db = helper.writableDatabase
                db.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() }
                app.getDatabasePath(NAME).copyTo(to)
                DatabaseUtils.queryNumEntries(db, TABLE).toInt()
            }
        }
    }

    /**
     * Replaces the whole log with [from] (a checked backup copy, see [com.yaksh.thali.backup.BackupService]).
     * Checked again and swapped in by [LogRestore] with every reader and writer held off; reopening
     * upgrades an older backup through [LogSchema]. Throws [LogRestore.Failed] with the log unchanged.
     * Every flow re-reads either way.
     */
    suspend fun replaceWith(from: File) = withContext(io) {
        try {
            lock.write {
                LogRestore.swap(
                    incoming = from,
                    live = app.getDatabasePath(NAME),
                    inspect = { inspect(it) },
                    open = { DatabaseUtils.queryNumEntries(helper.writableDatabase, TABLE) },   // upgrades now, not on the first screen's read
                    close = { helper.close() },
                )
            }
        } finally {
            writes.bump()
            foodWrites.bump()
            weightWrites.bump()
            waterWrites.bump()
        }
    }

    /** What a backup's DB holds, read without changing it. Throws on a file SQLite can't read. */
    private fun inspect(file: File): LogRestore.Info =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
            val tables = d.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                buildSet { while (c.moveToNext()) add(c.getString(0)) }
            }
            val intact = d.rawQuery("PRAGMA quick_check", null).use { c -> c.moveToFirst() && c.getString(0) == "ok" }
            val entries = if (TABLE in tables) DatabaseUtils.queryNumEntries(d, TABLE) else -1L
            LogRestore.Info(d.version, tables, entries, intact)
        }

    // ---- Water ----

    /** Ml drunk on [day]; 0 when none logged. */
    fun water(day: LocalDate): Flow<Double> = waterDays[day]

    /** Ml per day from [from] to [to], both included; days with none are absent. */
    fun waterRange(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, Double>> = waterRanges[from to to]

    /** Adds [ml] to [day] (negative takes some off); never below 0, and a day back at 0 has no row. */
    suspend fun addWater(day: LocalDate, ml: Double) = withContext(io) {
        lock.read {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                val now = db.rawQuery("SELECT ml FROM $WATER WHERE day = ?", arrayOf(day.toString())).use { c ->
                    if (c.moveToFirst()) c.getDouble(0) else 0.0
                }
                val next = Water.add(now, ml)
                if (next <= 0.0) db.delete(WATER, "day = ?", arrayOf(day.toString()))
                else db.insertWithOnConflict(WATER, null, ContentValues().apply { put("day", day.toString()); put("ml", next) }, SQLiteDatabase.CONFLICT_REPLACE)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        waterWrites.bump()
    }

    // ---- The user's own foods ----

    override val myFoodsVersion get() = foodWrites.value

    override suspend fun myFoods(): List<MyFood> = withContext(io) { queryFoods() }

    /** For Settings → My foods: every food, by name. */
    fun myFoodList(): Flow<List<MyFood>> = foodWrites.map { queryFoods() }.flowOn(io)

    /** Inserts a new food (id 0) or rewrites an existing one; returns its id. */
    suspend fun saveMyFood(food: MyFood): Long = withContext(io) {
        val id = lock.read {
            val db = helper.writableDatabase
            if (food.id == 0L) db.insertOrThrow(MY_FOODS, null, food.values())
            else food.id.also { db.update(MY_FOODS, food.values(), "id = ?", arrayOf(it.toString())) }
        }
        foodWrites.bump()
        id
    }

    /** Entries already logged with it keep their numbers: they're snapshots. */
    suspend fun deleteMyFood(id: Long) = withContext(io) {
        lock.read { helper.writableDatabase.delete(MY_FOODS, "id = ?", arrayOf(id.toString())) }
        foodWrites.bump()
    }

    private fun queryFoods(): List<MyFood> = lock.read {
        helper.readableDatabase.query(MY_FOODS, FOOD_COLUMNS, null, null, null, null, "name COLLATE NOCASE, id").use { c ->
            val cols = FoodColumns(c)
            buildList { while (c.moveToNext()) add(c.myFood(cols)) }
        }
    }

    private fun MyFood.values() = ContentValues().apply {
        put("name", name)
        put("kcal", per100g.kcal)
        put("protein_g", per100g.proteinG)
        put("carb_g", per100g.carbG)
        put("fat_g", per100g.fatG)
        put("free_sugar_g", per100g.freeSugarG)
        put("fibre_g", per100g.fibreG)
        put("cholesterol_mg", per100g.cholesterolMg)
        put("sat_fat_g", per100g.satFatG)
        put("serving_unit", servingUnit)
        put("serving_grams", servingGrams)
        put("source", source)
        put("created", created.toString())
        put("recipe", recipe?.encode())
    }

    /** [FOOD_COLUMNS]' positions, looked up once per cursor rather than once per row. */
    private class FoodColumns(c: Cursor) {
        val id = c.getColumnIndexOrThrow("id")
        val name = c.getColumnIndexOrThrow("name")
        val kcal = c.getColumnIndexOrThrow("kcal")
        val protein = c.getColumnIndexOrThrow("protein_g")
        val carb = c.getColumnIndexOrThrow("carb_g")
        val fat = c.getColumnIndexOrThrow("fat_g")
        val freeSugar = c.getColumnIndexOrThrow("free_sugar_g")
        val fibre = c.getColumnIndexOrThrow("fibre_g")
        val cholesterol = c.getColumnIndexOrThrow("cholesterol_mg")
        val satFat = c.getColumnIndexOrThrow("sat_fat_g")
        val servingUnit = c.getColumnIndexOrThrow("serving_unit")
        val servingGrams = c.getColumnIndexOrThrow("serving_grams")
        val source = c.getColumnIndexOrThrow("source")
        val created = c.getColumnIndexOrThrow("created")
        val recipe = c.getColumnIndexOrThrow("recipe")
    }

    private fun Cursor.myFood(k: FoodColumns): MyFood {
        fun dblOrNull(i: Int) = if (isNull(i)) null else getDouble(i)
        return MyFood(
            id = getLong(k.id),
            name = getString(k.name),
            per100g = Nutrients(
                getDouble(k.kcal), getDouble(k.protein), getDouble(k.carb), getDouble(k.fat),
                dblOrNull(k.freeSugar), dblOrNull(k.fibre), dblOrNull(k.cholesterol), dblOrNull(k.satFat),
            ),
            servingUnit = getString(k.servingUnit),
            servingGrams = dblOrNull(k.servingGrams),
            source = getString(k.source),
            created = LocalDate.parse(getString(k.created)),
            recipe = Recipe.decode(if (isNull(k.recipe)) null else getString(k.recipe)),
        )
    }

    private fun query(where: String, args: Array<String>): List<LogEntry> = lock.read {
        helper.readableDatabase.query(TABLE, ENTRY_COLUMNS, where, args, null, null, "logged_at, id").use { c ->
            val cols = EntryColumns(c)
            buildList { while (c.moveToNext()) add(c.entry(cols)) }
        }
    }

    private fun LogEntry.values() = ContentValues().apply {
        put("day", day.toString())
        put("logged_at", loggedAt.toString())
        put("food_code", foodCode)
        put("food_name", foodName)
        put("said", said)
        put("quantity", quantity)
        put("unit", unit)
        put("sugar", sugar?.name)
        put("grams", grams)
        put("kcal", nutrients.kcal)
        put("protein_g", nutrients.proteinG)
        put("carb_g", nutrients.carbG)
        put("fat_g", nutrients.fatG)
        put("free_sugar_g", nutrients.freeSugarG)
        put("fibre_g", nutrients.fibreG)
        put("cholesterol_mg", nutrients.cholesterolMg)
        put("sat_fat_g", nutrients.satFatG)
        put("input", input)
    }

    /** [ENTRY_COLUMNS]' positions, looked up once per cursor rather than once per row. */
    private class EntryColumns(c: Cursor) {
        val id = c.getColumnIndexOrThrow("id")
        val day = c.getColumnIndexOrThrow("day")
        val loggedAt = c.getColumnIndexOrThrow("logged_at")
        val foodCode = c.getColumnIndexOrThrow("food_code")
        val foodName = c.getColumnIndexOrThrow("food_name")
        val said = c.getColumnIndexOrThrow("said")
        val quantity = c.getColumnIndexOrThrow("quantity")
        val unit = c.getColumnIndexOrThrow("unit")
        val sugar = c.getColumnIndexOrThrow("sugar")
        val grams = c.getColumnIndexOrThrow("grams")
        val kcal = c.getColumnIndexOrThrow("kcal")
        val protein = c.getColumnIndexOrThrow("protein_g")
        val carb = c.getColumnIndexOrThrow("carb_g")
        val fat = c.getColumnIndexOrThrow("fat_g")
        val freeSugar = c.getColumnIndexOrThrow("free_sugar_g")
        val fibre = c.getColumnIndexOrThrow("fibre_g")
        val cholesterol = c.getColumnIndexOrThrow("cholesterol_mg")
        val satFat = c.getColumnIndexOrThrow("sat_fat_g")
        val input = c.getColumnIndexOrThrow("input")
    }

    private fun Cursor.entry(k: EntryColumns): LogEntry {
        fun dblOrNull(i: Int) = if (isNull(i)) null else getDouble(i)
        return LogEntry(
            id = getLong(k.id),
            day = LocalDate.parse(getString(k.day)),
            loggedAt = LocalDateTime.parse(getString(k.loggedAt)),
            foodCode = getString(k.foodCode),
            foodName = getString(k.foodName),
            said = getString(k.said),
            quantity = getDouble(k.quantity),
            unit = getString(k.unit),
            sugar = getString(k.sugar)?.let { Sugar.valueOf(it) },
            grams = getDouble(k.grams),
            nutrients = Nutrients(
                getDouble(k.kcal), getDouble(k.protein), getDouble(k.carb), getDouble(k.fat),
                dblOrNull(k.freeSugar), dblOrNull(k.fibre), dblOrNull(k.cholesterol), dblOrNull(k.satFat),
            ),
            input = getString(k.input),
        )
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, NAME, null, LogSchema.VERSION) {
        override fun onCreate(db: SQLiteDatabase) = LogSchema.create(db::execSQL)

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) =
            LogSchema.upgrade(oldVersion, db::execSQL)
    }

    companion object {
        const val NAME = "thali-log.db"
        private const val TABLE = LogSchema.ENTRIES
        private const val MY_FOODS = LogSchema.MY_FOODS
        private const val WEIGHTS = LogSchema.WEIGHTS
        private const val WATER = LogSchema.WATER

        /** Only what [LogEntry] reads, rather than every column. */
        private val ENTRY_COLUMNS = arrayOf(
            "id", "day", "logged_at", "food_code", "food_name", "said", "quantity", "unit", "sugar", "grams",
            "kcal", "protein_g", "carb_g", "fat_g", "free_sugar_g", "fibre_g", "cholesterol_mg", "sat_fat_g", "input",
        )
        private val FOOD_COLUMNS = arrayOf(
            "id", "name", "kcal", "protein_g", "carb_g", "fat_g", "free_sugar_g", "fibre_g", "cholesterol_mg",
            "sat_fat_g", "serving_unit", "serving_grams", "source", "created", "recipe",
        )
    }
}
