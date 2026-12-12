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
        dr: Boolean = false,
        cr: Boolean = false,
        error: String = ""
    ) = SmsVoucherAssistantGuide.evaluate(
        eventKind, direction, purpose, purposeConfirmationRequired, bank, category,
        amount, date, narration, emi, split, manual, dr, cr, error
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

    @Test fun manualMappingRequiresTwoDifferentLedgersAtUiBoundary() {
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
}
