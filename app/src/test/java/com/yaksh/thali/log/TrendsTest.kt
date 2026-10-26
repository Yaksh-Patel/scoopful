package com.yaksh.thali.log

import com.yaksh.thali.food.Nutrients
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/** History's numbers: period bounds, the counted-day rule, and everything averaged over it. */
class TrendsTest {

    private fun d(s: String) = LocalDate.parse(s)

    private var id = 0L
    private fun e(
        at: String, kcal: Double, code: String = "F", name: String = code, sugar: Double? = null,
        fibre: Double? = null, cholesterol: Double? = null,
    ): LogEntry {
        val t = LocalDateTime.parse(at)
        return LogEntry(
            id = ++id, day = Days.logDay(t), loggedAt = t, foodCode = code, foodName = name, said = name,
            quantity = 1.0, unit = "piece", sugar = null, grams = 100.0,
            nutrients = Nutrients(kcal, kcal / 40, kcal / 8, kcal / 90, sugar, fibre, cholesterol), input = "",
        )
    }

    /** A full day: breakfast and dinner, [kcal] split evenly. */
    private fun day(date: String, kcal: Double, code: String = "F") =
        listOf(e("${date}T08:00", kcal / 2, code), e("${date}T20:00", kcal / 2, code))

    private val flat = { _: LocalDate -> 2000 }

    @Test fun `spans follow the locale week start and the calendar`() {
        val thu = d("2026-10-22")
        assertEquals(Span(Period.WEEK, d("2026-10-19"), d("2026-10-25")), Span.of(Period.WEEK, thu, DayOfWeek.MONDAY))
        assertEquals(Span(Period.WEEK, d("2026-10-18"), d("2026-10-24")), Span.of(Period.WEEK, thu, DayOfWeek.SUNDAY))
        assertEquals(Span(Period.MONTH, d("2026-10-01"), d("2026-10-31")), Span.of(Period.MONTH, thu))
        assertEquals(Span(Period.YEAR, d("2026-01-01"), d("2026-12-31")), Span.of(Period.YEAR, thu))
        assertEquals(Span(Period.MONTH, d("2026-09-01"), d("2026-09-30")), Span.of(Period.MONTH, thu).shift(-1))
        assertEquals(d("2026-10-12"), Span.of(Period.WEEK, thu).shift(-1).start)
        assertEquals(7, Span.of(Period.WEEK, thu).days.size)
    }

    @Test fun `a day counts with two meals, not one`() {
        assertTrue(Trends.counts(day("2026-10-01", 1000.0)))
        assertFalse(Trends.counts(listOf(e("2026-10-01T08:00", 300.0), e("2026-10-01T09:30", 200.0))))
        // 1 a.m. belongs to the evening before (04:00 boundary): breakfast + that is two meals.
        assertTrue(Trends.counts(listOf(e("2026-10-01T08:00", 300.0), e("2026-10-02T01:00", 200.0))))
    }

    @Test fun `averages skip partial and unlogged days but still count them as logged`() {
        val entries = day("2026-10-01", 2000.0) + day("2026-10-03", 1000.0) + e("2026-10-05T08:00", 300.0)
        val t = Trends.of(Span.of(Period.MONTH, d("2026-10-01")), entries, today = d("2026-10-22"), targetOn = flat)
        assertEquals(22, t.elapsedDays)
        assertEquals(3, t.loggedDays)
        assertEquals(2, t.countedDays)
        assertEquals(1500.0, t.average!!.kcal, 1e-9)
        val bar = t.bars.single { it.key == d("2026-10-05") }
        assertTrue(bar.partial)
        assertEquals(300.0, bar.kcal!!, 1e-9)
        assertNull(t.bars.single { it.key == d("2026-10-02") }.kcal)
    }

    @Test fun `a finished or future span`() {
        val sep = Trends.of(Span.of(Period.MONTH, d("2026-09-01")), emptyList(), today = d("2026-10-22"), targetOn = flat)
        assertEquals(30, sep.elapsedDays)
        assertNull(sep.average)
        assertNull(sep.change)
        assertNull(sep.mealShares)
        val nov = Trends.of(Span.of(Period.MONTH, d("2026-11-01")), emptyList(), today = d("2026-10-22"), targetOn = flat)
        assertEquals(0, nov.elapsedDays)
    }

    @Test fun `days before the first log ever aren't missed days`() {
        val entries = day("2026-08-10", 1800.0)
        val year = Trends.of(Span.of(Period.YEAR, d("2026-10-22")), entries, d("2026-10-22"), flat, firstLogged = d("2026-08-10"))
        assertEquals(74, year.elapsedDays)   // 10 Aug to 22 Oct, not 295 from 1 Jan
        val july = Trends.of(Span.of(Period.MONTH, d("2026-07-01")), emptyList(), d("2026-10-22"), flat, firstLogged = d("2026-08-10"))
        assertEquals(0, july.elapsedDays)
    }

    @Test fun `change is against the previous period's counted days`() {
        val entries = day("2026-09-10", 1600.0) + day("2026-09-11", 1800.0) + e("2026-09-12T08:00", 100.0) +
            day("2026-10-02", 2000.0)
        val t = Trends.of(Span.of(Period.MONTH, d("2026-10-01")), entries, today = d("2026-10-22"), targetOn = flat)
        assertEquals(300.0, t.change!!, 1e-9)   // 2000 vs (1600 + 1800) / 2
    }

