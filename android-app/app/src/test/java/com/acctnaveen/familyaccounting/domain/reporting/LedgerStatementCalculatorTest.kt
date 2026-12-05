package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LedgerStatementCalculatorTest {
    private fun line(
        id: String,
        entry: String,
        ledger: String = "BANK",
        date: Long = 100L,
        sequence: Long? = null,
        debit: Long = 0L,
        credit: Long = 0L,
        ledgerName: String = ledger
    ) = PostedGlLine(
        lineId = id,
        entryId = entry,
        ledgerId = ledger,
        debitAmountPaise = debit,
        creditAmountPaise = credit,
        postingDate = date,
        postingSequence = sequence,
        voucherId = "V-$entry",
        financialYearId = "FY-2026",
        voucherNumber = "PV-$entry",
        voucherType = "PAYMENT",
        voucherNarration = "Narration $entry",
        ledgerName = ledgerName,
        accountType = if (ledger == "BANK") "ASSET" else "EXPENSE",
        ledgerIsActive = true
    )

    @Test fun calculatesOpeningAndRunningBalancesWithInclusiveDateRange() {
        val result = LedgerStatementCalculator.calculate(
            ledgerId = "BANK",
            fromInclusiveMillis = 100L,
            toInclusiveMillis = 200L,
            validatedLines = listOf(
                line("opening", "e0", date = 99L, debit = 10_000L),
                line("debit", "e1", date = 100L, debit = 5_000L),
                line("credit", "e2", date = 200L, credit = 2_000L)
            )
        )
        assertEquals(10_000L, result.openingBalancePaise)
        assertEquals(13_000L, result.closingBalancePaise)
        assertEquals(listOf(15_000L, 13_000L), result.rows.map { it.runningBalancePaise })
    }

    @Test fun usesCounterLedgerAsParticularsAndKeepsDeterministicLineOrder() {
        val lines = listOf(
            line("bank-z", "e1", date = 100L, sequence = 2L, debit = 20L),
            line("expense", "e1", ledger = "FOOD", date = 100L, sequence = 2L, credit = 20L, ledgerName = "Food"),
            line("bank-a", "e2", date = 100L, sequence = 1L, debit = 10L),
            line("salary", "e2", ledger = "SALARY", date = 100L, sequence = 1L, credit = 10L, ledgerName = "Salary")
        )
        val result = LedgerStatementCalculator.calculate("BANK", null, null, lines)
        assertEquals(listOf("e2", "e1"), result.rows.map { it.entryId })
        assertEquals(listOf("Salary", "Food"), result.rows.map { it.particulars })
        assertEquals(listOf(10L, 30L), result.rows.map { it.runningBalancePaise })
    }

    @Test fun rejectsInvalidDateRangeAndZeroOrDualSidedAmounts() {
        assertThrows(IllegalArgumentException::class.java) {
            LedgerStatementCalculator.calculate("BANK", 20L, 10L, emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            LedgerStatementCalculator.calculate("BANK", null, null, listOf(line("zero", "e0")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            LedgerStatementCalculator.calculate("BANK", null, null, listOf(line("both", "e0", debit = 1L, credit = 1L)))
        }
    }

    @Test fun rejectsBlankLedger() {
        assertThrows(IllegalArgumentException::class.java) {
            LedgerStatementCalculator.calculate("", null, null, emptyList())
        }
    }
}
