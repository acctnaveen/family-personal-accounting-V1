package com.acctnaveen.familyaccounting.feature.reports

import java.math.BigDecimal
/** Pure CSV formatter shared by Ledger Statement and Ledger Book exports. */
object LedgerStatementCsvFormatter {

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

        record("Date", "Voucher No.", "Particulars", "Dr", "Cr", "Running Balance")
        rows.forEach { row ->
            record(
                historyDate(row.date),
                row.voucherNumber,
                row.particulars,
                money(row.debitPaise),
                money(row.creditPaise),
                money(row.runningBalancePaise)
            )
        }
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
