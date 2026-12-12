package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyOutflowCalculatorTest {
    private val calculator = MoneyOutflowCalculator()
    private val bank = ledger("bank", "ASSET", "BANK", "HDFC Bank")
    private val cash = ledger("cash", "ASSET", "CASH", "Cash in Hand")
    private val expense = ledger("expense", "EXPENSE", "EXPENSE", "Groceries")
    private val asset = ledger("asset", "ASSET", "FIXED_ASSET", "Laptop")
    private val receivable = ledger("receivable", "ASSET", "RECEIVABLE", "Loan to Friend")
    private val loan = ledger("loan", "LIABILITY", "LOAN", "Home Loan")
    private val card = ledger("card", "LIABILITY", "CREDIT_CARD", "Credit Card Outstanding")

    @Test
    fun classifiesExpenseAssetLoanRepaymentAndCardSettlementSeparately() {
        val lines = listOf(
            line("e-exp", "expense", debit = 1_000, date = 100),
            line("e-exp", "bank", credit = 1_000, date = 100),
            line("e-asset", "asset", debit = 2_000, date = 101),
            line("e-asset", "bank", credit = 2_000, date = 101),
            line("e-loan", "receivable", debit = 3_000, date = 102),
            line("e-loan", "bank", credit = 3_000, date = 102),
            line("e-repay", "loan", debit = 4_000, date = 103),
            line("e-repay", "bank", credit = 4_000, date = 103),
            line("e-card", "card", debit = 5_000, date = 104),
            line("e-card", "bank", credit = 5_000, date = 104)
        )
        val result = calculator.calculate(
            lines, listOf(bank, expense, asset, receivable, loan, card), 100, 104
        )
        assertEquals(15_000L, result.totalOutflowPaise)
        assertEquals(1_000L, result.expenseOutflowPaise)
        assertEquals(14_000L, result.nonExpenseOutflowPaise)
        assertEquals(1_000L, result.categories.single { it.category == MoneyOutflowCategory.EXPENSES }.amountPaise)
        assertEquals(2_000L, result.categories.single { it.category == MoneyOutflowCategory.ASSET_PURCHASES }.amountPaise)
        assertEquals(3_000L, result.categories.single { it.category == MoneyOutflowCategory.LOANS_GIVEN }.amountPaise)
        assertEquals(4_000L, result.categories.single { it.category == MoneyOutflowCategory.LOAN_REPAYMENT }.amountPaise)
        assertEquals(5_000L, result.categories.single { it.category == MoneyOutflowCategory.CARD_SETTLEMENT }.amountPaise)
        assertTrue(result.isReconciled)
    }

    @Test
    fun positiveBankOpeningBalanceDebitAgainstEquityIsNeverAnOutflow() {
        val equity = ledger("positive-opening-equity", "EQUITY", "EQUITY", "Opening Balance Equity")
        val result = calculator.calculate(
            listOf(
                // Reproduce the UI metadata defect: Dr Bank / Cr Equity, but
                // the persisted sourceType was left at JournalEntryEntity's default.
                line("positive-opening", "bank", debit = 8_000, date = 100,
                    voucherType = "OPENING_BALANCE", sourceType = "VOUCHER"),
                line("positive-opening", "positive-opening-equity", credit = 8_000, date = 100,
                    voucherType = "OPENING_BALANCE", sourceType = "VOUCHER")
            ),
            listOf(bank, equity), 100, 100
        )
        assertEquals(0L, result.totalOutflowPaise)
        assertEquals(0L, result.unclassifiedOutflowPaise)
        assertTrue(result.transactions.isEmpty())
        assertTrue(result.isReconciled)
    }

    @Test
    fun excludesLegacyOpeningBalanceCorrectionReversalLinkedToOriginalVoucher() {
        val equity = ledger("reversal-opening-equity", "EQUITY", "EQUITY", "Opening Balance Equity")
        val originalVoucherId = "voucher-original-opening"
        val lines = listOf(
            // Original opening position is outside the selected report window.
            line("original-opening", "bank", debit = 1_804_977, date = 50,
                voucherType = "OPENING_BALANCE", sourceType = "OPENING_BALANCE",
                voucherId = originalVoucherId),
            line("original-opening", "reversal-opening-equity", credit = 1_804_977, date = 50,
                voucherType = "OPENING_BALANCE", sourceType = "OPENING_BALANCE",
                voucherId = originalVoucherId),
            // Legacy correction reversal: its own voucher type/sourceType do not
            // identify the opening balance, but reversalOfVoucherId does.
            line("opening-reversal", "reversal-opening-equity", debit = 1_804_977, date = 100,
                voucherType = "REVERSAL", sourceType = "VOUCHER",
                voucherId = "voucher-opening-reversal", reversalOfVoucherId = originalVoucherId),
            line("opening-reversal", "bank", credit = 1_804_977, date = 100,
                voucherType = "REVERSAL", sourceType = "VOUCHER",
                voucherId = "voucher-opening-reversal", reversalOfVoucherId = originalVoucherId),
            // Genuine payment on the same date must continue to count.
            line("real-payment-same-day", "expense", debit = 500, date = 100),
            line("real-payment-same-day", "bank", credit = 500, date = 100)
        )
        val result = calculator.calculate(lines, listOf(bank, equity, expense), 100, 100)

        assertEquals(500L, result.totalOutflowPaise)
        assertEquals(0L, result.unclassifiedOutflowPaise)
        assertEquals(1, result.transactions.size)
        assertEquals("real-payment-same-day", result.transactions.single().entryId)
        assertTrue(result.isReconciled)
    }

    @Test
    fun excludesTransferBetweenCashAndBank() {
        val result = calculator.calculate(
            listOf(
                line("transfer", "cash", debit = 2_500, date = 100),
                line("transfer", "bank", credit = 2_500, date = 100)
            ),
            listOf(bank, cash), 100, 100
        )
        assertEquals(0L, result.totalOutflowPaise)
        assertTrue(result.isReconciled)
    }

    @Test
    fun keepsUnknownCounterpartVisibleAsUnclassified() {
        val unknown = ledger("other", "ASSET", "GENERAL", "Other Asset")
        val result = calculator.calculate(
            listOf(
                line("unknown", "other", debit = 700, date = 100),
                line("unknown", "bank", credit = 700, date = 100)
            ),
            listOf(bank, unknown), 100, 100
        )
        assertEquals(700L, result.unclassifiedOutflowPaise)
        assertEquals(700L, result.totalOutflowPaise)
        assertTrue(result.isReconciled)
    }

    @Test
    fun excludesOpeningBalanceEntriesForDebitAndCreditBankPositions() {
        val equity = ledger("opening-equity", "EQUITY", "EQUITY", "Opening Balance Equity")
        val result = calculator.calculate(
            listOf(
                // Normal positive bank opening balance.
                line("opening-debit", "bank", debit = 8_000, date = 100, voucherType = "OPENING_BALANCE"),
                line("opening-debit", "opening-equity", credit = 8_000, date = 100, voucherType = "OPENING_BALANCE"),
                // Credit/overdrawn bank opening position would look like cash outflow
                // if voucher type were not excluded before classification.
                line("opening-credit", "bank", credit = 2_000, date = 100, voucherType = "OPENING_BALANCE"),
                line("opening-credit", "opening-equity", debit = 2_000, date = 100, voucherType = "OPENING_BALANCE")
            ),
            listOf(bank, equity), 100, 100
        )
        assertEquals(0L, result.totalOutflowPaise)
        assertEquals(0L, result.unclassifiedOutflowPaise)
        assertTrue(result.transactions.isEmpty())
        assertTrue(result.isReconciled)
    }

    @Test
    fun excludesOpeningBalanceFormattingVariantsFromUnclassifiedOutflow() {
        val equity = ledger("opening-equity-variants", "EQUITY", "EQUITY", "Opening Balance Equity")
        val result = calculator.calculate(
            listOf(
                // Legacy/display variants must be treated identically to the canonical enum value.
                line("opening-space", "bank", credit = 1_200, date = 100, voucherType = "OPENING BALANCE"),
                line("opening-space", "opening-equity-variants", debit = 1_200, date = 100, voucherType = "OPENING BALANCE"),
                line("opening-hyphen", "bank", credit = 800, date = 100, voucherType = " opening-balance "),
                line("opening-hyphen", "opening-equity-variants", debit = 800, date = 100, voucherType = " opening-balance ")
            ),
            listOf(bank, equity), 100, 100
        )
        assertEquals(0L, result.totalOutflowPaise)
        assertEquals(0L, result.unclassifiedOutflowPaise)
        assertTrue(result.transactions.isEmpty())
        assertTrue(result.isReconciled)
    }

    @Test
    fun persistedOpeningBalanceSourceOverridesMisleadingVoucherTypeAtAnyDateInRange() {
        val equity = ledger("source-opening-equity", "EQUITY", "EQUITY", "Opening Balance Equity")
        val result = calculator.calculate(
            listOf(
                // Source metadata is authoritative even if the voucher label resembles a payment.
                line("source-ob-early", "bank", credit = 2_000, date = 100, voucherType = "PAYMENT", sourceType = "OPENING_BALANCE"),
                line("source-ob-early", "source-opening-equity", debit = 2_000, date = 100, voucherType = "PAYMENT", sourceType = "OPENING_BALANCE"),
                line("source-ob-late", "bank", credit = 3_000, date = 300, voucherType = "PAYMENT", sourceType = "OPENING_BALANCE"),
                line("source-ob-late", "source-opening-equity", debit = 3_000, date = 300, voucherType = "PAYMENT", sourceType = "OPENING_BALANCE"),
                // A genuine payment in the same selected period must remain reportable.
                line("real-payment", "expense", debit = 700, date = 200, voucherType = "PAYMENT", sourceType = "VOUCHER"),
                line("real-payment", "bank", credit = 700, date = 200, voucherType = "PAYMENT", sourceType = "VOUCHER")
            ),
            listOf(bank, expense, equity), 100, 300
        )
        assertEquals(700L, result.totalOutflowPaise)
        assertEquals(0L, result.unclassifiedOutflowPaise)
        assertEquals(1, result.transactions.size)
        assertEquals("real-payment", result.transactions.single().entryId)
        assertTrue(result.isReconciled)
    }

    @Test
    fun persistedOrdinaryVoucherSourceOverridesOpeningBalanceLikeLabel() {
        val equity = ledger("ordinary-source-equity", "EQUITY", "EQUITY", "Opening Balance Equity")
        val result = calculator.calculate(
            listOf(
                // A user-editable voucher label must not override the persisted posting origin.
                line("real-payment-labelled-ob", "expense", debit = 900, date = 100, voucherType = "OPENING BALANCE", sourceType = "VOUCHER"),
                line("real-payment-labelled-ob", "bank", credit = 900, date = 100, voucherType = "OPENING BALANCE", sourceType = "VOUCHER")
            ),
            listOf(bank, expense, equity), 100, 100
        )
        assertEquals(900L, result.totalOutflowPaise)
        assertEquals(900L, result.expenseOutflowPaise)
        assertEquals(0L, result.unclassifiedOutflowPaise)
        assertEquals(1, result.transactions.size)
        assertTrue(result.isReconciled)
    }

    @Test
    fun legacyProjectionWithoutSourceMetadataStillUsesVoucherTypeFallback() {
        val equity = ledger("legacy-source-equity", "EQUITY", "EQUITY", "Opening Balance Equity")
        val result = calculator.calculate(
            listOf(
                line("legacy-opening", "bank", credit = 1_100, date = 100, voucherType = "OPENING BALANCE"),
                line("legacy-opening", "legacy-source-equity", debit = 1_100, date = 100, voucherType = "OPENING BALANCE")
            ),
            listOf(bank, equity), 100, 100
        )
        assertEquals(0L, result.totalOutflowPaise)
        assertTrue(result.transactions.isEmpty())
        assertTrue(result.isReconciled)
    }

    @Test
    fun excludesYearEndClosingEntriesFromMoneyOutflow() {
        val equity = ledger("closing-equity", "EQUITY", "EQUITY", "Retained Earnings")
        val result = calculator.calculate(
            listOf(
                line("year-close", "bank", credit = 1_500, date = 100, voucherType = "YEAR_END_CLOSE"),
                line("year-close", "closing-equity", debit = 1_500, date = 100, voucherType = "YEAR_END_CLOSE")
            ),
            listOf(bank, equity), 100, 100
        )
        assertEquals(0L, result.totalOutflowPaise)
        assertTrue(result.transactions.isEmpty())
        assertTrue(result.isReconciled)
    }

    @Test
    fun excludesRowsOutsideSelectedDateRange() {
        val result = calculator.calculate(
            listOf(
                line("before", "expense", debit = 300, date = 99),
                line("before", "bank", credit = 300, date = 99),
                line("inside", "expense", debit = 500, date = 100),
                line("inside", "bank", credit = 500, date = 100)
            ),
            listOf(bank, expense), 100, 100
        )
        assertEquals(500L, result.totalOutflowPaise)
    }

    private fun ledger(id: String, type: String, subtype: String, name: String) =
        LedgerEntity(
            ledgerId = id,
            ledgerCode = id,
            ledgerName = name,
            accountType = type,
            accountSubType = subtype
        )

    private fun line(
        entry: String,
        ledgerId: String,
        debit: Long = 0,
        credit: Long = 0,
        date: Long,
        voucherType: String = "PAYMENT",
        sourceType: String? = null,
        voucherId: String = "voucher-$entry",
        reversalOfVoucherId: String? = null,
        correctsVoucherId: String? = null
    ) = PostedGlLine(
        lineId = "$entry-$ledgerId",
        entryId = entry,
        ledgerId = ledgerId,
        debitAmountPaise = debit,
        creditAmountPaise = credit,
        postingDate = date,
        postingSequence = date,
        voucherId = voucherId,
        financialYearId = "FY",
        voucherNumber = "V-$entry",
        voucherType = voucherType,
        voucherNarration = entry,
        ledgerName = ledgerId,
        accountType = null,
        ledgerIsActive = true,
        reversalOfVoucherId = reversalOfVoucherId,
        correctsVoucherId = correctsVoucherId,
        sourceType = sourceType
    )
}