    @Test fun `each day is measured against its own target`() {
        val history = TargetHistory.decode("2026-10-01=2000,2026-10-10=1500", 1500, d("1970-01-01"))
        val entries = day("2026-10-05", 1800.0) + day("2026-10-12", 1400.0)
        val t = Trends.of(Span.of(Period.MONTH, d("2026-10-01")), entries, today = d("2026-10-22"), targetOn = history::on)
        assertEquals(1750.0, t.target!!, 1e-9)
        assertEquals(2000.0, t.bars.single { it.key == d("2026-10-05") }.target, 0.0)
        assertEquals(1500.0, t.bars.single { it.key == d("2026-10-12") }.target, 0.0)
    }

    @Test fun `foods by times logged and by kcal, partial days included`() {
        val entries = listOf(
            e("2026-10-01T08:00", 95.0, "chai", "Masala chai"), e("2026-10-01T17:00", 95.0, "chai", "Masala chai"),
            e("2026-10-01T13:00", 600.0, "biryani", "Biryani"),
            e("2026-10-02T08:00", 95.0, "chai", "Masala chai"),
        )
        val t = Trends.of(Span.of(Period.MONTH, d("2026-10-01")), entries, today = d("2026-10-22"), targetOn = flat)
        assertEquals(listOf("Masala chai", "Biryani"), t.mostLogged.map { it.name })
        assertEquals(3, t.mostLogged.first().times)
        assertEquals(listOf("Biryani", "Masala chai"), t.biggestSources.map { it.name })
        assertEquals(885.0, t.totalKcal, 1e-9)
    }

    @Test fun `meal shares, weekdays and free sugar come from counted days`() {
        val entries = listOf(
            e("2026-10-05T08:00", 300.0, sugar = 10.0), e("2026-10-05T13:00", 500.0, sugar = null),
            e("2026-10-05T20:00", 200.0, sugar = 6.0),
            e("2026-10-12T08:00", 1000.0, sugar = 4.0), e("2026-10-12T20:00", 1000.0, sugar = 0.0),
            e("2026-10-06T08:00", 5000.0, sugar = 50.0), // partial: left out
        )
        val t = Trends.of(Span.of(Period.MONTH, d("2026-10-01")), entries, today = d("2026-10-22"), targetOn = flat)
        assertEquals(mapOf(Meal.MORNING to 43, Meal.AFTERNOON to 17, Meal.EVENING to 40), t.mealShares)
        assertEquals(1500.0, t.weekdays.getValue(DayOfWeek.MONDAY), 1e-9)   // 5th and 12th are Mondays
        assertEquals(setOf(DayOfWeek.MONDAY), t.weekdays.keys)
        assertEquals(10.0, t.freeSugar!!.perDay, 1e-9)   // (10 + 6 + 4 + 0) / 2 counted days
        assertEquals(80, t.freeSugar!!.knownPercent)     // 4 of 5 items
    }

    @Test fun `fibre and cholesterol average only the days where every item has a figure`() {
        val entries = listOf(
            e("2026-10-05T08:00", 300.0, fibre = 4.0, cholesterol = 200.0), e("2026-10-05T20:00", 500.0),  // logged before chunk 28
            e("2026-10-12T08:00", 400.0, fibre = 6.0, cholesterol = 0.0), e("2026-10-12T20:00", 600.0, fibre = 10.0),
            e("2026-10-13T08:00", 400.0, fibre = 2.0, cholesterol = 50.0), e("2026-10-13T20:00", 600.0, fibre = 4.0, cholesterol = 10.0),
        )
        val t = Trends.of(Span.of(Period.MONTH, d("2026-10-01")), entries, today = d("2026-10-22"), targetOn = flat)
        // The 5th would undercount (one item unknown): left out, not averaged in at 4 g.
        assertEquals(WholeDaysAverage(11.0, 2, 3), t.fibre)           // (16 + 6) / 2 whole days
        assertEquals(WholeDaysAverage(60.0, 1, 3), t.cholesterol)     // only the 13th is whole
        val old = Trends.of(Span.of(Period.MONTH, d("2026-10-01")), day("2026-10-05", 1800.0), today = d("2026-10-22"), targetOn = flat)
        assertNull(old.fibre)                               // nothing known: no figure at all, not 0
    }

    @Test fun `a day's sum counts the items that have a figure, and says how many don't`() {
        val es = listOf(e("2026-10-05T08:00", 300.0, fibre = 4.0), e("2026-10-05T13:00", 500.0, fibre = 2.5, cholesterol = 30.0), e("2026-10-05T20:00", 200.0))
        val total = Days.total(es)
        assertEquals(6.5, total.fibreG!!, 1e-9)
        assertEquals(30.0, total.cholesterolMg!!, 1e-9)
        assertEquals(Unknowns(items = 3, fibre = 1, cholesterol = 2), Days.unknowns(es))
        assertNull(Days.total(listOf(e("2026-10-05T08:00", 300.0))).fibreG)
    }

    @Test fun `a year is twelve monthly averages`() {
        val entries = day("2026-03-02", 1800.0) + day("2026-03-03", 2200.0) + e("2026-04-01T08:00", 500.0)
        val t = Trends.of(Span.of(Period.YEAR, d("2026-10-22")), entries, today = d("2026-10-22"), targetOn = flat)
        assertEquals(12, t.bars.size)
        assertEquals(2000.0, t.bars[2].kcal!!, 1e-9)
        assertNull(t.bars[3].kcal)   // April only has a partial day
        assertEquals(d("2026-03-01"), t.bars[2].key)
    }
}
