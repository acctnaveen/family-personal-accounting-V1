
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
        accountType = "ASSET"
    )

    private val bank = LedgerEntity(
        ledgerId = "bank",
        ledgerCode = "1002",
        ledgerName = "HDFC Bank",
        accountType = "ASSET"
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
        accountType = "EQUITY"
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
        assertTrue(result.isReconciled)
    }

    @Test
    fun genericAssetIsLeftUnclassifiedUnlessUserProvidesActivityOverride() {
        val fixedDeposit = LedgerEntity(
            ledgerId = "fd",
            ledgerCode = "1200",
            ledgerName = "Fixed Deposit",
            accountType = "ASSET"
        )
        val fdEntry = entry("fd-investment", 100L)
        val lines = listOf(
            line("fd-debit", fdEntry.entryId, "fd", debit = 10000L),
            line("fd-bank", fdEntry.entryId, "cash", credit = 10000L)
        )

        val conservative = calculator.calculate(
            ledgers = listOf(cash, fixedDeposit),
            entries = listOf(fdEntry),
            lines = lines,
            fromDateInclusive = 100L,
            toDateInclusive = 200L
        )
        val explicitlyClassified = calculator.calculate(
            ledgers = listOf(cash, fixedDeposit),
            entries = listOf(fdEntry),
            lines = lines,
            fromDateInclusive = 100L,
            toDateInclusive = 200L,
            cashFlowClassifications = mapOf("fd" to CashFlowCategory.INVESTING)
        )

        assertEquals(10000L, conservative.unclassified.totalOutflowPaise)
        assertEquals(10000L, explicitlyClassified.investing.totalOutflowPaise)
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
}
