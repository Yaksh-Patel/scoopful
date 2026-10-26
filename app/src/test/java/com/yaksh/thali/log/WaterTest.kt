package com.yaksh.thali.log

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class WaterTest {

    @Test fun `glasses round, never go below zero, and read in ml or litres`() {
        assertEquals(500.0, Water.add(250.0, 250.0), 0.0)
        assertEquals(0.0, Water.add(100.0, -250.0), 0.0)     // a long-press on a nearly empty day
        assertEquals(2, Water.glasses(600.0, 250.0))
        assertEquals(0, Water.glasses(600.0, 0.0))
        assertEquals("750 ml", Water.litres(750.0))
        assertEquals("1.5 l", Water.litres(1500.0))
        assertEquals("2 l", Water.litres(2000.0))
    }

    @Test fun `History's water is a day's average over the days it was logged`() {
        val span = Span.of(Period.MONTH, LocalDate.parse("2026-10-01"))
        val water = mapOf(LocalDate.parse("2026-10-05") to 2000.0, LocalDate.parse("2026-10-06") to 1000.0,
            LocalDate.parse("2026-09-30") to 5000.0)   // outside the span
        val t = Trends.of(span, emptyList(), LocalDate.parse("2026-10-22"), { 2000 }, water = water)
        assertEquals(WaterAverage(1500.0, 2), t.water)
        assertEquals(null, Trends.of(span, emptyList(), LocalDate.parse("2026-10-22"), { 2000 }).water)
    }
}
