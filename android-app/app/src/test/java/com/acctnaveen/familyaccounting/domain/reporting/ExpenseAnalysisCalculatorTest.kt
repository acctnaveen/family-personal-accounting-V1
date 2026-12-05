package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseAnalysisCalculatorTest {

    private val ledgers = listOf(
        LedgerEntity("groceries", "5001", "Groceries", "EXPENSE"),
        LedgerEntity("bank", "1001", "HDFC Bank", "ASSET"),
        LedgerEntity("merchant", "2001", "Local Store", "LIABILITY"),
        LedgerEntity("loan", "2002", "Personal Loan", "LIABILITY"),
        LedgerEntity("card", "CC01", "HDFC Credit Card", "LIABILITY")
    )

    private fun voucher(id: String, type: String, narration: String) =
        VoucherEntity(
            voucherId = id,
            voucherNumber = "$type-$id",
            voucherType = type,
            voucherDate = 100L,
            narration = narration
        )

    private fun entry(id: String, voucherId: String, reversalOf: String? = null) =
        JournalEntryEntity(
            entryId = id,
            voucherId = voucherId,
            postingDate = 100L,
            reversalOfVoucherId = reversalOf
        )

    private fun line(
        id: String,
        voucherId: String,
        ledgerId: String,
        accountType: String,
        debit: Long = 0L,
        credit: Long = 0L,
        date: Long = 100L,
        voucherType: String = "PAYMENT",
        narration: String = "Test narration"
    ) = PostedGlLine(
        lineId = id,
        entryId = "entry-$id",
        ledgerId = ledgerId,
        debitAmountPaise = debit,
        creditAmountPaise = credit,
        postingDate = date,
        postingSequence = id.hashCode().toLong(),
        voucherId = voucherId,
        financialYearId = "FY-2026",
        voucherNumber = "$voucherType-$voucherId",
        voucherType = voucherType,
        voucherNarration = narration,
        ledgerName = ledgers.firstOrNull { it.ledgerId == ledgerId }?.ledgerName ?: ledgerId,
        accountType = accountType,
        ledgerIsActive = true
    )

    @Test
    fun includesRefundAsNegativeExpenseAndUsesValidatedPartyDetails() {
        val vouchers = listOf(
            voucher("v1", "PAYMENT", "Grocery purchase"),
            voucher("v2", "RECEIPT", "Grocery refund")
        )
        val result = ExpenseAnalysisCalculator().calculate(
            ledgers = ledgers,
            vouchers = vouchers,
            entries = listOf(entry("e1", "v1"), entry("e2", "v2")),
            validatedLines = listOf(
                line("l1", "v1", "groceries", "EXPENSE", debit = 10_000L, narration = "Grocery purchase"),
                line("l2", "v1", "merchant", "LIABILITY", credit = 10_000L, narration = "Grocery purchase"),
                line("l3", "v2", "groceries", "EXPENSE", credit = 2_000L, voucherType = "RECEIPT", narration = "Grocery refund"),
                line("l4", "v2", "bank", "ASSET", debit = 2_000L, voucherType = "RECEIPT", narration = "Grocery refund")
            )
        )

        assertEquals(listOf(10_000L, -2_000L), result.expenseRows.sortedByDescending { it.amountPaise }.map { it.amountPaise })
        assertEquals("Local Store", result.expenseRows.first { it.amountPaise > 0L }.merchant)
        assertEquals("Groceries", result.expenseRows.first().category)
    }

    @Test
    fun excludesPermanentlyReversedAndReversalVouchersAndCreditCardPartyLines() {
        val vouchers = listOf(
            voucher("original", "PAYMENT", "Original expense"),
            voucher("reversal", "REVERSAL", "Reversal of PAYMENT-original | correction"),
            voucher("card", "PAYMENT", "Card purchase"),
            voucher("loan", "PAYMENT", "Loan repayment")
        )
        val entries = listOf(
            entry("e-original", "original", reversalOf = "original"),
            entry("e-reversal", "reversal"),
            entry("e-card", "card"),
            entry("e-loan", "loan")
        )
        val lines = listOf(
            line("original-expense", "original", "groceries", "EXPENSE", debit = 5_000L),
            line("reversal-expense", "reversal", "groceries", "EXPENSE", credit = 5_000L, voucherType = "REVERSAL"),
            line("card-expense", "card", "groceries", "EXPENSE", debit = 3_000L, narration = "Card purchase"),
            line("card-liability", "card", "card", "LIABILITY", credit = 3_000L, narration = "Card purchase"),
            line("loan-liability", "loan", "loan", "LIABILITY", debit = 1_000L, narration = "Loan repayment"),
            line("loan-bank", "loan", "bank", "ASSET", credit = 1_000L, narration = "Loan repayment")
        )

        val result = ExpenseAnalysisCalculator().calculate(ledgers, vouchers, entries, lines)

        assertEquals(1, result.expenseRows.size)
        assertEquals("card", result.expenseRows.single().voucherId)
        assertEquals("Card purchase", result.expenseRows.single().merchant)
        assertEquals(1, result.paymentRows.size)
        assertEquals("Personal Loan", result.paymentRows.single().merchant)
        assertTrue(result.paymentRows.none { it.merchant.contains("Credit Card", true) })
    }

    @Test
    fun supportsLegacyNarrationBasedReversalLinks() {
        val original = voucher("old", "PAYMENT", "Old expense")
        val reversal = voucher("rev-old", "REVERSAL", "Reversal of PAYMENT-old | old-format marker")
        val result = ExpenseAnalysisCalculator().calculate(
            ledgers,
            listOf(original, reversal),
            emptyList(),
            listOf(line("old-expense", "old", "groceries", "EXPENSE", debit = 5_000L))
        )

        assertTrue(result.expenseRows.isEmpty())
    }
}
