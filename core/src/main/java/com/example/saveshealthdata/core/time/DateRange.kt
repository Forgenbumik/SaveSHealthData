package com.example.saveshealthdata.core.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Calendar dates are inclusive; queries use [start, endExclusive) in the chosen zone. */
data class DateRange(val first: LocalDate, val last: LocalDate, val zone: ZoneId) {
    init { require(!last.isBefore(first)) { "Дата окончания раньше даты начала" } }
    val start: Instant get() = first.atStartOfDay(zone).toInstant()
    val endExclusive: Instant get() = last.plusDays(1).atStartOfDay(zone).toInstant()
}
