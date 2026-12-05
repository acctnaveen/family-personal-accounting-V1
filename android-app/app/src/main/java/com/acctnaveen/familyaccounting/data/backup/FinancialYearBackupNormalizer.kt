package com.acctnaveen.familyaccounting.data.backup

import com.acctnaveen.familyaccounting.domain.accounting.FinancialYearResolver

/**
 * Repairs only missing FY metadata in legacy backups, using the actual
 * journal posting date and Indian FY calendar. Existing links are never
 * silently reassigned. No opening or closing vouchers are fabricated.
 */
internal object FinancialYearBackupNormalizer {

    fun normalize(
        model: BackupFileModel,
        createdAt: Long = model.exportedAt
    ): BackupFileModel {
        val years = model.financialYears.toMutableList()
        require(years.map { it.financialYearId }.toSet().size == years.size) {
            "Backup contains duplicate financial-year IDs."
        }
        require(years.all { it.startDate >= 0L && it.endDate >= it.startDate }) {
            "Backup contains an invalid financial-year date range."
        }

        val orderedYears = years.sortedBy { it.startDate }
        orderedYears.zipWithNext().forEach { (first, second) ->
            require(first.endDate < second.startDate) {
                "Backup financial years overlap. Resolve the FY registry before restoring."
            }
        }

        val mappedEntries = model.journalEntries.map { entry ->
            require(entry.postingDate >= 0L) {
                "Journal entry ${entry.entryId} has an invalid posting date."
            }
            val matchingYears = years.filter {
                entry.postingDate in it.startDate..it.endDate
            }
            require(matchingYears.size <= 1) {
                "Journal entry ${entry.entryId} falls into overlapping financial years."
            }

            if (entry.financialYearId != null) {
                val linkedYear = years.firstOrNull { it.financialYearId == entry.financialYearId }
                    ?: throw IllegalArgumentException(
                        "Journal entry ${entry.entryId} refers to a missing financial year."
                    )
                require(entry.postingDate in linkedYear.startDate..linkedYear.endDate) {
                    "Journal entry ${entry.entryId} date does not match its saved financial year."
                }
                require(matchingYears.singleOrNull()?.financialYearId == linkedYear.financialYearId) {
                    "Journal entry ${entry.entryId} has conflicting financial-year metadata."
                }
                entry
            } else {
                val year = matchingYears.singleOrNull() ?: run {
                    val period = FinancialYearResolver.periodForEpochMillis(entry.postingDate)
                    val derived = FinancialYearResolver.entityFor(
                        period = period,
                        createdAt = createdAt
                    )
                    // Search the evolving list, not a stale pre-loop snapshot:
                    // several legacy entries can belong to the same derived FY.
                    val existing = years.firstOrNull {
                        it.financialYearId == derived.financialYearId
                    }
                    if (existing != null) {
                        require(
                            existing.startDate == derived.startDate &&
                                existing.endDate == derived.endDate
                        ) {
                            "Backup financial-year ID conflicts with the posting date of ${entry.entryId}."
                        }
                        existing
                    } else {
                        years += derived
                        derived
                    }
                }
                entry.copy(financialYearId = year.financialYearId)
            }
        }

        val finalYears = years.sortedBy { it.startDate }
        finalYears.zipWithNext().forEach { (first, second) ->
            require(first.endDate < second.startDate) {
                "Derived financial years overlap an existing backup period."
            }
        }
        return model.copy(
            journalEntries = mappedEntries,
            financialYears = finalYears
        )
    }
}
