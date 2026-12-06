package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import java.util.Locale

/**
 * Conservative grouping for review-first SMS batch posting.
 *
 * Drafts with the same merchant, money direction and compatible purpose are
 * grouped across bank accounts. Each draft retains its own bank-ledger mapping.
 * Amount, date and account are intentionally not grouping keys.
 */
object SmsTransactionGrouping {
    fun findSimilarPendingDrafts(
        anchor: DraftTransactionEntity,
        pendingDrafts: List<DraftTransactionEntity>
    ): List<DraftTransactionEntity> {
        val merchantKey = normalize(anchor.merchantOrParty)
        val approvedPurpose = (anchor.confirmedPurpose ?: anchor.suggestedPurpose)
            .trim().uppercase(Locale.ROOT)

        if (
            anchor.sourceType != "SMS" ||
            merchantKey.isBlank() ||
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
                candidate.eventKind !in setOf(
                    "UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION",
                    "MANDATE_INFORMATION", "NON_FINANCIAL", "REFUND", "REVERSAL"
                )
        }.sortedByDescending { it.transactionDate }
    }

    private fun normalize(value: String?): String =
        value?.trim()?.lowercase(Locale.ROOT)?.replace(Regex("\\s+"), " ").orEmpty()
}
