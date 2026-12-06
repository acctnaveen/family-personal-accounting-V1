package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import java.util.Locale

/**
 * Conservative grouping for review-first SMS batch posting.
 *
 * Only drafts with the same merchant, money direction, bank and exact
 * account suffix are grouped. Amount and date are intentionally not keys.
 */
object SmsTransactionGrouping {
    fun findSimilarPendingDrafts(
        anchor: DraftTransactionEntity,
        pendingDrafts: List<DraftTransactionEntity>
    ): List<DraftTransactionEntity> {
        val merchantKey = normalize(anchor.merchantOrParty)
        val bankKey = normalize(anchor.bankName)
        val accountLast4 = anchor.accountLast4.orEmpty()
        val approvedPurpose = (anchor.confirmedPurpose ?: anchor.suggestedPurpose)
            .trim().uppercase(Locale.ROOT)

        if (
            anchor.sourceType != "SMS" ||
            merchantKey.isBlank() ||
            bankKey.isBlank() ||
            accountLast4.length != 4 ||
            anchor.direction.uppercase(Locale.ROOT) !in setOf("DEBIT", "CREDIT") ||
            approvedPurpose.isBlank() || approvedPurpose == "UNKNOWN" ||
            anchor.eventKind in setOf(
                "UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION",
                "MANDATE_INFORMATION", "NON_FINANCIAL", "REFUND", "REVERSAL"
            )
        ) {
            return listOf(anchor)
        }

        return pendingDrafts.filter { candidate ->
            val candidatePurpose = (
                candidate.confirmedPurpose
                    ?: candidate.suggestedPurpose.takeIf { it.isNotBlank() && !it.equals("UNKNOWN", true) }
            )?.trim()?.uppercase(Locale.ROOT).orEmpty()
            candidate.sourceType == "SMS" &&
                candidate.status in setOf("PENDING_REVIEW", "READY") &&
                candidate.direction.equals(anchor.direction, ignoreCase = true) &&
                // The user confirms the anchor's purpose once in the batch
                // dialog; unconfirmed same-merchant drafts can inherit it
                // only after the user selects them and confirms posting.
                (candidatePurpose.isBlank() || candidatePurpose == approvedPurpose) &&
                normalize(candidate.merchantOrParty) == merchantKey &&
                normalize(candidate.bankName) == bankKey &&
                candidate.accountLast4 == accountLast4 &&
                candidate.eventKind !in setOf(
                    "UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION",
                    "MANDATE_INFORMATION", "NON_FINANCIAL", "REFUND", "REVERSAL"
                )
        }.sortedByDescending { it.transactionDate }
    }

    private fun normalize(value: String?): String =
        value?.trim()?.lowercase(Locale.ROOT)?.replace(Regex("\\s+"), " ").orEmpty()
}
