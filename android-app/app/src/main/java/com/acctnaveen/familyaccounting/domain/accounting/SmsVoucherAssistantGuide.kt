package com.acctnaveen.familyaccounting.domain.accounting

/**
 * Presentation guidance for the SMS-to-voucher workflow.
 *
 * This planner never approves or posts a voucher. The existing posting service
 * remains the source of truth for all accounting validation and persistence.
 */
enum class SmsAssistantTarget { DETAILS, PURPOSE, BANK, CATEGORY, PREVIEW }

enum class SmsAssistantSeverity { INFO, ACTION_REQUIRED, BLOCKED, READY }

data class SmsAssistantStep(
    val target: SmsAssistantTarget,
    val title: String,
    val explanation: String,
    val complete: Boolean,
    val readyForConfirmation: Boolean = false
)

data class SmsAssistantGuidance(
    val severity: SmsAssistantSeverity,
    val headline: String,
    val explanation: String,
    val nextTarget: SmsAssistantTarget,
    val steps: List<SmsAssistantStep>,
    val requiresCorrection: Boolean = false
)

object SmsVoucherAssistantGuide {
    private val nonPostableKinds = setOf(
        "UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION",
        "MANDATE_INFORMATION", "NON_FINANCIAL"
    )

    fun evaluate(
        eventKind: String,
        direction: String,
        purpose: String,
        purposeConfirmationRequired: Boolean,
        bankLedgerSelected: Boolean,
        categoryLedgerSelected: Boolean,
        amountValid: Boolean,
        dateValid: Boolean,
        narrationValid: Boolean,
        isEmiWorkflow: Boolean,
        emiSplitMatches: Boolean,
        manualMapping: Boolean,
        manualDebitSelected: Boolean,
        manualCreditSelected: Boolean,
        postingError: String = "",
        cardExpenseLedgerSelected: Boolean = false,
        requiresBankLedger: Boolean = true,
        isCardPurchaseWorkflow: Boolean = false,
        suggestedPurpose: String = "",
        manualLedgersDistinct: Boolean = true,
        confirmedTargets: Set<SmsAssistantTarget> = emptySet(),
        purposeAlreadyConfirmed: Boolean = false
    ): SmsAssistantGuidance {
        val kind = eventKind.trim().uppercase()
        val flow = direction.trim().uppercase()
        val selectedPurpose = purpose.trim().uppercase()
        val effectivePurpose = suggestedPurpose.ifBlank { purpose }.trim().uppercase()
        val nonPostable = kind in nonPostableKinds || flow in setOf("REMINDER", "INFO")
        val purposeFieldsComplete = !purposeConfirmationRequired || selectedPurpose.isNotBlank()
        val detailsFieldsComplete = amountValid && dateValid && narrationValid
        val bankFieldsComplete = !requiresBankLedger || manualMapping || bankLedgerSelected
        val categoryFieldsComplete = if (manualMapping) {
            manualDebitSelected && manualCreditSelected && manualLedgersDistinct
        } else if (isCardPurchaseWorkflow) {
            categoryLedgerSelected && cardExpenseLedgerSelected
        } else {
            categoryLedgerSelected
        }
        val requiresLinkedWorkflow = effectivePurpose in setOf("OWN_ACCOUNT_TRANSFER", "REFUND", "REVERSAL") ||
            kind in setOf("REFUND", "REVERSAL", "TRANSFER")
        val needsManualMapping = !manualMapping && (flow !in setOf("DEBIT", "CREDIT") || effectivePurpose == "OTHER")
        val splitComplete = !isEmiWorkflow || emiSplitMatches
        val categoryReady = categoryFieldsComplete && splitComplete && !needsManualMapping

        val detailsComplete = detailsFieldsComplete && SmsAssistantTarget.DETAILS in confirmedTargets
        val purposeComplete = purposeFieldsComplete &&
            (!purposeConfirmationRequired || purposeAlreadyConfirmed || SmsAssistantTarget.PURPOSE in confirmedTargets)
        val bankComplete = bankFieldsComplete &&
            (!requiresBankLedger || manualMapping || SmsAssistantTarget.BANK in confirmedTargets)
        val categoryComplete = categoryReady && SmsAssistantTarget.CATEGORY in confirmedTargets

        val steps = listOf(
            SmsAssistantStep(
                SmsAssistantTarget.DETAILS,
                "Check SMS details",
                "Verify the amount, transaction date, party and narration against the original SMS.",
                complete = detailsComplete,
                readyForConfirmation = detailsFieldsComplete && !detailsComplete
            ),
            SmsAssistantStep(
                SmsAssistantTarget.PURPOSE,
                "Confirm transaction purpose",
                "Confirm whether this is an expense, income, loan, transfer, card payment or another event.",
                complete = purposeComplete,
                readyForConfirmation = purposeConfirmationRequired && !purposeAlreadyConfirmed &&
                    purposeFieldsComplete && !purposeComplete
            ),
            SmsAssistantStep(
                SmsAssistantTarget.BANK,
                "Select the bank / cash account",
                "Choose the account that actually received or paid the money. Do not rely on the bank name alone.",
                complete = bankComplete,
                readyForConfirmation = requiresBankLedger && !manualMapping && bankFieldsComplete && !bankComplete
            ),
            SmsAssistantStep(
                SmsAssistantTarget.CATEGORY,
                if (manualMapping) "Check debit and credit ledgers" else "Select the correct category / liability",
                if (manualMapping) "Both ledgers must be active, different and suitable for posting."
                else "Choose the correct expense, income, asset or liability ledger. A suggestion is not a confirmation.",
                complete = categoryComplete,
                readyForConfirmation = categoryReady && !categoryComplete
            ),
            SmsAssistantStep(
                SmsAssistantTarget.PREVIEW,
                "Review and post",
                "Check the final Dr / Cr preview. Posting happens only after the user's explicit confirmation.",
                complete = false
            )
        )

        if (nonPostable) {
            return SmsAssistantGuidance(
                SmsAssistantSeverity.BLOCKED,
                "This message is not a completed transaction",
                "It appears to be a reminder, failed payment, balance alert or informational SMS. Keep it as evidence; do not create a voucher from it.",
                SmsAssistantTarget.DETAILS,
                steps
            )
        }

        val errorTarget = postingError.takeIf { it.isNotBlank() }?.let(::targetForError)
        if (errorTarget != null) {
            return SmsAssistantGuidance(
                SmsAssistantSeverity.ACTION_REQUIRED,
                "Let's fix the posting issue",
                explainError(postingError),
                errorTarget,
                steps,
                requiresCorrection = true
            )
        }

        val requiredStepsComplete = steps.dropLast(1).all { it.complete }
        val next = when {
            !purposeFieldsComplete -> SmsAssistantTarget.PURPOSE
            needsManualMapping -> SmsAssistantTarget.CATEGORY
            requiresLinkedWorkflow && requiredStepsComplete -> SmsAssistantTarget.DETAILS
            else -> steps.firstOrNull { !it.complete }?.target ?: SmsAssistantTarget.PREVIEW
        }
        val ready = detailsComplete && purposeComplete && bankComplete && categoryComplete && splitComplete &&
            !requiresLinkedWorkflow && !needsManualMapping &&
            (flow == "DEBIT" || flow == "CREDIT" || manualMapping || isCardPurchaseWorkflow)
        if (ready) {
            return SmsAssistantGuidance(
                SmsAssistantSeverity.READY,
                "Your voucher is ready for final review",
                "The required details have been confirmed. Review the Dr / Cr preview below; the app will still run its full accounting validation before posting.",
                SmsAssistantTarget.PREVIEW,
                steps
            )
        }

        val nextStep = steps.firstOrNull { it.target == next }
        return SmsAssistantGuidance(
            SmsAssistantSeverity.ACTION_REQUIRED,
            nextStep?.title ?: "Review this transaction",
            when {
                !amountValid -> "Enter a valid positive amount with no more than two decimal places."
                !dateValid -> "Correct the transaction date. Use the actual transaction date from the SMS or statement."
                !narrationValid -> "Add a short, meaningful narration before continuing."
                !purposeFieldsComplete -> "Please select the transaction purpose. The SMS direction or UPI ID alone cannot prove whether this is a loan, expense or gift."
                needsManualMapping -> "This SMS direction or purpose is unclear. Enable manual Dr / Cr mapping, select two different ledgers, and review the entry. You can still use this draft; the assistant will not guess the accounting treatment."
                !detailsComplete && detailsFieldsComplete -> "Do the amount, date and narration match the original SMS? Confirm Yes to continue, or No to edit these details."
                !purposeComplete && purposeFieldsComplete -> "Is the selected transaction purpose correct? Confirm Yes to continue, or No to change the purpose."
                requiresLinkedWorkflow -> when (effectivePurpose) {
                    "OWN_ACCOUNT_TRANSFER" -> "Go back to the SMS inbox and confirm the matching bank messages. The two movements must create one Contra voucher, not two expenses."
                    "REFUND", "REVERSAL" -> "Find and match the original voucher before posting this refund or reversal."
                    else -> "This purpose needs manual review. Do not create an ordinary payment or receipt voucher from an unclear event."
                }
                !bankFieldsComplete -> "Select or create the correct bank / cash ledger. You can keep reviewing this draft even when the SMS bank name is unfamiliar."
                !bankComplete && bankFieldsComplete -> "Is this the correct bank / cash account for the movement? Confirm Yes to continue, or No to change the account."
                isCardPurchaseWorkflow && !cardExpenseLedgerSelected -> "Select the expense category for this card purchase. The card liability is not a bank account."
                !categoryFieldsComplete -> "Select or create the correct posting ledger. You can change the suggestion at any time."
                !splitComplete -> "The EMI principal, interest and charges must add up exactly to the SMS amount. Use the lender statement; do not estimate the split."
                !categoryComplete && categoryReady -> "Are these the correct posting ledgers? Confirm Yes to continue, or No to change the ledger selection."
                else -> "Complete the highlighted review step, then continue to the voucher preview."
            },
            next,
            steps
        )
    }

