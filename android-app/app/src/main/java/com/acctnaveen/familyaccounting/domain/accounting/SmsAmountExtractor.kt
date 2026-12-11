package com.acctnaveen.familyaccounting.domain.accounting

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Extracts the amount belonging to the financial event, not an available
 * balance, card limit, statement due or another amount in the same SMS.
 * Ambiguous messages are retained for manual review instead of guessed.
 */
object SmsAmountExtractor {
    private val amountNumberPattern =
        """((?:\\d{1,2}(?:,\\d{2})*,\\d{3}|\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d{1,2})?)"""

    // Explicit currency markers remain the strongest signal.
    private val amountRegex = Regex(
        """(?i)(?:INR|Rs\\.?|₹)\\s*$amountNumberPattern"""
    )

    // Some banks omit the currency marker entirely (e.g. "debited by 1.00").
    // Accept a bare number only when it is immediately tied to a completed
    // money-movement verb; never scan arbitrary numbers as transaction amounts.
    private val contextualBareAmountRegex = Regex(
        """(?i)\\b(?:debited|debit|deducted|credited|credit|paid|sent|received|spent|withdrawn|transferred|charged)\\s+(?:(?:by|with|of|for)\\s+)?$amountNumberPattern\\b"""
    )

    private val excludedContext = listOf(
        "available balance", "avl bal", "available bal", "balance",
        "ledger balance", "current balance", "closing balance",
        "outstanding", "credit limit", "card limit", "cash limit", "available limit",
        "minimum amount due", "minimum due", "total amount due",
        "total due", "statement due", "amount payable", "reward points"
    )

    private val positiveContext = listOf(
        "debited", "debit", "deducted", "credited", "credit",
        "sent", "paid", "payment of", "received", "refunded",
        "spent", "withdrawn", "withdrawal", "purchase", "purchased",
        "charged", "transaction amount", "txn amount", "amount",
        "transferred", "deposit"
    )

    fun extractPaise(message: String): Long? {
        if (message.isBlank() || message.length > 5000) return null

        val matches = (amountRegex.findAll(message).toList() +
            contextualBareAmountRegex.findAll(message).toList())
            .distinctBy { match ->
                // Both patterns can identify the same numeric token. Deduplicate
                // by the captured amount's absolute character range.
                (match.groups.getOrNull(1)?.range?.first ?: match.range.first) to
                    (match.groups.getOrNull(1)?.range?.last ?: match.range.last)
            }

        val candidates = matches.mapNotNull { match ->
            val raw = match.groupValues.getOrNull(1)?.replace(",", "")?.trim()
                ?: return@mapNotNull null
            val amount = try {
                BigDecimal(raw).setScale(2, RoundingMode.UNNECESSARY)
                    .movePointRight(2).longValueExact()
            } catch (_: Exception) {
                return@mapNotNull null
            }
            if (amount <= 0L) return@mapNotNull null

            val rawBefore = message.substring(0, match.range.first)
            val clauseStart = maxOf(
                rawBefore.lastIndexOf('.'),
                rawBefore.lastIndexOf(';'),
                rawBefore.lastIndexOf('!'),
                rawBefore.lastIndexOf('?'),
                rawBefore.lastIndexOf('\n')
            ) + 1
            val before = rawBefore.substring(clauseStart)
                .takeLast(90).lowercase(Locale.ROOT)
            val after = message.substring(match.range.last + 1)
                .take(65).lowercase(Locale.ROOT)
            // Exclusion labels precede the non-transaction amount (e.g.
            // "Bal INR 64.94"). Do not inspect the following SMS footer:
            // a valid transaction often has "Bal INR ..." after it.
            if (excludedContext.any(before::contains) ||
                Regex("""\b(?:avl\.?\s*bal|bal(?:ance)?)\b""", RegexOption.IGNORE_CASE)
                    .containsMatchIn(before)
            ) return@mapNotNull null

            val score = positiveContext.count { term ->
                containsTerm(before, term) || containsTerm(after.take(35), term)
            }
            Candidate(amount, score)
        }.toList()

        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates.single().amountPaise

        val highestScore = candidates.maxOf { it.score }
        val best = candidates.filter { it.score == highestScore }
        if (highestScore == 0 || best.map { it.amountPaise }.distinct().size != 1) {
            return null
        }
        return best.first().amountPaise
    }

    private fun containsTerm(text: String, term: String): Boolean =
        Regex("""(?<![a-z])${Regex.escape(term)}(?![a-z])""").containsMatchIn(text)

    private data class Candidate(val amountPaise: Long, val score: Int)
}
