package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseAnalysisCalculatorTest {
    private val calculator = ExpenseAnalysisCalculator()

    @Test
    fun reportsExpenseFromValidatedPostedLines() {
        val result = calculator.calculate(listOf(
            line("1", "E1", "V1", "PAYMENT", "Food", "EXPENSE", debit = 12_500L, credit = 0L),
            line("2", "E1", "V1", "PAYMENT", "HDFC Bank", "ASSET", debit = 0L, credit = 12_500L)
        ))
        assertEquals(1, result.expenseRows.size)
        assertEquals(12_500L, result.expenseRows.single().amountPaise)
        assertEquals("Food", result.expenseRows.single().category)
    }

    @Test
    fun reversalCreditReducesExpenseWithoutHidingOriginalVoucher() {
        val result = calculator.calculate(listOf(
            line("1", "E1", "V1", "PAYMENT", "Food", "EXPENSE", debit = 10_000L, credit = 0L),
            line("2", "E1", "V1", "PAYMENT", "HDFC Bank", "ASSET", debit = 0L, credit = 10_000L),
            line("3", "E2", "V2", "REVERSAL", "Food", "EXPENSE", debit = 0L, credit = 4_000L),
            line("4", "E2", "V2", "REVERSAL", "HDFC Bank", "ASSET", debit = 4_000L, credit = 0L)
        ))
        assertEquals(2, result.expenseRows.size)
        assertEquals(10_000L, result.expenseRows.first { it.voucherId == "V1" }.amountPaise)
        assertEquals(-4_000L, result.expenseRows.first { it.voucherId == "V2" }.amountPaise)
    }

    @Test
    fun vendorPaymentIsShownButLoanAndCardLiabilitiesAreExcluded() {
        val result = calculator.calculate(listOf(
            line("1", "E1", "V1", "PAYMENT", "Local Vendor", "LIABILITY", debit = 5_000L, credit = 0L),
            line("2", "E1", "V1", "PAYMENT", "HDFC Bank", "ASSET", debit = 0L, credit = 5_000L),
            line("3", "E2", "V2", "PAYMENT", "Home Loan", "LIABILITY", debit = 8_000L, credit = 0L),
            line("4", "E2", "V2", "PAYMENT", "HDFC Bank", "ASSET", debit = 0L, credit = 8_000L),
            line("5", "E3", "V3", "PAYMENT", "Credit Card", "LIABILITY", debit = 3_000L, credit = 0L),
            line("6", "E3", "V3", "PAYMENT", "HDFC Bank", "ASSET", debit = 0L, credit = 3_000L)
        ))
        assertEquals(1, result.paymentRows.size)
        assertEquals("Local Vendor", result.paymentRows.single().merchant)
    }

    @Test
    fun explicitLiabilitySubtypesClassifyCustomNamedPayableLoanAndCardCorrectly() {
        val result = calculator.calculate(
            listOf(
                line("1", "E1", "V1", "PAYMENT", "Asha", "LIABILITY", debit = 5_000L, credit = 0L),
                line("2", "E1", "V1", "PAYMENT", "Salary A/c", "ASSET", debit = 0L, credit = 5_000L),
                line("3", "E2", "V2", "PAYMENT", "Personal Finance", "LIABILITY", debit = 8_000L, credit = 0L),
                line("4", "E2", "V2", "PAYMENT", "Salary A/c", "ASSET", debit = 0L, credit = 8_000L),
                line("5", "E3", "V3", "PAYMENT", "Everyday Card", "LIABILITY", debit = 3_000L, credit = 0L),
                line("6", "E3", "V3", "PAYMENT", "Salary A/c", "ASSET", debit = 0L, credit = 3_000L)
            ),
            ledgers = listOf(
                LedgerEntity("Asha", "2091", "Asha", "LIABILITY", accountSubType = "PAYABLE"),
                LedgerEntity("Personal_Finance", "2092", "Personal Finance", "LIABILITY", accountSubType = "LOAN"),
                LedgerEntity("Everyday_Card", "2093", "Everyday Card", "LIABILITY", accountSubType = "CREDIT_CARD")
            )
        )
        assertEquals(1, result.paymentRows.size)
        assertEquals("Asha", result.paymentRows.single().merchant)
    }

    @Test
    fun yearEndClosingEntriesAreExcluded() {
        val result = calculator.calculate(listOf(
            line("1", "E1", "V1", "YEAR_END_CLOSE", "Food", "EXPENSE", debit = 0L, credit = 10_000L,
                narration = "Year-end P&L closing for FY 2026")
        ))
        assertTrue(result.expenseRows.isEmpty())
    }

    @Test
    fun amountOverflowIsRejectedInsteadOfWrapping() {
        try {
            calculator.calculate(listOf(
                line("1", "E1", "V1", "PAYMENT", "Food", "EXPENSE", debit = Long.MAX_VALUE, credit = 0L),
                line("2", "E1", "V1", "PAYMENT", "Food", "EXPENSE", debit = 1L, credit = 0L)
            ))
            throw AssertionError("Expected overflow to be rejected")
        } catch (_: ArithmeticException) {
            // expected
        }
    }

    private fun line(
        lineId: String,
        entryId: String,
        voucherId: String,
        voucherType: String,
        ledgerName: String,
        accountType: String,
        debit: Long,
        credit: Long,
        narration: String = "Test transaction"
    ) = PostedGlLine(
        lineId = lineId,
        entryId = entryId,
        ledgerId = ledgerName.replace(" ", "_"),
        debitAmountPaise = debit,
        creditAmountPaise = credit,
        postingDate = 1_798_000_000_000L,
        postingSequence = entryId.removePrefix("E").toLongOrNull(),
        voucherId = voucherId,
        financialYearId = "FY-2026",
        voucherNumber = voucherId,
        voucherType = voucherType,
        voucherNarration = narration,
        ledgerName = ledgerName,
        accountType = accountType,
        ledgerIsActive = true
    )
}
