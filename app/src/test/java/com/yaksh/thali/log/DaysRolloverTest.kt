package com.yaksh.thali.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** The widget's 04:00 roll-over: when the next log day starts, and when a shown day is out of date. */
class DaysRolloverTest {

    private fun at(s: String) = LocalDateTime.parse(s)

    @Test fun `before 4 am the next day starts the same morning`() {
        assertEquals(at("2026-10-22T04:00"), Days.nextDayStart(at("2026-10-22T00:00")))
        assertEquals(at("2026-10-22T04:00"), Days.nextDayStart(at("2026-10-22T03:59:59")))
    }

    @Test fun `at 4 am exactly the day has just started, so the next is tomorrow`() {
        assertEquals(at("2026-10-23T04:00"), Days.nextDayStart(at("2026-10-22T04:00")))
    }

    @Test fun `after 4 am the next day starts tomorrow morning`() {
        assertEquals(at("2026-10-23T04:00"), Days.nextDayStart(at("2026-10-22T04:00:01")))
        assertEquals(at("2026-10-23T04:00"), Days.nextDayStart(at("2026-10-22T13:30")))
        assertEquals(at("2026-10-23T04:00"), Days.nextDayStart(at("2026-10-22T23:59")))
    }

    @Test fun `it crosses month, leap-day and year ends`() {
        assertEquals(at("2026-11-01T04:00"), Days.nextDayStart(at("2026-10-31T21:00")))
        assertEquals(at("2028-02-29T04:00"), Days.nextDayStart(at("2028-02-28T10:00")))
        assertEquals(at("2027-01-01T04:00"), Days.nextDayStart(at("2026-12-31T23:00")))
        // Past midnight on New Year's Day, still the old year's log day.
        assertEquals(at("2027-01-01T04:00"), Days.nextDayStart(at("2027-01-01T02:00")))
    }

    @Test fun `the next start is always after now and within a day`() {
        var t = at("2026-12-30T00:00")
        while (t < at("2027-01-02T00:00")) {
            val next = Days.nextDayStart(t)
            assertTrue("$t -> $next", next > t && !next.isAfter(t.plusDays(1)))
            assertEquals(Days.logDay(t).plusDays(1), Days.logDay(next))
            t = t.plusMinutes(7)
        }
    }

    @Test fun `a shown day goes stale at 4 am, not midnight`() {
        val shown = LocalDate.parse("2026-10-22")
        assertFalse(Days.isStale(shown, at("2026-10-22T04:00")))
        assertFalse(Days.isStale(shown, at("2026-10-23T03:59")))
        assertTrue(Days.isStale(shown, at("2026-10-23T04:00")))
        assertTrue(Days.isStale(shown, at("2026-10-22T03:59")))   // the clock went back: also reload
    }

    @Test fun `nothing shown yet is stale`() {
        assertTrue(Days.isStale(null, at("2026-10-22T12:00")))
    }
}
