package com.yaksh.thali.log

import org.junit.Assert.assertEquals
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/** The log DB's migrations, run on real SQLite: a phone's log must come through every upgrade whole. */
class LogSchemaTest {

    private fun db(): Connection = DriverManager.getConnection("jdbc:sqlite::memory:")

    private fun Connection.exec(sql: String) = createStatement().use { it.execute(sql) }

    private fun Connection.rows(sql: String): List<List<Any?>> = createStatement().use { st ->
        st.executeQuery(sql).use { rs ->
            buildList { while (rs.next()) add((1..rs.metaData.columnCount).map { rs.getObject(it) }) }
        }
    }

    private fun Connection.schema() = rows("SELECT type, name, sql FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY name")

    /** Version 1 exactly as shipped in chunk 9 (and as tools/seed_emulator.py still writes it). */
    private fun Connection.version1() {
        exec(
            """CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, logged_at TEXT NOT NULL,
            food_code TEXT NOT NULL, food_name TEXT NOT NULL, said TEXT NOT NULL, quantity REAL NOT NULL, unit TEXT NOT NULL,
            sugar TEXT, grams REAL NOT NULL, kcal REAL NOT NULL, protein_g REAL NOT NULL, carb_g REAL NOT NULL,
            fat_g REAL NOT NULL, free_sugar_g REAL, input TEXT NOT NULL)""",
        )
        exec("CREATE INDEX entries_day ON entries(day)")
    }

    /** Version 2 as shipped in chunk 13: version 1 plus my_foods. */
    private fun Connection.version2() {
        version1()
        exec(
            """CREATE TABLE my_foods (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, kcal REAL NOT NULL,
            protein_g REAL NOT NULL, carb_g REAL NOT NULL, fat_g REAL NOT NULL, free_sugar_g REAL, serving_unit TEXT,
            serving_grams REAL, source TEXT NOT NULL, created TEXT NOT NULL)""",
        )
    }

    /** Version 3 as shipped in chunk 22: version 2 plus weights. */
    private fun Connection.version3() {
        version2()
        exec("CREATE TABLE weights (day TEXT PRIMARY KEY, kg REAL NOT NULL, logged_at TEXT NOT NULL)")
    }

    @Test
    fun `upgrading from version 1 keeps every entry and adds my_foods`() {
        db().use { c ->
            c.version1()
            c.exec(
                "INSERT INTO entries (day, logged_at, food_code, food_name, said, quantity, unit, sugar, grams, kcal, protein_g, " +
                    "carb_g, fat_g, free_sugar_g, input) VALUES ('2026-10-21', '2026-10-21T13:30', 'ASC113', 'Boiled rice', " +
                    "'chawal', 1, 'plate', NULL, 250, 290, 6, 63, 0.5, NULL, '1 plate chawal')",
            )
            val before = c.rows("SELECT * FROM entries")

            LogSchema.upgrade(1) { c.exec(it) }

            // Every v1 column as it was; the columns added since (fibre, cholesterol, saturated fat) are unknown.
            val after = c.rows("SELECT * FROM entries")
            assertEquals(before, after.map { it.take(before[0].size) })
            assertEquals(listOf(listOf(null, null, null)), after.map { it.drop(before[0].size) })
            c.exec(
                "INSERT INTO my_foods (name, kcal, protein_g, carb_g, fat_g, free_sugar_g, serving_unit, serving_grams, source, created) " +
                    "VALUES ('Chips', 500, 7, 50, 30, NULL, 'packet', 30, 'label', '2026-10-22')",
            )
            assertEquals(listOf(listOf<Any?>(1, "Chips")), c.rows("SELECT id, name FROM my_foods"))
        }
    }

