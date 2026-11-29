
package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FinancialYearCalculatorTest {

    @Test
    fun aprilFirst_startsNewFinancialYear() {
        val result = FinancialYearCalculator.forDate(
            LocalDate.of(2026, 4, 1)
        )

        assertEquals(2026, result.startYear)
        assertEquals(LocalDate.of(2026, 4, 1), result.startDate)
        assertEquals(LocalDate.of(2027, 3, 31), result.endDate)
        assertEquals("2026-27", result.label)
    }

    @Test
    fun marchThirtyFirst_belongsToPreviousFinancialYear() {
        val result = FinancialYearCalculator.forDate(
            LocalDate.of(2027, 3, 31)
        )

        assertEquals(2026, result.startYear)
        assertEquals("2026-27", result.label)
    }

    @Test
    fun january_belongsToPreviousFinancialYear() {
        val result = FinancialYearCalculator.forDate(
            LocalDate.of(2027, 1, 15)
        )

        assertEquals(2026, result.startYear)
        assertEquals("2026-27", result.label)
    }

    @Test
    fun marchFirst_belongsToPreviousFinancialYear() {
        val result = FinancialYearCalculator.forDate(
            LocalDate.of(2026, 3, 1)
        )

        assertEquals(2025, result.startYear)
        assertEquals("2025-26", result.label)
    }

    @Test
    fun leapYear_financialYearEndsOnMarchThirtyFirst() {
        val result = FinancialYearCalculator.forStartYear(2023)

        assertEquals(LocalDate.of(2023, 4, 1), result.startDate)
        assertEquals(LocalDate.of(2024, 3, 31), result.endDate)
        assertTrue(
            FinancialYearCalculator.containsDate(
                result,
                LocalDate.of(2024, 2, 29)
            )
        )
    }

    @Test
    fun containsDate_includesBothFinancialYearBoundaries() {
        val period = FinancialYearCalculator.forStartYear(2026)

        assertTrue(
            FinancialYearCalculator.containsDate(
                period,
                LocalDate.of(2026, 4, 1)
            )
        )

        assertTrue(
            FinancialYearCalculator.containsDate(
                period,
                LocalDate.of(2027, 3, 31)
            )
        )
    }

    @Test
    fun containsDate_excludesDatesOutsideFinancialYear() {
        val period = FinancialYearCalculator.forStartYear(2026)

        assertFalse(
            FinancialYearCalculator.containsDate(
                period,
                LocalDate.of(2026, 3, 31)
            )
        )

        assertFalse(
            FinancialYearCalculator.containsDate(
                period,
                LocalDate.of(2027, 4, 1)
            )
        )
    }

    @Test
    fun forStartYear_rejectsUnsupportedYear() {
        var exceptionThrown = false

        try {
            FinancialYearCalculator.forStartYear(9999)
        } catch (exception: IllegalArgumentException) {
            exceptionThrown = true
        }

        assertTrue(exceptionThrown)
    }
}
