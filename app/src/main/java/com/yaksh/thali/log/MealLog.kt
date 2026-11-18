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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The user's food log: `thali-log.db`, the one database the app writes. Lives in the normal
 * databases directory, so Android auto-backup covers it (the food database deliberately isn't).
 *
 * Also holds the user's own foods ([MyFood]), which [com.yaksh.thali.food.FoodDatabase] merges in.
 *
 * **Main-safe**, like [com.yaksh.thali.food.FoodDatabase]: every read and write hops to [io].
 * The schema is [LogSchema]; never drop user data.
 */
class MealLog(context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) : MyFoodSource {

    private val app = context.applicationContext
    private val helper = Helper(app)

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

    fun day(day: LocalDate): Flow<List<LogEntry>> =
        writes.map { query("day = ?", arrayOf(day.toString())) }.flowOn(io)

    /** Every entry from [from] to [to], both included: the calendar's month. ISO dates sort as text. */
    fun range(from: LocalDate, to: LocalDate): Flow<List<LogEntry>> =
        writes.map { query("day BETWEEN ? AND ?", arrayOf(from.toString(), to.toString())) }.flowOn(io)

    /** The first day anything was logged; null on an empty log. Days before it weren't missed. */
    fun firstDay(): Flow<LocalDate?> = writes.map {
        helper.readableDatabase.rawQuery("SELECT MIN(day) FROM $TABLE", null).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) LocalDate.parse(c.getString(0)) else null
        }
    }.flowOn(io)

    /** Returns the new ids, in order. One transaction: a meal is saved whole or not at all. */
    suspend fun add(entries: List<LogEntry>): List<Long> = withContext(io) {
        val db = helper.writableDatabase
        db.beginTransaction()
        val ids = try {
            entries.map { db.insertOrThrow(TABLE, null, it.values()) }.also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
        writes.value++
        ids
    }

    /** Rewrites one entry in place (item sheet edits). */
    suspend fun update(entry: LogEntry) = withContext(io) {
        helper.writableDatabase.update(TABLE, entry.values(), "id = ?", arrayOf(entry.id.toString()))
        writes.value++
    }

    suspend fun delete(ids: List<Long>) = withContext(io) {
        if (ids.isEmpty()) return@withContext
        helper.writableDatabase.delete(TABLE, "id IN (${ids.joinToString(",")})", null)
        writes.value++
    }

    // ---- Weigh-ins ----

    /** Every weigh-in, oldest first. A few hundred rows at most, so History reads them all. */
    fun weights(): Flow<List<WeightEntry>> = weightWrites.map {
        helper.readableDatabase.query(WEIGHTS, arrayOf("day", "kg"), null, null, null, null, "day").use { c ->
            buildList { while (c.moveToNext()) add(WeightEntry(LocalDate.parse(c.getString(0)), c.getDouble(1))) }
        }
    }.flowOn(io)

    /** Replaces [day]'s weigh-in, if it had one. */
    suspend fun setWeight(day: LocalDate, kg: Double) = withContext(io) {
        val values = ContentValues().apply {
            put("day", day.toString())
            put("kg", kg)
            put("logged_at", LocalDateTime.now().toString())
        }
        helper.writableDatabase.insertWithOnConflict(WEIGHTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        weightWrites.value++
    }

    suspend fun deleteWeight(day: LocalDate) = withContext(io) {
        helper.writableDatabase.delete(WEIGHTS, "day = ?", arrayOf(day.toString()))
        weightWrites.value++
    }

    // ---- Backup (chunk 33) ----

    /** Every entry, oldest first: the CSV export. */
    suspend fun allEntries(): List<LogEntry> = withContext(io) { query("1 = 1", emptyArray()) }

    suspend fun allWater(): Map<LocalDate, Double> = withContext(io) {
        helper.readableDatabase.rawQuery("SELECT day, ml FROM $WATER", null).use { c ->
            buildMap { while (c.moveToNext()) put(LocalDate.parse(c.getString(0)), c.getDouble(1)) }
        }
    }

    /** A consistent copy of the whole log DB at [to] (which must not exist): what a backup carries. */
    suspend fun snapshot(to: File): Int = withContext(io) {
        val db = helper.writableDatabase
        if (Build.VERSION.SDK_INT >= 30) {
            db.execSQL("VACUUM INTO ?", arrayOf(to.path))
        } else {
            // Older SQLite has no VACUUM INTO; a transaction holds writers off while the file is copied.
            db.beginTransaction()
            try { app.getDatabasePath(NAME).copyTo(to) } finally { db.endTransaction() }
        }
        DatabaseUtils.queryNumEntries(db, TABLE).toInt()
    }

    /**
     * Replaces the whole log with [from] (a checked backup copy, see [com.yaksh.thali.backup.BackupService]).
     * Closed first; reopening upgrades an older backup through [LogSchema]. Every flow re-reads.
     */
    suspend fun replaceWith(from: File) = withContext(io) {
        helper.close()
        val path = app.getDatabasePath(NAME)
        from.copyTo(path, overwrite = true)
        listOf("-journal", "-wal", "-shm").forEach { File(path.path + it).delete() }
        helper.writableDatabase   // upgrade now, not on the first screen's read
        writes.value++
        foodWrites.value++
        weightWrites.value++
        waterWrites.value++
    }

    // ---- Water ----

    /** Ml drunk on [day]; 0 when none logged. */
    fun water(day: LocalDate): Flow<Double> = waterWrites.map {
        helper.readableDatabase.rawQuery("SELECT ml FROM $WATER WHERE day = ?", arrayOf(day.toString())).use { c ->
            if (c.moveToFirst()) c.getDouble(0) else 0.0
        }
    }.flowOn(io)

    /** Ml per day from [from] to [to], both included; days with none are absent. */
    fun waterRange(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, Double>> = waterWrites.map {
        helper.readableDatabase.rawQuery(
            "SELECT day, ml FROM $WATER WHERE day BETWEEN ? AND ?", arrayOf(from.toString(), to.toString()),
        ).use { c -> buildMap { while (c.moveToNext()) put(LocalDate.parse(c.getString(0)), c.getDouble(1)) } }
    }.flowOn(io)

    /** Adds [ml] to [day] (negative takes some off); never below 0, and a day back at 0 has no row. */
    suspend fun addWater(day: LocalDate, ml: Double) = withContext(io) {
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
        waterWrites.value++
    }

    // ---- The user's own foods ----

    override val myFoodsVersion get() = foodWrites.value

    override suspend fun myFoods(): List<MyFood> = withContext(io) { queryFoods() }

    /** For Settings → My foods: every food, by name. */
    fun myFoodList(): Flow<List<MyFood>> = foodWrites.map { queryFoods() }.flowOn(io)

    /** Inserts a new food (id 0) or rewrites an existing one; returns its id. */
    suspend fun saveMyFood(food: MyFood): Long = withContext(io) {
        val db = helper.writableDatabase
        val id = if (food.id == 0L) db.insertOrThrow(MY_FOODS, null, food.values())
        else food.id.also { db.update(MY_FOODS, food.values(), "id = ?", arrayOf(it.toString())) }
        foodWrites.value++
        id
    }

    /** Entries already logged with it keep their numbers: they're snapshots. */
    suspend fun deleteMyFood(id: Long) = withContext(io) {
        helper.writableDatabase.delete(MY_FOODS, "id = ?", arrayOf(id.toString()))
        foodWrites.value++
    }

    private fun queryFoods(): List<MyFood> =
        helper.readableDatabase.query(MY_FOODS, null, null, null, null, null, "name COLLATE NOCASE, id").use { c ->
            buildList { while (c.moveToNext()) add(c.myFood()) }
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

    private fun Cursor.myFood(): MyFood {
        fun col(name: String) = getColumnIndexOrThrow(name)
        fun dblOrNull(name: String) = col(name).let { if (isNull(it)) null else getDouble(it) }
        return MyFood(
            id = getLong(col("id")),
            name = getString(col("name")),
            per100g = Nutrients(
                getDouble(col("kcal")), getDouble(col("protein_g")), getDouble(col("carb_g")), getDouble(col("fat_g")),
                dblOrNull("free_sugar_g"), dblOrNull("fibre_g"), dblOrNull("cholesterol_mg"), dblOrNull("sat_fat_g"),
            ),
            servingUnit = getString(col("serving_unit")),
            servingGrams = dblOrNull("serving_grams"),
            source = getString(col("source")),
            created = LocalDate.parse(getString(col("created"))),
            recipe = Recipe.decode(col("recipe").let { if (isNull(it)) null else getString(it) }),
        )
    }

    private fun query(where: String, args: Array<String>): List<LogEntry> =
        helper.readableDatabase.query(TABLE, null, where, args, null, null, "logged_at, id").use { c ->
            buildList { while (c.moveToNext()) add(c.entry()) }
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

    private fun Cursor.entry(): LogEntry {
        fun str(col: String) = getString(getColumnIndexOrThrow(col))
        fun dbl(col: String) = getDouble(getColumnIndexOrThrow(col))
        fun dblOrNull(col: String) = getColumnIndexOrThrow(col).let { if (isNull(it)) null else getDouble(it) }
        return LogEntry(
            id = getLong(getColumnIndexOrThrow("id")),
            day = LocalDate.parse(str("day")),
            loggedAt = LocalDateTime.parse(str("logged_at")),
            foodCode = str("food_code"),
            foodName = str("food_name"),
            said = str("said"),
            quantity = dbl("quantity"),
            unit = str("unit"),
            sugar = str("sugar")?.let { Sugar.valueOf(it) },
            grams = dbl("grams"),
            nutrients = Nutrients(
                dbl("kcal"), dbl("protein_g"), dbl("carb_g"), dbl("fat_g"),
                dblOrNull("free_sugar_g"), dblOrNull("fibre_g"), dblOrNull("cholesterol_mg"), dblOrNull("sat_fat_g"),
            ),
            input = str("input"),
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
    }
}
