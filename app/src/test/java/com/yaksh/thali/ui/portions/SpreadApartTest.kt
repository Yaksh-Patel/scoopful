package com.yaksh.thali.ui.portions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpreadApartTest {
    @Test fun farApartLabelsStayCentredOnTheirTicks() {
        val xs = spreadApart(listOf(100f, 200f, 300f), listOf(40f, 40f, 40f), gap = 6f, width = 400f)
        assertEquals(listOf(80f, 180f, 280f), xs)
    }

    @Test fun touchingLabelsSpreadAroundTheirMiddle() {
        // A bowl: ticks 38 px apart, labels 50 px wide.
        val xs = spreadApart(listOf(100f, 138f, 260f), listOf(50f, 50f, 50f), gap = 6f, width = 400f)
        for (i in 1 until xs.size) assertTrue("label $i overlaps", xs[i] >= xs[i - 1] + 50f + 6f - 0.01f)
        // The first two share their ticks' middle (119): one each side of it.
        assertEquals(119f, (xs[0] + xs[1] + 50f) / 2, 0.01f)
        assertEquals(235f, xs[2], 0.01f)  // the third, far enough off, stays on its tick
    }

    @Test fun keptInsideTheRow() {
        val xs = spreadApart(listOf(5f, 395f), listOf(40f, 40f), gap = 6f, width = 400f)
        assertEquals(0f, xs[0], 0.01f)
        assertEquals(360f, xs[1], 0.01f)
    }
}
