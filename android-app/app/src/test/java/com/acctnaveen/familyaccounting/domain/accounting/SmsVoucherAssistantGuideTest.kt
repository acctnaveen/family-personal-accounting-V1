package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsVoucherAssistantGuideTest {
    private fun evaluate(
        eventKind: String = "BANK_TRANSACTION",
        direction: String = "DEBIT",
        purpose: String = "PERSONAL_EXPENSE",
        purposeConfirmationRequired: Boolean = false,
        bank: Boolean = true,
        category: Boolean = true,
        amount: Boolean = true,
        date: Boolean = true,
        narration: Boolean = true,
        emi: Boolean = false,
        split: Boolean = true,
        manual: Boolean = false,
        card: Boolean = false,
        cardExpense: Boolean = false,
        requiresBank: Boolean = true,
        dr: Boolean = false,
        cr: Boolean = false,
        error: String = "",
        suggestedPurpose: String = "",
        distinct: Boolean = true
    ) = SmsVoucherAssistantGuide.evaluate(
        eventKind = eventKind,
        direction = direction,
        purpose = purpose,
        purposeConfirmationRequired = purposeConfirmationRequired,
        bankLedgerSelected = bank,
        categoryLedgerSelected = category,
        amountValid = amount,
        dateValid = date,
        narrationValid = narration,
        isEmiWorkflow = emi,
        emiSplitMatches = split,
        manualMapping = manual,
        manualDebitSelected = dr,
        manualCreditSelected = cr,
        postingError = error,
        cardExpenseLedgerSelected = cardExpense,
        requiresBankLedger = requiresBank,
        isCardPurchaseWorkflow = card,
        suggestedPurpose = suggestedPurpose,
        manualLedgersDistinct = distinct
    )

    @Test fun readyVoucherStillRequiresFinalPreview() {
        val result = evaluate()
        assertEquals(SmsAssistantSeverity.READY, result.severity)
        assertEquals(SmsAssistantTarget.PREVIEW, result.nextTarget)
        assertTrue(result.explanation.contains("full accounting validation"))
    }

    @Test fun ambiguousPurposeIsTheNextStep() {
        val result = evaluate(purpose = "", purposeConfirmationRequired = true)
        assertEquals(SmsAssistantTarget.PURPOSE, result.nextTarget)
        assertTrue(result.explanation.contains("UPI ID alone"))
    }

    @Test fun unfamiliarBankDoesNotBlockDraftCreationButRequiresAccountSelection() {
        val result = evaluate(bank = false)
        assertEquals(SmsAssistantTarget.BANK, result.nextTarget)
        assertTrue(result.explanation.contains("unfamiliar"))
    }

    @Test fun remindersAndFailedMessagesAreNeverVoucherReady() {
        listOf("UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION").forEach { kind ->
            assertEquals(SmsAssistantSeverity.BLOCKED, evaluate(eventKind = kind).severity)
        }
    }

    @Test fun emiSplitMustEqualSmsAmount() {
        val result = evaluate(emi = true, split = false)
        assertEquals(SmsAssistantTarget.CATEGORY, result.nextTarget)
        assertTrue(result.explanation.contains("add up exactly"))
    }

    @Test fun manualMappingRequiresTwoLedgers() {
        val result = evaluate(manual = true, dr = true, cr = false)
        assertEquals(SmsAssistantTarget.CATEGORY, result.nextTarget)
    }

    @Test fun postingErrorSuggestsARelevantEditableSection() {
        val result = evaluate(error = "Bank account ledger is inactive")
        assertEquals(SmsAssistantSeverity.ACTION_REQUIRED, result.severity)
        assertEquals(SmsAssistantTarget.BANK, result.nextTarget)
        assertTrue(result.explanation.contains("Suggested fix"))
    }

    @Test fun amountAndDateErrorsAreDirectedToDetails() {
        assertEquals(SmsAssistantTarget.DETAILS, SmsVoucherAssistantGuide.targetForError("Invalid transaction date"))
        assertEquals(SmsAssistantTarget.DETAILS, SmsVoucherAssistantGuide.targetForError("Amount must be positive"))
    }

    @Test fun cardPurchaseDoesNotAskForBankLedgerButRequiresExpenseAndCardLedgers() {
        val missingExpense = evaluate(
            card = true, bank = false, category = true, cardExpense = false, requiresBank = false
        )
        assertEquals(SmsAssistantTarget.CATEGORY, missingExpense.nextTarget)
        assertTrue(missingExpense.explanation.contains("expense category"))
        val ready = evaluate(
            card = true, bank = false, category = true, cardExpense = true, requiresBank = false
        )
        assertEquals(SmsAssistantSeverity.READY, ready.severity)
    }

    @Test fun suggestedPurposeIsNotTreatedAsUserConfirmation() {
        val result = evaluate(
            purpose = "", suggestedPurpose = "OWN_ACCOUNT_TRANSFER", purposeConfirmationRequired = true
        )
        assertEquals(SmsAssistantTarget.PURPOSE, result.nextTarget)
    }

    @Test fun manualMappingCannotTreatSameLedgerAsBothSidesAsReady() {
        val result = evaluate(manual = true, dr = true, cr = true, distinct = false)
        assertEquals(SmsAssistantTarget.CATEGORY, result.nextTarget)
    }

    @Test fun unknownSmsDirectionCanUseExplicitManualDrCrMapping() {
        val result = evaluate(direction = "UNKNOWN", manual = true, dr = true, cr = true)
        assertEquals(SmsAssistantSeverity.READY, result.severity)
    }

    @Test fun unknownSmsDirectionIsDirectedToManualMappingInsteadOfBlocked() {
        val result = evaluate(direction = "UNKNOWN")
        assertEquals(SmsAssistantTarget.CATEGORY, result.nextTarget)
        assertTrue(result.explanation.contains("manual Dr / Cr mapping"))
    }

    @Test fun otherPurposeCanBePostedOnlyAfterExplicitManualMapping() {
        val result = evaluate(purpose = "OTHER", manual = true, dr = true, cr = true)
        assertEquals(SmsAssistantSeverity.READY, result.severity)
    }

    @Test fun ownAccountTransferRequiresLinkedContraReviewAfterConfirmation() {
        val result = evaluate(purpose = "OWN_ACCOUNT_TRANSFER")
        assertEquals(SmsAssistantSeverity.ACTION_REQUIRED, result.severity)
        assertTrue(result.explanation.contains("one Contra voucher"))
    }
}
