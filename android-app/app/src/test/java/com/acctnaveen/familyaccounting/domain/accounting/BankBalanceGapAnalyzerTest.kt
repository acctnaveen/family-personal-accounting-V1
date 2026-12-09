package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BankBalanceGapAnalyzerTest {
    private val account = BankAccountEntity(
        accountId = "bank-1",
        bankName = "Punjab National Bank",
        accountLast4 = "2708",
        lastSmsBalancePaise = 10_000_00L,
        lastSmsBalanceDate = 1_000L
    )

    private fun draft(
        id: String,
        amount: Long,
        direction: String = "CREDIT",
        bank: String = "Punjab National Bank",
        last4: String = "2708",
        date: Long = 900L,
        status: String = "PENDING_REVIEW",
        source: String = "SMS"
    ) = DraftTransactionEntity(
        draftId = id,
        sourceType = source,
        transactionDate = date,
        amountPaise = amount,
        direction = direction,
        merchantOrParty = "Test party",
        narration = "Test SMS",
        bankName = bank,
        accountLast4 = last4,
        status = status
    )

    @Test
    fun identifiesOneExactPendingCreditAsGapCause() {
        val result = BankBalanceGapAnalyzer.analyze(
            account,
            bookBalancePaise = 9_000_00L,
            drafts = listOf(draft("credit", 1_000_00L))
        )

        assertEquals(BankGapAnalysisStatus.EXACT_PENDING_MATCH, result.status)
        assertEquals(listOf("credit"), result.matchedDrafts.map { it.draftId })
        assertEquals(1_000_00L, result.differencePaise)
    }

    @Test
    fun identifiesUniqueCombinationIncludingDebitAndCredit() {
        val result = BankBalanceGapAnalyzer.analyze(
            account,
            bookBalancePaise = 9_500_00L,
            drafts = listOf(
                draft("credit", 1_000_00L, "CREDIT"),
                draft("debit", 500_00L, "DEBIT")
            )
        )

        assertEquals(BankGapAnalysisStatus.EXACT_PENDING_MATCH, result.status)
        assertEquals(setOf("credit", "debit"), result.matchedDrafts.map { it.draftId }.toSet())
    }

    @Test
    fun doesNotUseWrongAccountFuturePostedOrNonSmsDrafts() {
        val result = BankBalanceGapAnalyzer.analyze(
            account,
            bookBalancePaise = 9_000_00L,
            drafts = listOf(
                draft("wrong-account", 1_000_00L, last4 = "9999"),
                draft("future", 1_000_00L, date = 1_001L),
                draft("posted", 1_000_00L, status = "POSTED"),
                draft("manual", 1_000_00L, source = "MANUAL")
            )
        )

        assertEquals(BankGapAnalysisStatus.NO_PENDING_MATCH, result.status)
        assertTrue(result.matchedDrafts.isEmpty())
    }


    @Test
    fun includesRefundAndReversalCreditsInExactGapMatches() {
        listOf("REFUND", "REVERSAL").forEach { direction ->
            val draftId = direction.lowercase()
            val result = BankBalanceGapAnalyzer.analyze(
                account,
                bookBalancePaise = 9_000_00L,
                drafts = listOf(draft(draftId, 1_000_00L, direction))
            )

            assertEquals(BankGapAnalysisStatus.EXACT_PENDING_MATCH, result.status)
            assertEquals(listOf(draftId), result.matchedDrafts.map { it.draftId })
            assertEquals(1_000_00L, result.differencePaise)
        }
    }

    @Test
    fun reportsAmbiguousCombinationInsteadOfGuessing() {
        val result = BankBalanceGapAnalyzer.analyze(
            account,
            bookBalancePaise = 9_000_00L,
            drafts = listOf(
                draft("one", 1_000_00L),
                draft("two", 600_00L),
                draft("three", 400_00L)
            )
        )

        assertEquals(BankGapAnalysisStatus.MULTIPLE_POSSIBLE_MATCHES, result.status)
        assertTrue(result.matchedDrafts.isEmpty())
    }

    @Test
    fun reportsNoGapWhenBalancesMatch() {
        val result = BankBalanceGapAnalyzer.analyze(
            account,
            bookBalancePaise = 10_000_00L,
            drafts = emptyList()
        )

        assertEquals(BankGapAnalysisStatus.NO_GAP, result.status)
        assertEquals(0L, result.differencePaise)
    }
}
