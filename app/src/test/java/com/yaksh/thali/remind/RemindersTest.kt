package com.yaksh.thali.remind

import com.yaksh.thali.food.Nutrients
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.LogEntry
import com.yaksh.thali.log.Meal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class RemindersTest {

    private fun at(s: String) = LocalDateTime.parse(s)

    private fun entry(at: String) = LocalDateTime.parse(at).let { t ->
        LogEntry(day = Days.logDay(t), loggedAt = t, foodCode = "X", foodName = "x", said = "x", quantity = 1.0, unit = "piece",
            sugar = null, grams = 1.0, nutrients = Nutrients.ZERO, input = "x")
    }

    @Test fun `next time is today while it's ahead, else tomorrow`() {
        assertEquals(at("2026-10-26T14:30"), Reminders.nextAt(at("2026-10-26T11:00"), LocalTime.of(14, 30)))
        assertEquals(at("2026-10-27T14:30"), Reminders.nextAt(at("2026-10-26T14:30"), LocalTime.of(14, 30), java.time.LocalDate.parse("2026-10-26")))
        assertEquals(at("2026-10-27T10:30"), Reminders.nextAt(at("2026-10-26T23:59"), LocalTime.of(10, 30)))
    }

    @Test fun `re-armed inside its window, today's reminder still comes unless it already has`() {
        val today = java.time.LocalDate.parse("2026-10-26")
        // 11:21, the 11:20 alarm hasn't fired yet (inexact): an app launch re-arms it.
        assertEquals(at("2026-10-26T11:20"), Reminders.nextAt(at("2026-10-26T11:21"), LocalTime.of(11, 20), firedOn = null))
        assertEquals(at("2026-10-27T11:20"), Reminders.nextAt(at("2026-10-26T11:21"), LocalTime.of(11, 20), firedOn = today))
        // Past the window: tomorrow, fired or not.
        assertEquals(at("2026-10-27T11:20"), Reminders.nextAt(at("2026-10-26T11:40"), LocalTime.of(11, 20), firedOn = null))
    }

    @Test fun `due only when that meal has nothing logged that log day`() {
        val lunch = entry("2026-10-26T13:10")
        assertFalse(Reminders.due(Meal.AFTERNOON, at("2026-10-26T14:30"), listOf(lunch)))
        assertTrue(Reminders.due(Meal.EVENING, at("2026-10-26T21:30"), listOf(lunch)))
        // Yesterday's dinner doesn't count for today's.
        assertTrue(Reminders.due(Meal.EVENING, at("2026-10-26T21:30"), listOf(entry("2026-10-25T20:00"))))
        // 1 a.m. still belongs to the evening before (04:00 day boundary).
        assertFalse(Reminders.due(Meal.EVENING, at("2026-10-27T01:00"), listOf(entry("2026-10-26T20:00"))))
    }

    @Test fun `a reminder survives its stored form, and junk falls back`() {
        val r = Reminder(true, LocalTime.of(9, 5))
        assertEquals(r, Reminder.decode(r.encode(), Reminder.DEFAULTS.getValue(Meal.MORNING)))
        assertEquals(Reminder.DEFAULTS.getValue(Meal.MORNING), Reminder.decode("x", Reminder.DEFAULTS.getValue(Meal.MORNING)))
        assertTrue(Reminder.DEFAULTS.values.none { it.on })   // nothing on until the user turns it on
    }

    @Test fun `the notification names the meal`() {
        assertEquals("Nothing logged for lunch yet", Reminders.title(Meal.AFTERNOON))
    }
}
