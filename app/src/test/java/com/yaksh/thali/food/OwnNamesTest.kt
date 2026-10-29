package com.yaksh.thali.food

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class OwnNamesTest {
    private fun food(id: Long, name: String) = MyFood(id, name, Nutrients(100.0, 1.0, 1.0, 1.0, null), null, null, MyFood.SOURCE_RECIPE, LocalDate.of(2026, 10, 28))

    private val dal = food(1, "Ghar ki dal")
    private val chai = food(2, "Mummy wali chai")

    @Test fun `the user's food named in full wins over what the model shortened it to`() {
        assertEquals(mapOf(0 to dal), OwnNames.claim("1 katori ghar ki dal", listOf("dal"), listOf(dal, chai)))
        assertEquals(mapOf(1 to dal), OwnNames.claim("2 roti and Ghar-ki-dal", listOf("roti", "dal"), listOf(dal)))
    }

    @Test fun `a part of the name, or a name only nearly said, claims nothing`() {
        assertEquals(emptyMap<Int, MyFood>(), OwnNames.claim("1 katori dal", listOf("dal"), listOf(dal)))
        assertEquals(emptyMap<Int, MyFood>(), OwnNames.claim("ghar ka khana, dal", listOf("dal"), listOf(dal)))
    }

    @Test fun `an item that isn't part of the name is left alone, and each food goes to one item`() {
        assertEquals(emptyMap<Int, MyFood>(), OwnNames.claim("ghar ki dal", listOf("rice"), listOf(dal)))
        assertEquals(mapOf(0 to dal), OwnNames.claim("ghar ki dal", listOf("dal", "dal"), listOf(dal)))
        // Already named in full: the matcher's own whole-name rule handles it.
        assertEquals(emptyMap<Int, MyFood>(), OwnNames.claim("ghar ki dal", listOf("ghar ki dal"), listOf(dal)))
    }

    @Test fun `both of two foods named in one sentence`() {
        assertEquals(mapOf(0 to chai, 1 to dal), OwnNames.claim("mummy wali chai and ghar ki dal", listOf("chai", "dal"), listOf(dal, chai)))
    }
}
