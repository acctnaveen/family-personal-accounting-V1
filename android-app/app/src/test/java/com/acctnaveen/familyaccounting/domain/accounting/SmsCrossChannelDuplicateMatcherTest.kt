package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsCrossChannelDuplicateMatcherTest {
    private fun draft(
        id: String,
        sender: String,
        merchant: String?,
        date: Long = 1_800_000_000_000L,
        bankName: String? = "PNB",
        last4: String? = "1234",
        reference: String? = null,
        status: String = "PENDING_REVIEW",
        direction: String = "DEBIT",
        eventKind: String = "ACTUAL_DEBIT",
        original: String = "Transaction message"
    ) = DraftTransactionEntity(
        draftId = id,
        sourceType = "SMS",
        transactionReference = reference,
        transactionDate = date,
        amountPaise = 50_000L,
        direction = direction,
        merchantOrParty = merchant,
        narration = merchant.orEmpty(),
        status = status,
        senderAddress = sender,
        bankName = bankName,
        accountLast4 = last4,
        eventKind = eventKind,
        originalMessage = original
    )

    @Test
    fun suggestsSameBankAndUpiMovementWhenAccountAmountDateAndMerchantMatch() {
        val bank = draft(
            id = "bank",
            sender = "HDFCBK",
            merchant = "SHOP",
            original = "Rs 500 debited from XX1234 towards SHOP"
        )
        val upi = draft(
            id = "upi",
            sender = "PAYTM",
            merchant = "SHOP@OKHDFC",
            original = "UPI payment of Rs 500 to SHOP@OKHDFC from account XX1234"
        )

        val result = SmsCrossChannelDuplicateMatcher().suggest(listOf(bank, upi))

        assertEquals(1, result.size)
        assertEquals("bank", result.single().bankDraftId)
        assertEquals("upi", result.single().upiDraftId)
        assertEquals(90, result.single().confidenceScore)
    }

    @Test
    fun exactReferenceCanMatchWhenUpiMessageDoesNotExposeBankAccount() {
        val bank = draft(
            id = "bank",
            sender = "HDFCBK",
            merchant = "SHOP",
            reference = "UTR123456789",
            original = "Rs 500 debited from XX1234 towards SHOP UTR123456789"
        )
        val upi = draft(
            id = "upi",
            sender = "PHONEPE",
            merchant = null,
            bankName = null,
            last4 = null,
            reference = "UTR123456789",
            original = "UPI payment Rs 500 UTR123456789"
        )

        val result = SmsCrossChannelDuplicateMatcher().suggest(listOf(bank, upi))

        assertEquals(1, result.size)
        assertEquals(98, result.single().confidenceScore)
    }

    @Test
    fun appliesInclusiveOneDayToleranceAcrossCalendarDayBoundary() {
        val bank = draft("bank", "HDFCBK", "SHOP", date = 1_800_000_000_000L)
        val upiWithinWindow = draft(
            "upi-within",
            "PAYTM",
            "SHOP@OKHDFC",
            date = 1_800_000_000_000L + SmsCrossChannelDuplicateMatcher.DEFAULT_TOLERANCE_MILLIS
        )
        val upiOutsideWindow = draft(
            "upi-outside",
            "PAYTM",
            "SHOP@OKHDFC",
            date = 1_800_000_000_000L +
                SmsCrossChannelDuplicateMatcher.DEFAULT_TOLERANCE_MILLIS + 1L
        )

        val result = SmsCrossChannelDuplicateMatcher()
            .suggest(listOf(bank, upiWithinWindow, upiOutsideWindow))

        assertEquals(1, result.size)
        assertEquals("upi-within", result.single().upiDraftId)
    }

    @Test
    fun doesNotSuggestWhenAmountOrReferenceDiffers() {
        val bank = draft(
            id = "bank",
            sender = "HDFCBK",
            merchant = "SHOP",
            reference = "REF-A"
        )
        val wrongAmount = draft(
            id = "upi-amount",
            sender = "PAYTM",
            merchant = "SHOP",
            reference = "REF-A"
        ).copy(amountPaise = 60_000L)
        val wrongReference = draft(
            id = "upi-reference",
            sender = "PAYTM",
            merchant = "SHOP",
            reference = "REF-B"
        )

        assertTrue(
            SmsCrossChannelDuplicateMatcher()
                .suggest(listOf(bank, wrongAmount, wrongReference)).isEmpty()
        )
    }

    @Test
    fun doesNotSuggestAmbiguousUpiMatchToTwoEquallyPlausibleBankDebits() {
        val bankOne = draft("bank-1", "HDFCBK", "SHOP")
        val bankTwo = draft("bank-2", "HDFCBK", "SHOP")
        val upi = draft(
            id = "upi",
            sender = "PAYTM",
            merchant = "SHOP@OKHDFC",
            original = "UPI payment to SHOP@OKHDFC"
        )

        assertTrue(
            SmsCrossChannelDuplicateMatcher()
                .suggest(listOf(bankOne, bankTwo, upi)).isEmpty()
        )
    }

    @Test
    fun doesNotMatchSameChannelPostedOrNonPostableDrafts() {
        val bankOne = draft("bank-1", "HDFCBK", "SHOP")
        val bankTwo = draft("bank-2", "ICICIB", "SHOP", bankName = "ICICI")
        val postedUpi = draft("upi-posted", "PAYTM", "SHOP").copy(
            status = "POSTED",
            postedVoucherId = "voucher-1"
        )
        val reminder = draft("upi-reminder", "PAYTM", "SHOP").copy(
            eventKind = "UPCOMING_REMINDER"
        )

        assertTrue(
            SmsCrossChannelDuplicateMatcher()
                .suggest(listOf(bankOne, bankTwo, postedUpi, reminder)).isEmpty()
        )
    }

    @Test
    fun doesNotReuseOneBankDraftAsDuplicateForTwoEquallyPlausibleUpiDrafts() {
        val bank = draft("bank", "HDFCBK", "SHOP")
        val upiOne = draft(
            id = "upi-1",
            sender = "PAYTM",
            merchant = "SHOP@OKHDFC",
            original = "UPI payment to SHOP@OKHDFC"
        )
        val upiTwo = draft(
            id = "upi-2",
            sender = "PHONEPE",
            merchant = "SHOP@OKHDFC",
            original = "UPI payment to SHOP@OKHDFC"
        )

        assertTrue(
            SmsCrossChannelDuplicateMatcher()
                .suggest(listOf(bank, upiOne, upiTwo)).isEmpty()
        )
    }
}
