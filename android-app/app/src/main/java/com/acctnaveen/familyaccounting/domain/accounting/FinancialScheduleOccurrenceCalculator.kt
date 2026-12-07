package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.FinancialScheduleEntity
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

data class FinancialScheduleAdvance(
    val nextDueDate: Long?,
    val shouldDeactivate: Boolean
)

/** Advances a reminder only after the linked draft has actually been posted. */
object FinancialScheduleOccurrenceCalculator {
    fun afterPostedTransaction(
        schedule: FinancialScheduleEntity,
        transactionDate: Long
    ): FinancialScheduleAdvance {
        if (schedule.frequency.equals("ONE_TIME", ignoreCase = true)) {
            return FinancialScheduleAdvance(nextDueDate = null, shouldDeactivate = true)
        }

        val dueDate = Instant.ofEpochMilli(schedule.nextDueDate)
            .atZone(IndianDateTime.zone)
            .toLocalDate()
        val originalDayOfMonth = dueDate.dayOfMonth
        var nextDate = addInterval(dueDate, schedule.frequency, originalDayOfMonth)
        var nextMillis = IndianDateTime.startOfDay(nextDate)

        while (nextMillis <= transactionDate) {
            nextDate = addInterval(nextDate, schedule.frequency, originalDayOfMonth)
            nextMillis = IndianDateTime.startOfDay(nextDate)
        }

        if (schedule.endDate != null && nextMillis > schedule.endDate) {
            return FinancialScheduleAdvance(nextDueDate = null, shouldDeactivate = true)
        }
        return FinancialScheduleAdvance(nextDueDate = nextMillis, shouldDeactivate = false)
    }

    private fun addInterval(date: LocalDate, frequency: String, originalDay: Int): LocalDate {
        val nextMonth = when (frequency.uppercase()) {
            "WEEKLY" -> return date.plusWeeks(1)
            "QUARTERLY" -> YearMonth.from(date).plusMonths(3)
            "YEARLY" -> YearMonth.from(date).plusYears(1)
            else -> YearMonth.from(date).plusMonths(1)
        }
        return nextMonth.atDay(originalDay.coerceAtMost(nextMonth.lengthOfMonth()))
    }
}
