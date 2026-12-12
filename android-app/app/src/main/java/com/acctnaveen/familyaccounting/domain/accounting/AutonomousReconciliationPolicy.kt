package com.acctnaveen.familyaccounting.domain.accounting

data class AutonomousReconciliationCandidate(
    val statementRowId: String,
    val journalEntryId: String,
    val bankLedgerId: String,
    val exactReferenceMatch: Boolean,
    val exactAmountMatch: Boolean,
    val exactDirectionMatch: Boolean,
    val postedEntryBalanced: Boolean,
    val dateDifferenceMillis: Long
)

data class AutonomousReconciliationDecision(
    val approvedMatches: List<AutonomousReconciliationCandidate>,
    val manualReview: List<AutonomousReconciliationCandidate>,
    val ambiguousStatementRowIds: Set<String>,
    val conflictingJournalEntryIds: Set<String>
)

/**
 * Conservative policy gate. It authorizes only exact, balanced and globally
 * one-to-one statement-to-GL candidates. It never mutates accounting data.
 */
object AutonomousReconciliationPolicy {
    const val MAX_REFERENCE_MATCH_DATE_GAP_MILLIS = 48L * 60L * 60L * 1000L

    fun decide(
        candidates: List<AutonomousReconciliationCandidate>
    ): AutonomousReconciliationDecision {
        val eligible = candidates.filter {
            it.statementRowId.isNotBlank() &&
                it.journalEntryId.isNotBlank() &&
                it.bankLedgerId.isNotBlank() &&
                it.exactReferenceMatch &&
                it.exactAmountMatch &&
                it.exactDirectionMatch &&
                it.postedEntryBalanced &&
                it.dateDifferenceMillis in 0L..MAX_REFERENCE_MATCH_DATE_GAP_MILLIS
        }

        val byStatement = eligible.groupBy { it.statementRowId }
        val byEntryAndLedger = eligible.groupBy { it.journalEntryId to it.bankLedgerId }
        val ambiguousRows = byStatement.filterValues { it.size > 1 }.keys
        val conflictingEntries = byEntryAndLedger.filterValues { it.size > 1 }
            .keys.map { it.first }.toSet()

        val approved = eligible.filter { candidate ->
            byStatement[candidate.statementRowId]?.size == 1 &&
                byEntryAndLedger[candidate.journalEntryId to candidate.bankLedgerId]?.size == 1
        }
        val approvedKeys = approved.map { it.statementRowId to it.journalEntryId }.toSet()
        val manual = candidates.filterNot {
            (it.statementRowId to it.journalEntryId) in approvedKeys
        }

        return AutonomousReconciliationDecision(
            approvedMatches = approved,
            manualReview = manual,
            ambiguousStatementRowIds = ambiguousRows,
            conflictingJournalEntryIds = conflictingEntries
        )
    }
}
