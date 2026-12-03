package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import kotlin.math.abs

data class SmsContraCandidate(
    val outgoingDraftId: String,
    val incomingDraftId: String,
    val amountPaise: Long,
    val dateDifferenceMillis: Long,
    val confidenceScore: Int,
    val matchReason: String
)

/**
 * Finds possible transfers between two separately imported personal bank accounts.
 * This class only suggests candidates; it never marks drafts as matched or posts a voucher.
 * Confirmation and account-ledger validation must happen in the posting service.
 */
class SmsContraMatcher {
    fun suggest(
        drafts: List<DraftTransactionEntity>,
        toleranceMillis: Long = DEFAULT_TOLERANCE_MILLIS
    ): List<SmsContraCandidate> {
        require(toleranceMillis >= 0L) { "Date tolerance cannot be negative." }

        val pending = drafts.filter {
            it.sourceType.equals("SMS", true) &&
                it.status in setOf("PENDING_REVIEW", "READY") &&
                it.postedVoucherId.isNullOrBlank() &&
                it.amountPaise > 0L &&
                it.transactionDate >= 0L &&
                it.currencyCode.equals("INR", true) &&
                it.bankName.isNullOrBlank().not() &&
                it.accountLast4?.matches(Regex("\\d{4}")) == true &&
                it.direction.uppercase() in setOf("DEBIT", "CREDIT") &&
                it.eventKind !in setOf(
                    "UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION",
                    "MANDATE_INFORMATION", "NON_FINANCIAL", "REFUND", "REVERSAL"
                )
        }

        val results = mutableListOf<SmsContraCandidate>()
        for (outgoing in pending.filter { it.direction.equals("DEBIT", true) }) {
            for (incoming in pending.filter { it.direction.equals("CREDIT", true) }) {
                if (outgoing.draftId == incoming.draftId) continue
                if (outgoing.amountPaise != incoming.amountPaise) continue

                val outgoingAccount = accountKey(outgoing)
                val incomingAccount = accountKey(incoming)
                if (outgoingAccount == incomingAccount) continue

                val timeDifference = absoluteDifference(
                    outgoing.transactionDate,
                    incoming.transactionDate
                )
                if (timeDifference > toleranceMillis) continue

                val outgoingReference = outgoing.transactionReference.normalizedReference()
                val incomingReference = incoming.transactionReference.normalizedReference()
                if (
                    outgoingReference != null &&
                    incomingReference != null &&
                    outgoingReference != incomingReference
                ) continue

                val exactReference = outgoingReference != null &&
                    incomingReference != null &&
                    outgoingReference == incomingReference
                val score = when {
                    exactReference -> 100
                    timeDifference <= SAME_DAY_MILLIS -> 90
                    else -> 75
                }
                results += SmsContraCandidate(
                    outgoingDraftId = outgoing.draftId,
                    incomingDraftId = incoming.draftId,
                    amountPaise = outgoing.amountPaise,
                    dateDifferenceMillis = timeDifference,
                    confidenceScore = score,
                    matchReason = if (exactReference) {
                        "Same amount, opposite direction, different accounts and matching bank reference."
                    } else {
                        "Same amount, opposite direction, different accounts and nearby transaction times. Confirm manually."
                    }
                )
            }
        }
        return results.sortedWith(
            compareByDescending<SmsContraCandidate> { it.confidenceScore }
                .thenBy { it.dateDifferenceMillis }
                .thenBy { it.outgoingDraftId }
                .thenBy { it.incomingDraftId }
        )
    }

    private fun accountKey(draft: DraftTransactionEntity): String =
        draft.bankName!!.trim().lowercase() + "|" + draft.accountLast4

    private fun String?.normalizedReference(): String? =
        this?.trim()?.uppercase()?.filter { it.isLetterOrDigit() }?.takeIf { it.isNotBlank() }

    private fun absoluteDifference(first: Long, second: Long): Long =
        if (first >= second) first - second else second - first

    companion object {
        const val SAME_DAY_MILLIS = 86_400_000L
        const val DEFAULT_TOLERANCE_MILLIS = 3L * SAME_DAY_MILLIS
    }
}
