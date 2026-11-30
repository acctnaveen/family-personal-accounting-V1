package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigDecimal

class LoanEmiCalculatorTest {
    @Test
    fun zeroInterestLoanDividesPrincipalAcrossMonths() {
        val result = LoanEmiCalculator.calculate(
            principalPaise = 1_200_000L,
            annualInterestRatePercent = BigDecimal.ZERO,
            tenureMonths = 12
        )

        assertEquals(100_000L, result.monthlyEmiPaise)
        assertEquals(0L, result.totalInterestPaise)
        assertEquals(1_200_000L, result.totalPaymentPaise)
        assertEquals(0L, result.schedule.last().closingBalancePaise)
    }

    @Test
    fun interestBearingLoanAmortisesAndTotalsReconcile() {
        val result = LoanEmiCalculator.calculate(
            principalPaise = 5_000_000_00L,
            annualInterestRatePercent = BigDecimal("8.5"),
            tenureMonths = 240
        )

        assertTrue(result.monthlyEmiPaise > 0L)
        assertTrue(result.totalInterestPaise > 0L)
        assertEquals(5_000_000_00L, result.schedule.sumOf { it.principalPaise })
        assertEquals(result.totalInterestPaise, result.schedule.sumOf { it.interestPaise })
        assertEquals(0L, result.schedule.last().closingBalancePaise)
        assertEquals(240, result.schedule.size)
    }

    @Test
    fun rejectsInvalidPrincipalRateAndTenure() {
        assertThrows(IllegalArgumentException::class.java) {
            LoanEmiCalculator.calculate(0L, BigDecimal("8.5"), 120)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LoanEmiCalculator.calculate(100_000L, BigDecimal("-1"), 12)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LoanEmiCalculator.calculate(100_000L, BigDecimal("8.5"), 0)
        }
    }
}
