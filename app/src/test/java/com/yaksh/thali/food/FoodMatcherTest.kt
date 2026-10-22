package com.yaksh.thali.food

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The matcher's rules, one at a time, on a hand-built list. Accuracy is FoodMatcherGoldenTest. */
class FoodMatcherTest {

    private val matcher = FoodMatcher(
        listOf(
            FoodNames("PLAIN", "Plain parantha/paratha", listOf("Plain parantha", "Plain paratha")),
            FoodNames("ALOO", "Potato parantha/paratha (Aloo ka parantha/paratha)",
                listOf("Potato parantha", "Potato paratha", "Aloo ka parantha", "Aloo ka paratha")),
            FoodNames("SWEET", "Sweet Lassi (Meethi lassi)", listOf("Sweet Lassi", "Meethi lassi", "lassi")),
            FoodNames("SALT", "Lassi (salted)", listOf("Lassi")),
            FoodNames("CHK", "Chicken curry", emptyList()),
            FoodNames("CUKE", "Cucumber", listOf("kheera")),
            FoodNames("KHEER", "Rice kheer (Chawal ki kheer)", listOf("Rice kheer", "Chawal ki kheer")),
            FoodNames("NAAN", "Naan", emptyList()),
            FoodNames("RPOW", "Rasam powder (Rasam masala)", listOf("Rasam powder", "Rasam masala")),
            FoodNames("RLEM", "Rasam with lemon (Nimmakaya rasam)", listOf("Rasam with lemon", "Nimmakaya rasam")),
            FoodNames("CORN", "Cornflakes with milk", emptyList()),
            FoodNames("MOONG", "Washed moong dal (Dhuli moong ki dal)", listOf("Washed moong dal", "Dhuli moong ki dal")),
            FoodNames("MIXD", "Mixed dal", emptyList()),
        )
    )

    private fun code(r: MatchResult) = (r as? MatchResult.Matched)?.food?.code
    private fun asks(r: MatchResult) = (r as? MatchResult.Ambiguous)?.candidates?.map { it.code }.orEmpty()

    @Test
    fun `confident only when the food's full name adds nothing`() {
        assertEquals("PLAIN", code(matcher.match("paratha")))
        assertEquals("PLAIN", code(matcher.match("Parathas")))
        assertEquals("ALOO", code(matcher.match("aloo paratha")))
        assertEquals("ALOO", code(matcher.match("aloo ka parantha")))
        assertEquals("CHK", code(matcher.match("Chicken Curry")))
    }

    @Test
    fun `a generic word asks instead of picking`() {
        assertEquals(setOf("SWEET", "SALT"), asks(matcher.match("lassi")).toSet())
        assertEquals(setOf("MOONG", "MIXD"), asks(matcher.match("dal")).toSet())
    }

    @Test
    fun `a typo is suggested, never confident`() {
        assertEquals("CHK", asks(matcher.match("chiken curry")).first())
        // "kheer" is one edit from "kheera" (cucumber): must not become a confident cucumber.
        val kheer = matcher.match("kheer")
        assertEquals(null, code(kheer))
        assertEquals("KHEER", asks(kheer).first())
    }

    @Test
    fun `partial matches ask, unknown foods are not found`() {
        assertEquals(listOf("NAAN"), asks(matcher.match("butter naan")))
        assertEquals(MatchResult.NotFound, matcher.match("jalebi"))
        assertEquals(MatchResult.NotFound, matcher.match("  "))
    }

    @Test
    fun `dishes rank before ingredients`() {
        assertEquals(listOf("RLEM", "RPOW"), asks(matcher.match("rasam")))
    }

    @Test
    fun `words run together are retried`() {
        assertEquals("CORN", asks(matcher.match("corn flakes")).first())
    }

    @Test
    fun `a remembered pick makes the second time automatic`() {
        val memory = InMemoryChoices()
        assertTrue(matcher.match("dal", memory) is MatchResult.Ambiguous)
        memory.remember(FoodMatcher.memoryKey("dal"), "MOONG")
        val again = matcher.match("Daal", memory) as MatchResult.Matched  // same key as "dal"
        assertEquals("MOONG" to Via.MEMORY, again.food.code to again.via)
        // A stale code (food removed in a DB rebuild) falls through to normal matching.
        memory.remember(FoodMatcher.memoryKey("naan"), "GONE")
        assertEquals("NAAN", code(matcher.match("naan", memory)))
    }

    @Test fun `search finds foods while the last word is still being typed`() {
        val s = { q: String -> matcher.search(q).map { it.code } }
        assertEquals(listOf("KHEER"), s("rice khe"))
        assertTrue("CHK" in s("chick"))
        assertEquals(listOf("MIXD", "MOONG"), s("dal").sorted())
        // Never confident, so a generic word lists every dish with it, dishes before ingredients.
        assertEquals(listOf("RLEM", "RPOW"), s("rasam"))
        assertEquals(emptyList<String>(), s(""))
    }
}
