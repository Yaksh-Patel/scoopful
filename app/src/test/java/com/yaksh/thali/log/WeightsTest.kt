package com.yaksh.thali.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class WeightsTest {

    private fun d(day: Int) = LocalDate.of(2026, 10, day)
    private fun w(day: Int, kg: Double) = WeightEntry(d(day), kg)

    @Test
    fun `the trend is the mean of the last seven days of weigh-ins`() {
        val points = Weights.trend(listOf(w(3, 74.0), w(1, 72.0), w(9, 70.0)))
        assertEquals(listOf(d(1), d(3), d(9)), points.map { it.day })
        assertEquals(72.0, points[0].trend, 1e-9)
        assertEquals(73.0, points[1].trend, 1e-9) // 1st and 3rd
        // The 9th's window is the 3rd–9th: the 1st has dropped out.
        assertEquals(72.0, points[2].trend, 1e-9)
    }

    @Test
    fun `a span's first trend still counts the days before it`() {
        val v = Weights.view(d(5), d(11), listOf(w(1, 80.0), w(5, 78.0), w(11, 76.0)))
        assertEquals(listOf(d(5), d(11)), v.points.map { it.day })
        assertEquals(79.0, v.points[0].trend, 1e-9) // 1st and 5th
        assertEquals(77.0, v.points[1].trend, 1e-9) // 5th and 11th
        assertEquals(-2.0, v.change!!, 1e-9)
    }

    @Test
    fun `later weigh-ins don't leak into a past span`() {
        val v = Weights.view(d(1), d(7), listOf(w(2, 70.0), w(8, 90.0)))
        assertEquals(70.0, v.latest!!.trend, 1e-9)
        assertNull(v.change)
    }

    @Test
    fun `scale format`() {
        assertEquals("72.5", Weights.kg(72.45))
        assertEquals("70.0", Weights.kg(70.0))
    }
}
