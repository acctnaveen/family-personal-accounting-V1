
package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CashFlowCalculatorTest {

    private val calculator = CashFlowCalculator()

    private val cash = LedgerEntity(
        ledgerId = "cash",
        ledgerCode = "1001",
        ledgerName = "Cash in Hand",
        accountType = "ASSET",
        accountSubType = AccountSubType.CASH
    )

    private val bank = LedgerEntity(
        ledgerId = "bank",
        ledgerCode = "1002",
        ledgerName = "HDFC Bank",
        accountType = "ASSET",
        accountSubType = AccountSubType.BANK
    )

    private val sales = LedgerEntity(
        ledgerId = "sales",
        ledgerCode = "4001",
        ledgerName = "Sales Income",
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
        ledgerName = "Owner Capital",
        accountType = "EQUITY",
        accountSubType = AccountSubType.CAPITAL
    )

    @Test
    fun cashReceiptIsReportedAsOperatingInflow() {

        val result = calculator.calculate(
            ledgers = listOf(cash, sales),
            entries = listOf(entry("e1", 100L)),
            lines = listOf(
                line("l1", "e1", "cash", debit = 1000L),
                line("l2", "e1", "sales", credit = 1000L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )

        assertEquals(1000L, result.totalInflowPaise)
        assertEquals(0L, result.totalOutflowPaise)
        assertEquals(1000L, result.operating.totalInflowPaise)
        assertEquals(1000L, result.netCashMovementPaise)
        assertEquals(setOf("e1"), result.inflowEntryIds)
        assertEquals(setOf("e1"), result.entryIdsByCategory[CashFlowCategory.OPERATING])
        assertTrue(result.isReconciled)
    }

    @Test
    fun cashPaymentIsReportedAsOperatingOutflow() {

        val result = calculator.calculate(
            ledgers = listOf(cash, expense),
            entries = listOf(entry("e1", 100L)),
            lines = listOf(
                line("l1", "e1", "expense", debit = 300L),
                line("l2", "e1", "cash", credit = 300L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )

        assertEquals(0L, result.totalInflowPaise)
        assertEquals(300L, result.totalOutflowPaise)
        assertEquals(300L, result.operating.totalOutflowPaise)
        assertEquals(-300L, result.netCashMovementPaise)
        assertEquals(setOf("e1"), result.outflowEntryIds)
        assertEquals(setOf("e1"), result.entryIdsByCategory[CashFlowCategory.OPERATING])
        assertTrue(result.isReconciled)
    }

    @Test
    fun transferBetweenCashAndBankIsExcludedFromCashFlow() {

        val result = calculator.calculate(
            ledgers = listOf(cash, bank),
            entries = listOf(entry("e1", 100L)),
            lines = listOf(
                line("l1", "e1", "cash", debit = 1000L),
                line("l2", "e1", "bank", credit = 1000L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )

        assertEquals(0L, result.totalInflowPaise)
        assertEquals(0L, result.totalOutflowPaise)
        assertEquals(0L, result.netCashMovementPaise)
        assertEquals(2, result.cashLedgerCount)
        assertTrue(result.isReconciled)
    }

    @Test
    fun openingAndClosingCashBalancesAreCalculatedCorrectly() {

        val result = calculator.calculate(
            ledgers = listOf(cash, capital, sales),
            entries = listOf(
                entry("opening", 50L),
                entry("receipt", 150L)
            ),
            lines = listOf(
                line("l1", "opening", "cash", debit = 5000L),
                line("l2", "opening", "capital", credit = 5000L),

                line("l3", "receipt", "cash", debit = 2000L),
                line("l4", "receipt", "sales", credit = 2000L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )

        assertEquals(5000L, result.openingCashBalancePaise)
        assertEquals(2000L, result.totalInflowPaise)
        assertEquals(0L, result.totalOutflowPaise)
        assertEquals(2000L, result.netCashMovementPaise)
        assertEquals(7000L, result.closingCashBalancePaise)
        assertEquals(setOf("opening"), result.openingBalanceEntryIds)
        assertEquals(setOf("opening", "receipt"), result.closingBalanceEntryIds)
        assertTrue(result.isReconciled)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unbalancedJournalEntryIsRejected() {

        calculator.calculate(
            ledgers = listOf(cash, sales),
            entries = listOf(entry("e1", 100L)),
            lines = listOf(
                line("l1", "e1", "cash", debit = 1000L),
                line("l2", "e1", "sales", credit = 900L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )
    }

    @Test
    fun invalidDateRangeIsRejected() {

        try {
            calculator.calculate(
                ledgers = listOf(cash, sales),
                entries = emptyList(),
                lines = emptyList(),
                fromDateInclusive = 200L,
                toDateInclusive = 100L
            )
        } catch (exception: IllegalArgumentException) {
            assertFalse(exception.message.isNullOrBlank())
            return
        }

        throw AssertionError("Invalid date range was not rejected.")
    }

    @Test
    fun investmentAndLoanReceivableMovementsUseChartHierarchy() {
        val investments = LedgerEntity(
            ledgerId = "investments",
            ledgerCode = "1002",
            ledgerName = "Investments and Deposits",
            accountType = "ASSET",
            accountSubType = AccountSubType.INVESTMENT
        )
        val mutualFunds = LedgerEntity(
            ledgerId = "mutual-funds",
            ledgerCode = "1060",
            ledgerName = "ABC Fund",
            accountType = "ASSET",
            parentLedgerId = "investments"
        )
        val moneyReceivable = LedgerEntity(
            ledgerId = "receivable-group",
            ledgerCode = "1120",
            ledgerName = "Money Receivable",
            accountType = "ASSET",
            accountSubType = AccountSubType.FINANCING_RECEIVABLE
        )
        val personalLoan = LedgerEntity(
            ledgerId = "loan-given",
            ledgerCode = "1121",
            ledgerName = "Personal loan to friend",
            accountType = "ASSET",
            parentLedgerId = "receivable-group"
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, investments, mutualFunds, moneyReceivable, personalLoan),
            entries = listOf(entry("fund-purchase", 100L), entry("loan-given", 101L)),
            lines = listOf(
                line("fund-cash", "fund-purchase", "cash", credit = 1_000L),
                line("fund-asset", "fund-purchase", "mutual-funds", debit = 1_000L),
                line("loan-cash", "loan-given", "cash", credit = 2_000L),
                line("loan-asset", "loan-given", "loan-given", debit = 2_000L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 101L
        )

        assertEquals(3_000L, result.investing.totalOutflowPaise)
        assertEquals(0L, result.unclassified.netFlowPaise)
        assertTrue(result.isReconciled)
    }

    @Test
    fun borrowedMoneyIsFinancingAndClassificationIgnoresLedgerName() {
        val borrowing = LedgerEntity(
            ledgerId = "borrowed",
            ledgerCode = "2060",
            ledgerName = "Money Borrowed",
            accountType = "LIABILITY",
            accountSubType = AccountSubType.BORROWING
        )
        val island = LedgerEntity(
            ledgerId = "island",
            ledgerCode = "2099",
            ledgerName = "Island Property Reserve",
            accountType = "ASSET",
            accountSubType = AccountSubType.UNCLASSIFIED
        )
        val result = calculator.calculate(
            ledgers = listOf(cash, borrowing, island),
            entries = listOf(entry("loan", 100L), entry("island", 101L)),
            lines = listOf(
                line("loan-cash", "loan", "cash", debit = 2_000L),
                line("loan-liability", "loan", "borrowed", credit = 2_000L),
                line("island-cash", "island", "cash", credit = 500L),
                line("island-asset", "island", "island", debit = 500L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 101L
        )
        assertEquals(2_000L, result.financing.totalInflowPaise)
        assertEquals(500L, result.unclassified.totalOutflowPaise)
        assertTrue(result.isReconciled)
    }

    @Test
    fun explicitlyTypedInvestmentCategoriesAreInvestingEvenWithRenamedLedgers() {
        val fixedDeposit = LedgerEntity(
            ledgerId = "fd",
            ledgerCode = "1050",
            ledgerName = "My renamed savings product",
            accountType = "ASSET",
            accountSubType = AccountSubType.INVESTMENT
        )
        val result = calculator.calculate(
            ledgers = listOf(cash, fixedDeposit),
            entries = listOf(entry("fd-purchase", 100L)),
            lines = listOf(
                line("fd-cash", "fd-purchase", "cash", credit = 750L),
                line("fd-asset", "fd-purchase", "fd", debit = 750L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 100L
        )
        assertEquals(750L, result.investing.totalOutflowPaise)
        assertTrue(result.isReconciled)
    }

    @Test
    fun unknownBalanceSheetCounterpartRemainsUnclassified() {
        val otherAsset = LedgerEntity(
            ledgerId = "other-asset",
            ledgerCode = "1199",
            ledgerName = "Unmapped Personal Asset",
            accountType = "ASSET"
        )

        val result = calculator.calculate(
            ledgers = listOf(cash, otherAsset),
            entries = listOf(entry("asset", 100L)),
            lines = listOf(
                line("cash", "asset", "cash", credit = 500L),
                line("asset", "asset", "other-asset", debit = 500L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 100L
        )

        assertEquals(500L, result.unclassified.totalOutflowPaise)
        assertTrue(result.isReconciled)
    }

    private fun entry(
        id: String,
        date: Long
    ) = JournalEntryEntity(
        entryId = id,
        voucherId = "voucher_$id",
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

    @Test
    fun dateWindowIncludesBothBoundariesAndExcludesOutsideTransactions() {
        val result = calculator.calculate(
            ledgers = listOf(cash, capital, sales, expense),
            entries = listOf(
                entry("before", 99L),
                entry("at-start", 100L),
                entry("at-end", 200L),
                entry("after", 201L)
            ),
            lines = listOf(
                line("l1", "before", "cash", debit = 5_000L),
                line("l2", "before", "capital", credit = 5_000L),
                line("l3", "at-start", "cash", debit = 1_000L),
                line("l4", "at-start", "sales", credit = 1_000L),
                line("l5", "at-end", "expense", debit = 200L),
                line("l6", "at-end", "cash", credit = 200L),
                line("l7", "after", "cash", debit = 3_000L),
                line("l8", "after", "sales", credit = 3_000L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )

        assertEquals(5_000L, result.openingCashBalancePaise)
        assertEquals(1_000L, result.totalInflowPaise)
        assertEquals(200L, result.totalOutflowPaise)
        assertEquals(5_800L, result.closingCashBalancePaise)
        assertEquals(setOf("at-start"), result.inflowEntryIds)
        assertEquals(setOf("at-end"), result.outflowEntryIds)
        assertEquals(setOf("before", "at-start", "at-end"), result.closingBalanceEntryIds)
        assertTrue(result.isReconciled)
    }

    @Test
    fun compoundVoucher_preservesGrossCashInflowsAndOutflows() {
        val result = calculator.calculate(
            ledgers = listOf(cash, sales, expense),
            entries = listOf(entry("compound", 100L)),
            lines = listOf(
                line("cash-in", "compound", "cash", debit = 10_000L),
                line("cash-out", "compound", "cash", credit = 4_000L),
                line("income", "compound", "sales", credit = 10_000L),
                line("expense", "compound", "expense", debit = 4_000L)
            ),
            fromDateInclusive = 100L,
            toDateInclusive = 100L
        )

        assertEquals(10_000L, result.totalInflowPaise)
        assertEquals(4_000L, result.totalOutflowPaise)
        assertEquals(6_000L, result.netCashMovementPaise)
        assertEquals(10_000L, result.operating.totalInflowPaise)
        assertEquals(4_000L, result.operating.totalOutflowPaise)
        assertEquals(6_000L, result.closingCashBalancePaise)
        assertEquals(setOf("compound"), result.inflowEntryIds)
        assertEquals(setOf("compound"), result.outflowEntryIds)
        assertTrue(result.isReconciled)
    }
}
