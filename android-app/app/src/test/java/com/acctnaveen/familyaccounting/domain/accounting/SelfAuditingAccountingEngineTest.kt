package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfAuditingAccountingEngineTest {
    private fun input(
        statements: List<StatementAuditEvidence> = emptyList(),
        drafts: List<PostedDraftAuditEvidence> = emptyList(),
        vouchers: Set<String> = emptySet(),
        entries: Set<String> = emptySet(),
        entryLedgers: Map<String, Set<String>> = emptyMap(),
        movements: Map<String, Long> = emptyMap(),
        vouchersWithEntries: Set<String> = emptySet(),
        opening: List<OpeningBalanceAuditEvidence> = emptyList()
    ) = SelfAuditInput(
        databaseCounts = emptyList(),
        generalLedgerIssues = emptyList(),
        financialEventFindings = emptyList(),
        statementRows = statements,
        postedDrafts = drafts,
        existingVoucherIds = vouchers,
        existingEntryIds = entries,
        entryLedgerIds = entryLedgers,
        entryBankMovementPaise = movements,
        voucherIdsWithEntries = vouchersWithEntries,
        openingBalanceLines = opening
    )

    @Test
    fun cleanMatchedStatementRowHasNoFinding() {
        val result = SelfAuditingAccountingEngine.inspect(
            input(
                statements = listOf(StatementAuditEvidence("row-1", "bank-1", 1_800_000_000_000L, 10_000L, "DEBIT", "MATCHED", "entry-1")),
                entries = setOf("entry-1"),
                entryLedgers = mapOf("entry-1" to setOf("bank-1")),
                movements = mapOf("entry-1|bank-1" to -10_000L)
            )
        )
        assertTrue(result.findings.isEmpty())
        assertEquals(1, result.checkedStatementRows)
    }

    @Test
    fun matchedStatementWithoutEntryIsAnError() {
        val result = SelfAuditingAccountingEngine.inspect(
            input(statements = listOf(StatementAuditEvidence("row-1", "bank-1", 1_800_000_000_000L, 10_000L, "DEBIT", "MATCHED", "missing")))
        )
        assertTrue(result.findings.any { it.code == "BROKEN_STATEMENT_MATCH_LINK" })
        assertEquals(1, result.errorCount)
    }

    @Test
    fun matchedStatementMustTouchItsBankLedger() {
        val result = SelfAuditingAccountingEngine.inspect(
            input(
                statements = listOf(StatementAuditEvidence("row-1", "bank-1", 1_800_000_000_000L, 10_000L, "DEBIT", "MATCHED", "entry-1")),
                entries = setOf("entry-1"),
                entryLedgers = mapOf("entry-1" to setOf("bank-2"))
            )
        )
        assertTrue(result.findings.any { it.code == "STATEMENT_MATCH_WRONG_BANK_LEDGER" })
    }

    @Test
    fun multipleRowsCannotBeMatchedToSameEntryForSameBank() {
        val result = SelfAuditingAccountingEngine.inspect(
            input(
                statements = listOf(
                    StatementAuditEvidence("row-1", "bank-1", 1_800_000_000_000L, 10_000L, "DEBIT", "MATCHED", "entry-1"),
                    StatementAuditEvidence("row-2", "bank-1", 1_800_000_000_100L, 10_000L, "DEBIT", "MATCHED", "entry-1")
                ),
                entries = setOf("entry-1"),
                entryLedgers = mapOf("entry-1" to setOf("bank-1"))
            )
        )
        assertTrue(result.findings.any { it.code == "MULTIPLE_STATEMENT_ROWS_FOR_ONE_ENTRY" })
    }

    @Test
    fun matchedStatementAmountMustEqualSignedBankLedgerMovement() {
        val result = SelfAuditingAccountingEngine.inspect(
            input(
                statements = listOf(StatementAuditEvidence("row-1", "bank-1", 1_800_000_000_000L, 10_000L, "DEBIT", "MATCHED", "entry-1")),
                entries = setOf("entry-1"),
                entryLedgers = mapOf("entry-1" to setOf("bank-1")),
                movements = mapOf("entry-1|bank-1" to -9_999L)
            )
        )
        assertTrue(result.findings.any { it.code == "STATEMENT_MATCH_AMOUNT_OR_DIRECTION_MISMATCH" })
    }

    @Test
    fun postedDraftVoucherMustHaveJournalEntry() {
        val result = SelfAuditingAccountingEngine.inspect(
            input(
                drafts = listOf(PostedDraftAuditEvidence("draft-1", "POSTED", "voucher-1")),
                vouchers = setOf("voucher-1"),
                vouchersWithEntries = emptySet()
            )
        )
        assertTrue(result.findings.any { it.code == "POSTED_DRAFT_WITHOUT_VOUCHER" })
    }

    @Test
    fun invalidStatementAmountOrDirectionIsRejected() {
        val result = SelfAuditingAccountingEngine.inspect(
            input(statements = listOf(StatementAuditEvidence("row-1", "bank-1", 1_800_000_000_000L, 0L, "UNKNOWN", "IMPORTED", null)))
        )
        assertTrue(result.findings.any { it.code == "INVALID_STATEMENT_ROW" })
    }

    @Test
    fun postedDraftMustPointToAnExistingVoucher() {
        val result = SelfAuditingAccountingEngine.inspect(
            input(drafts = listOf(PostedDraftAuditEvidence("draft-1", "POSTED", "missing-voucher")))
        )
        assertTrue(result.findings.any { it.code == "POSTED_DRAFT_WITHOUT_VOUCHER" })
    }

    @Test
    fun openingBalanceCannotUseProfitAndLossLedger() {
        val result = SelfAuditingAccountingEngine.inspect(
            input(opening = listOf(OpeningBalanceAuditEvidence("entry-1", "expense-1", "OPENING_BALANCE", "EXPENSE")))
        )
        assertTrue(result.findings.any { it.code == "OPENING_BALANCE_ON_PROFIT_LOSS_LEDGER" })
    }

    @Test
    fun pendingDuplicateAndUnassignedStatementRowsAreWarningsNotErrors() {
        val result = SelfAuditingAccountingEngine.inspect(
            input(statements = listOf(
                StatementAuditEvidence("duplicate", "bank-1", 1_800_000_000_000L, 10_000L, "DEBIT", "POSSIBLE_DUPLICATE", null),
                StatementAuditEvidence("unassigned", null, 1_800_000_000_000L, 10_000L, "CREDIT", "IMPORTED", null)
            ))
        )
        assertEquals(2, result.warningCount)
        assertEquals(0, result.errorCount)
        assertFalse(result.isClean)
    }
}