    fun targetForError(message: String): SmsAssistantTarget {
        val value = message.lowercase()
        return when {
            listOf("date", "amount", "narration", "reference", "invalid number").any { value.contains(it) } ->
                SmsAssistantTarget.DETAILS
            listOf("purpose", "transfer", "loan type", "confirm the transaction").any { value.contains(it) } ->
                SmsAssistantTarget.PURPOSE
            listOf("bank", "account", "cash ledger").any { value.contains(it) } ->
                SmsAssistantTarget.BANK
            listOf(
                "ledger", "category", "debit", "credit", "balance", "posting", "principal",
                "interest", "charges", "split", "unbalanced", "difference", "mismatch"
            ).any { value.contains(it) } -> SmsAssistantTarget.CATEGORY
            else -> SmsAssistantTarget.PREVIEW
        }
    }

    private fun explainError(message: String): String {
        val hint = when (targetForError(message)) {
            SmsAssistantTarget.DETAILS -> "Open the SMS details section and correct the amount, date, narration or reference. The original SMS remains unchanged."
            SmsAssistantTarget.PURPOSE -> "Confirm or correct the transaction purpose. Do not force a loan or expense classification when the SMS is unclear."
            SmsAssistantTarget.BANK -> "Check the selected bank / cash ledger and account mapping. An unfamiliar bank SMS must remain editable."
            SmsAssistantTarget.CATEGORY -> "Check the selected ledger types and Dr / Cr preview. Create a suitable ledger if needed; do not change the amount just to force balance."
            SmsAssistantTarget.PREVIEW -> "Review the full message and voucher preview. If the issue persists, retain the draft and retry after correcting its source details."
        }
        return "$message\n\nSuggested fix: $hint"
    }
}
