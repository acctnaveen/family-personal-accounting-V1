package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsTransactionGroupingTest {

    private fun draft(
        id: String,
        merchant: String? = "Bisendre Singh",
        bank: String? = "Punjab National Bank",
        last4: String? = "1234",
        direction: String = "DEBIT",
        source: String = "SMS",
        amount: Long = 1500L,
        date: Long = 1L
    ) = DraftTransactionEntity(
        draftId = id,
        sourceType = source,
        transactionDate = date,
        amountPaise = amount,
        direction = direction,
        merchantOrParty = merchant,
        narration = "SMS transaction"
    ).copy(
        bankName = bank,
        accountLast4 = last4
    )

    @Test
    fun groupsSameMerchantDirectionAndExactBankAccount_evenWhenAmountAndDateDiffer() {
        val anchor = draft("one", amount = 1500L, date = 100L)
        val similar = draft(
            "two",
            merchant = "  BISENDRE   SINGH ",
            bank = "punjab national bank",
            amount = 2500L,
            date = 200L
        )

        val result = SmsTransactionGrouping.findSimilarPendingDrafts(
            anchor,
            listOf(anchor, similar)
        )

        assertEquals(listOf("two", "one"), result.map { it.draftId })
    }

    @Test
    fun doesNotGroupDifferentMerchantBankAccountOrDirection() {
        val anchor = draft("anchor")
        val candidates = listOf(
            anchor,
            draft("merchant", merchant = "Other person"),
            draft("bank", bank = "HDFC Bank"),
            draft("account", last4 = "9999"),
            draft("direction", direction = "CREDIT")
        )

        val result = SmsTransactionGrouping.findSimilarPendingDrafts(anchor, candidates)

        assertEquals(listOf("anchor"), result.map { it.draftId })
    }

    @Test
    fun doesNotGuessWhenMerchantOrAccountSuffixIsMissing() {
        val missingAccount = draft("anchor", last4 = null)
        val missingMerchant = draft("merchant", merchant = null)

        assertEquals(
            listOf("anchor"),
            SmsTransactionGrouping.findSimilarPendingDrafts(
                missingAccount,
                listOf(missingAccount, draft("other", last4 = null))
            ).map { it.draftId }
        )
        assertEquals(
            listOf("merchant"),
            SmsTransactionGrouping.findSimilarPendingDrafts(
                missingMerchant,
                listOf(missingMerchant, draft("other", merchant = null))
            ).map { it.draftId }
        )
    }

    @Test
    fun groupsPunctuationAndMinorLongMerchantNameVariations() {
        val anchor = draft("anchor", merchant = "Flipkart Internet Pvt Ltd")
        val punctuationVariant = draft("variant", merchant = "FLIPKART-INTERNET PVT. LTD.")

        val result = SmsTransactionGrouping.findSimilarPendingDrafts(
            anchor,
            listOf(anchor, punctuationVariant)
        )

        assertEquals(setOf("anchor", "variant"), result.map { it.draftId }.toSet())
    }

    @Test
    fun doesNotFuzzyGroupShortOrMateriallyDifferentMerchantNames() {
        val anchor = draft("anchor", merchant = "Amazon")
        val other = draft("other", merchant = "Amazin")

        val result = SmsTransactionGrouping.findSimilarPendingDrafts(
            anchor,
            listOf(anchor, other)
        )

        assertEquals(listOf("anchor"), result.map { it.draftId })
    }

    @Test
    fun doesNotGroupNonSmsOrUnsupportedTransactionDirections() {
        val nonSms = draft("manual", source = "MANUAL")
        val transfer = draft("transfer", direction = "TRANSFER")

        assertTrue(
            SmsTransactionGrouping.findSimilarPendingDrafts(
                nonSms,
                listOf(nonSms, draft("sms"))
            ).size == 1
        )
        assertTrue(
            SmsTransactionGrouping.findSimilarPendingDrafts(
                transfer,
                listOf(transfer, draft("another", direction = "TRANSFER"))
            ).size == 1
        )
    }
}
