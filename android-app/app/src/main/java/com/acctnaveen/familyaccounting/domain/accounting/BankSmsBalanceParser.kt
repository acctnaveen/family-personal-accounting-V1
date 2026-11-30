
package com.acctnaveen.familyaccounting.domain.accounting

import java.math.BigDecimal
import java.math.RoundingMode

object BankSmsBalanceParser {

    private val balanceRegex = Regex(
        """(?i)\b(?:avl\.?\s*bal(?:ance)?|available\s*bal(?:ance)?|a\s*/\s*c\s*bal(?:ance)?|account\s*bal(?:ance)?|current\s*bal(?:ance)?|ledger\s*bal(?:ance)?)\s*(?:is\s+|[:\-]\s*)?(?:(?:INR|Rs\.?|₹)\s*)?(-?(?:\d{1,3}(?:,\d{2})*,\d{3}|\d{1,3}(?:,\d{3})+|\d+)(?:\.\d{1,2})?)"""
    )

    /**
     * Extracts only an explicitly labelled bank balance.
     *
     * Returns null when the SMS does not contain a recognisable
     * balance label or when the amount cannot be parsed safely.
     *
     * The returned value is in paise.
     */
    fun extractBalancePaise(message: String): Long? {

        if (message.isBlank()) return null

        val match = balanceRegex.find(message) ?: return null

        val rawAmount = match.groupValues
            .getOrNull(1)
            ?.replace(",", "")
            ?.trim()
            ?: return null

        return try {
            BigDecimal(rawAmount)
                .setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }
}
