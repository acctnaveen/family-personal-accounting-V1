package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        distinct: Boolean = true,
        confirmed: Set<SmsAssistantTarget> = emptySet(),
        purposeAlreadyConfirmed: Boolean = false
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
        manualLedgersDistinct = distinct,
        confirmedTargets = confirmed,
        purposeAlreadyConfirmed = purposeAlreadyConfirmed
    )

    private val normalConfirmed = setOf(
        SmsAssistantTarget.DETAILS,
        SmsAssistantTarget.BANK,
        SmsAssistantTarget.CATEGORY
    )

    @Test fun readyVoucherRequiresYesConfirmationsAndStillStopsAtFinalPreview() {
        val needsConfirmation = evaluate()
        assertEquals(SmsAssistantSeverity.ACTION_REQUIRED, needsConfirmation.severity)
        assertEquals(SmsAssistantTarget.DETAILS, needsConfirmation.nextTarget)
        assertTrue(needsConfirmation.steps.first().readyForConfirmation)

        val result = evaluate(confirmed = normalConfirmed)
        assertEquals(SmsAssistantSeverity.READY, result.severity)
        assertEquals(SmsAssistantTarget.PREVIEW, result.nextTarget)
        assertTrue(result.explanation.contains("full accounting validation"))
    }

    @Test fun purposeSuggestionIsNotApprovalAndMustBeConfirmed() {
        val missingPurpose = evaluate(
            purpose = "", suggestedPurpose = "OWN_ACCOUNT_TRANSFER", purposeConfirmationRequired = true
        )
        assertEquals(SmsAssistantTarget.PURPOSE, missingPurpose.nextTarget)

        val awaitingYes = evaluate(
            purpose = "PERSONAL_EXPENSE",
            purposeConfirmationRequired = true,
            confirmed = setOf(SmsAssistantTarget.DETAILS)
        )
        assertEquals(SmsAssistantTarget.PURPOSE, awaitingYes.nextTarget)
        assertTrue(awaitingYes.steps[1].readyForConfirmation)

        val accepted = evaluate(
            purpose = "PERSONAL_EXPENSE",
            purposeConfirmationRequired = true,
            confirmed = setOf(SmsAssistantTarget.DETAILS, SmsAssistantTarget.PURPOSE, SmsAssistantTarget.BANK, SmsAssistantTarget.CATEGORY)
        )
        assertEquals(SmsAssistantSeverity.READY, accepted.severity)
    }

    @Test fun previouslyConfirmedPurposeDoesNotAskAgain() {
        val result = evaluate(
            purpose = "PERSONAL_EXPENSE",
            purposeConfirmationRequired = true,
            purposeAlreadyConfirmed = true,
            confirmed = normalConfirmed
        )
        assertEquals(SmsAssistantSeverity.READY, result.severity)
        assertFalse(result.steps[1].readyForConfirmation)
    }

    @Test fun unfamiliarBankDoesNotBlockDraftCreationButRequiresSelectionAndYes() {
        val result = evaluate(bank = false, confirmed = setOf(SmsAssistantTarget.DETAILS))
        assertEquals(SmsAssistantTarget.BANK, result.nextTarget)
        assertTrue(result.explanation.contains("unfamiliar"))

        val awaitingYes = evaluate(confirmed = setOf(SmsAssistantTarget.DETAILS))
        assertEquals(SmsAssistantTarget.BANK, awaitingYes.nextTarget)
        assertTrue(awaitingYes.steps[2].readyForConfirmation)
    }

    @Test fun remindersAndFailedMessagesAreNeverVoucherReady() {
        listOf("UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION").forEach { kind ->
            assertEquals(SmsAssistantSeverity.BLOCKED, evaluate(eventKind = kind).severity)
        }
    }

    @Test fun emiSplitMustEqualSmsAmountBeforeLedgerConfirmation() {
        val result = evaluate(
            emi = true,
            split = false,
            confirmed = setOf(SmsAssistantTarget.DETAILS, SmsAssistantTarget.BANK)
        )
        assertEquals(SmsAssistantTarget.CATEGORY, result.nextTarget)
        assertTrue(result.explanation.contains("add up exactly"))
    }

    @Test fun manualMappingRequiresTwoDifferentLedgersAndConfirmation() {
        val incomplete = evaluate(
            manual = true, dr = true, cr = false,
            confirmed = setOf(SmsAssistantTarget.DETAILS)
        )
        assertEquals(SmsAssistantTarget.CATEGORY, incomplete.nextTarget)

        val sameLedger = evaluate(
            manual = true, dr = true, cr = true, distinct = false,
            confirmed = setOf(SmsAssistantTarget.DETAILS)
        )
        assertEquals(SmsAssistantTarget.CATEGORY, sameLedger.nextTarget)

        val awaitingYes = evaluate(
            manual = true, dr = true, cr = true,
            confirmed = setOf(SmsAssistantTarget.DETAILS)
        )
        assertTrue(awaitingYes.steps[3].readyForConfirmation)
    }

    @Test fun postingErrorSuggestsARelevantEditableSection() {
        val result = evaluate(error = "Bank account ledger is inactive")
        assertEquals(SmsAssistantSeverity.ACTION_REQUIRED, result.severity)
        assertEquals(SmsAssistantTarget.BANK, result.nextTarget)
        assertTrue(result.requiresCorrection)
        assertTrue(result.explanation.contains("Suggested fix"))
    }

    @Test fun amountAndDateErrorsAreDirectedToDetails() {
        assertEquals(SmsAssistantTarget.DETAILS, SmsVoucherAssistantGuide.targetForError("Invalid transaction date"))
        assertEquals(SmsAssistantTarget.DETAILS, SmsVoucherAssistantGuide.targetForError("Amount must be positive"))
    }

    @Test fun cardPurchaseDoesNotAskForBankLedgerButRequiresBothLedgersAndYes() {
        val missingExpense = evaluate(
            card = true, bank = false, category = true, cardExpense = false, requiresBank = false,
            confirmed = setOf(SmsAssistantTarget.DETAILS)
        )
        assertEquals(SmsAssistantTarget.CATEGORY, missingExpense.nextTarget)
        assertTrue(missingExpense.explanation.contains("expense category"))

        val result = evaluate(
            card = true, bank = false, category = true, cardExpense = true, requiresBank = false,
            confirmed = setOf(SmsAssistantTarget.DETAILS)
        )
        assertEquals(SmsAssistantTarget.CATEGORY, result.nextTarget)
        assertTrue(result.steps[3].readyForConfirmation)

        val ready = evaluate(
            card = true, bank = false, category = true, cardExpense = true, requiresBank = false,
            confirmed = setOf(SmsAssistantTarget.DETAILS, SmsAssistantTarget.CATEGORY)
        )
        assertEquals(SmsAssistantSeverity.READY, ready.severity)
    }

    @Test fun unknownSmsDirectionCanUseExplicitManualDrCrMapping() {
        val result = evaluate(
            direction = "UNKNOWN", manual = true, dr = true, cr = true,
            confirmed = setOf(SmsAssistantTarget.DETAILS, SmsAssistantTarget.CATEGORY)
        )
        assertEquals(SmsAssistantSeverity.READY, result.severity)
    }

    @Test fun unknownSmsDirectionIsDirectedToManualMappingInsteadOfBlocked() {
        val result = evaluate(direction = "UNKNOWN")
        assertEquals(SmsAssistantTarget.CATEGORY, result.nextTarget)
        assertTrue(result.explanation.contains("manual Dr / Cr mapping"))
    }

    @Test fun otherPurposeCanBePostedOnlyAfterExplicitManualMapping() {
        val result = evaluate(
            purpose = "OTHER", manual = true, dr = true, cr = true,
            confirmed = setOf(SmsAssistantTarget.DETAILS, SmsAssistantTarget.CATEGORY)
        )
        assertEquals(SmsAssistantSeverity.READY, result.severity)
    }

    @Test fun ownAccountTransferRequiresLinkedContraReviewAfterRequiredConfirmations() {
        val result = evaluate(
            purpose = "OWN_ACCOUNT_TRANSFER",
            confirmed = setOf(SmsAssistantTarget.DETAILS, SmsAssistantTarget.BANK, SmsAssistantTarget.CATEGORY)
        )
        assertEquals(SmsAssistantSeverity.ACTION_REQUIRED, result.severity)
        assertTrue(result.explanation.contains("one Contra voucher"))
        assertFalse(result.severity == SmsAssistantSeverity.READY)
    }
}
