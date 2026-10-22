package com.yaksh.thali.food

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EnergySplitTest {

    private fun split(p: Double, c: Double, f: Double) = Nutrients(0.0, p, c, f, null).energySplit()

    @Test fun `share of energy from 4-4-9, always 100`() {
        assertEquals(listOf(20, 50, 30), split(25.0, 62.5, 16.6667))   // 100 / 250 / 150 kcal
        assertEquals(listOf(0, 0, 100), split(0.0, 0.0, 10.0))         // ghee
        // Thirds round to 33/33/33; the leftover point goes to one part, not lost.
        assertEquals(100, split(9.0, 9.0, 4.0)!!.sum())
        for (p in 0..30) for (f in 0..10) split(p * 1.7, 40.0, f * 2.3)?.let { assertEquals(100, it.sum()) }
    }

    @Test fun `nothing eaten has no split`() {
        assertNull(split(0.0, 0.0, 0.0))
    }
}
