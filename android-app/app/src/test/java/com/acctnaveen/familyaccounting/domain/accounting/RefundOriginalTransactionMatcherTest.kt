package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RefundOriginalTransactionMatcherTest {
    private val refundDate = 1_735_689_600_000L

    @Test
    fun uniqueSameMerchantBankAccountAndOppositeMovementProducesSuggestion() {
        val result = RefundOriginalTransactionMatcher.suggest(
            refund = refund(),
            eventKind = SmsEventKind.REFUND,
            postedDrafts = listOf(originalPurchase())
        )

        assertTrue(result is RefundOriginalMatch.Unique)
        assertEquals("PURCHASE-001", (result as RefundOriginalMatch.Unique).original.postedVoucherId)
    }

    @Test
    fun equallyStrongOriginalPurchasesRemainAmbiguous() {
        val result = RefundOriginalTransactionMatcher.suggest(
            refund = refund(),
            eventKind = SmsEventKind.REFUND,
            postedDrafts = listOf(
                originalPurchase("purchase-1", "PURCHASE-001"),
                originalPurchase("purchase-2", "PURCHASE-002")
            )
        )

        assertTrue(result is RefundOriginalMatch.Ambiguous)
        assertEquals(2, (result as RefundOriginalMatch.Ambiguous).candidateCount)
    }

    @Test
    fun differentBankAccountIsNotSuggested() {
        val result = RefundOriginalTransactionMatcher.suggest(
            refund = refund(),
            eventKind = SmsEventKind.REFUND,
            postedDrafts = listOf(originalPurchase().copy(accountLast4 = "9999"))
        )

        assertTrue(result is RefundOriginalMatch.None)
    }

    @Test
    fun reversalRequiresExactOriginalAmount() {
        val result = RefundOriginalTransactionMatcher.suggest(
            refund = refund(),
            eventKind = SmsEventKind.REVERSAL,
            postedDrafts = listOf(originalPurchase().copy(amountPaise = 12_499L))
        )

        assertTrue(result is RefundOriginalMatch.None)
    }

    private fun refund() = ParsedSmsTransaction(
        amountPaise = 12_500L,
        direction = "CREDIT",
        transactionDate = refundDate,
        transactionReference = "REFUND-123456",
        accountLast4 = "1234",
        merchantOrParty = "AMAZON",
        upiHandle = null,
        paymentRail = "UPI",
        bankName = "HDFC Bank",
        originalMessage = "Rs 125 refunded by AMAZON",
        senderAddress = "HDFCBK",
        narration = "Refund from AMAZON",
        sourceFingerprint = "refund-fingerprint",
        confidenceScore = 95
    )

    private fun originalPurchase(
        id: String = "purchase",
        voucherId: String = "PURCHASE-001"
    ) = DraftTransactionEntity(
        draftId = id,
        sourceType = "SMS",
        transactionReference = "ORIGINAL-123456",
        transactionDate = refundDate - 86_400_000L,
        amountPaise = 12_500L,
        direction = "DEBIT",
        merchantOrParty = "AMAZON",
        narration = "Purchase from AMAZON",
        status = "POSTED",
        bankName = "HDFC Bank",
        accountLast4 = "1234",
        postedVoucherId = voucherId,
        eventKind = "ACTUAL_DEBIT"
    )
}
