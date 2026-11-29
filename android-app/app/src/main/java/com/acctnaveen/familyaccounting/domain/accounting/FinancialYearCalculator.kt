
package com.acctnaveen.familyaccounting.domain.accounting

import java.time.LocalDate

data class FinancialYearPeriod(
    val startYear: Int,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val label: String
)

object FinancialYearCalculator {

    /**
     * Indian financial year:
     * 1 April to 31 March.
     */
    fun forDate(date: LocalDate): FinancialYearPeriod {
        val startYear = if (date.monthValue >= 4) {
            date.year
        } else {
            date.year - 1
        }

        return forStartYear(startYear)
    }

    /**
     * Creates a financial year for the supplied starting year.
     * Example: 2026 means 01-Apr-2026 to 31-Mar-2027.
     */
    fun forStartYear(startYear: Int): FinancialYearPeriod {
        require(startYear in 1900..9998) {
            "Financial year starting year is out of supported range."
        }

        val startDate = LocalDate.of(startYear, 4, 1)
        val endDate = LocalDate.of(startYear + 1, 3, 31)

        return FinancialYearPeriod(
            startYear = startYear,
            startDate = startDate,
            endDate = endDate,
            label = "$startYear-${(startYear + 1).toString().takeLast(2)}"
        )
    }

    fun containsDate(
        period: FinancialYearPeriod,
        date: LocalDate
    ): Boolean {
        return !date.isBefore(period.startDate) &&
            !date.isAfter(period.endDate)
    }
}
