package com.yaksh.thali.log

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.sqlite.SQLiteConfig
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * The restore swap on real SQLite (sqlite-jdbc standing in for Android's): a bad backup or a failed
 * open must leave the user's log exactly as it was, and a good one must leave nothing else behind.
 */
class LogRestoreTest {

    @get:Rule val tmp = TemporaryFolder()

    private val dbDir by lazy { tmp.newFolder("databases") }
    private val cacheDir by lazy { tmp.newFolder("cache") }
    private val live by lazy { File(dbDir, "thali-log.db") }

    private fun connect(f: File): Connection = DriverManager.getConnection("jdbc:sqlite:${f.path}")

    private fun Connection.exec(vararg sql: String) = createStatement().use { st -> sql.forEach { st.execute(it) } }

    private fun Connection.long(sql: String): Long = createStatement().use { st -> st.executeQuery(sql).use { it.next(); it.getLong(1) } }

    private fun Connection.strings(sql: String): List<String> = createStatement().use { st ->
        st.executeQuery(sql).use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
    }

    private fun insert(foods: List<String>) = foods.map { food ->
        "INSERT INTO entries (day, logged_at, food_code, food_name, said, quantity, unit, sugar, grams, kcal, protein_g, " +
            "carb_g, fat_g, free_sugar_g, input) VALUES ('2026-10-21', '2026-10-21T13:30', 'X', '$food', '$food', 1, " +
            "'plate', NULL, 100, 100, 1, 1, 1, NULL, '$food')"
    }.toTypedArray()

    /** A log at today's [LogSchema.VERSION] holding [foods]. */
    private fun current(f: File, vararg foods: String): File = f.also {
        connect(it).use { c ->
            LogSchema.create { sql -> c.exec(sql) }
            c.exec("PRAGMA user_version = ${LogSchema.VERSION}", *insert(foods.toList()))
        }
    }

    /** A version-3 log (entries, my_foods, weights), as LogSchemaTest builds it. */
    private fun version3(f: File, vararg foods: String): File = f.also {
        connect(it).use { c ->
            c.exec(
                """CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, logged_at TEXT NOT NULL,
                food_code TEXT NOT NULL, food_name TEXT NOT NULL, said TEXT NOT NULL, quantity REAL NOT NULL, unit TEXT NOT NULL,
                sugar TEXT, grams REAL NOT NULL, kcal REAL NOT NULL, protein_g REAL NOT NULL, carb_g REAL NOT NULL,
                fat_g REAL NOT NULL, free_sugar_g REAL, input TEXT NOT NULL)""",
                "CREATE INDEX entries_day ON entries(day)",
                """CREATE TABLE my_foods (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, kcal REAL NOT NULL,
                protein_g REAL NOT NULL, carb_g REAL NOT NULL, fat_g REAL NOT NULL, free_sugar_g REAL, serving_unit TEXT,
                serving_grams REAL, source TEXT NOT NULL, created TEXT NOT NULL)""",
                "CREATE TABLE weights (day TEXT PRIMARY KEY, kg REAL NOT NULL, logged_at TEXT NOT NULL)",
                "PRAGMA user_version = 3",
                *insert(foods.toList()),
            )
        }
    }

    /** The app's read-only look, on sqlite-jdbc. */
    private fun inspect(f: File): LogRestore.Info {
        val props = SQLiteConfig().apply { setReadOnly(true) }.toProperties()
        return DriverManager.getConnection("jdbc:sqlite:${f.path}", props).use { c ->
            val version = c.long("PRAGMA user_version").toInt()
            val tables = c.strings("SELECT name FROM sqlite_master WHERE type = 'table'").toSet()
            val intact = c.strings("PRAGMA quick_check") == listOf("ok")
            val entries = if (LogSchema.ENTRIES in tables) c.long("SELECT count(*) FROM entries") else -1L
            LogRestore.Info(version, tables, entries, intact)
        }
    }

    /** What SQLiteOpenHelper does on open: upgrade through [LogSchema]. Returns the entry count. */
    private fun openLive(): Long = connect(live).use { c ->
        val v = c.long("PRAGMA user_version").toInt()
        if (v < LogSchema.VERSION) {
            LogSchema.upgrade(v) { c.exec(it) }
            c.exec("PRAGMA user_version = ${LogSchema.VERSION}")
        }
        c.long("SELECT count(*) FROM entries")
    }

    private fun swap(incoming: File, open: () -> Long = { openLive() }) =
        LogRestore.swap(incoming, live, { inspect(it) }, open, close = {})

    private fun foods(f: File) = connect(f).use { it.strings("SELECT food_name FROM entries ORDER BY id") }

    private fun leftovers() = dbDir.list()!!.sorted()

    @Test
    fun `a good backup replaces the log and leaves nothing else behind`() {
        current(live, "Dal")
        val incoming = current(File(cacheDir, "restore.db"), "Roti", "Rice")
        swap(incoming)
        assertEquals(listOf("Roti", "Rice"), foods(live))
        assertEquals(listOf("thali-log.db"), leftovers())
        assertTrue("the caller deletes its own copy", incoming.exists())
    }

    @Test
    fun `an older backup comes in upgraded to the current schema, entries whole`() {
        current(live, "Dal")
        swap(version3(File(cacheDir, "restore.db"), "Poha"))
        connect(live).use { c ->
            assertEquals(LogSchema.VERSION.toLong(), c.long("PRAGMA user_version"))
            assertTrue(LogSchema.WATER in c.strings("SELECT name FROM sqlite_master WHERE type = 'table'"))
            assertTrue("sat_fat_g" in c.strings("SELECT name FROM pragma_table_info('entries')"))
        }
        assertEquals(listOf("Poha"), foods(live))
        assertEquals(listOf("thali-log.db"), leftovers())
    }

    @Test
    fun `a restore onto a phone with no log yet just puts it in place`() {
        swap(current(File(cacheDir, "restore.db"), "Idli"))
        assertEquals(listOf("Idli"), foods(live))
        assertEquals(listOf("thali-log.db"), leftovers())
    }

    private fun assertRefused(incoming: File, messagePart: String) {
        current(live, "Dal")
        val before = live.readBytes()
        val e = assertThrows(LogRestore.Failed::class.java) { swap(incoming) }
        assertTrue(e.message!!, e.message!!.contains(messagePart))
        assertArrayEquals(before, live.readBytes())
        assertEquals(listOf("thali-log.db"), leftovers())
    }

    @Test
    fun `garbage is refused and the log is untouched`() {
        val junk = File(cacheDir, "restore.db").apply { writeBytes(ByteArray(8192) { (it * 31 % 251).toByte() }) }
        assertRefused(junk, "damaged")
    }

    @Test
    fun `a backup missing a table its version must have is refused`() {
        val incoming = current(File(cacheDir, "restore.db"), "Roti").also { connect(it).use { c -> c.exec("DROP TABLE water") } }
        assertRefused(incoming, "water")
    }

    @Test
    fun `a backup from a newer app is refused`() {
        val incoming = current(File(cacheDir, "restore.db"), "Roti")
            .also { connect(it).use { c -> c.exec("PRAGMA user_version = ${LogSchema.VERSION + 1}") } }
        assertRefused(incoming, "newer")
    }

    @Test
    fun `a SQLite file that isn't a log is refused`() {
        val other = File(cacheDir, "restore.db").also { connect(it).use { c -> c.exec("CREATE TABLE notes (t TEXT)") } }
        assertRefused(other, "isn't a Scoopful log")
    }

    @Test
    fun `an open that fails puts the old log back byte for byte`() {
        current(live, "Dal")
        val wal = File(live.path + "-wal").apply { writeBytes(byteArrayOf(1, 2, 3)) }   // travels with the log and back
        val before = live.readBytes()
        val boom = IllegalStateException("boom")
        val e = assertThrows(LogRestore.Failed::class.java) {
            swap(current(File(cacheDir, "restore.db"), "Roti")) { throw boom }
        }
        assertSame(boom, e.cause)
        assertArrayEquals(before, live.readBytes())
        assertArrayEquals(byteArrayOf(1, 2, 3), wal.readBytes())
        assertEquals(listOf("thali-log.db", "thali-log.db-wal"), leftovers())
    }

    @Test
    fun `an open that finds fewer entries than checked (an empty DB made instead) puts the old log back`() {
        current(live, "Dal")
        val before = live.readBytes()
        assertThrows(LogRestore.Failed::class.java) {
            swap(current(File(cacheDir, "restore.db"), "Roti", "Rice")) { 0L }
        }
        assertArrayEquals(before, live.readBytes())
        assertEquals(listOf("thali-log.db"), leftovers())
    }

    @Test
    fun `a stale WAL beside the old log never meets the restored one`() {
        current(live, "Dal")
        File(live.path + "-wal").writeBytes(byteArrayOf(9, 9, 9))
        swap(current(File(cacheDir, "restore.db"), "Roti"))
        assertEquals(listOf("Roti"), foods(live))
        assertEquals(listOf("thali-log.db"), leftovers())
    }

    @Test
    fun `a restore cut off between its renames is put back on the next start`() {
        current(live, "Dal")
        val before = live.readBytes()
        assertTrue(live.renameTo(File(live.path + ".bak")))
        LogRestore.recover(live)
        assertArrayEquals(before, live.readBytes())
        assertEquals(listOf("thali-log.db"), leftovers())
    }

    @Test
    fun `required tables follow the schema steps`() {
        assertEquals(setOf("entries"), LogRestore.requiredTables(1))
        assertEquals(setOf("entries", "my_foods", "weights"), LogRestore.requiredTables(4))
        assertEquals(setOf("entries", "my_foods", "weights", "water"), LogRestore.requiredTables(LogSchema.VERSION))
    }
}
