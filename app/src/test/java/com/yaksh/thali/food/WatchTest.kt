package com.yaksh.thali.food

import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.parse.Sugar
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.time.LocalDate
import java.time.LocalDateTime

/** The health conditions' marks (chunk 44) on the real food database, through the app's own loader. */
class WatchTest {

    private fun marks(code: String, unit: String = "piece"): Set<Mark> {
        val f = loader.food(code) ?: error("no food $code")
        return Watch.marks(f.per100g, f.tags, unit)
    }

    @Test fun `sweets and sugary drinks are high sugar, plain chai isn't`() {
        assertTrue(Mark.HIGH_SUGAR in marks("ASC348"))                 // gulab jamun, 39.9 g free sugar / 100 g
        assertTrue(Mark.HIGH_SUGAR in marks("USDA:174852", "glass"))    // cola, 9.9 g / 100 ml: a sugary drink
        assertTrue(Mark.HIGH_SUGAR !in marks("ASC001", "cup"))          // hot chai, 2.6 g / 100 ml
    }

    @Test fun `pickles are salty, fried food is fried, a composite is what its parts are`() {
        assertEquals(setOf(Mark.SALTY), marks("ASC507", "teaspoon"))    // mango pickle
        assertTrue(Mark.FRIED in marks("ASC361"))                       // samosa
        assertTrue(Mark.FRIED in marks("CMP:chole_bhature", "plate"))   // its bhatura is fried
    }

    @Test fun `saturated fat comes through for INDB and USDA, and marks butter, ghee and paneer makhani`() {
        val roti = loader.food("ASC096")!!.per100g!!
        assertEquals(1.74, roti.satFatG!!, 0.01)                        // INDB sfa_mg, in grams
        assertTrue(Mark.HIGH_SAT_FAT in marks("USDA:173410", "teaspoon")) // butter, 51 g / 100 g
        assertTrue(Mark.HIGH_SAT_FAT in marks("USDA:173412", "teaspoon")) // ghee
        assertTrue(Mark.HIGH_SAT_FAT in marks("ASC222", "katori"))      // paneer in butter sauce, 5.3 g
        assertTrue(loader.food("CMP:chole_bhature")!!.per100g!!.satFatG != null)  // summed from both parts
    }

    @Test fun `everyday staples carry no mark`() {
        assertEquals(emptySet<Mark>(), marks("ASC096"))                 // roti
        assertEquals(emptySet<Mark>(), marks("ASC113", "katori"))       // rice
    }

    @Test fun `only the ticked conditions' marks are shown, in a fixed order`() {
        val all = setOf(Mark.HIGH_SAT_FAT, Mark.HIGH_SUGAR, Mark.FRIED)
        assertEquals(listOf(Mark.HIGH_SUGAR), Watch.shown(all, setOf(Condition.DIABETES)))
        assertEquals(listOf(Mark.FRIED, Mark.HIGH_SAT_FAT), Watch.shown(all, setOf(Condition.HIGH_CHOLESTEROL)))
        assertEquals(emptyList<Mark>(), Watch.shown(all, emptySet()))
    }

    private fun entry(code: String, quantity: Double, unit: String, sugar: Sugar? = null): LogEntry {
        val f = loader.food(code)!!
        val e = Nutrition.estimate(f, quantity, unit, sugar)!!
        return LogEntry(day = LocalDate.parse("2026-11-18"), loggedAt = LocalDateTime.parse("2026-11-18T09:00"), foodCode = code,
            foodName = f.name, said = f.name, quantity = quantity, unit = unit, sugar = sugar, grams = e.grams,
            nutrients = e.nutrients, input = f.name)
    }

    @Test fun `an entry is judged by what was eaten, so sugar-free still counts`() {
        assertTrue(Mark.HIGH_SUGAR in Watch.marks(entry("ASC348", 1.0, "piece"), loader.food("ASC348")!!.tags))
        // Cola with "no sugar" said: the model's modifier takes the free sugar out, and so the mark.
        assertTrue(Mark.HIGH_SUGAR !in Watch.marks(entry("USDA:174852", 1.0, "glass", Sugar.NONE), emptySet()))
    }

    @Test fun `the day's figures add the items that have them and count the salty ones`() {
        val tags = { code: String -> loader.food(code)?.tags.orEmpty() }
        val day = listOf(entry("ASC348", 2.0, "piece"), entry("ASC507", 1.0, "teaspoon"), entry("ASC096", 2.0, "piece"))
        val w = Watch.day(day, tags)
        assertEquals(1, w.saltyItems)
        assertEquals(0, w.satFatUnknown)
        assertTrue(w.freeSugarG!! > 20)
        val old = day.first().copy(nutrients = day.first().nutrients.copy(satFatG = null))  // logged before chunk 44
        assertEquals(1, Watch.day(listOf(old), tags).satFatUnknown)
        assertNull(Watch.day(listOf(old), tags).satFatG)
        assertEquals(WatchDay(0.0, 0.0, 0, 0), Watch.day(emptyList(), tags))
    }

    companion object {
        private val DB = File("src/main/assets/thali-foods.db")
        private lateinit var conn: Connection
        lateinit var loader: FoodLoader

        @BeforeClass @JvmStatic
        fun open() {
            conn = DriverManager.getConnection("jdbc:sqlite:${DB.path}")
            loader = FoodLoader { sql, args ->
                conn.prepareStatement(sql).use { st ->
                    args.forEachIndexed { i, a -> st.setString(i + 1, a) }
                    st.executeQuery().use { rs ->
                        val n = rs.metaData.columnCount
                        buildList { while (rs.next()) add((1..n).map { rs.getObject(it) }) }
                    }
                }
            }
        }

        @AfterClass @JvmStatic
        fun close() = conn.close()
    }
}
