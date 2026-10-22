package com.yaksh.thali.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JunkRulesTest {

    private fun item(name: String) = ParsedItem(name, 1.0, "glass", PortionBasis.ASSUMED)

    @Test
    fun `questions are not logs`() {
        assertTrue(JunkRules.isQuestion("how many calories in roti?"))
        assertTrue(JunkRules.isQuestion("what should I eat today"))
        assertTrue(JunkRules.isQuestion("kya main paneer kha sakta hoon"))
        assertFalse(JunkRules.isQuestion("2 roti aur dal"))
        assertFalse(JunkRules.isQuestion("dal chawal and salad"))
    }

    @Test
    fun `water and medicine are dropped, coconut water is kept`() {
        val kept = JunkRules.dropNonFood(
            listOf(item("water"), item("vitamin d tablet"), item("coconut water"), item("chai"), item("paani"))
        )
        assertEquals(listOf("coconut water", "chai"), kept.map { it.name })
    }

    @Test
    fun `food with pani in the name is kept`() {
        val kept = JunkRules.dropNonFood(
            listOf(item("pani puri"), item("nimbu pani"), item("nariyal pani"), item("plain water"), item("pani"), item("glass of water"))
        )
        assertEquals(listOf("pani puri", "nimbu pani", "nariyal pani"), kept.map { it.name })
    }
}
