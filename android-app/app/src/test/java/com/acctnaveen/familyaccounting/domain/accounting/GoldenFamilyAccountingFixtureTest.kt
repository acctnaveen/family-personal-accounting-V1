package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Golden end-to-end accounting fixture for the core financial report engine.
 *
 * It intentionally combines opening capital, income, expense, own-account
 * transfer, loan principal/interest, card purchase/settlement, refund and
 * asset acquisition. Each journal is independently validated before the
 * resulting books are checked.
 */
class GoldenFamilyAccountingFixtureTest {

    private data class JournalFixture(
        val voucher: VoucherEntity,
        val entry: JournalEntryEntity,
        val lines: List<JournalLineEntity>
    )

    private val ledgers = listOf(
        LedgerEntity("bank", "1001", "Primary Bank", "ASSET"),
        LedgerEntity("cash", "1002", "Cash in Hand", "ASSET"),
        LedgerEntity("loan", "2001", "Personal Loan", "LIABILITY"),
        LedgerEntity("card", "2002", "Credit Card", "LIABILITY"),
        LedgerEntity("capital", "3001", "Owner Capital", "EQUITY"),
        LedgerEntity("salary", "4001", "Salary Income", "INCOME"),
        LedgerEntity("groceries", "5001", "Groceries", "EXPENSE"),
        LedgerEntity("interest", "5002", "Loan Interest", "EXPENSE"),
        LedgerEntity("furniture", "1501", "Household Furniture", "ASSET")
    )

    private fun journal(
        id: String,
        type: String,
        date: Long,
        narration: String,
        vararg postings: Triple<String, Long, Long>
    ): JournalFixture {
        val voucherId = "v-$id"
        val entryId = "e-$id"
        val voucher = VoucherEntity(
            voucherId = voucherId,
            voucherNumber = "$type-$id",
            voucherType = type,
            voucherDate = date,
            narration = narration
        )
        val entry = JournalEntryEntity(
            entryId = entryId,
            voucherId = voucherId,
            postingDate = date
        )
        val lines = postings.mapIndexed { index, posting ->
            JournalLineEntity(
                lineId = "l-$id-$index",
                entryId = entryId,
                ledgerId = posting.first,
                debitAmountPaise = posting.second,
                creditAmountPaise = posting.third
            )
        }
        return JournalFixture(voucher, entry, lines)
    }

    @Test
    fun familyAccountingGoldenScenario_keepsEveryJournalBalancedAndReportsCorrectly() {
        val journals = listOf(
            journal(
                "opening", "OPENING_BALANCE", 100L, "Starting capital",
                Triple("bank", 10_000_000L, 0L),
                Triple("capital", 0L, 10_000_000L)
            ),
            journal(
                "salary", "RECEIPT", 200L, "Monthly salary received",
                Triple("bank", 500_000L, 0L),
                Triple("salary", 0L, 500_000L)
            ),
            journal(
                "groceries", "PAYMENT", 300L, "Groceries paid from bank",
                Triple("groceries", 100_000L, 0L),
                Triple("bank", 0L, 100_000L)
            ),
            journal(
                "transfer", "CONTRA", 400L, "Own bank to cash transfer",
                Triple("cash", 50_000L, 0L),
                Triple("bank", 0L, 50_000L)
            ),
            journal(
                "loan", "RECEIPT", 500L, "Personal loan disbursed",
                Triple("bank", 200_000L, 0L),
                Triple("loan", 0L, 200_000L)
            ),
            journal(
                "emi", "PAYMENT", 600L, "Loan EMI principal and interest",
                Triple("loan", 30_000L, 0L),
                Triple("interest", 5_000L, 0L),
                Triple("bank", 0L, 35_000L)
            ),
            journal(
                "card-purchase", "PAYMENT", 700L, "Groceries purchased on credit card",
                Triple("groceries", 20_000L, 0L),
                Triple("card", 0L, 20_000L)
            ),
            journal(
                "card-settlement", "PAYMENT", 800L, "Credit card bill paid from bank",
                Triple("card", 20_000L, 0L),
                Triple("bank", 0L, 20_000L)
            ),
            journal(
                "refund", "RECEIPT", 900L, "Groceries refund received",
                Triple("bank", 10_000L, 0L),
                Triple("groceries", 0L, 10_000L)
            ),
            journal(
                "asset", "PAYMENT", 1_000L, "Household furniture purchased",
                Triple("furniture", 80_000L, 0L),
                Triple("bank", 0L, 80_000L)
            )
        )

        val validator = AccountingValidator()
        journals.forEach { journal ->
            assertTrue(
                "Journal ${journal.entry.entryId} must balance independently",
                validator.validate(journal.lines)
            )
        }

        val report = FinancialReportCalculator().calculate(
            ledgers = ledgers,
            vouchers = journals.map { it.voucher },
            entries = journals.map { it.entry },
            lines = journals.flatMap { it.lines },
            fromDateInclusive = 200L,
            toDateInclusive = 1_000L
        )

        // P&L includes the card purchase and interest, reduces expense by the
        // refund, and excludes the transfer, loan principal, card settlement
        // and asset acquisition.
        assertEquals(500_000L, report.profitLoss.totalIncomePaise)
        assertEquals(115_000L, report.profitLoss.totalExpensePaise)
        assertEquals(385_000L, report.profitLoss.netProfitPaise)

        // Cumulative Trial Balance includes opening capital and all later
        // activity, with no artificial debit/credit imbalance.
        assertTrue(report.trialBalance.isBalanced)
        assertEquals(10_670_000L, report.trialBalance.totalDebitPaise)
        assertEquals(10_670_000L, report.trialBalance.totalCreditPaise)

        // Assets: bank 10,425,000 + cash 50,000 + furniture 80,000.
        // Liabilities: loan principal outstanding 170,000; card fully settled.
        // Equity: capital 10,000,000 + current accumulated profit 385,000.
        assertEquals(10_555_000L, report.balanceSheet.totalAssetsPaise)
        assertEquals(170_000L, report.balanceSheet.totalLiabilitiesPaise)
        assertEquals(10_000_000L, report.balanceSheet.totalEquityPaise)
        assertEquals(385_000L, report.balanceSheet.accumulatedProfitPaise)
        assertEquals(10_555_000L, report.balanceSheet.totalLiabilitiesAndEquityPaise)
        assertTrue(report.balanceSheet.isBalanced)

        // Opening balance is outside the selected period; all other ten-line
        // journal content remains visible as a two-line-or-more Day Book.
        assertFalse(report.dayBook.any { it.entryId == "e-opening" })
        assertEquals(19, report.dayBook.size)
        assertTrue(report.integrityIssues.isEmpty())
    }
}
