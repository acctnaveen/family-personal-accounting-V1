package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyInflowCalculatorTest {
    private val calculator = MoneyInflowCalculator()
    private val bank = ledger("bank", "ASSET", "BANK", "HDFC Bank")
    private val income = ledger("income", "INCOME", "INCOME", "Salary")
    private val loan = ledger("loan", "LIABILITY", "LOAN", "Personal Loan")
    private val receivable = ledger("receivable", "ASSET", "RECEIVABLE", "Loan Given")

    @Test
    fun classifiesIncomeLoanReceivedAndLoanRecoverySeparately() {
        val result = calculator.calculate(
            listOf(
                line("salary", "bank", debit = 10_000, date = 100),
                line("salary", "income", credit = 10_000, date = 100),
                line("borrowed", "bank", debit = 20_000, date = 101),
                line("borrowed", "loan", credit = 20_000, date = 101),
                line("recovery", "bank", debit = 5_000, date = 102),
                line("recovery", "receivable", credit = 5_000, date = 102)
            ),
            listOf(bank, income, loan, receivable), 100, 102
        )
        assertEquals(35_000L, result.totalInflowPaise)
        assertEquals(10_000L, result.transactions.filter { it.category == MoneyInflowCategory.INCOME }.sumOf { it.amountPaise })
        assertEquals(20_000L, result.transactions.filter { it.category == MoneyInflowCategory.LOAN_RECEIVED }.sumOf { it.amountPaise })
        assertEquals(5_000L, result.transactions.filter { it.category == MoneyInflowCategory.LOAN_RECOVERY }.sumOf { it.amountPaise })
        assertTrue(result.isReconciled)
    }

    @Test
    fun excludesOpeningBalancesAndInternalBankTransfers() {
        val equity = ledger("equity", "EQUITY", "CAPITAL", "Opening Balance Equity")
        val result = calculator.calculate(
            listOf(
                line("opening", "bank", debit = 50_000, date = 100, voucherType = "OPENING_BALANCE"),
                line("opening", "equity", credit = 50_000, date = 100, voucherType = "OPENING_BALANCE"),
                line("transfer", "bank", debit = 7_000, date = 101),
                line("transfer", "cash", credit = 7_000, date = 101)
            ),
            listOf(bank, equity, ledger("cash", "ASSET", "CASH", "Cash")), 100, 101
        )
        assertEquals(0L, result.totalInflowPaise)
        assertTrue(result.transactions.isEmpty())
        assertTrue(result.isReconciled)
    }

    @Test
    fun unknownCounterpartRemainsVisibleAsUnclassified() {
        val unknown = ledger("other", "ASSET", "GENERAL", "Other Asset")
        val result = calculator.calculate(
            listOf(
                line("unknown", "bank", debit = 800, date = 100),
                line("unknown", "other", credit = 800, date = 100)
            ),
            listOf(bank, unknown), 100, 100
        )
        assertEquals(800L, result.totalInflowPaise)
        assertEquals(800L, result.unclassifiedInflowPaise)
        assertTrue(result.isReconciled)
    }

    private fun ledger(id: String, type: String, subtype: String, name: String) =
        LedgerEntity(ledgerId = id, ledgerCode = id, ledgerName = name, accountType = type, accountSubType = subtype)

    private fun line(
        entry: String,
        ledgerId: String,
        debit: Long = 0,
        credit: Long = 0,
        date: Long,
        voucherType: String = "RECEIPT"
    ) = PostedGlLine(
        lineId = "$entry-$ledgerId",
        entryId = entry,
        ledgerId = ledgerId,
        debitAmountPaise = debit,
        creditAmountPaise = credit,
        postingDate = date,
        postingSequence = date,
        voucherId = "voucher-$entry",
        financialYearId = "FY",
        voucherNumber = "V-$entry",
        voucherType = voucherType,
        voucherNarration = entry,
        ledgerName = ledgerId,
        accountType = null,
        ledgerIsActive = true,
        sourceType = if (voucherType == "OPENING_BALANCE") "OPENING_BALANCE" else "VOUCHER"
    )
}
