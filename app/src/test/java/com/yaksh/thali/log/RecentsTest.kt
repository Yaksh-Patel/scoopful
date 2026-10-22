package com.yaksh.thali.log

import com.yaksh.thali.food.Nutrients
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/** The search sheet's "usual foods": what's logged on most days comes first. */
class RecentsTest {

    private var id = 0L
    private fun e(code: String, at: String, q: Double = 1.0, unit: String = "piece", name: String = code) = LogEntry(
        id = ++id, day = Days.logDay(LocalDateTime.parse(at)), loggedAt = LocalDateTime.parse(at), foodCode = code,
        foodName = name, said = name, quantity = q, unit = unit, sugar = null, grams = 0.0, nutrients = Nutrients.ZERO,
        input = "",
    )

    @Test fun `days logged beat entries`() {
        val ranked = Recents.rank(
            listOf(
                e("chai", "2026-10-20T08:00"), e("chai", "2026-10-20T11:00"), e("chai", "2026-10-20T17:00"),
                e("roti", "2026-10-19T13:00"), e("roti", "2026-10-20T13:00"),
            ),
        )
        assertEquals(listOf("roti", "chai"), ranked.map { it.code })
    }

    @Test fun `then more entries, then the most recent`() {
        val ranked = Recents.rank(
            listOf(
                e("dal", "2026-10-18T13:00"), e("dal", "2026-10-18T20:00"),
                e("rice", "2026-10-18T13:00"),
                e("poha", "2026-10-21T08:00"),
            ),
        )
        assertEquals(listOf("dal", "poha", "rice"), ranked.map { it.code })
    }

    @Test fun `each keeps its latest amount and name`() {
        val r = Recents.rank(
            listOf(
                e("rice", "2026-10-21T13:00", 2.0, "katori", "Rice"),
                e("rice", "2026-10-18T13:00", 1.0, "plate", "Boiled rice"),
            ),
        ).single()
        assertEquals(2.0, r.quantity, 0.0)
        assertEquals("katori", r.unit)
        assertEquals("Rice", r.name)
    }

    @Test fun `nothing logged, nothing listed`() {
        assertEquals(emptyList<RecentFood>(), Recents.rank(emptyList()))
    }
}
