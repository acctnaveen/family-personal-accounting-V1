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
            anchor.direction.uppercase(Locale.ROOT) !in setOf("DEBIT", "CREDIT")
        ) {
            return listOf(anchor)
        }

        return pendingDrafts.filter { candidate ->
            candidate.sourceType == "SMS" &&
                candidate.direction.equals(anchor.direction, ignoreCase = true) &&
                merchantsEquivalent(merchantKey, normalize(candidate.merchantOrParty)) &&
                normalize(candidate.bankName) == bankKey &&
                candidate.accountLast4 == accountLast4
        }.sortedByDescending { it.transactionDate }
    }

    /**
     * Normalises punctuation and whitespace variations from bank SMS templates.
     * Fuzzy matching is restricted to long names and a very high similarity
     * threshold so short or common names are never casually merged.
     */
    private fun merchantsEquivalent(first: String, second: String): Boolean {
        if (first == second) return true
        if (first.length < 10 || second.length < 10) return false
        if (kotlin.math.abs(first.length - second.length) > 1) return false
        val distance = levenshtein(first, second)
        val similarity = 1.0 - distance.toDouble() / maxOf(first.length, second.length)
        return similarity >= 0.94
    }

    private fun levenshtein(first: String, second: String): Int {
        var previous = IntArray(second.length + 1) { it }
        for (i in first.indices) {
            val current = IntArray(second.length + 1)
            current[0] = i + 1
            for (j in second.indices) {
                val cost = if (first[i] == second[j]) 0 else 1
                current[j + 1] = minOf(
                    current[j] + 1,
                    previous[j + 1] + 1,
                    previous[j] + cost
                )
            }
            previous = current
        }
        return previous[second.length]
    }

    private fun normalize(value: String?): String =
        value?.trim()?.lowercase(Locale.ROOT)
            ?.replace(Regex("[^a-z0-9]"), "")
            .orEmpty()
}
