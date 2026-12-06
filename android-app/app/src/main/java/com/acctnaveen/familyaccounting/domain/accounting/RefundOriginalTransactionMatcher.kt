package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import java.util.Locale

sealed class RefundOriginalMatch {
    data class Unique(val original: DraftTransactionEntity) : RefundOriginalMatch()
    data class Ambiguous(val candidateCount: Int) : RefundOriginalMatch()
    object None : RefundOriginalMatch()
}

/**
 * Conservative suggestion-only matcher. It never links or posts a refund.
 * A unique result is shown to the user as a possible original movement.
 */
object RefundOriginalTransactionMatcher {
    private const val MAX_AGE_MILLIS = 180L * 24L * 60L * 60L * 1000L

    fun suggest(
        refund: ParsedSmsTransaction,
        eventKind: SmsEventKind,
        postedDrafts: List<DraftTransactionEntity>
    ): RefundOriginalMatch {
        if (eventKind != SmsEventKind.REFUND && eventKind != SmsEventKind.REVERSAL) {
            return RefundOriginalMatch.None
        }
        val merchant = normalizeMerchant(refund.merchantOrParty)
            ?: return RefundOriginalMatch.None
        // The parser intentionally keeps REFUND/REVERSAL as special event directions.
        // Use the classifier's underlying money direction for matching the original movement.
        val refundDirection = SmsFinancialEventClassifier.classify(refund.originalMessage).direction.name
        val bank = normalizeBank(refund.bankName)
        val account = refund.accountLast4?.filter(Char::isDigit)?.takeLast(4)

        val candidates = postedDrafts.mapNotNull { original ->
            if (original.status != "POSTED" || original.postedVoucherId.isNullOrBlank()) return@mapNotNull null
            if (original.transactionDate > refund.transactionDate) return@mapNotNull null
            val age = refund.transactionDate - original.transactionDate
            if (age !in 0L..MAX_AGE_MILLIS) return@mapNotNull null
            if (normalizeMerchant(original.merchantOrParty) != merchant) return@mapNotNull null

            val originalDirection = original.direction.uppercase(Locale.ROOT)
            val directionMatches = when (eventKind) {
                SmsEventKind.REFUND -> originalDirection == "DEBIT" && refundDirection == "CREDIT"
                SmsEventKind.REVERSAL -> originalDirection != refundDirection
                else -> false
            }
            if (!directionMatches) return@mapNotNull null

            val amountMatches = when (eventKind) {
                SmsEventKind.REFUND -> original.amountPaise >= refund.amountPaise
                SmsEventKind.REVERSAL -> original.amountPaise == refund.amountPaise
                else -> false
            }
            if (!amountMatches) return@mapNotNull null

            val originalBank = normalizeBank(original.bankName)
            val originalAccount = original.accountLast4?.filter(Char::isDigit)?.takeLast(4)
            if (bank != null && originalBank != null && bank != originalBank) return@mapNotNull null
            if (account != null && originalAccount != null && account != originalAccount) return@mapNotNull null
            val sameBank = bank != null && bank == originalBank
            val sameAccount = account != null && account == originalAccount
            if (!sameBank && !sameAccount) return@mapNotNull null

            val exactAmount = original.amountPaise == refund.amountPaise
            val ageDays = age / (24L * 60L * 60L * 1000L)
            val score = 100 + (if (sameAccount) 20 else 0) +
                (if (sameBank) 10 else 0) +
                (if (exactAmount) 10 else 0) -
                ageDays.toInt()
            original to score
        }.sortedByDescending { it.second }

        if (candidates.isEmpty()) return RefundOriginalMatch.None
        if (candidates.size == 1) return RefundOriginalMatch.Unique(candidates.first().first)

        val best = candidates[0]
        val second = candidates[1]
        return if (best.second - second.second >= 15) {
            RefundOriginalMatch.Unique(best.first)
        } else {
            RefundOriginalMatch.Ambiguous(candidates.size)
        }
    }

    private fun normalizeMerchant(value: String?): String? =
        value?.uppercase(Locale.ROOT)?.filter(Char::isLetterOrDigit)?.takeIf { it.length >= 3 }

    private fun normalizeBank(value: String?): String? =
        value?.uppercase(Locale.ROOT)?.filter(Char::isLetterOrDigit)?.takeIf { it.isNotBlank() }
}
