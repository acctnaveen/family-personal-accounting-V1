package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutonomousReconciliationPolicyTest {
    private fun candidate(
        row: String = "ROW-1",
        entry: String = "ENTRY-1",
        reference: Boolean = true,
        amount: Boolean = true,
        direction: Boolean = true,
        balanced: Boolean = true,
        gap: Long = 60_000L
    ) = AutonomousReconciliationCandidate(
        statementRowId = row,
        journalEntryId = entry,
        bankLedgerId = "BANK-1",
        exactReferenceMatch = reference,
        exactAmountMatch = amount,
        exactDirectionMatch = direction,
        postedEntryBalanced = balanced,
        dateDifferenceMillis = gap
    )

    @Test fun uniqueExactEvidence_isApproved() {
        val result = AutonomousReconciliationPolicy.decide(listOf(candidate()))
        assertEquals(1, result.approvedMatches.size)
        assertTrue(result.manualReview.isEmpty())
    }

    @Test fun missingExactReference_requiresManualReview() {
        val result = AutonomousReconciliationPolicy.decide(listOf(candidate(reference = false)))
        assertTrue(result.approvedMatches.isEmpty())
        assertEquals(1, result.manualReview.size)
    }

    @Test fun amountOrDirectionMismatch_requiresManualReview() {
        val result = AutonomousReconciliationPolicy.decide(listOf(
            candidate(amount = false),
            candidate(row = "ROW-2", entry = "ENTRY-2", direction = false)
        ))
        assertTrue(result.approvedMatches.isEmpty())
        assertEquals(2, result.manualReview.size)
    }

    @Test fun unbalancedEntry_requiresManualReview() {
        val result = AutonomousReconciliationPolicy.decide(listOf(candidate(balanced = false)))
        assertTrue(result.approvedMatches.isEmpty())
    }

    @Test fun dateOutsideStrictWindow_requiresManualReview() {
        val result = AutonomousReconciliationPolicy.decide(listOf(candidate(
            gap = AutonomousReconciliationPolicy.MAX_REFERENCE_MATCH_DATE_GAP_MILLIS + 1
        )))
        assertTrue(result.approvedMatches.isEmpty())
    }

    @Test fun twoEntriesForOneStatementRow_areAmbiguous() {
        val result = AutonomousReconciliationPolicy.decide(listOf(
            candidate(entry = "ENTRY-1"), candidate(entry = "ENTRY-2")
        ))
        assertTrue(result.approvedMatches.isEmpty())
        assertEquals(setOf("ROW-1"), result.ambiguousStatementRowIds)
        assertEquals(2, result.manualReview.size)
    }

    @Test fun twoStatementRowsForOneEntry_conflictAndRemainManual() {
        val result = AutonomousReconciliationPolicy.decide(listOf(
            candidate(row = "ROW-1"), candidate(row = "ROW-2")
        ))
        assertTrue(result.approvedMatches.isEmpty())
        assertEquals(setOf("ENTRY-1"), result.conflictingJournalEntryIds)
    }

    @Test fun independentOneToOneMatches_canBothBeApproved() {
        val result = AutonomousReconciliationPolicy.decide(listOf(
            candidate(row = "ROW-1", entry = "ENTRY-1"),
            candidate(row = "ROW-2", entry = "ENTRY-2")
        ))
        assertEquals(2, result.approvedMatches.size)
    }

    @Test fun negativeDateGap_isRejected() {
        val result = AutonomousReconciliationPolicy.decide(listOf(candidate(gap = -1L)))
        assertTrue(result.approvedMatches.isEmpty())
    }
}
