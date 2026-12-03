package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Assert.assertThrows
import org.junit.Test

class BankReconciliationIntegrityTest {

    private val calculator = BankReconciliationCalculator()
    private val bank = LedgerEntity(
        ledgerId = "bank",
        ledgerCode = "1001",
        ledgerName = "Test Bank",
        accountType = "ASSET"
    )

    @Test
    fun rejectsDuplicateJournalLineIdsDuringReconciliation() {
        assertInvalid(
            listOf(
                line("duplicate", "bank", debit = 100L),
                line("duplicate", "expense", credit = 100L)
            )
        )
    }

    @Test
    fun rejectsBlankLedgerIdDuringReconciliation() {
        assertInvalid(
            listOf(
                line("bank-line", "bank", debit = 100L),
                line("blank-ledger-line", " ", credit = 100L)
            )
        )
    }

    @Test
    fun rejectsOverflowingJournalTotalsDuringReconciliation() {
        assertInvalid(
            listOf(
                line("bank-line", "bank", credit = Long.MAX_VALUE),
                line("expense-line", "expense", debit = Long.MAX_VALUE),
                line("other-line", "other", debit = 1L)
            )
        )
    }

    private fun assertInvalid(lines: List<JournalLineEntity>) {
        assertThrows(IllegalArgumentException::class.java) {
            calculator.calculate(
                ledger = bank,
                vouchers = emptyList(),
                entries = listOf(
                    JournalEntryEntity(
                        entryId = "entry",
                        voucherId = "voucher",
                        postingDate = 100L
                    )
                ),
                lines = lines,
                statementDate = 200L,
                statementBalancePaise = 100L
            )
        }
    }

    private fun line(
        id: String,
        ledgerId: String,
        debit: Long = 0L,
        credit: Long = 0L
    ) = JournalLineEntity(
        lineId = id,
        entryId = "entry",
        ledgerId = ledgerId,
        debitAmountPaise = debit,
        creditAmountPaise = credit
    )
}
