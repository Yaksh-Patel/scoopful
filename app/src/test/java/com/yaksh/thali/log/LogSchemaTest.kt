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

            assertEquals(before, c.rows("SELECT * FROM entries"))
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
