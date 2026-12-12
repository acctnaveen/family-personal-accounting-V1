package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneralLedgerIntegrityValidatorTest {
    private val validator = GeneralLedgerIntegrityValidator()

    private fun line(
        id: String,
        entry: String,
        ledger: String,
        debit: Long = 0L,
        credit: Long = 0L,
        type: String = "ASSET",
        active: Boolean? = true,
        financialYearId: String? = "FY-2026",
        date: Long = 1_800_000_000_000L
    ) = PostedGlLine(
        lineId = id,
        entryId = entry,
        ledgerId = ledger,
        debitAmountPaise = debit,
        creditAmountPaise = credit,
        postingDate = date,
        postingSequence = 1L,
        voucherId = "v-$entry",
        financialYearId = financialYearId,
        voucherNumber = "JV-$entry",
        voucherType = "JOURNAL",
        voucherNarration = "Test entry",
        ledgerName = ledger,
        accountType = type,
        ledgerIsActive = active
    )

    @Test
    fun balancedEntryIsIncluded() {
        val result = validator.validate(
            listOf(
                line("l1", "e1", "cash", debit = 500L),
                line("l2", "e1", "capital", credit = 500L, type = "EQUITY")
            )
        )

        assertTrue(result.isComplete)
        assertEquals(2, result.validLines.size)
        assertTrue(result.quarantinedEntryIds.isEmpty())
    }

    @Test
    fun oneMalformedLineQuarantinesTheWholeEntry() {
        val result = validator.validate(
            listOf(
                line("l1", "e1", "cash", debit = 500L),
                line("l2", "e1", "capital", debit = 500L, type = "EQUITY")
            )
        )

        assertFalse(result.isComplete)
        assertTrue("e1" in result.quarantinedEntryIds)
        assertTrue(result.validLines.isEmpty())
        assertTrue(result.issues.any { it.code == "UNBALANCED_ENTRY" })
    }

    @Test
    fun deactivatedLedgerDoesNotInvalidateHistoricalPostedEntry() {
        val result = validator.validate(
            listOf(
                line("l1", "e1", "cash", debit = 500L),
                line("l2", "e1", "capital", credit = 500L, type = "EQUITY", active = false)
            )
        )

        assertTrue(result.isComplete)
        assertEquals(2, result.validLines.size)
        assertTrue(result.issues.isEmpty())
    }

    @Test
    fun ownersEquityWithoutApostropheIsARecognizedAccountType() {
        val result = validator.validate(
            listOf(
                line("l1", "e1", "cash", debit = 500L),
                line("l2", "e1", "capital", credit = 500L, type = "OWNERS EQUITY")
            )
        )

        assertTrue(result.isComplete)
        assertEquals(2, result.validLines.size)
    }

    @Test
    fun unknownAccountTypeStillQuarantinesAllLinesInEntry() {
        val result = validator.validate(
            listOf(
                line("l1", "e1", "cash", debit = 500L),
                line("l2", "e1", "unknown", credit = 500L, type = "MISC", active = false)
            )
        )

        assertEquals(0, result.validLines.size)
        assertTrue(result.issues.any { it.code == "UNKNOWN_ACCOUNT_TYPE" })
    }

    @Test
    fun unmappedFinancialYearQuarantinesTheWholeEntry() {
        val result = validator.validate(
            listOf(
                line("l1", "e1", "cash", debit = 500L, financialYearId = null),
                line("l2", "e1", "capital", credit = 500L, type = "EQUITY", financialYearId = null)
            )
        )

        assertTrue(result.quarantinedEntryIds.contains("e1"))
        assertTrue(result.issues.any { it.code == "UNMAPPED_FINANCIAL_YEAR" })
        assertTrue(result.validLines.isEmpty())
    }

    @Test
    fun duplicateLineIdQuarantinesEveryAffectedEntry() {
        val result = validator.validate(
            listOf(
                line("duplicate", "e1", "cash", debit = 500L),
                line("credit-e1", "e1", "capital", credit = 500L, type = "EQUITY"),
                line("duplicate", "e2", "cash", debit = 700L),
                line("credit-e2", "e2", "capital", credit = 700L, type = "EQUITY")
            )
        )

        assertEquals(setOf("e1", "e2"), result.quarantinedEntryIds)
        assertTrue(result.validLines.isEmpty())
        assertEquals(2, result.issues.count { it.code == "DUPLICATE_JOURNAL_LINE_ID" })
    }

    @Test
    fun blankLineIdQuarantinesItsWholeEntry() {
        val result = validator.validate(
            listOf(
                line("", "e1", "cash", debit = 500L),
                line("l2", "e1", "capital", credit = 500L, type = "EQUITY")
            )
        )

        assertEquals(setOf("e1"), result.quarantinedEntryIds)
        assertTrue(result.validLines.isEmpty())
        assertTrue(result.issues.any { it.code == "BLANK_JOURNAL_LINE_ID" })
    }

    @Test
    fun invalidPostingDateQuarantinesEntryInsteadOfThrowing() {
        val result = validator.validate(
            listOf(
                line("l1", "e1", "cash", debit = 500L, date = -1L),
                line("l2", "e1", "capital", credit = 500L, type = "EQUITY", date = -1L)
            )
        )

        assertEquals(setOf("e1"), result.quarantinedEntryIds)
        assertTrue(result.validLines.isEmpty())
        assertTrue(result.issues.any { it.code == "INVALID_POSTING_DATE" })
    }

    @Test
    fun entryWithoutLinesIsReportedAndQuarantined() {
        val result = validator.validate(emptyList(), entriesWithoutLines = listOf("e-empty"))

        assertTrue(result.quarantinedEntryIds.contains("e-empty"))
        assertTrue(result.issues.any { it.code == "ENTRY_WITHOUT_LINES" })
    }
}
