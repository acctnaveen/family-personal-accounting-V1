package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BankReconciliationCalculatorTest {

    private val calculator = BankReconciliationCalculator()

    private val bank = LedgerEntity(
        ledgerId = "bank",
        ledgerCode = "1001",
        ledgerName = "HDFC Bank",
        accountType = "ASSET"
    )

    private val capital = LedgerEntity(
        ledgerId = "capital",
        ledgerCode = "3001",
        ledgerName = "Owner Capital",
        accountType = "EQUITY"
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
        ledgerName = "Bank Charges",
        accountType = "EXPENSE"
    )

    @Test
    fun matchingStatementAndBookBalancesAreMatched() {

        val result = calculator.calculate(
            ledger = bank,
            vouchers = emptyList(),
            entries = listOf(entry("e1", "v1", 100L)),
            lines = listOf(
                line("l1", "e1", "bank", debit = 10000L),
                line("l2", "e1", "sales", credit = 10000L)
            ),
            statementDate = 200L,
            statementBalancePaise = 10000L
        )

        assertEquals(10000L, result.bookBalancePaise)
        assertEquals(10000L, result.statementBalancePaise)
        assertEquals(0L, result.differencePaise)
        assertEquals(
            BankReconciliationStatus.MATCHED,
            result.status
        )
        assertTrue(result.isMatched)
    }

    @Test
    fun higherStatementBalanceShowsPositiveDifference() {

        val result = calculator.calculate(
            ledger = bank,
            vouchers = emptyList(),
            entries = listOf(entry("e1", "v1", 100L)),
            lines = listOf(
                line("l1", "e1", "bank", debit = 8000L),
                line("l2", "e1", "sales", credit = 8000L)
            ),
            statementDate = 200L,
            statementBalancePaise = 10000L
        )

        assertEquals(8000L, result.bookBalancePaise)
        assertEquals(10000L, result.statementBalancePaise)
        assertEquals(2000L, result.differencePaise)
        assertEquals(
            BankReconciliationStatus.DIFFERENCE,
            result.status
        )
        assertFalse(result.isMatched)
    }

    @Test
    fun lowerStatementBalanceShowsNegativeDifference() {

        val result = calculator.calculate(
            ledger = bank,
            vouchers = emptyList(),
            entries = listOf(entry("e1", "v1", 100L)),
            lines = listOf(
                line("l1", "e1", "bank", debit = 10000L),
                line("l2", "e1", "sales", credit = 10000L)
            ),
            statementDate = 200L,
            statementBalancePaise = 7500L
        )

        assertEquals(10000L, result.bookBalancePaise)
        assertEquals(-2500L, result.differencePaise)
        assertEquals(
            BankReconciliationStatus.DIFFERENCE,
            result.status
        )
    }

    @Test
    fun openingBalanceVoucherIsIncludedSeparately() {

        val vouchers = listOf(
            voucher(
                id = "v-opening",
                type = "OPENING_BALANCE"
            )
        )

        val result = calculator.calculate(
            ledger = bank,
            vouchers = vouchers,
            entries = listOf(
                entry("e-opening", "v-opening", 100L).copy(sourceType = "OPENING_BALANCE"),
                entry("e-sale", "v-sale", 150L)
            ),
            lines = listOf(
                line(
                    "l1",
                    "e-opening",
                    "bank",
                    debit = 50000L
                ),
                line(
                    "l2",
                    "e-opening",
                    "capital",
                    credit = 50000L
                ),
                line(
                    "l3",
                    "e-sale",
                    "bank",
                    debit = 10000L
                ),
                line(
                    "l4",
                    "e-sale",
                    "sales",
                    credit = 10000L
                )
            ),
            statementDate = 200L,
            statementBalancePaise = 60000L
        )

        assertEquals(50000L, result.openingBalancePaise)
        assertEquals(10000L, result.transactionMovementPaise)
        assertEquals(60000L, result.bookBalancePaise)
        assertEquals(1, result.openingVoucherCount)
        assertEquals(1, result.transactionCount)
        assertTrue(result.isMatched)
    }

    @Test
    fun openingBalanceDatedAfterStatementDateIsExcluded() {
        val result = calculator.calculate(
            ledger = bank,
            vouchers = listOf(voucher("v-opening", "OPENING_BALANCE")),
            entries = listOf(
                entry("e-opening", "v-opening", 300L).copy(sourceType = "OPENING_BALANCE"),
                entry("e-before", "v-before", 100L)
            ),
            lines = listOf(
                line("l1", "e-opening", "bank", debit = 50000L),
                line("l2", "e-opening", "capital", credit = 50000L),
                line("l3", "e-before", "bank", debit = 7000L),
                line("l4", "e-before", "sales", credit = 7000L)
            ),
            statementDate = 200L,
            statementBalancePaise = 7000L
        )

        assertEquals(0L, result.openingBalancePaise)
        assertEquals(7000L, result.transactionMovementPaise)
        assertEquals(7000L, result.bookBalancePaise)
        assertEquals(0, result.openingVoucherCount)
        assertEquals(1, result.transactionCount)
        assertTrue(result.isMatched)
    }

    @Test
    fun openingBalanceCorrectionReconcilesToCorrectedAmountWithoutRewritingHistory() {
        val vouchers = listOf(
            voucher("v-opening-original", "OPENING_BALANCE"),
            voucher("v-opening-reversal", "REVERSAL"),
            voucher("v-opening-replacement", "OPENING_BALANCE")
        )
        val entries = listOf(
            entry("e-opening-original", "v-opening-original", 100L).copy(sourceType = "OPENING_BALANCE"),
            entry("e-opening-reversal", "v-opening-reversal", 300L),
            entry("e-opening-replacement", "v-opening-replacement", 300L).copy(sourceType = "OPENING_BALANCE")
        )
        val lines = listOf(
            line("l1", "e-opening-original", "bank", debit = 10_000L),
            line("l2", "e-opening-original", "capital", credit = 10_000L),
            line("l3", "e-opening-reversal", "bank", credit = 10_000L),
            line("l4", "e-opening-reversal", "capital", debit = 10_000L),
            line("l5", "e-opening-replacement", "bank", debit = 15_000L),
            line("l6", "e-opening-replacement", "capital", credit = 15_000L)
        )

        val beforeCorrection = calculator.calculate(
            ledger = bank,
            vouchers = vouchers,
            entries = entries,
            lines = lines,
            statementDate = 200L,
            statementBalancePaise = 10_000L
        )
        assertEquals(10_000L, beforeCorrection.bookBalancePaise)
        assertTrue(beforeCorrection.isMatched)

        val afterCorrection = calculator.calculate(
            ledger = bank,
            vouchers = vouchers,
            entries = entries,
            lines = lines,
            statementDate = 400L,
            statementBalancePaise = 15_000L
        )
        assertEquals(25_000L, afterCorrection.openingBalancePaise)
        assertEquals(-10_000L, afterCorrection.transactionMovementPaise)
        assertEquals(15_000L, afterCorrection.bookBalancePaise)
        assertTrue(afterCorrection.isMatched)
    }

    @Test
    fun persistedOrdinaryVoucherSourceOverridesOpeningBalanceLikeLabel() {
        val result = calculator.calculate(
            ledger = bank,
            vouchers = listOf(voucher("v-normal", "OPENING_BALANCE")),
            entries = listOf(entry("e-normal", "v-normal", 100L).copy(sourceType = "VOUCHER")),
            lines = listOf(
                line("l-bank", "e-normal", "bank", debit = 2_000L),
                line("l-income", "e-normal", "sales", credit = 2_000L)
            ),
            statementDate = 200L,
            statementBalancePaise = 2_000L
        )

        assertEquals(0L, result.openingBalancePaise)
        assertEquals(2_000L, result.transactionMovementPaise)
        assertEquals(1, result.transactionCount)
        assertTrue(result.isMatched)
    }

    @Test
    fun transactionsAfterStatementDateAreExcluded() {

        val result = calculator.calculate(
            ledger = bank,
            vouchers = emptyList(),
            entries = listOf(
                entry("e-before", "v-before", 100L),
                entry("e-after", "v-after", 300L)
            ),
            lines = listOf(
                line("l1", "e-before", "bank", debit = 5000L),
                line("l2", "e-before", "sales", credit = 5000L),

                line("l3", "e-after", "bank", debit = 9000L),
                line("l4", "e-after", "sales", credit = 9000L)
            ),
            statementDate = 200L,
            statementBalancePaise = 5000L
        )

        assertEquals(5000L, result.bookBalancePaise)
        assertEquals(1, result.transactionCount)
        assertTrue(result.isMatched)
    }

    @Test
    fun negativeStatementBalanceSupportsBankOverdraftReconciliation() {
        val result = calculator.calculate(
            ledger = bank,
            vouchers = emptyList(),
            entries = listOf(entry("e1", "v1", 100L)),
            lines = listOf(
                line("l1", "e1", "bank", credit = 25_000L),
                line("l2", "e1", "capital", debit = 25_000L)
            ),
            statementDate = 200L,
            statementBalancePaise = -25_000L
        )

        assertEquals(-25_000L, result.bookBalancePaise)
        assertEquals(-25_000L, result.statementBalancePaise)
        assertEquals(0L, result.differencePaise)
        assertTrue(result.isMatched)
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonAssetLedgerIsRejected() {

        calculator.calculate(
            ledger = expense,
            vouchers = emptyList(),
            entries = emptyList(),
            lines = emptyList(),
            statementDate = 200L,
            statementBalancePaise = 1000L
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun unbalancedJournalEntryIsRejected() {

        calculator.calculate(
            ledger = bank,
            vouchers = emptyList(),
            entries = listOf(entry("e1", "v1", 100L)),
            lines = listOf(
                line("l1", "e1", "bank", debit = 10000L),
                line("l2", "e1", "sales", credit = 9000L)
            ),
            statementDate = 200L,
            statementBalancePaise = 10000L
        )
    }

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
        type: String
    ) = VoucherEntity(
        voucherId = id,
        voucherNumber = id,
        voucherType = type,
        voucherDate = 100L,
        narration = "Test voucher"
    )
}
