package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BankTransactionMatcherTest {

    private val matcher = BankTransactionMatcher()
    private val date = 1_735_689_600_000L

    private fun row(
        id: String = "ROW-1",
        direction: String = "DEBIT",
        status: String = "IMPORTED",
        matchedEntryId: String? = null
    ) = BankStatementTransactionEntity(
        statementRowId = id,
        importBatchId = "BATCH-1",
        sourceFileName = "statement.csv",
        bankLedgerId = "BANK",
        transactionDate = date,
        narration = "UPI grocery store",
        direction = direction,
        amountPaise = 50000L,
        sourceRowNumber = 2,
        sourceFingerprint = "FP-$id",
        status = status,
        matchedJournalEntryId = matchedEntryId
    )

    private fun voucher(id: String, narration: String = "UPI grocery store") =
        VoucherEntity(id, "PAY-$id", "PAYMENT", date, narration)

    private fun entry(id: String, postingDate: Long = date) =
        JournalEntryEntity(id, id, postingDate)

    private fun bankMovementLines(
        entryId: String,
        debit: Long,
        credit: Long
    ) = listOf(
        JournalLineEntity("BANK-$entryId", entryId, "BANK", debit, credit),
        JournalLineEntity("OFFSET-$entryId", entryId, "EXPENSE", credit, debit)
    )

    @Test
    fun exactAmountDirectionAndDate_producesCandidate() {
        val result = matcher.suggestMatches(
            statementRows = listOf(row()),
            vouchers = listOf(voucher("ENTRY-1")),
            entries = listOf(entry("ENTRY-1")),
            lines = bankMovementLines("ENTRY-1", 0L, 50000L)
        )

        assertEquals(1, result.size)
        assertEquals(1, result.single().candidates.size)
        assertEquals("ENTRY-1", result.single().candidates.single().journalEntryId)
        // Even a strong match is capped below 100%; confirmation remains manual.
        assertEquals(95, result.single().candidates.single().confidenceScore)
    }

    @Test
    fun oppositeBankMovementDirection_isNotSuggested() {
        val result = matcher.suggestMatches(
            statementRows = listOf(row(direction = "DEBIT")),
            vouchers = listOf(voucher("ENTRY-1")),
            entries = listOf(entry("ENTRY-1")),
            lines = bankMovementLines("ENTRY-1", 50000L, 0L)
        )

        assertTrue(result.single().candidates.isEmpty())
    }

    @Test
    fun differentAmount_isNotSuggested() {
        val result = matcher.suggestMatches(
            statementRows = listOf(row()),
            vouchers = listOf(voucher("ENTRY-1")),
            entries = listOf(entry("ENTRY-1")),
            lines = bankMovementLines("ENTRY-1", 0L, 60000L)
        )

        assertTrue(result.single().candidates.isEmpty())
    }

    @Test
    fun dateOutsideTolerance_isNotSuggested() {
        val result = matcher.suggestMatches(
            statementRows = listOf(row()),
            vouchers = listOf(voucher("ENTRY-1")),
            entries = listOf(entry("ENTRY-1", date + 4L * 86_400_000L)),
            lines = bankMovementLines("ENTRY-1", 0L, 50000L)
        )

        assertTrue(result.single().candidates.isEmpty())
    }

    @Test
    fun alreadyMatchedEntry_isExcludedFromSuggestions() {
        val matchedRow = row(
            id = "ROW-MATCHED",
            status = "MATCHED",
            matchedEntryId = "ENTRY-1"
        )
        val importedRow = row(id = "ROW-NEW")

        val result = matcher.suggestMatches(
            statementRows = listOf(matchedRow, importedRow),
            vouchers = listOf(voucher("ENTRY-1")),
            entries = listOf(entry("ENTRY-1")),
            lines = bankMovementLines("ENTRY-1", 0L, 50000L)
        )

        assertEquals(1, result.size)
        assertTrue(result.single().candidates.isEmpty())
    }

    @Test
    fun equalTopCandidates_areFlaggedAsAmbiguous() {
        val result = matcher.suggestMatches(
            statementRows = listOf(row()),
            vouchers = listOf(voucher("ENTRY-1"), voucher("ENTRY-2")),
            entries = listOf(entry("ENTRY-1"), entry("ENTRY-2")),
            lines = bankMovementLines("ENTRY-1", 0L, 50000L) +
                bankMovementLines("ENTRY-2", 0L, 50000L)
        )

        assertEquals(2, result.single().candidates.size)
        assertTrue(result.single().isAmbiguous)
    }

    @Test
    fun persistedOrdinaryVoucherSourceOverridesOpeningBalanceLikeLabel() {
        val result = matcher.suggestMatches(
            statementRows = listOf(row()),
            vouchers = listOf(voucher("ENTRY-1").copy(voucherType = "OPENING_BALANCE")),
            entries = listOf(entry("ENTRY-1").copy(sourceType = "VOUCHER")),
            lines = bankMovementLines("ENTRY-1", 0L, 50_000L)
        )

        assertEquals(1, result.single().candidates.size)
        assertEquals("ENTRY-1", result.single().candidates.single().journalEntryId)
    }

    @Test
    fun persistedOpeningBalanceSourceOverridesOrdinaryVoucherLabel() {
        val result = matcher.suggestMatches(
            statementRows = listOf(row()),
            vouchers = listOf(voucher("ENTRY-1")),
            entries = listOf(entry("ENTRY-1").copy(sourceType = "OPENING_BALANCE")),
            lines = bankMovementLines("ENTRY-1", 0L, 50_000L)
        )

        assertTrue(result.single().candidates.isEmpty())
    }

    @Test
    fun invalidNegativeTolerance_isRejected() {
        val error = runCatching {
            matcher.suggestMatches(emptyList(), emptyList(), emptyList(), emptyList(), -1L)
        }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
    }
}
