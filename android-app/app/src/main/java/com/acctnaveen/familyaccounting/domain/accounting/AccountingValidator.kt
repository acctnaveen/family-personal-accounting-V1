
package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity

class AccountingValidator {

    fun validate(
        lines: List<JournalLineEntity>
    ): Boolean {

        // A valid voucher must contain at least two journal lines.
        if (lines.size < 2) return false

        // Required identifiers must be present.
        if (lines.any {
                it.lineId.isBlank() ||
                it.entryId.isBlank() ||
                it.ledgerId.isBlank()
            }
        ) return false

        // Every journal line ID must be unique.
        if (lines.map { it.lineId }.distinct().size != lines.size) {
            return false
        }

        // All lines must belong to the same journal entry.
        if (lines.map { it.entryId }.distinct().size != 1) {
            return false
        }

        // Negative amounts and invalid Dr/Cr combinations are not allowed.
        for (line in lines) {

            if (line.debitAmountPaise < 0L) return false

            if (line.creditAmountPaise < 0L) return false

            // Each line must have exactly one positive side.
            val hasDebit = line.debitAmountPaise > 0L
            val hasCredit = line.creditAmountPaise > 0L

            if (hasDebit == hasCredit) return false
        }

        return try {

            var totalDebit = 0L
            var totalCredit = 0L

            for (line in lines) {
                totalDebit = Math.addExact(
                    totalDebit,
                    line.debitAmountPaise
                )

                totalCredit = Math.addExact(
                    totalCredit,
                    line.creditAmountPaise
                )
            }

            // A valid voucher must have a non-zero balanced total.
            totalDebit > 0L &&
                totalCredit > 0L &&
                totalDebit == totalCredit

        } catch (_: ArithmeticException) {
            // Reject amounts that overflow Long.
            false
        }
    }
}
