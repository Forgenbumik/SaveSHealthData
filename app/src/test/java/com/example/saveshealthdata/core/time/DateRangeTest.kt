package com.example.saveshealthdata.core.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class DateRangeTest {
    @Test fun `inclusive last date uses following midnight in selected zone`() {
        val range = DateRange(LocalDate.parse("2026-10-23"), LocalDate.parse("2026-10-23"), ZoneId.of("Europe/Moscow"))
        assertEquals("2026-10-22T21:00:00Z", range.start.toString())
        assertEquals("2026-10-23T21:00:00Z", range.endExclusive.toString())
    }

    @Test fun `DST calendar day is not assumed to be 24 hours`() {
        val range = DateRange(LocalDate.parse("2026-03-29"), LocalDate.parse("2026-03-29"), ZoneId.of("Europe/Berlin"))
        assertEquals(23, Duration.between(range.start, range.endExclusive).toHours())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `reversed dates rejected`() {
        DateRange(LocalDate.parse("2026-10-22"), LocalDate.parse("2026-10-21"), ZoneId.of("UTC"))
    }
}
