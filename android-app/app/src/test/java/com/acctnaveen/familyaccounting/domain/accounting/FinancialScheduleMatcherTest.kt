package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.FinancialScheduleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FinancialScheduleMatcherTest {
    private fun epoch(date: LocalDate): Long = IndianDateTime.startOfDay(date)

    private fun draft(
        direction: String = "DEBIT",
        amountPaise: Long = 25_000L,
        party: String = "Muthoot Finance",
        eventKind: String = "ACTUAL_DEBIT",
        date: LocalDate = LocalDate.of(2026, 12, 7)
    ) = DraftTransactionEntity(
        draftId = "sms-1",
        sourceType = "SMS",
        transactionDate = epoch(date),
        amountPaise = amountPaise,
        direction = direction,
        merchantOrParty = party,
        narration = "Payment confirmed to Muthoot Finance",
        eventKind = eventKind
    )

    private fun schedule(
        type: String = "EMI",
        direction: String = "PAYMENT",
        amountPaise: Long = 25_000L,
        minimumDuePaise: Long? = null,
        title: String = "Muthoot Loan EMI",
        date: LocalDate = LocalDate.of(2026, 12, 8)
    ) = FinancialScheduleEntity(
        scheduleId = "schedule-1",
        scheduleType = type,
        title = title,
        amountPaise = amountPaise,
        direction = direction,
        frequency = "MONTHLY",
        nextDueDate = epoch(date),
        minimumDuePaise = minimumDuePaise
    )

    @Test
    fun exactMerchantAmountAndDueDateProduceHighConfidenceSuggestion() {
        val result = FinancialScheduleMatcher.suggest(draft(), listOf(schedule()))

        assertEquals(1, result.size)
        assertTrue(result.single().confidencePercent >= 90)
        assertTrue(result.single().matchReason.contains("amount exact"))
    }

    @Test
    fun creditCardMinimumPaymentCanMatchWithinStatementDueRange() {
        val result = FinancialScheduleMatcher.suggest(
            draft(amountPaise = 5_000L, party = "HDFC Credit Card"),
            listOf(
                schedule(
                    type = "CREDIT_CARD",
                    amountPaise = 20_000L,
                    minimumDuePaise = 5_000L,
                    title = "HDFC Credit Card Bill"
                )
            )
        )

        assertEquals(1, result.size)
        assertTrue(result.single().matchReason.contains("minimum and total card due"))
    }

    @Test
    fun wrongDirectionAmountOrMerchantDoesNotCreateSuggestion() {
        assertTrue(
            FinancialScheduleMatcher.suggest(
                draft(direction = "CREDIT"),
                listOf(schedule())
            ).isEmpty()
        )
        assertTrue(
            FinancialScheduleMatcher.suggest(
                draft(amountPaise = 90_000L),
                listOf(schedule())
            ).isEmpty()
        )
        assertTrue(
            FinancialScheduleMatcher.suggest(
                draft(party = "Unrelated Grocery Store"),
                listOf(schedule())
            ).isEmpty()
        )
    }

    @Test
    fun failedReminderAndInformationalSmsNeverMatchSchedules() {
        listOf("FAILED_TRANSACTION", "UPCOMING_REMINDER", "BALANCE_INFORMATION", "NON_FINANCIAL").forEach { kind ->
            assertTrue(
                kind,
                FinancialScheduleMatcher.suggest(
                    draft(eventKind = kind),
                    listOf(schedule())
                ).isEmpty()
            )
        }
    }

    @Test
    fun multipleMatchesAreRankedAndLimitedToThree() {
        val schedules = (1..5).map { index ->
            schedule().copy(scheduleId = "schedule-$index", title = "Muthoot Loan EMI $index")
        }

        val result = FinancialScheduleMatcher.suggest(draft(), schedules)

        assertEquals(3, result.size)
        assertTrue(result.zipWithNext().all { (a, b) -> a.confidencePercent >= b.confidencePercent })
    }
}
