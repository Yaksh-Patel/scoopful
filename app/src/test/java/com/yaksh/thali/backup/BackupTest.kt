package com.yaksh.thali.backup

import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.log.LogSchema
import com.yaksh.thali.log.WeightEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.sql.DriverManager
import java.time.LocalDate
import java.time.LocalDateTime

class BackupTest {

    private val manifest = Backup.Manifest(Backup.FORMAT, LocalDateTime.parse("2026-10-26T11:30"), LogSchema.VERSION, 1, "0.1")

    /** A real log DB file, made by the app's own schema. */
    private fun logDb(): File {
        val f = File.createTempFile("log", ".db").apply { delete(); deleteOnExit() }
        DriverManager.getConnection("jdbc:sqlite:${f.path}").use { c ->
            LogSchema.create { sql -> c.createStatement().use { it.execute(sql) } }
            c.createStatement().use {
                it.execute(
                    "INSERT INTO entries (day, logged_at, food_code, food_name, said, quantity, unit, grams, kcal, protein_g, carb_g, " +
                        "fat_g, fibre_g, input) VALUES ('2026-10-26', '2026-10-26T09:00', 'ASC096', 'Chapati', 'roti', 2, 'piece', 72, " +
                        "146, 4.3, 25, 3.2, 4.5, '2 roti')",
                )
                it.execute("INSERT INTO water (day, ml) VALUES ('2026-10-26', 500)")
                it.execute("PRAGMA user_version = ${LogSchema.VERSION}")
            }
        }
        return f
    }

    private val prefs = mapOf(
        "settings" to mapOf("target_kcal" to 1800, "theme" to "DARK", "size_glass" to 250f, "onboarded" to true, "big" to 1L, "set" to setOf("a", "b")),
        "food-choices" to mapOf("dal" to "ASC155"),
    )

    @Test fun `a backup comes back whole, the log DB byte for byte`() {
        val db = logDb()
        val out = ByteArrayOutputStream()
        db.inputStream().use { Backup.write(out, manifest, it, prefs) }

        val back = Backup.read(ByteArrayInputStream(out.toByteArray()), LogSchema.VERSION)
        assertEquals(manifest, back.manifest)
        assertTrue(db.readBytes().contentEquals(back.db))
        assertEquals(prefs, back.prefs)   // every type comes back as itself (Float stays Float, Long stays Long)

        val restored = File.createTempFile("restored", ".db").apply { writeBytes(back.db); deleteOnExit() }
        DriverManager.getConnection("jdbc:sqlite:${restored.path}").use { c ->
            c.createStatement().executeQuery("SELECT kcal, fibre_g, cholesterol_mg FROM entries").use { rs ->
                rs.next(); assertEquals(146.0, rs.getDouble(1), 0.0); assertEquals(4.5, rs.getDouble(2), 0.0)
                rs.getDouble(3); assertTrue(rs.wasNull())
            }
            c.createStatement().executeQuery("SELECT ml FROM water").use { rs -> rs.next(); assertEquals(500.0, rs.getDouble(1), 0.0) }
        }
    }

    @Test fun `the keys file is never written`() {
        try {
            Backup.write(ByteArrayOutputStream(), manifest, ByteArrayInputStream(ByteArray(0)), mapOf("cloud" to mapOf("k" to "secret")))
            fail("wrote the keys")
        } catch (e: IllegalArgumentException) {
            assertTrue("cloud" in e.message!!)
        }
    }

    @Test fun `a file that isn't ours, or is from a newer app, is refused with a sentence`() {
        fun refused(bytes: ByteArray, max: Int = LogSchema.VERSION): String = try {
            Backup.read(ByteArrayInputStream(bytes), max); fail("read it"); ""
        } catch (e: Backup.BadBackup) { e.message!! }
        assertTrue("isn't a Scoopful backup" in refused("hello".toByteArray()))
        val out = ByteArrayOutputStream()
        logDb().inputStream().use { Backup.write(out, manifest, it, prefs) }
        assertTrue("newer Scoopful" in refused(out.toByteArray(), max = LogSchema.VERSION - 1))
    }

    @Test fun `CSV has every nutrient, blanks for unknown, and quotes what needs it`() {
        val t = LocalDateTime.parse("2026-10-26T13:05:42")
        val e = LogEntry(
            id = 1, day = Days.logDay(t), loggedAt = t, foodCode = "ASC195", foodName = "Paneer curry", said = "paneer, \"spicy\"",
            quantity = 1.0, unit = "katori", sugar = null, grams = 175.0,
            nutrients = Nutrients(309.4, 14.0, 15.25, 22.0, null, 2.4, null), input = "1 katori paneer",
        )
        val csv = LogCsv.entries(listOf(e)).split("\r\n")
        assertEquals(LogCsv.HEADER.joinToString(","), csv[0])
        assertEquals("2026-10-26,13:05:42,lunch,Paneer curry,1,katori,175,309.4,14,15.25,22,,2.4,,ASC195,\"paneer, \"\"spicy\"\"\",1 katori paneer", csv[1])
        assertEquals("date,kg\r\n2026-10-25,72.4\r\n", LogCsv.weights(listOf(WeightEntry(LocalDate.parse("2026-10-25"), 72.4))))
        assertEquals("date,ml\r\n2026-10-26,500\r\n", LogCsv.water(mapOf(LocalDate.parse("2026-10-26") to 500.0)))
    }

    @Test fun `Today's card order and the look come back from a backup`() {
        val look = com.yaksh.thali.Preset.NIGHT.applyTo(com.yaksh.thali.Appearance()).copy(
            today = com.yaksh.thali.TodayLayout().moved(com.yaksh.thali.TodayCard.WATER, 0).showing(com.yaksh.thali.TodayCard.NEXT, false),
        )
        val settings = com.yaksh.thali.Appearance.write(look)
        val out = ByteArrayOutputStream()
        logDb().inputStream().use { Backup.write(out, manifest, it, mapOf("settings" to settings)) }
        val back = Backup.read(ByteArrayInputStream(out.toByteArray()), LogSchema.VERSION).prefs.getValue("settings")
        val restored = com.yaksh.thali.Appearance.read({ back[it] as String? }, { back[it] as Boolean? })
        assertEquals(look, restored)
        assertEquals("WATER,HERO,-NEXT,MEALS", back[com.yaksh.thali.Appearance.TODAY])
    }
}
