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
            .copy(confirmedPurpose = "PERSONAL_EXPENSE")
        val similar = draft(
            "two",
            merchant = "  BISENDRE   SINGH ",
            bank = "punjab national bank",
            amount = 2500L,
            date = 200L
        ).copy(confirmedPurpose = "PERSONAL_EXPENSE")

        val result = SmsTransactionGrouping.findSimilarPendingDrafts(
            anchor,
            listOf(anchor, similar)
        )

        assertEquals(listOf("two", "one"), result.map { it.draftId })
    }

    @Test
    fun doesNotGroupUnconfirmedOrDifferentlyPurposedPersonTransfers() {
        val unconfirmed = draft("unconfirmed").copy(
            counterpartyType = "PERSON",
            requiresPurposeConfirmation = true
        )
        val loanGiven = draft("loan-given").copy(confirmedPurpose = "LOAN_GIVEN")
        val expense = draft("expense").copy(confirmedPurpose = "PERSONAL_EXPENSE")

        assertEquals(
            listOf("unconfirmed"),
            SmsTransactionGrouping.findSimilarPendingDrafts(
                unconfirmed,
                listOf(unconfirmed, draft("other"))
            ).map { it.draftId }
        )
        assertEquals(
            listOf("loan-given"),
            SmsTransactionGrouping.findSimilarPendingDrafts(
                loanGiven,
                listOf(loanGiven, expense)
            ).map { it.draftId }
        )
    }

    @Test
    fun groupsSameMerchantDraftsWhenOnlyAnchorPurposeIsConfirmed() {
        val confirmedAnchor = draft("anchor").copy(
            confirmedPurpose = "LOAN_GIVEN",
            requiresPurposeConfirmation = false
        )
        val needsPurpose = draft("pending-person").copy(
            counterpartyType = "PERSON",
            requiresPurposeConfirmation = true,
            confirmedPurpose = null
        )
        val samePurposeAlreadyConfirmed = draft("confirmed-peer").copy(
            confirmedPurpose = "LOAN_GIVEN",
            requiresPurposeConfirmation = false
        )
        val conflictingPurpose = draft("expense-peer").copy(
            confirmedPurpose = "PERSONAL_EXPENSE",
            requiresPurposeConfirmation = false
        )

        val result = SmsTransactionGrouping.findSimilarPendingDrafts(
            confirmedAnchor,
            listOf(confirmedAnchor, needsPurpose, samePurposeAlreadyConfirmed, conflictingPurpose)
        )

        assertEquals(
            setOf("anchor", "pending-person", "confirmed-peer"),
            result.map { it.draftId }.toSet()
        )
    }

    @Test
    fun doesNotGroupDifferentMerchantOrDirection() {
        val anchor = draft("anchor").copy(confirmedPurpose = "PERSONAL_EXPENSE")
        val candidates = listOf(
            anchor,
            draft("merchant", merchant = "Other person").copy(confirmedPurpose = "PERSONAL_EXPENSE"),
            draft("bank", bank = "HDFC Bank").copy(confirmedPurpose = "PERSONAL_EXPENSE"),
            draft("account", last4 = "9999").copy(confirmedPurpose = "PERSONAL_EXPENSE"),
            draft("direction", direction = "CREDIT").copy(confirmedPurpose = "PERSONAL_EXPENSE")
        )

        val result = SmsTransactionGrouping.findSimilarPendingDrafts(anchor, candidates)

        assertEquals(setOf("anchor", "bank", "account"), result.map { it.draftId }.toSet())
    }

    @Test
    fun groupsSameMerchantAndPurposeAcrossDifferentBankAccounts() {
        val anchor = draft("anchor").copy(confirmedPurpose = "PERSONAL_EXPENSE")
        val anotherBank = draft(
            "other-bank",
            bank = "HDFC Bank",
            last4 = "9999"
        ).copy(confirmedPurpose = "PERSONAL_EXPENSE")

        val result = SmsTransactionGrouping.findSimilarPendingDrafts(
            anchor,
            listOf(anchor, anotherBank)
        )

        assertEquals(setOf("anchor", "other-bank"), result.map { it.draftId }.toSet())
    }

    @Test
    fun groupsWithoutAccountSuffixButNeverGuessesWithoutMerchant() {
        val missingAccount = draft("anchor", last4 = null)
            .copy(confirmedPurpose = "PERSONAL_EXPENSE")
        val otherMissingAccount = draft("other", last4 = null)
            .copy(confirmedPurpose = "PERSONAL_EXPENSE")
        val missingMerchant = draft("merchant", merchant = null)
            .copy(confirmedPurpose = "PERSONAL_EXPENSE")

        assertEquals(
            setOf("anchor", "other"),
            SmsTransactionGrouping.findSimilarPendingDrafts(
                missingAccount,
                listOf(missingAccount, otherMissingAccount)
            ).map { it.draftId }.toSet()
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
