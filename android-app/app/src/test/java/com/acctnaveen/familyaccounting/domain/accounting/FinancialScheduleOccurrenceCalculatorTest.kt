package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.FinancialScheduleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FinancialScheduleOccurrenceCalculatorTest {
    private fun epoch(date: LocalDate): Long = IndianDateTime.startOfDay(date)

    private fun schedule(
        frequency: String = "MONTHLY",
        dueDate: LocalDate = LocalDate.of(2026, 1, 31),
        endDate: LocalDate? = null
    ) = FinancialScheduleEntity(
        scheduleId = "schedule-1",
        scheduleType = "RECURRING",
        title = "Monthly personal payment",
        amountPaise = 10_000L,
        direction = "EXPENSE",
        frequency = frequency,
        nextDueDate = epoch(dueDate),
        endDate = endDate?.let(::epoch)
    )

    @Test
    fun monthlySchedulePreservesOriginalMonthEndDayAfterShortMonth() {
        val result = FinancialScheduleOccurrenceCalculator.afterPostedTransaction(
            schedule(),
            epoch(LocalDate.of(2026, 2, 28)) + 12 * 60 * 60 * 1000L
        )

        assertFalse(result.shouldDeactivate)
        assertEquals(epoch(LocalDate.of(2026, 3, 31)), result.nextDueDate)
    }

    @Test
    fun missedOccurrencesAreSkippedUntilNextDateAfterPostedTransaction() {
        val result = FinancialScheduleOccurrenceCalculator.afterPostedTransaction(
            schedule(dueDate = LocalDate.of(2026, 1, 5)),
            epoch(LocalDate.of(2026, 4, 9))
        )

        assertEquals(epoch(LocalDate.of(2026, 5, 5)), result.nextDueDate)
    }

    @Test
    fun oneTimeScheduleDeactivatesAfterPosting() {
        val result = FinancialScheduleOccurrenceCalculator.afterPostedTransaction(
            schedule(frequency = "ONE_TIME"),
            epoch(LocalDate.of(2026, 1, 31))
        )

        assertTrue(result.shouldDeactivate)
        assertEquals(null, result.nextDueDate)
    }

    @Test
    fun scheduleDeactivatesWhenNextOccurrenceExceedsEndDate() {
        val result = FinancialScheduleOccurrenceCalculator.afterPostedTransaction(
            schedule(
                dueDate = LocalDate.of(2026, 1, 31),
                endDate = LocalDate.of(2026, 2, 15)
            ),
            epoch(LocalDate.of(2026, 1, 31))
        )

        assertTrue(result.shouldDeactivate)
        assertEquals(null, result.nextDueDate)
    }

    @Test
    fun quarterlyAndYearlySchedulesAdvanceByTheirConfiguredIntervals() {
        val quarterly = FinancialScheduleOccurrenceCalculator.afterPostedTransaction(
            schedule(frequency = "QUARTERLY", dueDate = LocalDate.of(2026, 1, 15)),
            epoch(LocalDate.of(2026, 1, 15))
        )
        val yearly = FinancialScheduleOccurrenceCalculator.afterPostedTransaction(
            schedule(frequency = "YEARLY", dueDate = LocalDate.of(2026, 1, 15)),
            epoch(LocalDate.of(2026, 1, 15))
        )

        assertEquals(epoch(LocalDate.of(2026, 4, 15)), quarterly.nextDueDate)
        assertEquals(epoch(LocalDate.of(2027, 1, 15)), yearly.nextDueDate)
    }
}
