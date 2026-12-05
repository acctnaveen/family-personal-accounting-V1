package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantSpendingReportCalculatorTest {
    private val calculator = MerchantSpendingReportCalculator()

    @Test
    fun attributesOnlyPostedConfirmedSmsExpensesToMerchant() {
        val lines = listOf(
            line("1", "E1", "V1", "Food", "EXPENSE", 12_000L, 0L),
            line("2", "E1", "V1", "HDFC", "ASSET", 0L, 12_000L)
        )
        val drafts = listOf(draft("D1", "V1", "Corner Cafe", "PERSONAL_EXPENSE", 12_000L))
        val result = calculator.calculate(lines, drafts)
        assertEquals(12_000L, result.totalExpensePaise)
        assertEquals("Corner Cafe", result.rows.single().merchant)
        assertEquals(1, result.rows.single().transactionCount)
    }

    @Test
    fun reversalMovementReducesOriginalMerchantSpend() {
        val lines = listOf(
            line("1", "E1", "V1", "Food", "EXPENSE", 10_000L, 0L),
            line("2", "E1", "V1", "HDFC", "ASSET", 0L, 10_000L),
            line("3", "E2", "V2", "Food", "EXPENSE", 0L, 4_000L,
                reversalOfVoucherId = "V1"),
            line("4", "E2", "V2", "HDFC", "ASSET", 4_000L, 0L,
                reversalOfVoucherId = "V1")
        )
        val result = calculator.calculate(lines, listOf(
            draft("D1", "V1", "Corner Cafe", "PERSONAL_EXPENSE", 10_000L)
        ))
        assertEquals(6_000L, result.totalExpensePaise)
        assertEquals(2, result.rows.single().transactionCount)
    }

    @Test
    fun correctedReplacementInheritsOriginalMerchantAttribution() {
        val lines = listOf(
            line("1", "E1", "V1", "Food", "EXPENSE", 10_000L, 0L),
            line("2", "E1", "V1", "HDFC", "ASSET", 0L, 10_000L),
            line("3", "E2", "V2", "Food", "EXPENSE", 0L, 10_000L,
                reversalOfVoucherId = "V1"),
            line("4", "E2", "V2", "HDFC", "ASSET", 10_000L, 0L,
                reversalOfVoucherId = "V1"),
            line("5", "E3", "V3", "Food", "EXPENSE", 8_000L, 0L,
                correctsVoucherId = "V1"),
            line("6", "E3", "V3", "HDFC", "ASSET", 0L, 8_000L,
                correctsVoucherId = "V1")
        )
        val result = calculator.calculate(lines, listOf(
            draft("D1", "V1", "Corner Cafe", "PERSONAL_EXPENSE", 10_000L)
        ))
        assertEquals(8_000L, result.totalExpensePaise)
        assertEquals(3, result.rows.single().transactionCount)
    }

    @Test
    fun excludesLoanTransferCardSettlementAndNonSmsDrafts() {
        val lines = listOf(
            line("1", "E1", "V1", "Food", "EXPENSE", 10_000L, 0L),
            line("2", "E1", "V1", "HDFC", "ASSET", 0L, 10_000L),
            line("3", "E2", "V2", "Food", "EXPENSE", 20_000L, 0L),
            line("4", "E2", "V2", "HDFC", "ASSET", 0L, 20_000L),
            line("5", "E3", "V3", "Food", "EXPENSE", 30_000L, 0L),
            line("6", "E3", "V3", "HDFC", "ASSET", 0L, 30_000L)
        )
        val drafts = listOf(
            draft("D1", "V1", "Cafe", "LOAN_REPAYMENT", 10_000L),
            draft("D2", "V2", "Cafe", "OWN_ACCOUNT_TRANSFER", 20_000L),
            draft("D3", "V3", "Cafe", "PERSONAL_EXPENSE", 30_000L, sourceType = "MANUAL")
        )
        val result = calculator.calculate(lines, drafts)
        assertTrue(result.rows.isEmpty())
        assertEquals(0L, result.totalExpensePaise)
    }

    @Test
    fun overflowIsRejected() {
        try {
            calculator.calculate(listOf(
                line("1", "E1", "V1", "Food", "EXPENSE", Long.MAX_VALUE, 0L),
                line("2", "E1", "V1", "Food", "EXPENSE", 1L, 0L)
            ), listOf(draft("D1", "V1", "Cafe", "PERSONAL_EXPENSE", Long.MAX_VALUE)))
            throw AssertionError("Expected amount overflow to be rejected")
        } catch (_: ArithmeticException) {
            // expected
        }
    }

    private fun draft(
        id: String,
        voucherId: String,
        merchant: String,
        purpose: String,
        amount: Long,
        sourceType: String = "SMS"
    ) = DraftTransactionEntity(
        draftId = id,
        sourceType = sourceType,
        transactionDate = 1_798_000_000_000L,
        amountPaise = amount,
        direction = "DEBIT",
        merchantOrParty = merchant,
        narration = "SMS",
        status = "POSTED",
        postedVoucherId = voucherId,
        confirmedPurpose = purpose
    )

    private fun line(
        id: String,
        entryId: String,
        voucherId: String,
        ledgerName: String,
        accountType: String,
        debit: Long,
        credit: Long,
        reversalOfVoucherId: String? = null,
        correctsVoucherId: String? = null
    ) = PostedGlLine(
        lineId = id,
        entryId = entryId,
        ledgerId = ledgerName,
        debitAmountPaise = debit,
        creditAmountPaise = credit,
        postingDate = 1_798_000_000_000L,
        postingSequence = null,
        voucherId = voucherId,
        financialYearId = "FY-2026",
        voucherNumber = voucherId,
        voucherType = "PAYMENT",
        voucherNarration = "Merchant spend",
        ledgerName = ledgerName,
        accountType = accountType,
        ledgerIsActive = true,
        reversalOfVoucherId = reversalOfVoucherId,
        correctsVoucherId = correctsVoucherId
    )
}
