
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
    fun ownersEquityWithoutApostropheIsIncludedInBalanceSheet() {
        val ownersEquity = LedgerEntity(
            ledgerId = "owners-equity",
            ledgerCode = "3002",
            ledgerName = "Owner Equity",
            accountType = "OWNERS EQUITY"
        )
        val result = calculator.calculate(
            ledgers = listOf(cash, ownersEquity),
            vouchers = listOf(voucher("v-opening", "OB-001", 100L, "Opening capital")),
            entries = listOf(entry("e-opening", "v-opening", 100L)),
            lines = listOf(
                line("l-cash", "e-opening", "cash", debit = 1_000L),
                line("l-equity", "e-opening", "owners-equity", credit = 1_000L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 100L
        )

        assertTrue(result.integrityIssues.none { it.code == "UNKNOWN_ACCOUNT_TYPE" })
        assertEquals(1_000L, result.balanceSheet.totalEquityPaise)
        assertTrue(result.balanceSheet.isBalanced)
        assertTrue(result.trialBalance.isBalanced)
    }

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
    fun profitLoss_excludesYearEndCloseVoucherButBalanceSheetKeepsClosingTransfer() {
        val retained = LedgerEntity(
            ledgerId = "retained",
            ledgerCode = "3002",
            ledgerName = "Retained Earnings",
            accountType = "EQUITY"
        )
        val entries = listOf(
            entry("sale", "v-sale", 100L),
            entry("expense-entry", "v-expense", 200L),
            entry("year-close", "v-close", 300L).copy(sourceType = "YEAR_END_CLOSE")
        )
        val vouchers = listOf(
            voucher("v-sale", "RV-001", 100L, "Income"),
            voucher("v-expense", "PV-001", 200L, "Expense"),
            voucher("v-close", "YC-2026-00001", 300L, "Year-end P&L closing for FY 2026-2027")
                .copy(voucherType = VoucherType.YEAR_END_CLOSE.name)
        )
        val lines = listOf(
            line("sale-cash", "sale", "cash", debit = 10_000L),
            line("sale-income", "sale", "sales", credit = 10_000L),
            line("expense-dr", "expense-entry", "expense", debit = 3_000L),
            line("expense-cash", "expense-entry", "cash", credit = 3_000L),
            line("close-income", "year-close", "sales", debit = 10_000L),
            line("close-expense", "year-close", "expense", credit = 3_000L),
            line("close-retained", "year-close", "retained", credit = 7_000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, sales, expense, retained),
            vouchers = vouchers,
            entries = entries,
            lines = lines,
            fromDateInclusive = 100L,
            toDateInclusive = 300L
        )

        assertEquals(10_000L, result.profitLoss.totalIncomePaise)
        assertEquals(3_000L, result.profitLoss.totalExpensePaise)
        assertEquals(7_000L, result.profitLoss.netProfitPaise)
        assertEquals(
            10_000L,
            result.profitLossLedgerRows.single { it.ledgerId == "sales" }.totalCreditPaise
        )
        assertEquals(
            3_000L,
            result.profitLossLedgerRows.single { it.ledgerId == "expense" }.totalDebitPaise
        )
        assertTrue(result.trialBalance.isBalanced)
        assertEquals(7_000L, result.balanceSheet.totalAssetsPaise)
        assertEquals(7_000L, result.balanceSheet.totalEquityPaise)
        assertEquals(0L, result.balanceSheet.accumulatedProfitPaise)
        assertTrue(result.balanceSheet.isBalanced)
        assertTrue(result.dayBook.any { it.voucherNumber == "YC-2026-00001" })
    }

    @Test
    fun profitLoss_excludesLegacyJournalVoucherWithYearEndCloseNarration() {
        val retained = LedgerEntity(
            ledgerId = "retained",
            ledgerCode = "3002",
            ledgerName = "Retained Earnings",
            accountType = "EQUITY"
        )
        val entries = listOf(
            entry("sale", "v-sale", 100L),
            entry("legacy-close", "v-close", 200L).copy(sourceType = "YEAR_END_CLOSE")
        )
        val vouchers = listOf(
            voucher("v-sale", "RV-001", 100L, "Income"),
            voucher("v-close", "JV-LEGACY-CLOSE", 200L, "Year-end P&L closing for FY 2026-2027")
        )
        val lines = listOf(
            line("sale-cash", "sale", "cash", debit = 10_000L),
            line("sale-income", "sale", "sales", credit = 10_000L),
            line("close-income", "legacy-close", "sales", debit = 10_000L),
            line("close-retained", "legacy-close", "retained", credit = 10_000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, sales, retained),
            vouchers = vouchers,
            entries = entries,
            lines = lines,
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )

        assertEquals(10_000L, result.profitLoss.totalIncomePaise)
        assertEquals(10_000L, result.profitLoss.netProfitPaise)
        assertTrue(result.trialBalance.isBalanced)
        assertTrue(result.balanceSheet.isBalanced)
    }

    @Test
    fun persistedOrdinaryVoucherSourceOverridesYearEndCloseLikeLabelInProfitAndLoss() {
        val entries = listOf(entry("ordinary", "v-close-label", 100L).copy(sourceType = "VOUCHER"))
        val vouchers = listOf(
            voucher("v-close-label", "JV-001", 100L, "Ordinary receipt")
                .copy(voucherType = VoucherType.YEAR_END_CLOSE.name)
        )
        val lines = listOf(
            line("ordinary-cash", "ordinary", "cash", debit = 2_500L),
            line("ordinary-income", "ordinary", "sales", credit = 2_500L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, sales),
            vouchers = vouchers,
            entries = entries,
            lines = lines,
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )

        assertEquals(2_500L, result.profitLoss.totalIncomePaise)
        assertEquals(2_500L, result.profitLoss.netProfitPaise)
    }

    @Test
    fun persistedOpeningBalanceSourceIsExcludedFromProfitAndLossRegardlessOfVoucherLabel() {
        val entries = listOf(entry("opening", "v-payment-label", 100L).copy(sourceType = "OPENING_BALANCE"))
        val vouchers = listOf(
            voucher("v-payment-label", "OB-001", 100L, "Opening position")
                .copy(voucherType = VoucherType.PAYMENT.name)
        )
        val lines = listOf(
            line("opening-cash", "opening", "cash", debit = 3_000L),
            line("opening-income", "opening", "sales", credit = 3_000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, sales),
            vouchers = vouchers,
            entries = entries,
            lines = lines,
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )

        assertEquals(0L, result.profitLoss.totalIncomePaise)
        assertEquals(0L, result.profitLoss.netProfitPaise)
        assertEquals(3_000L, result.trialBalance.totalDebitPaise)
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
        assertEquals("1001", result.trialBalance.rows.single { it.ledgerId == "cash" }.ledgerCode)
        assertEquals("4001", result.trialBalance.rows.single { it.ledgerId == "sales" }.ledgerCode)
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

        assertEquals(2, result.dayBook.size)
        assertTrue(result.dayBook.all { it.voucherNumber == "JV-002" })
    }

    @Test
    fun dayBook_isSortedByOldestPostingDateFirstAndContainsOnlyPostedLines() {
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
            lines = listOf(
                line("l1", "e1", "cash", debit = 100L),
                line("l2", "e2", "cash", debit = 300L),
                line("l3", "e3", "cash", debit = 200L)
            )
        )

        assertEquals(
            listOf("JV-001", "JV-003", "JV-002"),
            result.dayBook.map { it.voucherNumber }
        )
    }

    @Test
    fun dayBook_calculatesLedgerSpecificOpeningAndRunningBalancesInStableOrder() {
        val entries = listOf(
            entry("opening", "v-opening", 10L),
            entry("e2", "v2", 100L),
            entry("e1", "v1", 100L)
        )
        val vouchers = listOf(
            voucher("v-opening", "OB-001", 10L, "Opening"),
            voucher("v1", "PV-001", 100L, "Debit movement"),
            voucher("v2", "RV-001", 100L, "Credit movement")
        )
        val lines = listOf(
            line("l-opening", "opening", "cash", debit = 1_000L, credit = 500L),
            line("l-e2", "e2", "cash", credit = 200L),
            line("l-e1", "e1", "cash", debit = 500L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash),
            vouchers = vouchers,
            entries = entries,
            lines = lines,
            fromDateInclusive = 100L,
            toDateInclusive = 100L
        )

        assertEquals(listOf("PV-001", "RV-001"), result.dayBook.map { it.voucherNumber })
        assertEquals(listOf(1_000L, 800L), result.dayBook.map { it.runningBalancePaise })
        assertEquals(listOf(500L, 500L), result.dayBook.map { it.openingBalancePaise })
        assertTrue("Every Day Book running balance must identify its ledger.", result.dayBook.all {
            it.particulars.contains("Cash")
        })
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
    fun historicalPostingToLedgerDeactivatedLater_remainsValidInFinancialReports() {
        val inactiveCash = cash.copy(isActive = false)
        val result = calculator.calculate(
            ledgers = listOf(inactiveCash, sales, capital),
            vouchers = listOf(voucher("v1", "JV-001", 100L, "Historical capital receipt")),
            entries = listOf(entry("e1", "v1", 100L)),
            lines = listOf(
                line("l1", "e1", "cash", debit = 25_000L),
                line("l2", "e1", "capital", credit = 25_000L)
            )
        )

        assertTrue(result.integrityIssues.none { it.code == "POSTED_TO_INACTIVE_LEDGER" })
        assertEquals(25_000L, result.ledgerRows.single { it.ledgerId == "cash" }.closingDebitPaise)
        assertTrue(result.trialBalance.isBalanced)
        assertTrue(result.balanceSheet.isBalanced)
    }

    @Test
    fun unknownAccountType_isSurfacedAsIntegrityIssue() {
        val unknown = LedgerEntity(
            ledgerId = "legacy-unknown",
            ledgerCode = "9999",
            ledgerName = "Legacy Unclassified Ledger",
            accountType = "MISC"
        )
        val result = calculator.calculate(
            ledgers = listOf(cash, unknown),
            vouchers = listOf(voucher("v1", "JV-001", 100L, "Legacy entry")),
            entries = listOf(entry("e1", "v1", 100L)),
            lines = listOf(
                line("l1", "e1", "cash", debit = 10000L),
                line("l2", "e1", "legacy-unknown", credit = 10000L)
            )
        )

        assertTrue(result.trialBalance.isBalanced)
        assertFalse(result.balanceSheet.isBalanced)
        assertTrue(result.integrityIssues.any { it.code == "UNKNOWN_ACCOUNT_TYPE" })
    }

    @Test
    fun orphanJournalLine_isSurfacedAsIntegrityIssue() {
        val result = calculator.calculate(
            ledgers = listOf(cash, sales),
            vouchers = listOf(voucher("v1", "JV-001", 100L, "Valid entry")),
            entries = listOf(entry("e1", "v1", 100L)),
            lines = listOf(
                line("l1", "e1", "cash", debit = 10000L),
                line("l2", "e1", "sales", credit = 10000L),
                line("orphan", "missing-entry", "cash", debit = 500L)
            )
        )

        assertTrue(result.integrityIssues.any { it.code == "ORPHAN_JOURNAL_LINE_ENTRY" })
    }

    @Test
    fun malformedJournalLine_isSurfacedAsIntegrityIssue() {
        val result = calculator.calculate(
            ledgers = listOf(cash, sales),
            vouchers = listOf(voucher("v1", "JV-001", 100L, "Malformed entry")),
            entries = listOf(entry("e1", "v1", 100L)),
            lines = listOf(
                line("l1", "e1", "cash", debit = 10000L, credit = 100L),
                line("l2", "e1", "sales", credit = 10000L)
            )
        )

        assertTrue(result.integrityIssues.any { it.code == "INVALID_JOURNAL_LINE" })
    }

    @Test
    fun balanceSheet_preservesAbnormalAssetAndLiabilityClassification() {
        val overdrawnBank = cash.copy(ledgerId = "overdrawn-bank", ledgerName = "Overdrawn Bank")
        val advanceLiability = LedgerEntity(
            ledgerId = "advance-liability",
            ledgerCode = "2099",
            ledgerName = "Advance Paid",
            accountType = "LIABILITY"
        )
        val entries = listOf(
            entry("capital-entry", "v1", 100L),
            entry("overdraft-entry", "v2", 200L),
            entry("advance-entry", "v3", 300L)
        )
        val lines = listOf(
            line("l1", "capital-entry", "cash", debit = 200000L),
            line("l2", "capital-entry", "capital", credit = 200000L),
            line("l3", "overdraft-entry", "expense", debit = 100000L),
            line("l4", "overdraft-entry", "overdrawn-bank", credit = 100000L),
            line("l5", "advance-entry", "advance-liability", debit = 30000L),
            line("l6", "advance-entry", "cash", credit = 30000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, overdrawnBank, advanceLiability, capital, expense),
            vouchers = emptyList(),
            entries = entries,
            lines = lines
        )

        // Cash (170,000) + overdrawn asset (-100,000) + debit-balance
        // liability advance (30,000) = 100,000 net assets.
        // The overdrawn bank remains a negative asset; it is not moved to liabilities.
        assertEquals(100000L, result.balanceSheet.totalAssetsPaise)
        assertEquals(0L, result.balanceSheet.totalLiabilitiesPaise)
        assertEquals(-100000L, result.balanceSheet.accumulatedProfitPaise)
        assertEquals(100000L, result.balanceSheet.totalLiabilitiesAndEquityPaise)
        assertTrue(result.balanceSheet.isBalanced)
    }

    @Test
    fun profitLoss_preservesSignedExpenseAndIncomeBalancesByLedgerClassification() {
        val entries = listOf(entry("expense-refund", "v1", 100L), entry("income-reversal", "v2", 200L))
        val lines = listOf(
            line("l1", "expense-refund", "expense", credit = 5000L),
            line("l2", "expense-refund", "cash", debit = 5000L),
            line("l3", "income-reversal", "sales", debit = 2000L),
            line("l4", "income-reversal", "cash", credit = 2000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, sales, expense),
            vouchers = emptyList(),
            entries = entries,
            lines = lines
        )

        assertEquals(-2000L, result.profitLoss.totalIncomePaise)
        assertEquals(-5000L, result.profitLoss.totalExpensePaise)
        assertEquals(3000L, result.profitLoss.netProfitPaise)
    }

    @Test
    fun dayBook_containsOneRowPerLedgerPostingWithoutRunningBalance() {
        val entries = listOf(entry("e1", "v1", 200L), entry("e2", "v2", 100L))
        val vouchers = listOf(
            voucher("v1", "JV-002", 200L, "Expense payment"),
            voucher("v2", "JV-001", 100L, "Opening cash")
        )
        val lines = listOf(
            line("l1", "e1", "expense", debit = 5000L),
            line("l2", "e1", "cash", credit = 5000L),
            line("l3", "e2", "cash", debit = 10000L),
            line("l4", "e2", "capital", credit = 10000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, expense, capital),
            vouchers = vouchers,
            entries = entries,
            lines = lines
        )

        assertEquals(4, result.dayBook.size)
        assertEquals(listOf("JV-001", "JV-001", "JV-002", "JV-002"), result.dayBook.map { it.voucherNumber })
        assertEquals("Cash", result.dayBook.first().ledgerName)
        assertEquals(10000L, result.dayBook.first().debitAmountPaise)
        assertEquals("Capital", result.dayBook[1].ledgerName)
        assertEquals("Capital • Cash", result.dayBook[1].particulars)
    }

    @Test
    fun reportIntegrity_flagsExpenseLedgerMisclassifiedUnderAssetParent() {
        val assetsGroup = LedgerEntity(
            ledgerId = "assets-group",
            ledgerCode = "1000",
            ledgerName = "ASSETS",
            accountType = "ASSET"
        )
        val expensesGroup = LedgerEntity(
            ledgerId = "expenses-group",
            ledgerCode = "5000",
            ledgerName = "EXPENSES",
            accountType = "EXPENSE"
        )
        val misclassifiedExpense = LedgerEntity(
            ledgerId = "misclassified-expense",
            ledgerCode = "5010",
            ledgerName = "Groceries",
            accountType = "ASSET",
            parentLedgerId = "expenses-group"
        )

        val result = calculator.calculate(
            ledgers = listOf(assetsGroup, expensesGroup, misclassifiedExpense),
            vouchers = emptyList(),
            entries = listOf(entry("e1", "v1", 100L)),
            lines = listOf(line("l1", "e1", "misclassified-expense", debit = 1000L))
        )

        assertTrue(result.integrityIssues.any { it.code == "ACCOUNT_TYPE_PARENT_MISMATCH" })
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
    fun balanceSheet_classifiesAssetsLiabilitiesAndEquityByAccountTypeNotName() {
        val bank = cash.copy(
            ledgerId = "bank",
            ledgerName = "HDFC Salary Account"
        )
        val homeLoan = LedgerEntity(
            ledgerId = "home-loan",
            ledgerCode = "2020",
            ledgerName = "My Home Loan",
            accountType = "LIABILITY"
        )
        val personalCapital = capital.copy(
            ledgerId = "personal-capital",
            ledgerName = "Personal Capital"
        )
        val entries = listOf(
            entry("opening", "v1", 100L),
            entry("loan", "v2", 200L)
        )
        val lines = listOf(
            line("l1", "opening", "bank", debit = 500000L),
            line("l2", "opening", "personal-capital", credit = 500000L),
            line("l3", "loan", "bank", debit = 200000L),
            line("l4", "loan", "home-loan", credit = 200000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(bank, homeLoan, personalCapital),
            vouchers = emptyList(),
            entries = entries,
            lines = lines
        )

        assertEquals(700000L, result.balanceSheet.totalAssetsPaise)
        assertEquals(200000L, result.balanceSheet.totalLiabilitiesPaise)
        assertEquals(500000L, result.balanceSheet.totalEquityPaise)
        assertEquals(700000L, result.balanceSheet.totalLiabilitiesAndEquityPaise)
        assertTrue(result.balanceSheet.isBalanced)
    }

    @Test
    fun periodProfitLoss_doesNotIncludeOpeningCapitalOrPriorPeriodIncome() {
        val entries = listOf(
            entry("opening", "v1", 10L),
            entry("prior-income", "v2", 20L),
            entry("current-income", "v3", 30L),
            entry("current-expense", "v4", 40L)
        )
        val lines = listOf(
            line("l1", "opening", "cash", debit = 100000L),
            line("l2", "opening", "capital", credit = 100000L),
            line("l3", "prior-income", "cash", debit = 20000L),
            line("l4", "prior-income", "sales", credit = 20000L),
            line("l5", "current-income", "cash", debit = 50000L),
            line("l6", "current-income", "sales", credit = 50000L),
            line("l7", "current-expense", "expense", debit = 15000L),
            line("l8", "current-expense", "cash", credit = 15000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, sales, expense, capital),
            vouchers = emptyList(),
            entries = entries,
            lines = lines,
            fromDateInclusive = 30L,
            toDateInclusive = 40L
        )

        assertEquals(50000L, result.profitLoss.totalIncomePaise)
        assertEquals(15000L, result.profitLoss.totalExpensePaise)
        assertEquals(35000L, result.profitLoss.netProfitPaise)
        // The Balance Sheet carries all earnings from inception through the closing date.
        assertEquals(55000L, result.balanceSheet.accumulatedProfitPaise)
        assertTrue(result.balanceSheet.isBalanced)
    }


    @Test
    fun openingBalance_isIncludedInClosingReportsAndLaterBankSpendReducesDebitBalance() {
        val pnb = LedgerEntity(
            ledgerId = "pnb",
            ledgerCode = "1021",
            ledgerName = "PNB Savings",
            accountType = "ASSET"
        )
        val openingDate = 1_795_996_800_000L // 30-Nov-2026 UTC boundary
        val spendDate = openingDate + 3L * 24L * 60L * 60L * 1000L
        val entries = listOf(
            entry("opening-entry", "opening-voucher", openingDate),
            entry("spend-entry", "spend-voucher", spendDate)
        )
        val vouchers = listOf(
            voucher("opening-voucher", "OB-001", openingDate, "Opening PNB balance").copy(voucherType = "OPENING_BALANCE"),
            voucher("spend-voucher", "PV-001", spendDate, "UPI spending").copy(voucherType = "PAYMENT")
        )
        val lines = listOf(
            line("opening-pnb", "opening-entry", "pnb", debit = 10_000L),
            line("opening-equity", "opening-entry", "capital", credit = 10_000L),
            line("spend-expense", "spend-entry", "expense", debit = 2_000L),
            line("spend-pnb", "spend-entry", "pnb", credit = 2_000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(pnb, capital, expense),
            vouchers = vouchers,
            entries = entries,
            lines = lines,
            toDateInclusive = spendDate
        )
        val pnbRow = result.ledgerRows.single { it.ledgerId == "pnb" }
        assertEquals(10_000L, pnbRow.totalDebitPaise)
        assertEquals(2_000L, pnbRow.totalCreditPaise)
        assertEquals(8_000L, pnbRow.totalDebitPaise - pnbRow.totalCreditPaise)
        assertTrue(result.trialBalance.isBalanced)
    }

    @Test
    fun reportIntegrity_detectsIndividuallyUnbalancedEntriesEvenWhenTotalsNetToZero() {
        val entries = listOf(
            entry("e1", "v1", 100L),
            entry("e2", "v2", 200L)
        )
        val vouchers = listOf(
            voucher("v1", "JV-001", 100L, "First unbalanced entry"),
            voucher("v2", "JV-002", 200L, "Second unbalanced entry")
        )
        val lines = listOf(
            line("l1", "e1", "cash", debit = 100L),
            line("l2", "e1", "sales", credit = 90L),
            line("l3", "e2", "cash", debit = 90L),
            line("l4", "e2", "sales", credit = 100L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, sales),
            vouchers = vouchers,
            entries = entries,
            lines = lines
        )

        // The aggregate Trial Balance balances, but each source entry is wrong.
        assertTrue(result.trialBalance.isBalanced)
        assertEquals(
            2,
            result.integrityIssues.count { it.code == "UNBALANCED_JOURNAL_ENTRY" }
        )
    }

    @Test
    fun reportIntegrity_detectsJournalEntriesWithoutLines() {
        val result = calculator.calculate(
            ledgers = listOf(cash, sales),
            vouchers = listOf(voucher("v1", "JV-001", 100L, "Empty entry")),
            entries = listOf(entry("e1", "v1", 100L)),
            lines = emptyList()
        )

        assertTrue(result.integrityIssues.any { it.code == "EMPTY_JOURNAL_ENTRY" })
    }
    @Test
    fun balanceSheet_explicitCreditNormalContraAssetReducesTotalAssets() {
        val accumulatedDepreciation = LedgerEntity(
            ledgerId = "accumulated-depreciation",
            ledgerCode = "1590",
            ledgerName = "Accumulated Depreciation",
            accountType = "ASSET",
            normalBalance = "CREDIT"
        )
        val entries = listOf(
            entry("asset-purchase", "v1", 100L),
            entry("depreciation", "v2", 200L)
        )
        val lines = listOf(
            line("asset-dr", "asset-purchase", "cash", debit = 10_000L),
            line("capital-cr", "asset-purchase", "capital", credit = 10_000L),
            line("depreciation-expense", "depreciation", "expense", debit = 2_000L),
            line("accumulated-depreciation-cr", "depreciation", "accumulated-depreciation", credit = 2_000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, capital, expense, accumulatedDepreciation),
            vouchers = emptyList(),
            entries = entries,
            lines = lines
        )

        assertEquals("CREDIT", result.ledgerRows.single { it.ledgerId == "accumulated-depreciation" }.normalBalance)
        assertEquals(8_000L, result.balanceSheet.totalAssetsPaise)
        assertEquals(8_000L, result.balanceSheet.totalLiabilitiesAndEquityPaise)
        assertTrue(result.balanceSheet.isBalanced)
    }

    @Test
    fun balanceSheet_creditBalanceInDebitNormalAssetRemainsNegativeWithinAssets() {
        val entries = listOf(entry("overdraft", "v1", 100L))
        val lines = listOf(
            line("bank-credit", "overdraft", "cash", credit = 4_000L),
            line("loan-debit", "overdraft", "capital", debit = 4_000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, capital),
            vouchers = emptyList(),
            entries = entries,
            lines = lines
        )

        assertEquals(-4_000L, result.balanceSheet.totalAssetsPaise)
        assertEquals(0L, result.balanceSheet.totalLiabilitiesPaise)
        assertEquals(-4_000L, result.balanceSheet.totalEquityPaise)
        assertTrue(result.balanceSheet.isBalanced)
    }

    @Test
    fun balanceSheet_keepsOverdrawnAssetAsNegativeAssetNotLiability() {
        val bank = LedgerEntity(
            ledgerId = "overdrawn-bank",
            ledgerCode = "1002",
            ledgerName = "Overdrawn Bank",
            accountType = "ASSET"
        )
        val entries = listOf(entry("overdraft", "v-overdraft", 100L))
        val vouchers = listOf(voucher("v-overdraft", "JV-OVERDRAFT", 100L, "Overdrawn bank balance"))
        val lines = listOf(
            line("overdraft-equity", "overdraft", "capital", debit = 15_000L),
            line("overdraft-bank", "overdraft", "overdrawn-bank", credit = 15_000L)
        )

        val result = calculator.calculate(
            ledgers = listOf(bank, capital),
            vouchers = vouchers,
            entries = entries,
            lines = lines
        )

        assertEquals(-15_000L, result.balanceSheet.totalAssetsPaise)
        assertEquals(0L, result.balanceSheet.totalLiabilitiesPaise)
        assertEquals(-15_000L, result.balanceSheet.totalEquityPaise)
        assertTrue(result.balanceSheet.isBalanced)
    }

}
