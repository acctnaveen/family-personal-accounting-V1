package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LedgerBookCalculatorTest {
    private fun entry(id: String, date: Long, sequence: Long? = null) =
        JournalEntryEntity(entryId = id, voucherId = "V-$id", postingDate = date, postingSequence = sequence)

    private fun line(id: String, entry: String, ledger: String = "BANK", debit: Long = 0, credit: Long = 0) =
        JournalLineEntity(lineId = id, entryId = entry, ledgerId = ledger,
            debitAmountPaise = debit, creditAmountPaise = credit)

    private fun voucher(id: String) = VoucherEntity(
        voucherId = "V-$id", voucherNumber = "PV-$id", voucherType = "PAYMENT",
        voucherDate = 0L, narration = "Test $id"
    )

    @Test fun calculatesOpeningPeriodTotalsAndRunningBalance() {
        val result = LedgerBookCalculator.calculate(
            ledgerId = "BANK", fromInclusiveMillis = 100L, toInclusiveMillis = 200L,
            entries = listOf(entry("opening", 99L), entry("one", 100L), entry("two", 200L)),
            lines = listOf(
                line("l0", "opening", debit = 10_000L),
                line("l1", "one", debit = 5_000L),
                line("l2", "two", credit = 2_000L)
            ),
            vouchers = listOf(voucher("one"), voucher("two"))
        )

        assertEquals(10_000L, result.openingBalancePaise)
        assertEquals(5_000L, result.periodDebitPaise)
        assertEquals(2_000L, result.periodCreditPaise)
        assertEquals(13_000L, result.closingBalancePaise)
        assertEquals(listOf(15_000L, 13_000L), result.rows.map { it.runningBalancePaise })
        assertEquals(listOf("PV-one", "PV-two"), result.rows.map { it.voucherNumber })
    }

    @Test fun ordersSameDateEntriesByPostingSequenceThenStableEntryId() {
        val result = LedgerBookCalculator.calculate(
            ledgerId = "BANK", fromInclusiveMillis = 1L, toInclusiveMillis = 1L,
            entries = listOf(entry("z-null", 1L), entry("b-seq2", 1L, 2L), entry("a-seq1", 1L, 1L)),
            lines = listOf(
                line("z", "z-null", debit = 3L),
                line("b", "b-seq2", debit = 2L),
                line("a", "a-seq1", debit = 1L)
            ),
            vouchers = emptyList()
        )

        assertEquals(listOf("a-seq1", "b-seq2", "z-null"), result.rows.map { it.entryId })
        assertEquals(listOf(1L, 3L, 6L), result.rows.map { it.runningBalancePaise })
    }

    @Test fun ignoresOtherLedgersAndEntriesWithoutLedgerLines() {
        val result = LedgerBookCalculator.calculate(
            ledgerId = "BANK", fromInclusiveMillis = 0L, toInclusiveMillis = 10L,
            entries = listOf(entry("bank", 1L), entry("cash", 2L), entry("empty", 3L)),
            lines = listOf(line("bank-line", "bank", debit = 100L), line("cash-line", "cash", "CASH", debit = 900L)),
            vouchers = emptyList()
        )

        assertEquals(100L, result.closingBalancePaise)
        assertEquals(1, result.rows.size)
    }

    @Test fun rejectsInvalidDateRangeAndInvalidJournalAmounts() {
        assertThrows(IllegalArgumentException::class.java) {
            LedgerBookCalculator.calculate("BANK", 10L, 1L, emptyList(), emptyList(), emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            LedgerBookCalculator.calculate(
                "BANK", 0L, 10L, listOf(entry("bad", 1L)),
                listOf(line("bad-line", "bad", debit = 10L, credit = 10L)), emptyList()
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            LedgerBookCalculator.calculate(
                "BANK", 0L, 10L, listOf(entry("zero", 1L)),
                listOf(line("zero-line", "zero")), emptyList()
            )
        }
    }

    @Test fun rejectsBlankLedgerId() {
        assertThrows(IllegalArgumentException::class.java) {
            LedgerBookCalculator.calculate("", 0L, 10L, emptyList(), emptyList(), emptyList())
        }
    }
}
