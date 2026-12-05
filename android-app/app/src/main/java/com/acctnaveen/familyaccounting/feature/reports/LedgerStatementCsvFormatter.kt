package com.acctnaveen.familyaccounting.feature.reports

import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure CSV formatter shared by Ledger Statement and Ledger Book exports. */
object LedgerStatementCsvFormatter {
    private val dateFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ROOT)
        .withZone(ZoneId.systemDefault())

    fun format(
        ledgerName: String,
        periodLabel: String,
        openingBalancePaise: Long,
        rows: List<LedgerStatementExportRow>,
        closingBalancePaise: Long
    ): String {
        val output = StringBuilder("\uFEFF")
        fun record(vararg cells: String) {
            output.append(cells.joinToString(",") { escape(it) }).append("\r\n")
        }

        record("Ledger", ledgerName)
        record("Period", periodLabel)
        record("Opening Balance (INR)", money(openingBalancePaise))
        record(
            "Date", "Voucher Number", "Voucher Type", "Particulars",
            "Ledger Name", "Debit (INR)", "Credit (INR)", "Running Balance (INR)"
        )
        var debitTotal = 0L
        var creditTotal = 0L
        rows.forEach { row ->
            debitTotal = Math.addExact(debitTotal, row.debitPaise)
            creditTotal = Math.addExact(creditTotal, row.creditPaise)
            record(
                dateFormatter.format(Instant.ofEpochMilli(row.date)),
                row.voucherNumber,
                row.voucherType,
                row.narration,
                row.ledgerName,
                money(row.debitPaise),
                money(row.creditPaise),
                money(row.runningBalancePaise)
            )
        }
        record("Period Debit Total (INR)", money(debitTotal))
        record("Period Credit Total (INR)", money(creditTotal))
        record("Closing Balance (INR)", money(closingBalancePaise))
        return output.toString()
    }

    private fun money(paise: Long): String =
        BigDecimal.valueOf(paise, 2).setScale(2).toPlainString()

    private fun escape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.any { it == ',' || it == '\"' || it == '\n' || it == '\r' }) {
            "\"$escaped\""
        } else {
            escaped
        }
    }
}
