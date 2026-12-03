package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionSuggestionServiceTest {

    private val service = TransactionSuggestionService()

    private fun request(
        purposeConfirmed: Boolean = true,
        eventKind: String = "COMPLETED_TRANSACTION",
        direction: String = "DEBIT",
        sourceFingerprint: String = "sms-1",
        knownPostedFingerprints: Set<String> = emptySet(),
        amountPaise: Long = 15_000L,
        historicalAmountsPaise: List<Long> = listOf(10_000L, 12_000L, 15_000L, 18_000L),
        candidateLedgerId: String? = "ledger-food",
        approvedPostingCount: Int = 5
    ) = TransactionSuggestionRequest(
        merchantName = "Coffee Corner",
        direction = direction,
        amountPaise = amountPaise,
        sourceFingerprint = sourceFingerprint,
        knownPostedFingerprints = knownPostedFingerprints,
        eventKind = eventKind,
        purposeConfirmed = purposeConfirmed,
        candidateLedgerId = candidateLedgerId,
        approvedPostingCount = approvedPostingCount,
        historicalAmountsPaise = historicalAmountsPaise
    )

    @Test
    fun approvedMerchantAndConfirmedPurposeProduceExplainableSuggestion() {
        val result = service.evaluate(request())

        assertEquals(IntelligenceDecision.SUGGESTED, result.decision)
        assertEquals(95, result.confidencePercent)
        assertEquals("ledger-food", result.suggestedLedgerId)
        assertTrue(result.reasons.isNotEmpty())
    }

    @Test
    fun unconfirmedPurposeNeverProducesLedgerSuggestion() {
        val result = service.evaluate(request(purposeConfirmed = false))

        assertEquals(IntelligenceDecision.NEEDS_REVIEW, result.decision)
        assertNull(result.suggestedLedgerId)
    }

    @Test
    fun reminderIsBlockedEvenWhenMerchantRuleMatches() {
        val result = service.evaluate(request(eventKind = "UPCOMING_REMINDER"))

        assertEquals(IntelligenceDecision.BLOCKED, result.decision)
        assertNull(result.suggestedLedgerId)
    }

    @Test
    fun alreadyPostedFingerprintBlocksDuplicateSuggestion() {
        val result = service.evaluate(
            request(knownPostedFingerprints = setOf("sms-1"))
        )

        assertEquals(IntelligenceDecision.BLOCKED, result.decision)
        assertTrue(result.duplicateDetected)
        assertNull(result.suggestedLedgerId)
    }

    @Test
    fun unusualAmountSuppressesOtherwiseValidSuggestion() {
        val result = service.evaluate(
            request(
                amountPaise = 500_000L,
                historicalAmountsPaise = listOf(10_000L, 12_000L, 15_000L, 18_000L)
            )
        )

        assertEquals(IntelligenceDecision.NEEDS_REVIEW, result.decision)
        assertTrue(result.unusualAmount)
        assertNull(result.suggestedLedgerId)
    }

    @Test
    fun unknownDirectionDoesNotReuseMerchantRule() {
        val result = service.evaluate(request(direction = "TRANSFER"))

        assertEquals(IntelligenceDecision.NEEDS_REVIEW, result.decision)
        assertNull(result.suggestedLedgerId)
    }
}
