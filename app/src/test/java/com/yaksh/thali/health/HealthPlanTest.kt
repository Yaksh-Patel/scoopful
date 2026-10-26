package com.yaksh.thali.health

import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.log.WeightEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class HealthPlanTest {

    private val now = LocalDateTime.parse("2026-10-26T14:00")

    private fun entry(id: Long, kcal: Double = 100.0) = LocalDateTime.parse("2026-10-26T13:00").let { t ->
        LogEntry(id = id, day = Days.logDay(t), loggedAt = t, foodCode = "X", foodName = "Dal", said = "dal", quantity = 1.0,
            unit = "katori", sugar = null, grams = 175.0, nutrients = Nutrients(kcal, 5.0, 12.0, 3.0, null, 2.0, null), input = "dal")
    }

    @Test fun `new entries are written, unchanged ones left, edited ones replaced, deleted ones removed`() {
        val kept = entry(1)
        val edited = entry(2, kcal = 150.0)
        val added = entry(3)
        val existing = mapOf(
            HealthPlan.clientId(kept) to HealthPlan.version(kept),
            HealthPlan.clientId(edited) to HealthPlan.version(entry(2, kcal = 100.0)),
            "scoopful-entry-9" to 5L,                 // deleted from the log since
            "another-app-record" to 1L,               // never ours to touch
        )
        val d = HealthPlan.diff(listOf(kept, edited, added), existing, now)
        assertEquals(listOf(2L, 3L), d.write.map { it.id }.sorted())
        assertEquals(listOf("scoopful-entry-2", "scoopful-entry-9"), d.delete)
        assertEquals(1, d.removed)
    }

    @Test fun `an item timed later today waits for its time`() {
        val dinner = entry(4).copy(loggedAt = LocalDateTime.parse("2026-10-26T20:30"))
        assertEquals(emptyList<Long>(), HealthPlan.diff(listOf(dinner), emptyMap(), now).write.map { it.id })
        assertEquals(listOf(4L), HealthPlan.diff(listOf(dinner), emptyMap(), LocalDateTime.parse("2026-10-26T21:00")).write.map { it.id })
    }

    @Test fun `a version changes with what the record says, and is never 0`() {
        assertNotEquals(HealthPlan.version(entry(1)), HealthPlan.version(entry(1, kcal = 101.0)))
        assertEquals(HealthPlan.version(entry(1)), HealthPlan.version(entry(1)))
        assertTrue(HealthPlan.version(entry(1)) > 0)
    }

    @Test fun `weigh-ins come in for days without one of the user's, the day's last reading`() {
        val readings = listOf(
            LocalDateTime.parse("2026-10-24T07:00") to 72.9, LocalDateTime.parse("2026-10-24T21:00") to 73.4,
            LocalDateTime.parse("2026-10-25T07:00") to 72.6,
            LocalDateTime.parse("2026-10-26T01:30") to 72.8,   // before 04:00: still the 25th's log day
        )
        val mine = listOf(WeightEntry(LocalDate.parse("2026-10-25"), 72.5))
        assertEquals(listOf(WeightEntry(LocalDate.parse("2026-10-24"), 73.4)), HealthPlan.weightsToImport(readings, mine))
    }
}
