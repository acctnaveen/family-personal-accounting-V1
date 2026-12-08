package com.acctnaveen.familyaccounting.feature.reports

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerStatementCsvFormatterTest {

    @Test
    fun allReportAndLedgerExportDatesUseIndianTimezone() {
        val timestamp = Instant.parse("2026-12-04T20:00:00Z").toEpochMilli()

        assertEquals("05/12/2026", historyDate(timestamp))
        assertEquals("05-12-2026", financialReportExportDate(timestamp))
        assertEquals("90071992547409.93", exactRupeesFromPaise(9_007_199_254_740_993L))
    }

    @Test
    fun usesOnlyTheStandardSixColumnHistoryLayout() {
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
        assertTrue(csv.contains("Period,2026-12-01 to 2026-12-31"))
        assertTrue(csv.contains("Opening Balance,1000.00"))
        assertTrue(csv.contains("Date,Voucher No.,Particulars,Dr,Cr,Running Balance"))
        assertTrue(csv.contains("Closing Balance,1250.00"))
        assertTrue(csv.contains("PV-2026-00001,Monthly rent,0.00,250.00,750.00"))
        assertTrue(csv.contains("RV-2026-00001,Salary,500.00,0.00,1250.00"))
        assertTrue(!csv.contains("Voucher Type"))
        assertTrue(!csv.contains("Opening Balance (INR)"))
        assertTrue(!csv.contains("Period Debit Total"))
    }

    @Test
    fun streamingCsvWriterMatchesStringFormatter() {
        val rows = listOf(
            LedgerStatementExportRow(
                date = 1_796_774_400_000L,
                voucherNumber = "PV-1",
                voucherType = "PAYMENT",
                narration = "Tea, coffee",
                ledgerName = "Bank",
                debitPaise = 1_250L,
                creditPaise = 0L,
                runningBalancePaise = 1_250L
            )
        )
        val expected = LedgerStatementCsvFormatter.format(
            ledgerName = "Bank",
            periodLabel = "FY",
            openingBalancePaise = 0L,
            rows = rows,
            closingBalancePaise = 1_250L
        )
        val actual = StringBuilder()
        LedgerStatementCsvFormatter.writeTo(
            output = actual,
            ledgerName = "Bank",
            periodLabel = "FY",
            openingBalancePaise = 0L,
            rows = rows,
            closingBalancePaise = 1_250L
        )
        assertEquals(expected, actual.toString())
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

        assertTrue(csv.contains("\"Refund, \"\"cash\"\"\nreceived\""))
    }
}
