package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine

data class GeneralLedgerIntegrityIssue(
    val entryId: String,
    val code: String,
    val message: String
)

data class GeneralLedgerIntegrityResult(
    val validLines: List<PostedGlLine>,
    val quarantinedEntryIds: Set<String>,
    val issues: List<GeneralLedgerIntegrityIssue>
) {
    val isComplete: Boolean get() = issues.isEmpty()
}

/**
 * Quarantines a complete journal entry if any line or required relationship
 * is invalid. It never repairs or deletes historical accounting records.
 */
class GeneralLedgerIntegrityValidator {
    fun validate(
        lines: List<PostedGlLine>,
        entriesWithoutLines: List<String> = emptyList()
    ): GeneralLedgerIntegrityResult {
        val issues = mutableListOf<GeneralLedgerIntegrityIssue>()
        val quarantined = linkedSetOf<String>()

        fun reject(entryId: String, code: String, message: String) {
            quarantined += entryId
            issues += GeneralLedgerIntegrityIssue(entryId, code, message)
        }

        entriesWithoutLines.forEach { entryId ->
            reject(entryId, "ENTRY_WITHOUT_LINES", "Journal entry has no journal lines.")
        }

        lines.groupBy { it.entryId }.forEach { (entryId, entryLines) ->
            if (entryLines.any { it.postingDate == null }) {
                reject(entryId, "ORPHAN_JOURNAL_LINE", "Journal line refers to a missing journal entry.")
            }
            entryLines.forEach { line ->
                val date = line.postingDate
                if (date != null) {
                    val expectedFinancialYearId = "FY-" +
                        FinancialYearResolver.periodForEpochMillis(date).startYear
                    if (line.financialYearId == null) {
                        reject(
                            entryId,
                            "UNMAPPED_FINANCIAL_YEAR",
                            "Journal entry has no persisted financial-year assignment."
                        )
                    } else if (line.financialYearId != expectedFinancialYearId) {
                        reject(
                            entryId,
                            "FINANCIAL_YEAR_DATE_MISMATCH",
                            "Journal entry financial year does not match its posting date."
                        )
                    }
                }
            }
            if (entryLines.any { it.voucherId == null || it.voucherNumber == null }) {
                reject(entryId, "MISSING_VOUCHER", "Journal entry is not linked to a valid voucher.")
            }
            if (entryLines.any { it.ledgerName == null || it.accountType == null }) {
                reject(entryId, "UNKNOWN_LEDGER", "Journal line refers to a missing ledger.")
            }
            // A ledger may be deactivated after it has historical postings.
            // Inactive status prevents new postings at VoucherPostingService;
            // it must not invalidate or hide previously committed accounting history.
            if (entryLines.any { !isKnownAccountType(it.accountType) }) {
                reject(entryId, "UNKNOWN_ACCOUNT_TYPE", "Journal entry uses an unclassified ledger.")
            }
            if (entryLines.size < 2) {
                reject(entryId, "INSUFFICIENT_LINES", "A posted journal entry must contain at least two lines.")
            }

            if (entryLines.any { line ->
                    line.debitAmountPaise < 0L ||
                        line.creditAmountPaise < 0L ||
                        ((line.debitAmountPaise > 0L) == (line.creditAmountPaise > 0L))
                }
            ) {
                reject(entryId, "INVALID_JOURNAL_LINE", "A journal line has invalid debit/credit amounts.")
            }

            try {
                val debit = entryLines.fold(0L) { total, line ->
                    Math.addExact(total, line.debitAmountPaise)
                }
                val credit = entryLines.fold(0L) { total, line ->
                    Math.addExact(total, line.creditAmountPaise)
                }
                if (debit <= 0L || credit <= 0L || debit != credit) {
                    reject(entryId, "UNBALANCED_ENTRY", "Journal entry debit and credit totals do not agree.")
                }
            } catch (_: ArithmeticException) {
                reject(entryId, "AMOUNT_OVERFLOW", "Journal entry amount exceeds the supported integer range.")
            }
        }

        val validLines = lines.filterNot { it.entryId in quarantined }
        return GeneralLedgerIntegrityResult(
            validLines = validLines,
            quarantinedEntryIds = quarantined,
            issues = issues.distinctBy { "${it.entryId}:${it.code}" }
        )
    }

    private fun isKnownAccountType(value: String?): Boolean =
        when (value?.trim()?.uppercase()) {
            "ASSET", "ASSETS",
            "LIABILITY", "LIABILITIES",
            "EQUITY", "CAPITAL", "OWNER'S EQUITY",
            "INCOME", "REVENUE", "SALES",
            "EXPENSE", "EXPENSES", "COST" -> true
            else -> false
        }
}
