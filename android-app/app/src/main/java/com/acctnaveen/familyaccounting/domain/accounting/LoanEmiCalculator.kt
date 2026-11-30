package com.acctnaveen.familyaccounting.domain.accounting

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

data class LoanEmiMonth(
    val monthNumber: Int,
    val openingBalancePaise: Long,
    val emiPaise: Long,
    val interestPaise: Long,
    val principalPaise: Long,
    val closingBalancePaise: Long
)

data class LoanEmiResult(
    val principalPaise: Long,
    val annualInterestRatePercent: BigDecimal,
    val tenureMonths: Int,
    val monthlyEmiPaise: Long,
    val totalInterestPaise: Long,
    val totalPaymentPaise: Long,
    val schedule: List<LoanEmiMonth>
)

object LoanEmiCalculator {
    private val mathContext = MathContext.DECIMAL128

    fun calculate(
        principalPaise: Long,
        annualInterestRatePercent: BigDecimal,
        tenureMonths: Int
    ): LoanEmiResult {
        require(principalPaise > 0L) { "Loan amount must be greater than zero." }
        require(annualInterestRatePercent >= BigDecimal.ZERO) { "Interest rate cannot be negative." }
        require(annualInterestRatePercent <= BigDecimal("100")) { "Interest rate cannot exceed 100%." }
        require(tenureMonths in 1..600) { "Tenure must be between 1 and 600 months." }

        val principal = BigDecimal.valueOf(principalPaise)
        val monthlyRate = annualInterestRatePercent.divide(
            BigDecimal("1200"),
            mathContext
        )
        val rawEmi = if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
            principal.divide(BigDecimal.valueOf(tenureMonths.toLong()), mathContext)
        } else {
            val growth = BigDecimal.ONE.add(monthlyRate).pow(tenureMonths, mathContext)
            principal.multiply(monthlyRate, mathContext)
                .multiply(growth, mathContext)
                .divide(growth.subtract(BigDecimal.ONE, mathContext), mathContext)
        }
        val monthlyEmi = rawEmi.setScale(0, RoundingMode.HALF_UP).longValueExact().coerceAtLeast(1L)

        var balance = principalPaise
        var totalInterest = 0L
        val schedule = ArrayList<LoanEmiMonth>(tenureMonths)

        for (month in 1..tenureMonths) {
            val opening = balance
            val interest = BigDecimal.valueOf(opening)
                .multiply(monthlyRate, mathContext)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            val scheduledPrincipal = (monthlyEmi - interest).coerceAtLeast(0L)
            val principalPaid = if (month == tenureMonths) opening else minOf(opening, scheduledPrincipal)
            val actualEmi = Math.addExact(principalPaid, interest)
            balance = Math.subtractExact(opening, principalPaid)
            totalInterest = Math.addExact(totalInterest, interest)

            schedule += LoanEmiMonth(
                monthNumber = month,
                openingBalancePaise = opening,
                emiPaise = actualEmi,
                interestPaise = interest,
                principalPaise = principalPaid,
                closingBalancePaise = balance
            )
        }

        require(balance == 0L) { "Unable to amortise the loan within the selected tenure." }
        return LoanEmiResult(
            principalPaise = principalPaise,
            annualInterestRatePercent = annualInterestRatePercent,
            tenureMonths = tenureMonths,
            monthlyEmiPaise = schedule.first().emiPaise,
            totalInterestPaise = totalInterest,
            totalPaymentPaise = Math.addExact(principalPaise, totalInterest),
            schedule = schedule
        )
    }
}
