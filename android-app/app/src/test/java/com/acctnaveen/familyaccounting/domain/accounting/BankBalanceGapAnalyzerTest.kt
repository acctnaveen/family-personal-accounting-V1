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
        source: String = "SMS",
        originalMessage: String? = null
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
        status = status,
        originalMessage = originalMessage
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
    fun includesRefundAndDebitReversalAsPositiveBankMovements() {
        val cases = listOf(
            draft("refund", 1_000_00L, "REFUND"),
            draft("debit-reversal", 1_000_00L, "REVERSAL", originalMessage = "Your account was debited and the transaction has been reversed.")
        )
        cases.forEach { candidate ->
            val result = BankBalanceGapAnalyzer.analyze(
                account,
                bookBalancePaise = 9_000_00L,
                drafts = listOf(candidate)
            )

            assertEquals(BankGapAnalysisStatus.EXACT_PENDING_MATCH, result.status)
            assertEquals(listOf(candidate.draftId), result.matchedDrafts.map { it.draftId })
            assertEquals(1_000_00L, result.differencePaise)
        }
    }

    @Test
    fun creditReversalIsANegativeBankMovementAndMatchesNegativeGap() {
        val result = BankBalanceGapAnalyzer.analyze(
            account,
            bookBalancePaise = 11_000_00L,
            drafts = listOf(
                draft(
                    "credit-reversal",
                    1_000_00L,
                    "REVERSAL",
                    originalMessage = "Your account was credited and the transaction has been reversed."
                )
            )
        )

        assertEquals(BankGapAnalysisStatus.EXACT_PENDING_MATCH, result.status)
        assertEquals(listOf("credit-reversal"), result.matchedDrafts.map { it.draftId })
        assertEquals(-1_000_00L, result.differencePaise)
    }

    @Test
    fun doesNotGuessDirectionForUnclearReversalSms() {
        val result = BankBalanceGapAnalyzer.analyze(
            account,
            bookBalancePaise = 9_000_00L,
            drafts = listOf(draft("unclear-reversal", 1_000_00L, "REVERSAL"))
        )

        assertEquals(BankGapAnalysisStatus.NO_PENDING_MATCH, result.status)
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
