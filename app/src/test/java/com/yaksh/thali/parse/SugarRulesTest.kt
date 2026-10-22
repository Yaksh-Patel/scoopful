package com.yaksh.thali.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SugarRulesTest {

    private fun item(name: String) = ParsedItem(name, 1.0, "cup", PortionBasis.ASSUMED)

    @Test
    fun `reads sugar words in English and Hinglish`() {
        assertEquals(Sugar.NONE, SugarRules.detect("chai without sugar"))
        assertEquals(Sugar.NONE, SugarRules.detect("green tea, no sugar"))
        assertEquals(Sugar.NONE, SugarRules.detect("ek cup chai bina cheeni"))
        assertEquals(Sugar.LESS, SugarRules.detect("coffee kam cheeni"))
        assertEquals(Sugar.EXTRA, SugarRules.detect("Chai, EXTRA SUGAR"))
        assertNull(SugarRules.detect("2 roti aur dal"))
        assertNull(SugarRules.detect("chai"))
    }

    @Test
    fun `measured sugar means the drink itself gets none, so it isn't counted twice`() {
        assertEquals(Sugar.NONE, SugarRules.detect("2 teaspoon sugar in chai"))
        assertEquals(Sugar.NONE, SugarRules.detect("1 tsp sugar wali coffee"))
    }

    @Test
    fun `applies only to drinks, never food`() {
        val out = SugarRules.apply("chai without sugar aur 2 roti", listOf(item("chai"), item("roti")))
        assertEquals(Sugar.NONE, out[0].sugar)
        assertNull(out[1].sugar)
    }

    @Test
    fun `leaves everything alone when sugar isn't mentioned`() {
        val items = listOf(item("chai"), item("roti"))
        assertEquals(items, SugarRules.apply("chai aur roti", items))
    }
}