    @Test
    fun `a fresh install has the same schema as an upgraded one`() {
        val fresh = db().use { c -> LogSchema.create { c.exec(it) }; c.schema() }
        val upgraded = db().use { c -> c.version1(); LogSchema.upgrade(1) { c.exec(it) }; c.schema() }
        // Same tables and indexes; the v1 DDL text here is reflowed, so compare names, then my_foods' SQL.
        assertEquals(fresh.map { it.take(2) }, upgraded.map { it.take(2) })
        assertEquals(fresh.single { it[1] == "my_foods" }, upgraded.single { it[1] == "my_foods" })
        assertEquals(fresh.single { it[1] == "weights" }, upgraded.single { it[1] == "weights" })
    }

    @Test
    fun `upgrading from version 2 keeps foods and adds weights, one per day`() {
        db().use { c ->
            c.version2()
            c.exec(
                "INSERT INTO my_foods (name, kcal, protein_g, carb_g, fat_g, source, created) VALUES ('x', 1, 0, 0, 0, 'label', '2026-10-22')",
            )

            LogSchema.upgrade(2) { c.exec(it) }

            assertEquals(listOf(listOf<Any?>(1, "x")), c.rows("SELECT id, name FROM my_foods"))
            // MealLog.setWeight writes with REPLACE: a second weigh-in the same day replaces the first.
            c.exec("INSERT OR REPLACE INTO weights (day, kg, logged_at) VALUES ('2026-10-24', 72.6, '2026-10-24T07:00')")
            c.exec("INSERT OR REPLACE INTO weights (day, kg, logged_at) VALUES ('2026-10-24', 72.2, '2026-10-24T08:00')")
            assertEquals(listOf(listOf<Any?>("2026-10-24", 72.2)), c.rows("SELECT day, kg FROM weights"))
        }
    }

    @Test
    fun `upgrading from version 3 leaves old numbers unknown, not zero`() {
        db().use { c ->
            c.version3()
            c.exec(
                "INSERT INTO entries (day, logged_at, food_code, food_name, said, quantity, unit, sugar, grams, kcal, protein_g, " +
                    "carb_g, fat_g, free_sugar_g, input) VALUES ('2026-10-21', '2026-10-21T13:30', 'ASC096', 'Chapati', " +
                    "'roti', 2, 'piece', NULL, 72, 210, 6, 33, 5, NULL, '2 roti')",
            )
            c.exec("INSERT INTO my_foods (name, kcal, protein_g, carb_g, fat_g, source, created) VALUES ('x', 1, 0, 0, 0, 'label', '2026-10-22')")

            LogSchema.upgrade(3) { c.exec(it) }

            assertEquals(listOf(listOf<Any?>(210.0, null, null, null)), c.rows("SELECT kcal, fibre_g, cholesterol_mg, sat_fat_g FROM entries"))
            assertEquals(listOf(listOf<Any?>(null, null, null)), c.rows("SELECT fibre_g, cholesterol_mg, sat_fat_g FROM my_foods"))
        }
    }

    @Test
    fun `version 5 keeps one water row per day`() {
        db().use { c ->
            LogSchema.create { c.exec(it) }
            // MealLog.addWater writes with REPLACE, the day's total each time.
            c.exec("INSERT OR REPLACE INTO water (day, ml) VALUES ('2026-10-26', 250)")
            c.exec("INSERT OR REPLACE INTO water (day, ml) VALUES ('2026-10-26', 500)")
            assertEquals(listOf(listOf<Any?>("2026-10-26", 500.0)), c.rows("SELECT day, ml FROM water"))
        }
    }

    @Test
    fun `a deleted food's id is never reused`() {
        db().use { c ->
            LogSchema.create { c.exec(it) }
            fun add() = c.exec(
                "INSERT INTO my_foods (name, kcal, protein_g, carb_g, fat_g, source, created) VALUES ('x', 1, 0, 0, 0, 'label', '2026-10-22')",
            )
            add(); add()
            c.exec("DELETE FROM my_foods WHERE id = 2")
            add()
            // MY:2 may still be in the log and in choice memory: it must not name a new food.
            assertEquals(listOf(1, 3), c.rows("SELECT id FROM my_foods ORDER BY id").map { it[0] })
        }
    }
}
