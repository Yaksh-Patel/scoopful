package com.yaksh.thali.log

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TargetHistoryTest {
    private fun d(s: String) = LocalDate.parse(s)
    private val since = d("1970-01-01")

    @Test fun `a target holds until the next change`() {
        val h = TargetHistory.decode(null, 2000, since).with(d("2026-10-10"), 1800).with(d("2026-10-20"), 1600)
        assertEquals(2000, h.on(d("2026-10-01")))
        assertEquals(1800, h.on(d("2026-10-10")))
        assertEquals(1800, h.on(d("2026-10-19")))
        assertEquals(1600, h.on(d("2026-10-22")))
        assertEquals(1500, h.with(d("2026-10-20"), 1500).on(d("2026-10-20")))   // same day: replaced
    }

    @Test fun `days before the first record use the first`() {
        assertEquals(1800, TargetHistory.decode("2026-10-10=1800", 1800, since).on(d("2026-01-01")))
    }

    @Test fun `round trip, and junk is skipped`() {
        val h = TargetHistory.decode("2026-10-10=1800,bad,2026-13-01=5,2026-10-20=x,2026-10-21=1700", 1700, since)
        assertEquals("2026-10-10=1800,2026-10-21=1700", h.encode())
        assertEquals(h, TargetHistory.decode(h.encode(), 1700, since))
        assertEquals("1970-01-01=2000", TargetHistory.decode("", 2000, since).encode())
    }
}
