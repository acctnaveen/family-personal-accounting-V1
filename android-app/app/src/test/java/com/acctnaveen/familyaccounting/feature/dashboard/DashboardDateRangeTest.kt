package com.acctnaveen.familyaccounting.feature.dashboard

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DashboardDateRangeTest {
    private val india = ZoneId.of("Asia/Kolkata")

    @Test
    fun todayModeIncludesOnlyToday() {
        val today = LocalDate.of(2026, 12, 8)
        val range = resolveDashboardDateRange("TODAY", today, null, null, india)

        assertEquals(today, range.fromDate)
        assertEquals(today, range.toDate)
        assertEquals(today.atStartOfDay(india).toInstant().toEpochMilli(), range.startInclusiveMillis)
        assertEquals(today.plusDays(1).atStartOfDay(india).toInstant().toEpochMilli() - 1L, range.endInclusiveMillis)
    }

    @Test
    fun upToTodayStartsAtIndianFinancialYearBeginning() {
        val today = LocalDate.of(2026, 12, 8)
        val range = resolveDashboardDateRange("UP_TO_TODAY", today, null, null, india)

        assertEquals(LocalDate.of(2026, 4, 1), range.fromDate)
        assertEquals(today, range.toDate)
    }

    @Test
    fun customRangeUsesBothInclusiveDates() {
        val from = LocalDate.of(2026, 11, 20)
        val to = LocalDate.of(2026, 12, 8)
        val range = resolveDashboardDateRange("CUSTOM", to, from, to, india)

        assertEquals(from, range.fromDate)
        assertEquals(to, range.toDate)
        assertEquals(from.atStartOfDay(india).toInstant().toEpochMilli(), range.startInclusiveMillis)
        assertEquals(to.plusDays(1).atStartOfDay(india).toInstant().toEpochMilli() - 1L, range.endInclusiveMillis)
    }

    @Test
    fun customEndBeforeStartIsClampedToStart() {
        val from = LocalDate.of(2026, 12, 8)
        val earlier = from.minusDays(2)
        val range = resolveDashboardDateRange("CUSTOM", from, from, earlier, india)

        assertEquals(from, range.fromDate)
        assertEquals(from, range.toDate)
    }

    @Test
    fun januaryFinancialYearStartsInPreviousCalendarYear() {
        val today = LocalDate.of(2027, 1, 12)
        val range = resolveDashboardDateRange("UP_TO_TODAY", today, null, null, india)

        assertEquals(LocalDate.of(2026, 4, 1), range.fromDate)
        assertEquals(today, range.toDate)
    }
}
