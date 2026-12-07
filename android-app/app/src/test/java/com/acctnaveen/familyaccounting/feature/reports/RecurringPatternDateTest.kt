package com.acctnaveen.familyaccounting.feature.reports

import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class RecurringPatternDateTest {

    private fun draft(
        eventKind: String = "ACTUAL_DEBIT",
        purpose: String? = "PERSONAL_EXPENSE",
        direction: String = "DEBIT",
        status: String = "POSTED",
        sourceType: String = "SMS"
    ) = DraftTransactionEntity(
        draftId = "draft-1",
        sourceType = sourceType,
        transactionDate = Instant.parse("2026-12-07T20:00:00Z").toEpochMilli(),
        amountPaise = 12_500L,
        direction = direction,
        merchantOrParty = "Monthly Utility Provider",
        narration = "Payment to utility provider",
        status = status,
        eventKind = eventKind,
        confirmedPurpose = purpose
    )

    @Test
    fun recurringAnalysisAcceptsPostedFinancialSmsMovement() {
        assertEquals(true, isRecurringPatternCandidate(draft()))
    }

    @Test
    fun recurringAnalysisExcludesRefundsReversalsAndNonMovements() {
        val excluded = listOf(
            draft(eventKind = "REFUND"),
            draft(eventKind = "REVERSAL"),
            draft(purpose = "REVERSAL"),
            draft(eventKind = "FAILED_TRANSACTION"),
            draft(eventKind = "UPCOMING_REMINDER"),
            draft(eventKind = "BALANCE_INFORMATION"),
            draft(eventKind = "MANDATE_INFORMATION"),
            draft(direction = "TRANSFER"),
            draft(status = "PENDING_REVIEW"),
            draft(sourceType = "BANK_STATEMENT")
        )

        excluded.forEach { candidate ->
            assertEquals(candidate.eventKind + "/" + candidate.confirmedPurpose, false,
                isRecurringPatternCandidate(candidate))
        }
    }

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
