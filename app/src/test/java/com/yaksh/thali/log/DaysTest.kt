package com.yaksh.thali.log

import com.yaksh.thali.food.Nutrients
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DaysTest {

    private fun at(s: String) = LocalDateTime.parse(s)

    @Test fun `the log day turns over at 4 am, not midnight`() {
        assertEquals(LocalDate.parse("2026-10-21"), Days.logDay(at("2026-10-22T01:30")))
        assertEquals(LocalDate.parse("2026-10-21"), Days.logDay(at("2026-10-22T03:59")))
        assertEquals(LocalDate.parse("2026-10-22"), Days.logDay(at("2026-10-22T04:00")))
        assertEquals(LocalDate.parse("2026-10-22"), Days.logDay(at("2026-10-22T23:59")))
    }

    @Test fun `meals come from the clock`() {
        assertEquals(Meal.MORNING, Days.meal(LocalTime.of(4, 0)))
        assertEquals(Meal.MORNING, Days.meal(LocalTime.of(11, 59)))
        assertEquals(Meal.AFTERNOON, Days.meal(LocalTime.of(12, 0)))
        assertEquals(Meal.EVENING, Days.meal(LocalTime.of(16, 0)))   // evening chai
        assertEquals(Meal.EVENING, Days.meal(LocalTime.of(1, 30)))   // late snack: still that evening
    }

    @Test fun `entries group by meal in day order and sum`() {
        fun e(time: String, kcal: Double) = LogEntry(
            day = LocalDate.parse("2026-10-22"), loggedAt = at(time), foodCode = "X", foodName = "x", said = "x",
            quantity = 1.0, unit = "piece", sugar = null, grams = 10.0,
            nutrients = Nutrients(kcal, 1.0, 2.0, 3.0, null), input = "x",
        )
        val entries = listOf(e("2026-10-22T20:00", 300.0), e("2026-10-22T08:10", 100.0), e("2026-10-22T08:00", 50.0))
        val meals = Days.byMeal(entries)
        assertEquals(listOf(Meal.MORNING, Meal.EVENING), meals.map { it.first })
        assertEquals(listOf(50.0, 100.0), meals[0].second.map { it.nutrients.kcal })
        assertEquals(450.0, Days.total(entries).kcal, 0.0)
        assertEquals(9.0, Days.total(entries).fatG, 0.0)
    }

    @Test fun `moving an entry to a meal keeps it on its log day`() {
        val day = LocalDate.parse("2026-10-22")
        for (m in Meal.entries) {
            val t = Days.timeIn(day, m)
            assertEquals(m, Days.meal(t.toLocalTime()))
            assertEquals(day, Days.logDay(t))
        }
    }

    private fun entry(day: String, time: String, kcal: Double) = LogEntry(
        day = LocalDate.parse(day), loggedAt = at(time), foodCode = "X", foodName = "x", said = "x",
        quantity = 1.0, unit = "piece", sugar = null, grams = 10.0,
        nutrients = Nutrients(kcal, 10.0, 20.0, 5.0, null), input = "x",
    )

    @Test fun `logging on a past day lands on that day, at the meal it is now`() {
        val now = at("2026-10-22T09:15")
        assertEquals(now, Days.loggedAt(LocalDate.parse("2026-10-22"), now))
        assertEquals(at("2026-10-20T08:30"), Days.loggedAt(LocalDate.parse("2026-10-20"), now))
        // 1 a.m. is still yesterday's log day, so "today" there is yesterday, logged as is.
        val late = at("2026-10-23T01:00")
        assertEquals(late, Days.loggedAt(LocalDate.parse("2026-10-22"), late))
        // From the calendar at 1 a.m. onto an older day: evening, and on that day.
        val t = Days.loggedAt(LocalDate.parse("2026-10-19"), late)
        assertEquals(LocalDate.parse("2026-10-19"), Days.logDay(t))
        assertEquals(Meal.EVENING, Days.meal(t.toLocalTime()))
    }

    @Test fun `summaries per logged day and the average skips unlogged days`() {
        val entries = listOf(
            entry("2026-10-01", "2026-10-01T08:00", 500.0),
            entry("2026-10-01", "2026-10-01T20:00", 1500.0),
            entry("2026-10-03", "2026-10-03T13:00", 1000.0),
        )
        val days = Days.summaries(entries)
        assertEquals(setOf(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-03")), days.keys)
        assertEquals(2, days.getValue(LocalDate.parse("2026-10-01")).items)
        assertEquals(2000.0, days.getValue(LocalDate.parse("2026-10-01")).total.kcal, 0.0)
        val avg = Days.average(days.values)!!
        assertEquals(1500.0, avg.kcal, 1e-9)   // (2000 + 1000) / 2, not / 3
        assertEquals(15.0, avg.proteinG, 1e-9)
        assertEquals(null, Days.average(emptyList()))
    }

    @Test fun `month grid pads to whole weeks from the locale's first day`() {
        // October 2026 starts on a Thursday and has 31 days.
        val sunday = Days.monthGrid(java.time.YearMonth.of(2026, 10), java.time.DayOfWeek.SUNDAY)
        assertEquals(35, sunday.size)
        assertEquals(List(4) { null }, sunday.take(4))
        assertEquals(LocalDate.parse("2026-10-01"), sunday[4])
        assertEquals(LocalDate.parse("2026-10-31"), sunday[34])
        val monday = Days.monthGrid(java.time.YearMonth.of(2026, 10), java.time.DayOfWeek.MONDAY)
        assertEquals(LocalDate.parse("2026-10-01"), monday[3])
        assertEquals(35, monday.size)
        assertEquals(null, monday.last())
        // February 2026 starts on a Sunday: exactly four weeks, no padding.
        val feb = Days.monthGrid(java.time.YearMonth.of(2026, 2), java.time.DayOfWeek.SUNDAY)
        assertEquals(28, feb.size)
        assertEquals(LocalDate.parse("2026-02-01"), feb.first())
    }

    @Test fun `sittings split on a long gap and at a meal boundary, never merge across meals`() {
        val d = "2026-10-22"
        val day = listOf(
            entry(d, "${d}T07:00", 24.0),   // chai
            entry(d, "${d}T09:00", 300.0),  // breakfast: 2 h later, a new sitting
            entry(d, "${d}T09:20", 100.0),  // same sitting
            entry(d, "${d}T11:50", 50.0),   // fruit
            entry(d, "${d}T12:10", 600.0),  // 20 min later but lunch: a new sitting
            entry(d, "${d}T16:30", 80.0),   // evening chai
            entry(d, "${d}T20:30", 500.0),  // dinner
            entry(d, "2026-10-23T00:50", 90.0), // late snack, still this evening's log day
        )
        val s = Days.sittings(day.shuffled(java.util.Random(1)))
        assertEquals(7, s.size)
        assertEquals(listOf(Meal.MORNING, Meal.MORNING, Meal.MORNING, Meal.AFTERNOON, Meal.EVENING, Meal.EVENING, Meal.EVENING), s.map { it.meal })
        assertEquals(LocalTime.of(9, 0), s[1].at)
        assertEquals(400.0, s[1].kcal, 0.0)
        assertEquals(2, s[1].items)
        assertEquals(day.sumOf { it.nutrients.kcal }, s.sumOf { it.kcal }, 1e-9)
        assertEquals(emptyList<Sitting>(), Days.sittings(emptyList()))
    }
}
