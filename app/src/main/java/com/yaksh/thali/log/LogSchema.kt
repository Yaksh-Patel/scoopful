package com.yaksh.thali.log

/**
 * The log DB's schema as plain SQL, so migrations run in JVM tests on sqlite-jdbc (LogSchemaTest)
 * exactly as [MealLog] runs them on the phone.
 *
 * A fresh install runs version 1 and then every upgrade step, so it can't differ from a phone that
 * upgraded. To change the schema: bump [VERSION] and add a step to [upgrade]. Never drop user data.
 */
object LogSchema {
    const val VERSION = 3

    const val ENTRIES = "entries"
    const val MY_FOODS = "my_foods"
    const val WEIGHTS = "weights"

    fun create(exec: (String) -> Unit) {
        V1.forEach(exec)
        upgrade(1, exec)
    }

    fun upgrade(from: Int, exec: (String) -> Unit) {
        if (from < 2) V2.forEach(exec)
        if (from < 3) V3.forEach(exec)
    }

    // logged_at is local wall-clock time (ISO), as the user lived it; day is fixed at save.
    private val V1 = listOf(
        """
        CREATE TABLE $ENTRIES (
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
        "CREATE INDEX entries_day ON $ENTRIES(day)",
    )

    // Chunk 13: the user's own foods (MyFood). Numbers per 100 g. AUTOINCREMENT so an id is never
    // reused: MY:<id> sits in entries and in choice memory.
    private val V2 = listOf(
        """
        CREATE TABLE $MY_FOODS (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            name TEXT NOT NULL,
            kcal REAL NOT NULL,
            protein_g REAL NOT NULL,
            carb_g REAL NOT NULL,
            fat_g REAL NOT NULL,
            free_sugar_g REAL,
            serving_unit TEXT,
            serving_grams REAL,
            source TEXT NOT NULL,
            created TEXT NOT NULL
        )
        """.trimIndent(),
    )

    // Chunk 22: weigh-ins, one per log day (a second the same day replaces the first).
    private val V3 = listOf(
        """
        CREATE TABLE $WEIGHTS (
            day TEXT PRIMARY KEY,
            kg REAL NOT NULL,
            logged_at TEXT NOT NULL
        )
        """.trimIndent(),
    )
}
