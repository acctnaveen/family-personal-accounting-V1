package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import com.acctnaveen.familyaccounting.domain.accounting.FinancialYearResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MerchantSpendingCalculatorTest {
    private val calculator = MerchantSpendingCalculator()
    private val postingDate = LocalDate.of(2026, 12, 5)
        .atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()
    private val financialYearId = "FY-${FinancialYearResolver.periodForEpochMillis(postingDate).startYear}"

    private fun line(
        id: String,
        entry: String,
        voucher: String,
        ledger: String,
        type: String,
        debit: Long = 0L,
        credit: Long = 0L,
        reversalOfVoucherId: String? = null,
        correctsVoucherId: String? = null
    ) = PostedGlLine(
        lineId = id,
        entryId = entry,
        ledgerId = ledger,
        debitAmountPaise = debit,
        creditAmountPaise = credit,
        postingDate = postingDate,
        postingSequence = 1L,
        voucherId = voucher,
        financialYearId = financialYearId,
        voucherNumber = "PV-$voucher",
        voucherType = "PAYMENT",
        voucherNarration = "Test",
        ledgerName = ledger,
        accountType = type,
        ledgerIsActive = true,
        reversalOfVoucherId = reversalOfVoucherId,
        correctsVoucherId = correctsVoucherId
    )

    private fun draft(
        id: String,
        voucher: String,
        merchant: String,
        amount: Long,
        direction: String = "DEBIT",
        purpose: String? = "EXPENSE"
    ) = DraftTransactionEntity(
        draftId = id,
        sourceType = "SMS",
        transactionDate = postingDate,
        amountPaise = amount,
        direction = direction,
        merchantOrParty = merchant,
        narration = "Test transaction",
        status = "POSTED",
        postedVoucherId = voucher,
        confirmedPurpose = purpose
    )

    @Test
    fun calculatesMerchantTotalsOnlyFromPostedExpenseLines() {
        val lines = listOf(
            line("l1", "e1", "v1", "food", "EXPENSE", debit = 1_000L),
            line("l2", "e1", "v1", "bank", "ASSET", credit = 1_000L),
            line("l3", "e2", "v2", "travel", "EXPENSE", debit = 2_000L),
            line("l4", "e2", "v2", "bank", "ASSET", credit = 2_000L)
        )
        val result = calculator.calculate(
            validatedLines = lines,
            postedSmsDrafts = listOf(
                draft("d1", "v1", "Cafe", 1_000L),
                draft("d2", "v2", "Taxi", 2_000L)
            )
        )

        assertEquals(3_000L, result.totalExpensePaise)
        assertEquals(2, result.transactionCount)
        assertEquals(listOf("Taxi", "Cafe"), result.rows.map { it.merchant })
    }

    @Test
    fun refundCreditReducesMerchantNetSpending() {
        val lines = listOf(
            line("purchase-expense", "e1", "purchase", "food", "EXPENSE", debit = 2_000L),
            line("purchase-bank", "e1", "purchase", "bank", "ASSET", credit = 2_000L),
            line("refund-expense", "e2", "refund", "food", "EXPENSE", credit = 500L),
            line("refund-bank", "e2", "refund", "bank", "ASSET", debit = 500L)
        )
        val result = calculator.calculate(
            validatedLines = lines,
            postedSmsDrafts = listOf(
                draft("d1", "purchase", "Store", 2_000L),
                draft("d2", "refund", "Store", 500L, direction = "CREDIT", purpose = "REFUND")
            )
        )

        assertEquals(1_500L, result.totalExpensePaise)
        assertEquals(2, result.transactionCount)
        assertEquals(1_500L, result.rows.single().totalExpensePaise)
    }

    @Test
    fun linkedReversalAndCorrectedReplacementInheritOriginalMerchant() {
        val lines = listOf(
            line("original-expense", "e1", "original", "food", "EXPENSE", debit = 10_000L),
            line("original-bank", "e1", "original", "bank", "ASSET", credit = 10_000L),
            line("reversal-expense", "e2", "reversal", "food", "EXPENSE", credit = 10_000L,
                reversalOfVoucherId = "original"),
            line("reversal-bank", "e2", "reversal", "bank", "ASSET", debit = 10_000L,
                reversalOfVoucherId = "original"),
            line("replacement-expense", "e3", "replacement", "food", "EXPENSE", debit = 8_000L,
                correctsVoucherId = "original"),
            line("replacement-bank", "e3", "replacement", "bank", "ASSET", credit = 8_000L,
                correctsVoucherId = "original")
        )
        val result = calculator.calculate(
            validatedLines = lines,
            postedSmsDrafts = listOf(draft("d1", "original", "Corner Cafe", 10_000L))
        )

        assertEquals(8_000L, result.totalExpensePaise)
        assertEquals(3, result.transactionCount)
        assertEquals("Corner Cafe", result.rows.single().merchant)
    }

    @Test
    fun excludesTransfersLoansUnconfirmedCreditsAndUnpostedDrafts() {
        val lines = listOf(
            line("l1", "e1", "v1", "expense", "EXPENSE", debit = 10_000L),
            line("l2", "e1", "v1", "bank", "ASSET", credit = 10_000L),
            line("l3", "e2", "v2", "expense", "EXPENSE", debit = 5_000L),
            line("l4", "e2", "v2", "bank", "ASSET", credit = 5_000L),
            line("l5", "e3", "v3", "expense", "EXPENSE", debit = 2_000L),
            line("l6", "e3", "v3", "bank", "ASSET", credit = 2_000L),
            line("l7", "e4", "v4", "expense", "EXPENSE", debit = 3_000L),
            line("l8", "e4", "v4", "bank", "ASSET", credit = 3_000L)
        )
        val result = calculator.calculate(
            validatedLines = lines,
            postedSmsDrafts = listOf(
                draft("transfer", "v1", "Own Account", 10_000L, purpose = "OWN_ACCOUNT_TRANSFER"),
                draft("loan", "v2", "Lender", 5_000L, purpose = "LOAN_REPAYMENT"),
                draft("credit", "v3", "Refund?", 2_000L, direction = "CREDIT", purpose = "UNKNOWN"),
                draft("unknown", "v4", "Unknown Payee", 3_000L, purpose = "UNKNOWN"),
                draft("pending", "missing", "Pending", 1_000L).copy(status = "PENDING_REVIEW")
            ),
            quarantinedEntryCount = 1
        )

        assertTrue(result.rows.isEmpty())
        assertEquals(0L, result.totalExpensePaise)
        assertEquals(1, result.quarantinedEntryCount)
    }
}
