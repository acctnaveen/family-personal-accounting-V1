package com.acctnaveen.familyaccounting.feature.reports

import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class RecurringPatternDateTest {
    @Test
    fun reportWindowUsesIndianLocalTodayAndInclusiveDayBoundaries() {
        // 18:45 UTC is already 00:15 on the following day in India.
        val now = Instant.parse("2026-12-07T18:45:00Z").toEpochMilli()

        val range = recurringPatternDateRange(now)

        assertEquals(IndianDateTime.startOfDay(LocalDate.of(2026, 6, 8)), range.first)
        assertEquals(IndianDateTime.endOfDay(LocalDate.of(2026, 12, 8)), range.last)
    }

    @Test
    fun displayedTransactionDateUsesIndiaLocalCalendarDate() {
        // 20:00 UTC is 01:30 IST on 8 December, not 7 December.
        val timestamp = Instant.parse("2026-12-07T20:00:00Z").toEpochMilli()

        assertEquals(LocalDate.of(2026, 12, 8), recurringPatternDate(timestamp))
    }
}
