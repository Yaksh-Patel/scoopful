package com.yaksh.thali.food

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** The user's own foods merged with the bundled ones: found by a parsed name, by search, by code. */
class FoodCatalogTest {

    private val day = LocalDate.of(2026, 10, 22)
    private val bar = MyFood(1, "Yoga bar protein bar", Nutrients(400.0, 30.0, 40.0, 13.0, 8.0), "piece", 60.0, MyFood.SOURCE_LABEL, day)
    private val lassi = MyFood(2, "Lassi", Nutrients(90.0, 3.0, 14.0, 2.5, 10.0), null, null, MyFood.SOURCE_LABEL, day)

    /** The bundled side: two foods, served by a fake SQL reader shaped like FoodLoader's query. */
    private val base = listOf(FoodNames("B1", "Lassi (salted)", listOf("Lassi")), FoodNames("B2", "Plain roti", listOf("roti")))
    private val loader = FoodLoader { sql, args ->
        when {
            "FROM foods" in sql && args[0] == "B2" -> listOf(listOf<Any?>("B2", "Plain roti", "INDB", "roti", 40.0, 300.0, 10.0, 50.0, 5.0, null, 6.3, 6.8, 1700.0))
            else -> emptyList()
        }
    }
    private val catalog = FoodCatalog(loader, base, listOf(bar, lassi))

    @Test
    fun `a parsed name finds the user's food, confidently only on its whole name`() {
        assertEquals(MatchResult.Matched(Candidate("MY:1", bar.name), Via.EXACT), catalog.match("yoga bar protein bar"))
        // A partial hit asks, as for any food.
        val partial = catalog.match("protein bar")
        assertTrue(partial is MatchResult.Ambiguous)
        assertEquals("MY:1", (partial as MatchResult.Ambiguous).candidates.first().code)
    }

    @Test
    fun `the same rules decide between the user's food and a bundled one`() {
        // Their "Lassi" adds nothing to the word; "Lassi (salted)" adds "salted". Same rule as ever.
        assertEquals("MY:2", (catalog.match("lassi") as MatchResult.Matched).food.code)
        // Equal search scores: the user's own first.
        assertEquals("MY:2", catalog.search("lassi").first().code)
    }

    @Test
    fun `a bundled food is read from the database once, an unknown code too`() {
        var reads = 0
        val counted = FoodLoader { sql, args ->
            reads++
            if ("FROM foods" in sql && args[0] == "B2") listOf(listOf<Any?>("B2", "Plain roti", "INDB", "roti", 40.0, 300.0, 10.0, 50.0, 5.0, null, 6.3, 6.8, 1700.0)) else emptyList()
        }
        val first = counted.food("B2")
        val afterFirst = reads
        assertTrue(afterFirst >= 3)
        assertTrue(first === counted.food("B2"))
        assertNull(counted.food("NOPE"))
        val afterMissing = reads
        assertNull(counted.food("NOPE"))
        assertEquals(afterMissing, reads)
        counted.clearCache()
        assertEquals("Plain roti", counted.food("B2")!!.name)
        assertTrue(reads > afterMissing)
    }

    @Test
    fun `search finds it while typing`() {
        assertEquals("MY:1", catalog.search("yoga ba").first().code)
    }

    @Test
    fun `food by code, from either side`() {
        val f = catalog.food("MY:1")!!
        assertEquals(400.0, f.per100g!!.kcal, 1e-9)
        // The serving is the user's word for it, whatever its size.
        assertEquals(120.0, Portions.grams(f, 2.0, "piece")!!, 1e-9)
        assertEquals(listOf("piece"), Portions.unitsFor(f).take(1))
        // No serving: household measures and grams only.
        assertNull(Portions.grams(catalog.food("MY:2")!!, 1.0, "piece"))
        assertEquals(150.0, Portions.grams(catalog.food("MY:2")!!, 1.0, "katori")!!, 1e-9)
        assertEquals("Plain roti", catalog.food("B2")!!.name)
    }

    @Test
    fun `a deleted food is gone from lookups and matching`() {
        val after = FoodCatalog(loader, base, listOf(lassi))
        assertNull(after.food("MY:1"))
        assertEquals(MatchResult.NotFound, after.match("yoga bar protein bar"))
        // A remembered pick of it falls through to normal matching rather than failing.
        val memory = InMemoryChoices().apply { remember(FoodMatcher.memoryKey("protein bar"), "MY:1") }
        assertEquals(MatchResult.NotFound, after.match("protein bar", memory))
    }

    @Test
    fun `on the real database, the user's food is found among 2k names`() {
        val names = FoodMatcherGoldenTest.loadNames(File("src/main/assets/thali-foods.db"))
        val real = FoodCatalog(loader, names, listOf(MyFood(7, "Epigamia Greek yogurt", Nutrients(110.0, 9.0, 6.0, 5.5, 3.0), "packet", 90.0, "label", day)))
        assertEquals("MY:7", (real.match("epigamia greek yogurt") as MatchResult.Matched).food.code)
        assertEquals("MY:7", real.search("epiga").first().code)
        // Not the whole name: never picked without asking.
        assertTrue((real.match("greek yogurt") as? MatchResult.Matched)?.food?.code != "MY:7")
    }
}
