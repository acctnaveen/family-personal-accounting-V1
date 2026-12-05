package com.acctnaveen.familyaccounting.feature.reports

import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerStatementCsvFormatterTest {

    @Test
    fun includesOpeningPeriodRowsTotalsAndClosingBalance() {
        val csv = LedgerStatementCsvFormatter.format(
            ledgerName = "HDFC Bank",
            periodLabel = "2026-12-01 to 2026-12-31",
            openingBalancePaise = 100_000L,
            rows = listOf(
                LedgerStatementExportRow(
                    date = 1_796_774_400_000L,
                    voucherNumber = "PV-2026-00001",
                    voucherType = "PAYMENT",
                    narration = "Monthly rent",
                    ledgerName = "HDFC Bank",
                    debitPaise = 0L,
                    creditPaise = 25_000L,
                    runningBalancePaise = 75_000L
                ),
                LedgerStatementExportRow(
                    date = 1_796_860_800_000L,
                    voucherNumber = "RV-2026-00001",
                    voucherType = "RECEIPT",
                    narration = "Salary",
                    ledgerName = "HDFC Bank",
                    debitPaise = 50_000L,
                    creditPaise = 0L,
                    runningBalancePaise = 125_000L
                )
            ),
            closingBalancePaise = 125_000L
        )

        assertTrue(csv.startsWith("\uFEFFLedger,HDFC Bank"))
        assertTrue(csv.contains("Opening Balance (INR),1000.00"))
        assertTrue(csv.contains("PV-2026-00001,PAYMENT,Monthly rent,HDFC Bank,0.00,250.00,750.00"))
        assertTrue(csv.contains("Period Debit Total (INR),500.00"))
        assertTrue(csv.contains("Period Credit Total (INR),250.00"))
        assertTrue(csv.contains("Closing Balance (INR),1250.00"))
    }

    @Test
    fun quotesCsvFieldsContainingCommasQuotesOrNewlines() {
        val csv = LedgerStatementCsvFormatter.format(
            ledgerName = "Family, HDFC",
            periodLabel = "FY 2026",
            openingBalancePaise = 0L,
            rows = listOf(
                LedgerStatementExportRow(
                    date = 1_796_774_400_000L,
                    voucherNumber = "JV-1",
                    voucherType = "JOURNAL",
                    narration = "Refund, \"cash\"\nreceived",
                    ledgerName = "Family, HDFC",
                    debitPaise = 1L,
                    creditPaise = 0L,
                    runningBalancePaise = 1L
                )
            ),
            closingBalancePaise = 1L
        )

        assertTrue(csv.contains("\"Family, HDFC\""))
        assertTrue(csv.contains("\"Refund, \"\"cash\"\"\nreceived\""))
    }
}
