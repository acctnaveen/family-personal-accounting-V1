package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsPaymentConfirmationMatcherTest {
    private fun draft(
        id: String,
        direction: String,
        party: String,
        date: Long,
        status: String = "PENDING_REVIEW",
        bank: String? = null,
        last4: String? = null
    ) = DraftTransactionEntity(
        draftId = id,
        sourceType = "SMS",
        transactionDate = date,
        amountPaise = 125_000L,
        direction = direction,
        merchantOrParty = party,
        narration = party,
        status = status,
        bankName = bank,
        accountLast4 = last4
    )

    @Test fun matchesBankDebitWithLenderReceiptWithoutCreatingSecondPayment() {
        val matcher = SmsPaymentConfirmationMatcher()
        val debit = draft("bank", "DEBIT", "Muthoot Finance", 1000L, bank = "PNB", last4 = "1234")
        val receipt = draft("lender", "CREDIT", "Muthoot Finance Limited", 2000L)
        val result = matcher.suggest(listOf(debit, receipt))
        assertEquals(1, result.size)
        assertEquals("bank", result.single().bankDebitDraftId)
        assertEquals("lender", result.single().lenderConfirmationDraftId)
    }

    @Test fun doesNotMatchDifferentAmountsOrDifferentParties() {
        val matcher = SmsPaymentConfirmationMatcher()
        val debit = draft("bank", "DEBIT", "Muthoot Finance", 1000L, bank = "PNB", last4 = "1234")
        val wrongParty = draft("other", "CREDIT", "Salary Credit", 1000L)
        assertTrue(matcher.suggest(listOf(debit, wrongParty)).isEmpty())
    }

    @Test fun doesNotMatchAlreadySuppressedConfirmation() {
        val debit = draft("bank", "DEBIT", "Muthoot Finance", 1000L, bank = "PNB", last4 = "1234")
        val receipt = draft("lender", "CREDIT", "Muthoot Finance", 1000L, status = "DUPLICATE")
        assertTrue(SmsPaymentConfirmationMatcher().suggest(listOf(debit, receipt)).isEmpty())
    }
}
