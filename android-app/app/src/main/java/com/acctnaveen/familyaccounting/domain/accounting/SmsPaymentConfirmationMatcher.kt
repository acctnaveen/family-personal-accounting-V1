package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import java.util.Locale

data class SmsPaymentConfirmationCandidate(
    val bankDebitDraftId: String,
    val lenderConfirmationDraftId: String,
    val amountPaise: Long,
    val dateDifferenceMillis: Long,
    val confidenceScore: Int,
    val reason: String
)

/**
 * Links a bank debit SMS to a lender's "payment received" SMS.
 * A candidate is only a review suggestion. Confirming it suppresses the lender
 * acknowledgement as a second posting; the bank debit remains the sole payment evidence.
 */
class SmsPaymentConfirmationMatcher {
    fun suggest(
        drafts: List<DraftTransactionEntity>,
        toleranceMillis: Long = DEFAULT_TOLERANCE_MILLIS
    ): List<SmsPaymentConfirmationCandidate> {
        require(toleranceMillis >= 0L)
        val debits = drafts.filter {
            it.sourceType.equals("SMS", true) &&
                it.direction.equals("DEBIT", true) &&
                it.bankName?.isNotBlank() == true &&
                it.accountLast4?.matches(Regex("\\d{4}")) == true &&
                it.amountPaise > 0L &&
                it.status in setOf("PENDING_REVIEW", "READY", "POSTED") &&
                it.status != "IGNORED" && it.status != "DUPLICATE"
        }
        val confirmations = drafts.filter {
            it.sourceType.equals("SMS", true) &&
                it.direction.equals("CREDIT", true) &&
                it.amountPaise > 0L &&
                it.status in setOf("PENDING_REVIEW", "READY") &&
                it.postedVoucherId.isNullOrBlank() &&
                it.eventKind !in setOf("UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION", "MANDATE_INFORMATION", "NON_FINANCIAL", "REFUND", "REVERSAL")
        }
        val matches = mutableListOf<SmsPaymentConfirmationCandidate>()
        debits.forEach { debit ->
            confirmations.forEach { confirmation ->
                if (debit.draftId == confirmation.draftId || debit.amountPaise != confirmation.amountPaise) return@forEach
                val difference = absoluteDifference(debit.transactionDate, confirmation.transactionDate)
                if (difference > toleranceMillis) return@forEach
                val debitParty = partyTokens(debit)
                val confirmationParty = partyTokens(confirmation)
                val overlap = debitParty.intersect(confirmationParty)
                if (overlap.isEmpty()) return@forEach
                val debitRef = normalize(debit.transactionReference)
                val confirmationRef = normalize(confirmation.transactionReference)
                if (debitRef != null && confirmationRef != null && debitRef != confirmationRef) return@forEach
                val exactReference = debitRef != null && debitRef == confirmationRef
                val score = when {
                    exactReference -> 100
                    overlap.any { it.length >= 6 } && difference <= SAME_DAY_MILLIS -> 95
                    difference <= SAME_DAY_MILLIS -> 90
                    else -> 75
                }
                matches += SmsPaymentConfirmationCandidate(
                    bankDebitDraftId = debit.draftId,
                    lenderConfirmationDraftId = confirmation.draftId,
                    amountPaise = debit.amountPaise,
                    dateDifferenceMillis = difference,
                    confidenceScore = score,
                    reason = "Same amount, matching lender/counterparty wording and nearby dates. Confirm both original SMS messages."
                )
            }
        }
        return matches.sortedWith(
            compareByDescending<SmsPaymentConfirmationCandidate> { it.confidenceScore }
                .thenBy { it.dateDifferenceMillis }
                .thenBy { it.bankDebitDraftId }
                .thenBy { it.lenderConfirmationDraftId }
        )
    }

    private fun partyTokens(draft: DraftTransactionEntity): Set<String> =
        listOfNotNull(draft.merchantOrParty, draft.senderAddress)
            .flatMap { it.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")) }
            .filter { it.length >= 4 }
            .toSet()

    private fun normalize(value: String?): String? =
        value?.lowercase(Locale.ROOT)?.filter(Char::isLetterOrDigit)?.takeIf { it.isNotBlank() }

    private fun absoluteDifference(a: Long, b: Long): Long =
        if (a >= b) a - b else b - a

    companion object {
        const val SAME_DAY_MILLIS = 86_400_000L
        const val DEFAULT_TOLERANCE_MILLIS = 3L * SAME_DAY_MILLIS
    }
}
