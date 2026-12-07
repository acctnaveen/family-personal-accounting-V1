package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BankLedgerBalanceCalculatorTest {
    private val bankLedger = LedgerEntity(
        ledgerId = "bank-ledger",
        ledgerCode = "102001",
        ledgerName = "Savings Bank",
        accountType = "ASSET"
    )

    @Test
    fun calculatesDebitNormalBankBalanceFromPostedJournalLines() {
        val lines = listOf(
            line("1", debit = 100_000L, credit = 0L),
            line("2", debit = 0L, credit = 25_000L),
            line("3", debit = 5_000L, credit = 0L)
        )

        assertEquals(80_000L, BankLedgerBalanceCalculator.calculate(bankLedger, lines))
    }

    @Test
    fun ignoresJournalLinesForOtherLedgers() {
        val lines = listOf(
            line("1", debit = 100_000L, credit = 0L),
            line("2", ledgerId = "other", debit = 0L, credit = 90_000L)
        )

        assertEquals(100_000L, BankLedgerBalanceCalculator.calculate(bankLedger, lines))
    }

    @Test
    fun returnsNullWhenBalanceOverflowsLong() {
        val lines = listOf(
            line("1", debit = Long.MAX_VALUE, credit = 0L),
            line("2", debit = 1L, credit = 0L)
        )

        assertNull(BankLedgerBalanceCalculator.calculate(bankLedger, lines))
    }

    @Test
    fun inactiveAssetLedgerRetainsHistoricalBalanceButNonAssetDoesNot() {
        assertEquals(
            25_000L,
            BankLedgerBalanceCalculator.calculate(
                bankLedger.copy(isActive = false),
                listOf(line("inactive-history", debit = 25_000L, credit = 0L))
            )
        )
        assertNull(
            BankLedgerBalanceCalculator.calculate(
                bankLedger.copy(accountType = "EXPENSE"),
                emptyList()
            )
        )
    }

    private fun line(
        id: String,
        ledgerId: String = "bank-ledger",
        debit: Long,
        credit: Long
    ) = JournalLineEntity(
        lineId = id,
        entryId = "entry-$id",
        ledgerId = ledgerId,
        debitAmountPaise = debit,
        creditAmountPaise = credit
    )
}
