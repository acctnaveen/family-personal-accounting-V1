package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FinancialYearResolverTest {
    private val ist = ZoneId.of("Asia/Kolkata")

    @Test
    fun resolvesMarchThirtyFirstToPreviousFinancialYear() {
        val millis = LocalDate.of(2027, 3, 31)
            .atStartOfDay(ist).toInstant().toEpochMilli()

        val period = FinancialYearResolver.periodForEpochMillis(millis, ist)

        assertEquals("2026-27", period.label)
        assertEquals(2026, period.startYear)
    }

    @Test
    fun resolvesAprilFirstToNewFinancialYear() {
        val millis = LocalDate.of(2027, 4, 1)
            .atStartOfDay(ist).toInstant().toEpochMilli()

        val period = FinancialYearResolver.periodForEpochMillis(millis, ist)

        assertEquals("2027-28", period.label)
    }

    @Test
    fun createsInclusiveLocalDateBoundaries() {
        val period = FinancialYearCalculator.forStartYear(2026)
        val entity = FinancialYearResolver.entityFor(period, ist, createdAt = 123L)

        assertEquals("FY-2026", entity.financialYearId)
        assertEquals("FY 2026-27", entity.label)
        assertEquals(
            LocalDate.of(2026, 4, 1).atStartOfDay(ist).toInstant().toEpochMilli(),
            entity.startDate
        )
        assertEquals(
            LocalDate.of(2027, 3, 31).atTime(23, 59, 59, 999_000_000)
                .atZone(ist).toInstant().toEpochMilli(),
            entity.endDate
        )
        assertEquals("OPEN", entity.status)
        assertEquals(123L, entity.createdAt)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeTimestamp() {
        FinancialYearResolver.periodForEpochMillis(-1L, ist)
    }
}
