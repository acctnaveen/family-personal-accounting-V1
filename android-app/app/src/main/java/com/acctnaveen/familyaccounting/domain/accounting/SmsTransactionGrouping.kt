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

        if (
            anchor.sourceType != "SMS" ||
            merchantKey.isBlank() ||
            bankKey.isBlank() ||
            accountLast4.length != 4 ||
            anchor.direction.uppercase(Locale.ROOT) !in setOf("DEBIT", "CREDIT") ||
            anchor.requiresPurposeConfirmation
        ) {
            return listOf(anchor)
        }

        return pendingDrafts.filter { candidate ->
            candidate.sourceType == "SMS" &&
                candidate.direction.equals(anchor.direction, ignoreCase = true) &&
                !candidate.requiresPurposeConfirmation &&
                candidate.confirmedPurpose == anchor.confirmedPurpose &&
                normalize(candidate.merchantOrParty) == merchantKey &&
                normalize(candidate.bankName) == bankKey &&
                candidate.accountLast4 == accountLast4
        }.sortedByDescending { it.transactionDate }
    }

    private fun normalize(value: String?): String =
        value?.trim()?.lowercase(Locale.ROOT)?.replace(Regex("\\s+"), " ").orEmpty()
}
