
package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialReportCalculatorTest {

    private val calculator = FinancialReportCalculator()

    private val cash = LedgerEntity(
        ledgerId = "cash",
        ledgerCode = "1001",
        ledgerName = "Cash",
        accountType = "ASSET"
    )

    private val sales = LedgerEntity(
        ledgerId = "sales",
        ledgerCode = "4001",
        ledgerName = "Sales",
        accountType = "INCOME"
    )

    private val expense = LedgerEntity(
        ledgerId = "expense",
        ledgerCode = "5001",
        ledgerName = "Office Expense",
        accountType = "EXPENSE"
    )

    private val capital = LedgerEntity(
        ledgerId = "capital",
        ledgerCode = "3001",
        ledgerName = "Capital",
        accountType = "EQUITY"
    )

    private fun entry(
        id: String,
        voucherId: String,
        date: Long
    ) = JournalEntryEntity(
        entryId = id,
        voucherId = voucherId,
        postingDate = date
    )

    private fun line(
        id: String,
        entryId: String,
        ledgerId: String,
        debit: Long = 0L,
        credit: Long = 0L
    ) = JournalLineEntity(
        lineId = id,
        entryId = entryId,
        ledgerId = ledgerId,
        debitAmountPaise = debit,
        creditAmountPaise = credit
    )

    private fun voucher(
        id: String,
        number: String,
        date: Long,
        narration: String
    ) = VoucherEntity(
        voucherId = id,
        voucherNumber = number,
        voucherType = "JOURNAL",
        voucherDate = date,
        narration = narration
    )

    @Test
    fun profitAndLoss_calculatesIncomeExpenseAndProfit() {
        val entries = listOf(
            entry("e1", "v1", 100L),
            entry("e2", "v2", 200L)
        )

        val lines = listOf(
            line("l1", "e1", "cash", debit = 10000L),
            line("l2", "e1", "sales", credit = 10000L),
            line("l3", "e2", "expense", debit = 3000L),
            line("l4", "e2", "cash", credit = 3000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, sales, expense),
            vouchers = emptyList(),
            entries = entries,
            lines = lines,
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )

        assertEquals(10000L, result.profitLoss.totalIncomePaise)
        assertEquals(3000L, result.profitLoss.totalExpensePaise)
        assertEquals(7000L, result.profitLoss.netProfitPaise)
    }

    @Test
    fun profitAndLoss_exposesIncomeAndExpenseTotalsByIndividualLedger() {
        val salary = sales.copy(ledgerId = "salary", ledgerName = "Salary Income")
        val interest = sales.copy(ledgerId = "interest", ledgerName = "Interest Income")
        val groceries = expense.copy(ledgerId = "groceries", ledgerName = "Groceries")
        val fuel = expense.copy(ledgerId = "fuel", ledgerName = "Fuel")
        val entries = listOf(
            entry("salary-entry", "salary-voucher", 100L),
            entry("interest-entry", "interest-voucher", 110L),
            entry("grocery-entry", "grocery-voucher", 120L),
            entry("fuel-entry", "fuel-voucher", 130L)
        )
        val lines = listOf(
            line("salary-bank", "salary-entry", "cash", debit = 70_000L),
            line("salary-income", "salary-entry", "salary", credit = 70_000L),
            line("interest-bank", "interest-entry", "cash", debit = 10_000L),
            line("interest-income", "interest-entry", "interest", credit = 10_000L),
            line("grocery-expense", "grocery-entry", "groceries", debit = 15_000L),
            line("grocery-bank", "grocery-entry", "cash", credit = 15_000L),
            line("fuel-expense", "fuel-entry", "fuel", debit = 5_000L),
            line("fuel-bank", "fuel-entry", "cash", credit = 5_000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, salary, interest, groceries, fuel),
            vouchers = emptyList(),
            entries = entries,
            lines = lines,
            fromDateInclusive = 100L,
            toDateInclusive = 130L
        )

        assertEquals(80_000L, result.profitLoss.totalIncomePaise)
        assertEquals(20_000L, result.profitLoss.totalExpensePaise)
        assertEquals(60_000L, result.profitLoss.netProfitPaise)
        assertEquals(
            mapOf("salary" to 70_000L, "interest" to 10_000L),
            result.profitLoss.incomeByLedger.associate { it.ledgerId to it.amountPaise }
        )
        assertEquals(
            mapOf("groceries" to 15_000L, "fuel" to 5_000L),
            result.profitLoss.expenseByLedger.associate { it.ledgerId to it.amountPaise }
        )
    }

    @Test
    fun trialBalance_balancedEntriesProduceBalancedReport() {
        val entries = listOf(entry("e1", "v1", 100L))

        val lines = listOf(
            line("l1", "e1", "cash", debit = 10000L),
            line("l2", "e1", "sales", credit = 10000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, sales),
            vouchers = emptyList(),
            entries = entries,
            lines = lines
        )

        assertTrue(result.trialBalance.isBalanced)
        assertEquals(10000L, result.trialBalance.totalDebitPaise)
        assertEquals(10000L, result.trialBalance.totalCreditPaise)
    }

    @Test
    fun balanceSheet_includesAccumulatedProfit() {
        val entries = listOf(entry("e1", "v1", 100L))

        val lines = listOf(
            line("l1", "e1", "cash", debit = 7000L),
            line("l2", "e1", "sales", credit = 7000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, sales),
            vouchers = emptyList(),
            entries = entries,
            lines = lines
        )

        assertEquals(7000L, result.balanceSheet.totalAssetsPaise)
        assertEquals(7000L, result.balanceSheet.accumulatedProfitPaise)
        assertEquals(
            7000L,
            result.balanceSheet.totalLiabilitiesAndEquityPaise
        )
        assertTrue(result.balanceSheet.isBalanced)
    }

    @Test
    fun reports_usePeriodForProfitLossAndCumulativeForTrialBalance() {
        val entries = listOf(
            entry("opening", "v1", 50L),
            entry("sale", "v2", 150L)
        )

        val vouchers = listOf(
            voucher("v1", "JV-001", 50L, "Opening capital"),
            voucher("v2", "JV-002", 150L, "Cash sale")
        )

        val lines = listOf(
            line("l1", "opening", "cash", debit = 5000L),
            line("l2", "opening", "capital", credit = 5000L),
            line("l3", "sale", "cash", debit = 2000L),
            line("l4", "sale", "sales", credit = 2000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, capital, sales),
            vouchers = vouchers,
            entries = entries,
            lines = lines,
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )

        assertEquals(2000L, result.profitLoss.totalIncomePaise)
        assertEquals(0L, result.profitLoss.totalExpensePaise)

        assertTrue(result.trialBalance.isBalanced)
        assertEquals(7000L, result.trialBalance.totalDebitPaise)
        assertEquals(7000L, result.trialBalance.totalCreditPaise)

        assertEquals(1, result.dayBook.size)
        assertEquals("JV-002", result.dayBook[0].voucherNumber)
    }

    @Test
    fun dayBook_isSortedByNewestPostingDateFirst() {
        val entries = listOf(
            entry("e1", "v1", 100L),
            entry("e2", "v2", 300L),
            entry("e3", "v3", 200L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, sales),
            vouchers = listOf(
                voucher("v1", "JV-001", 100L, "First"),
                voucher("v2", "JV-002", 300L, "Third"),
                voucher("v3", "JV-003", 200L, "Second")
            ),
            entries = entries,
            lines = emptyList()
        )

        assertEquals(
            listOf("JV-002", "JV-003", "JV-001"),
            result.dayBook.map { it.voucherNumber }
        )
    }

    @Test
    fun transfersAndCreditCardPaymentsDoNotCreateIncomeOrExpense() {
        val bank = cash.copy(ledgerId = "bank", ledgerName = "Bank")
        val wallet = cash.copy(ledgerId = "wallet", ledgerName = "Wallet")
        val card = LedgerEntity(
            ledgerId = "card",
            ledgerCode = "CC001",
            ledgerName = "Credit Card",
            accountType = "LIABILITY"
        )

        val entries = listOf(
            entry("opening", "v1", 100L),
            entry("card-purchase", "v2", 200L),
            entry("transfer", "v3", 300L),
            entry("card-payment", "v4", 400L)
        )
        val lines = listOf(
            line("l1", "opening", "bank", debit = 10000L),
            line("l2", "opening", "capital", credit = 10000L),
            line("l3", "card-purchase", "expense", debit = 3000L),
            line("l4", "card-purchase", "card", credit = 3000L),
            line("l5", "transfer", "wallet", debit = 2000L),
            line("l6", "transfer", "bank", credit = 2000L),
            line("l7", "card-payment", "card", debit = 1000L),
            line("l8", "card-payment", "bank", credit = 1000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(bank, wallet, card, expense, capital),
            vouchers = emptyList(),
            entries = entries,
            lines = lines
        )

        assertEquals(0L, result.profitLoss.totalIncomePaise)
        assertEquals(3000L, result.profitLoss.totalExpensePaise)
        assertEquals(9000L, result.balanceSheet.totalAssetsPaise)
        assertEquals(2000L, result.balanceSheet.totalLiabilitiesPaise)
        assertTrue(result.balanceSheet.isBalanced)
        assertTrue(result.trialBalance.isBalanced)
    }

    @Test
    fun expenseRefundReducesNetExpenseAndKeepsBalanceSheetBalanced() {
        val bank = cash.copy(ledgerId = "bank", ledgerName = "Bank")
        val entries = listOf(
            entry("opening", "v1", 100L),
            entry("purchase", "v2", 200L),
            entry("refund", "v3", 300L)
        )
        val lines = listOf(
            line("l1", "opening", "bank", debit = 10000L),
            line("l2", "opening", "capital", credit = 10000L),
            line("l3", "purchase", "expense", debit = 3000L),
            line("l4", "purchase", "bank", credit = 3000L),
            line("l5", "refund", "bank", debit = 500L),
            line("l6", "refund", "expense", credit = 500L)
        )

        val result = calculator.calculate(
            ledgers = listOf(bank, expense, capital),
            vouchers = emptyList(),
            entries = entries,
            lines = lines
        )

        assertEquals(2500L, result.profitLoss.totalExpensePaise)
        assertEquals(7500L, result.balanceSheet.totalAssetsPaise)
        assertTrue(result.balanceSheet.isBalanced)
        assertTrue(result.trialBalance.isBalanced)
    }

    @Test
    fun calculate_rejectsInvalidDateRange() {
        var exceptionThrown = false

        try {
            calculator.calculate(
                ledgers = emptyList(),
                vouchers = emptyList(),
                entries = emptyList(),
                lines = emptyList(),
                fromDateInclusive = 200L,
                toDateInclusive = 100L
            )
        } catch (exception: IllegalArgumentException) {
            exceptionThrown = true
        }

        assertTrue(exceptionThrown)
    }

    @Test
    fun calculate_rejectsNegativeJournalAmounts() {
        var exceptionThrown = false

        try {
            calculator.calculate(
                ledgers = listOf(cash, sales),
                vouchers = emptyList(),
                entries = listOf(entry("e1", "v1", 100L)),
                lines = listOf(
                    line("l1", "e1", "cash", debit = -100L),
                    line("l2", "e1", "sales", credit = 100L)
                )
            )
        } catch (exception: IllegalArgumentException) {
            exceptionThrown = true
        }

        assertTrue(exceptionThrown)
    }
    @Test
    fun reversalVoucherOffsetsOriginalExpenseInFinancialTotals() {
        val original = entry("expense-entry", "expense-voucher", 100L)
        val reversal = entry("reversal-entry", "reversal-voucher", 200L)
        val vouchers = listOf(
            VoucherEntity("expense-voucher", "PAY-001", "PAYMENT", 100L, "Office expense"),
            VoucherEntity("reversal-voucher", "REV-001", "REVERSAL", 200L, "Reversal of PAY-001 | Office expense")
        )
        val lines = listOf(
            line("l1", "expense-entry", "expense", debit = 5000L),
            line("l2", "expense-entry", "cash", credit = 5000L),
            line("l3", "reversal-entry", "expense", credit = 5000L),
            line("l4", "reversal-entry", "cash", debit = 5000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, expense),
            vouchers = vouchers,
            entries = listOf(original, reversal),
            lines = lines,
            fromDateInclusive = 0L,
            toDateInclusive = 300L
        )

        assertEquals(0L, result.profitLoss.totalExpensePaise)
        assertEquals(0L, result.ledgerRows.first { it.ledgerId == "expense" }.closingDebitPaise)
        assertEquals(0L, result.ledgerRows.first { it.ledgerId == "cash" }.closingDebitPaise)
        assertEquals(2, result.dayBook.size)
        assertTrue(result.trialBalance.isBalanced)
    }

}
