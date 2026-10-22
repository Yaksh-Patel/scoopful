package com.yaksh.thali.log

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.parse.Sugar
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The user's food log: `thali-log.db`, the one database the app writes. Lives in the normal
 * databases directory, so Android auto-backup covers it (the food database deliberately isn't).
 *
 * **Main-safe**, like [com.yaksh.thali.food.FoodDatabase]: every read and write hops to [io].
 * Schema changes bump [Helper.VERSION] and add a step to `onUpgrade`; never drop user data.
 */
class MealLog(context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) {

    private val helper = Helper(context.applicationContext)

    /** Bumped on every write; [day] re-queries on each bump. */
    private val writes = MutableStateFlow(0L)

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
            nutrients = Nutrients(dbl("kcal"), dbl("protein_g"), dbl("carb_g"), dbl("fat_g"), dblOrNull("free_sugar_g")),
            input = str("input"),
        )
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, "thali-log.db", null, VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            // logged_at is local wall-clock time (ISO), as the user lived it; day is fixed at save.
            db.execSQL(
                """
                CREATE TABLE $TABLE (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    day TEXT NOT NULL,
                    logged_at TEXT NOT NULL,
                    food_code TEXT NOT NULL,
                    food_name TEXT NOT NULL,
                    said TEXT NOT NULL,
                    quantity REAL NOT NULL,
                    unit TEXT NOT NULL,
                    sugar TEXT,
                    grams REAL NOT NULL,
                    kcal REAL NOT NULL,
                    protein_g REAL NOT NULL,
                    carb_g REAL NOT NULL,
                    fat_g REAL NOT NULL,
                    free_sugar_g REAL,
                    input TEXT NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX entries_day ON $TABLE(day)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // No migrations yet. Add `if (oldVersion < N)` steps here; never drop the table.
        }

        companion object {
            const val VERSION = 1
        }
    }

    private companion object {
        const val TABLE = "entries"
    }
}
