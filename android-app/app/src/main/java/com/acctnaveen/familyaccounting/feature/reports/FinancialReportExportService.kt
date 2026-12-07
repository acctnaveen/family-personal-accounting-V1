
package com.acctnaveen.familyaccounting.feature.reports

import android.content.Context
import java.math.BigDecimal
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.acctnaveen.familyaccounting.domain.accounting.CashFlowReport
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReports
import com.acctnaveen.familyaccounting.domain.accounting.LedgerReportRow
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Exports the currently calculated financial reports.
 *
 * PDF uses Android PdfDocument.
 * Excel uses a genuine Office Open XML .xlsx workbook.
 *
 * Monetary values are stored in paise in the application
 * and exported as rupees with two decimal places.
 */
internal fun exactRupeesFromPaise(paise: Long): String =
    BigDecimal.valueOf(paise, 2).toPlainString()

internal fun financialReportExportDate(timestamp: Long): String =
    runCatching {
        java.time.Instant.ofEpochMilli(timestamp)
            .atZone(IndianDateTime.zone)
            .toLocalDate()
            .format(java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ROOT))
    }.getOrDefault("-")

data class LedgerStatementExportRow(
    val date: Long,
    val voucherNumber: String,
    val voucherType: String,
    val narration: String,
    val ledgerName: String,
    val debitPaise: Long,
    val particulars: String = narration,
    val creditPaise: Long,
    val runningBalancePaise: Long
)

class FinancialReportExportService(
    private val context: Context
) {

    private data class ExcelCell(
        val value: String,
        val numeric: Boolean = false,
        val currency: Boolean = false
    )

    private data class ReportSheet(
        val name: String,
        val rows: List<List<ExcelCell>>
    )

    /**
     * Exports any posted transaction history using the application's single
     * six-column ledger layout. Numeric cells remain numeric in Excel.
     */
    /**
     * Exports a report's currently displayed summary table. Numeric columns
     * are written as real Excel numbers; the caller supplies the exact screen
     * rows so the export cannot silently recalculate different totals.
     */
    fun exportReportTableExcel(
        uri: Uri,
        reportTitle: String,
        headers: List<String>,
        rows: List<List<String>>,
        numericColumns: Set<Int> = emptySet(),
        currencyColumns: Set<Int> = emptySet()
    ) {
        writeToDocument(uri, "Excel") { output ->
            writeReportTableWorkbook(output, reportTitle, headers, rows, numericColumns, currencyColumns)
        }
    }

    internal fun writeReportTableWorkbook(
        output: OutputStream,
        reportTitle: String,
        headers: List<String>,
        rows: List<List<String>>,
        numericColumns: Set<Int> = emptySet(),
        currencyColumns: Set<Int> = emptySet()
    ) {
        require(headers.isNotEmpty()) { "At least one report column is required." }
        require(headers.size <= MAX_EXCEL_COLUMNS) { "This report has too many columns for Excel." }
        require(rows.size.toLong() + 1L <= MAX_EXCEL_ROWS) {
            "This report has too many rows for one Excel sheet. Apply a date filter and export a smaller period."
        }
        require(rows.all { it.size == headers.size }) { "Report rows do not match the column layout." }
        val sheetRows = mutableListOf<List<ExcelCell>>()
        sheetRows.add(headers.map(::textCell))
        rows.forEach { row ->
            sheetRows.add(row.mapIndexed { index, value ->
                if (index in numericColumns || index in currencyColumns) {
                    val normalized = value.replace(",", "").replace("₹", "").trim()
                    val numeric = normalized.toBigDecimalOrNull()
                    if (numeric == null) textCell(value) else ExcelCell(
                        value = numeric.toPlainString(),
                        numeric = true,
                        currency = index in currencyColumns
                    )
                } else {
                    textCell(value)
                }
            })
        }
        val sheetName = reportTitle.replace(Regex("[\\\\/?*\\[\\]:]"), " ")
            .trim().take(31).ifBlank { "Report" }
        writeWorkbook(output, listOf(ReportSheet(name = sheetName, rows = sheetRows)))
    }

    fun exportStandardHistoryExcel(
        uri: Uri,
        reportTitle: String,
        rows: List<StandardLedgerHistoryRow>
    ) {
        requireExcelRowCount(rows.size)
        writeToDocument(uri, "Excel") { output ->
            writeStandardHistoryWorkbook(output, reportTitle, rows)
        }
    }

    internal fun writeStandardHistoryWorkbook(
        output: OutputStream,
        reportTitle: String,
        rows: List<StandardLedgerHistoryRow>
    ) {
        requireExcelRowCount(rows.size)
        val sheetRows = mutableListOf<List<ExcelCell>>()
        sheetRows.add(
            listOf(
                textCell("Date"),
                textCell("Voucher No."),
                textCell("Particulars"),
                textCell("Dr"),
                textCell("Cr"),
                textCell("Running Balance")
            )
        )
        rows.forEach { row ->
            sheetRows.add(
                listOf(
                    textCell(historyDate(row.date)),
                    textCell(row.voucherNo),
                    textCell(row.particulars),
                    moneyCell(row.debitPaise),
                    moneyCell(row.creditPaise),
                    moneyCell(row.runningBalancePaise)
                )
            )
        }
        val sheetName = reportTitle.replace(Regex("[\\\\/?*\\[\\]:]"), " ")
            .trim().take(31).ifBlank { "History" }
        writeWorkbook(output, listOf(ReportSheet(name = sheetName, rows = sheetRows)))
    }

    fun exportLedgerStatementPdf(
        uri: Uri,
        ledgerName: String,
        periodLabel: String,
        openingBalancePaise: Long,
        rows: List<LedgerStatementExportRow>,
        closingBalancePaise: Long
    ) {
        require(rows.size.toLong() <= MAX_PDF_DETAIL_ROWS) {
            "This PDF is too large to prepare safely on the phone. Apply a date filter or use Excel export."
        }
        val lines = mutableListOf(
            "Ledger Report: $ledgerName",
            "Period: $periodLabel",
            "Date | Voucher No. | Particulars | Dr | Cr | Running Balance"
        )
        rows.forEach { row ->
            lines.add(
                "${historyDate(row.date)} | ${row.voucherNumber} | " +
                    "${row.particulars} | " +
                    "${formatRupees(row.debitPaise)} | ${formatRupees(row.creditPaise)} | " +
                    formatSignedRupees(row.runningBalancePaise)
            )
        }

        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val titlePaint = Paint().apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textSize = 15f; isAntiAlias = true }
        val bodyPaint = Paint().apply { typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL); textSize = 8f; isAntiAlias = true }
        val pages = lines.flatMap { wrapPdfLine(it, 105) }.chunked(48)
        try {
            pages.forEachIndexed { index, pageLines ->
                val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                val page = document.startPage(info)
                page.canvas.drawText("Family Accounting - Ledger Report", 36f, 32f, titlePaint)
                page.canvas.drawText("Page ${index + 1} of ${pages.size}", 500f, 32f, bodyPaint)
                var y = 62f
                pageLines.forEach { line ->
                    page.canvas.drawText(line, 36f, y, bodyPaint)
                    y += 15f
                }
                document.finishPage(page)
            }
            writeToDocument(uri, "PDF") { output -> document.writeTo(output) }
        } finally {
            document.close()
        }
    }

    fun exportLedgerStatementExcel(
        uri: Uri,
        ledgerName: String,
        periodLabel: String,
        openingBalancePaise: Long,
        rows: List<LedgerStatementExportRow>,
        closingBalancePaise: Long
    ) {
        requireExcelRowCount(rows.size)
        val sheetRows = mutableListOf<List<ExcelCell>>()
        sheetRows.add(listOf(
            textCell("Date"), textCell("Voucher No."), textCell("Particulars"),
            textCell("Dr"), textCell("Cr"), textCell("Running Balance")
        ))
        rows.forEach { row ->
            sheetRows.add(listOf(
                textCell(historyDate(row.date)),
                textCell(row.voucherNumber),
                textCell(row.particulars),
                moneyCell(row.debitPaise),
                moneyCell(row.creditPaise),
                moneyCell(row.runningBalancePaise)
            ))
        }
        writeToDocument(uri, "Excel") { output ->
            writeWorkbook(output, listOf(ReportSheet(name = "Ledger Statement", rows = sheetRows)))
        }
    }

    fun exportLedgerStatementCsv(
        uri: Uri,
        ledgerName: String,
        periodLabel: String,
        openingBalancePaise: Long,
        rows: List<LedgerStatementExportRow>,
        closingBalancePaise: Long
    ) {
        writeToDocument(uri, "CSV") { stream ->
            val writer = java.io.OutputStreamWriter(stream, Charsets.UTF_8)
            LedgerStatementCsvFormatter.writeTo(
                output = writer,
                ledgerName = ledgerName,
                periodLabel = periodLabel,
                openingBalancePaise = openingBalancePaise,
                rows = rows,
                closingBalancePaise = closingBalancePaise
            )
            writer.flush()
        }
    }

    fun exportPdf(
        uri: Uri,
        reports: FinancialReports,
        cashFlow: CashFlowReport?,
        periodLabel: String
    ) {
        require(
            reports.dayBook.size.toLong() + reports.trialBalance.rows.size +
                reports.ledgerRows.size <= MAX_PDF_DETAIL_ROWS
        ) {
            "This PDF is too large to prepare safely on the phone. Apply a date filter or use Excel export."
        }
        val lines = buildPdfLines(
            reports = reports,
            cashFlow = cashFlow,
            periodLabel = periodLabel
        )

        val document = PdfDocument()

        val pageWidth = 595
        val pageHeight = 842
        val leftMargin = 36f
        val lineHeight = 15f
        val topMargin = 65f
        val linesPerPage = 49

        val titlePaint = Paint().apply {
            typeface = Typeface.create(
                Typeface.DEFAULT,
                Typeface.BOLD
            )
            textSize = 16f
            isAntiAlias = true
        }

        val subtitlePaint = Paint().apply {
            typeface = Typeface.create(
                Typeface.DEFAULT,
                Typeface.NORMAL
            )
            textSize = 9f
            isAntiAlias = true
        }

        val bodyPaint = Paint().apply {
            typeface = Typeface.create(
                Typeface.MONOSPACE,
                Typeface.NORMAL
            )
            textSize = 8f
            isAntiAlias = true
        }

        try {
            val pages = lines.chunked(linesPerPage)

            pages.forEachIndexed { pageIndex, pageLines ->
                val pageInfo = PdfDocument.PageInfo.Builder(
                    pageWidth,
                    pageHeight,
                    pageIndex + 1
                ).create()

                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                canvas.drawText(
                    "Family Accounting - Financial Reports",
                    leftMargin,
                    32f,
                    titlePaint
                )

                canvas.drawText(
                    periodLabel,
                    leftMargin,
                    48f,
                    subtitlePaint
                )

                canvas.drawText(
                    "Page ${pageIndex + 1} of ${pages.size}",
                    500f,
                    48f,
                    subtitlePaint
                )

                var y = topMargin

                pageLines.forEach { line ->
                    canvas.drawText(
                        line,
                        leftMargin,
                        y,
                        bodyPaint
                    )
                    y += lineHeight
                }

                document.finishPage(page)
            }

            writeToDocument(uri, "PDF") { output -> document.writeTo(output) }
        } finally {
            document.close()
        }
    }

    fun exportExcel(
        uri: Uri,
        reports: FinancialReports,
        cashFlow: CashFlowReport?,
        periodLabel: String
    ) {
        val sheets = buildExcelSheets(
            reports = reports,
            cashFlow = cashFlow,
            periodLabel = periodLabel
        )

        writeToDocument(uri, "Excel") { output -> writeWorkbook(output, sheets) }
    }

    private fun buildPdfLines(
        reports: FinancialReports,
        cashFlow: CashFlowReport?,
        periodLabel: String
    ): List<String> {
        val result = mutableListOf<String>()

        fun addSection(title: String) {
            result.add("")
            result.add("================================================")
            result.add(title.uppercase(Locale.ROOT))
            result.add("================================================")
        }

        fun addValue(label: String, paise: Long) {
            result.add("$label: ${formatRupees(paise)}")
        }

        addSection("Profit and Loss")
        addValue(
            "Total Income",
            reports.profitLoss.totalIncomePaise
        )
        addValue(
            "Total Expenses",
            reports.profitLoss.totalExpensePaise
        )
        addValue(
            "Net Profit / Loss",
            reports.profitLoss.netProfitPaise
        )

        addSection("Trial Balance")
        result.add(
            "Ledger | Account Type | Closing Debit | Closing Credit"
        )

        reports.trialBalance.rows.forEach { row ->
            result.add(
                "${row.ledgerName} | ${row.accountType} | " +
                    "${formatRupees(row.closingDebitPaise)} | " +
                    formatRupees(row.closingCreditPaise)
            )
        }

        addValue(
            "Total Debit",
            reports.trialBalance.totalDebitPaise
        )
        addValue(
            "Total Credit",
            reports.trialBalance.totalCreditPaise
        )
        result.add(
            "Status: ${
                if (reports.trialBalance.isBalanced) {
                    "Balanced"
                } else {
                    "Not Balanced"
                }
            }"
        )

        addSection("Balance Sheet")
        addValue(
            "Total Assets",
            reports.balanceSheet.totalAssetsPaise
        )
        addValue(
            "Total Liabilities",
            reports.balanceSheet.totalLiabilitiesPaise
        )
        addValue(
            "Owner's Equity",
            reports.balanceSheet.totalEquityPaise
        )
        addValue(
            "Accumulated Profit / Loss",
            reports.balanceSheet.accumulatedProfitPaise
        )
        addValue(
            "Total Liabilities + Equity",
            reports.balanceSheet.totalLiabilitiesAndEquityPaise
        )
        result.add(
            "Status: ${
                if (reports.balanceSheet.isBalanced) {
                    "Balanced"
                } else {
                    "Not Balanced"
                }
            }"
        )

        addSection("Ledger Balances")
        result.add(
            "Ledger | Account Type | Debit Balance | Credit Balance"
        )

        reports.ledgerRows.forEach { row ->
            result.add(
                "${row.ledgerName} | ${row.accountType} | " +
                    "${formatRupees(row.closingDebitPaise)} | " +
                    formatRupees(row.closingCreditPaise)
            )
        }

        addSection("Day Book")
        result.add(
            "Date | Voucher No. | Particulars | Dr | Cr | Running Balance"
        )

        reports.dayBook.forEach { entry ->
            result.add(
                "${formatDate(entry.postingDate)} | " +
                    "${entry.voucherNumber} | " +
                    listOf(entry.ledgerName, entry.particulars, entry.narration).filter { it.isNotBlank() }.joinToString(" • ") + " | " +
                    "${formatRupees(entry.debitAmountPaise)} | " +
                    "${formatRupees(entry.creditAmountPaise)} | " +
                    formatSignedRupees(entry.runningBalancePaise)
            )
        }

        if (cashFlow != null) {
            addSection("Cash Flow Statement")

            addValue(
                "Opening Cash Balance",
                cashFlow.openingCashBalancePaise
            )

            addCashFlowSection(
                result,
                "Operating Activities",
                cashFlow.operating.totalInflowPaise,
                cashFlow.operating.totalOutflowPaise,
                cashFlow.operating.netFlowPaise
            )

            addCashFlowSection(
                result,
                "Investing Activities",
                cashFlow.investing.totalInflowPaise,
                cashFlow.investing.totalOutflowPaise,
                cashFlow.investing.netFlowPaise
            )

            addCashFlowSection(
                result,
                "Financing Activities",
                cashFlow.financing.totalInflowPaise,
                cashFlow.financing.totalOutflowPaise,
                cashFlow.financing.netFlowPaise
            )

            addCashFlowSection(
                result,
                "Unclassified Activities",
                cashFlow.unclassified.totalInflowPaise,
                cashFlow.unclassified.totalOutflowPaise,
                cashFlow.unclassified.netFlowPaise
            )

            addValue(
                "Total Inflow",
                cashFlow.totalInflowPaise
            )
            addValue(
                "Total Outflow",
                cashFlow.totalOutflowPaise
            )
            addValue(
                "Net Cash Movement",
                cashFlow.netCashMovementPaise
            )
            addValue(
                "Closing Cash Balance",
                cashFlow.closingCashBalancePaise
            )

            result.add(
                "Reconciliation: ${
                    if (cashFlow.isReconciled) {
                        "Balanced"
                    } else {
                        "Not Balanced"
                    }
                }"
            )
        }

        return result.flatMap { line ->
            wrapPdfLine(line, 100)
        }.ifEmpty {
            listOf("No financial report data available.")
        }
    }

    private fun addCashFlowSection(
        result: MutableList<String>,
        title: String,
        inflow: Long,
        outflow: Long,
        net: Long
    ) {
        result.add(title)
        result.add("  Inflow: ${formatRupees(inflow)}")
        result.add("  Outflow: ${formatRupees(outflow)}")
        result.add("  Net Movement: ${formatRupees(net)}")
    }

    private fun wrapPdfLine(
        value: String,
        maxLength: Int
    ): List<String> {
        if (value.length <= maxLength) {
            return listOf(value)
        }

        val result = mutableListOf<String>()
        var remaining = value

        while (remaining.length > maxLength) {
            var splitAt = remaining.lastIndexOf(
                ' ',
                maxLength
            )

            if (splitAt <= 0) {
                splitAt = maxLength
            }

            result.add(remaining.substring(0, splitAt))
            remaining = remaining.substring(splitAt).trimStart()
        }

        if (remaining.isNotEmpty()) {
            result.add(remaining)
        }

        return result
    }

    private fun buildExcelSheets(
        reports: FinancialReports,
        cashFlow: CashFlowReport?,
        periodLabel: String
    ): List<ReportSheet> {
        val sheets = mutableListOf<ReportSheet>()

        sheets.add(
            ReportSheet(
                name = "Profit and Loss",
                rows = listOf(
                    listOf(textCell("Report Period"), textCell(periodLabel)),
                    listOf(textCell("Particulars"), textCell("Amount (INR)")),
                    listOf(
                        textCell("Total Income"),
                        moneyCell(reports.profitLoss.totalIncomePaise)
                    ),
                    listOf(
                        textCell("Total Expenses"),
                        moneyCell(reports.profitLoss.totalExpensePaise)
                    ),
                    listOf(
                        textCell("Net Profit / Loss"),
                        moneyCell(reports.profitLoss.netProfitPaise)
                    )
                )
            )
        )

        val trialBalanceRows = mutableListOf<List<ExcelCell>>()
        trialBalanceRows.add(
            listOf(textCell("Report Period"), textCell(periodLabel))
        )
        trialBalanceRows.add(
            listOf(
                textCell("Ledger"),
                textCell("Account Type"),
                textCell("Total Debit (INR)"),
                textCell("Total Credit (INR)"),
                textCell("Closing Debit (INR)"),
                textCell("Closing Credit (INR)")
            )
        )

        reports.trialBalance.rows.forEach { row ->
            trialBalanceRows.add(ledgerCells(row))
        }

        trialBalanceRows.add(
            listOf(
                textCell("TOTAL"),
                textCell(""),
                moneyCell(
                    reports.trialBalance.rows.sumOf {
                        it.totalDebitPaise
                    }
                ),
                moneyCell(
                    reports.trialBalance.rows.sumOf {
                        it.totalCreditPaise
                    }
                ),
                moneyCell(reports.trialBalance.totalDebitPaise),
                moneyCell(reports.trialBalance.totalCreditPaise)
            )
        )

        trialBalanceRows.add(
            listOf(
                textCell("Status"),
                textCell(
                    if (reports.trialBalance.isBalanced) {
                        "Balanced"
                    } else {
                        "Not Balanced"
                    }
                )
            )
        )

        sheets.add(
            ReportSheet(
                name = "Trial Balance",
                rows = trialBalanceRows
            )
        )

        sheets.add(
            ReportSheet(
                name = "Balance Sheet",
                rows = listOf(
                    listOf(textCell("Report Period"), textCell(periodLabel)),
                    listOf(textCell("Particulars"), textCell("Amount (INR)")),
                    listOf(
                        textCell("Total Assets"),
                        moneyCell(reports.balanceSheet.totalAssetsPaise)
                    ),
                    listOf(
                        textCell("Total Liabilities"),
                        moneyCell(reports.balanceSheet.totalLiabilitiesPaise)
                    ),
                    listOf(
                        textCell("Owner's Equity"),
                        moneyCell(reports.balanceSheet.totalEquityPaise)
                    ),
                    listOf(
                        textCell("Accumulated Profit / Loss"),
                        moneyCell(reports.balanceSheet.accumulatedProfitPaise)
                    ),
                    listOf(
                        textCell("Total Liabilities + Equity"),
                        moneyCell(
                            reports.balanceSheet.totalLiabilitiesAndEquityPaise
                        )
                    ),
                    listOf(
                        textCell("Status"),
                        textCell(
                            if (reports.balanceSheet.isBalanced) {
                                "Balanced"
                            } else {
                                "Not Balanced"
                            }
                        )
                    )
                )
            )
        )

        val ledgerRows = mutableListOf<List<ExcelCell>>()
        ledgerRows.add(
            listOf(textCell("Report Period"), textCell(periodLabel))
        )
        ledgerRows.add(
            listOf(
                textCell("Ledger"),
                textCell("Account Type"),
                textCell("Total Debit (INR)"),
                textCell("Total Credit (INR)"),
                textCell("Closing Debit (INR)"),
                textCell("Closing Credit (INR)")
            )
        )

        reports.ledgerRows.forEach { row ->
            ledgerRows.add(ledgerCells(row))
        }

        sheets.add(
            ReportSheet(
                name = "Ledger Balances",
                rows = ledgerRows
            )
        )

        val dayBookRows = mutableListOf<List<ExcelCell>>()
        dayBookRows.add(
            listOf(
                textCell("Date"),
                textCell("Voucher No."),
                textCell("Particulars"),
                textCell("Dr"),
                textCell("Cr"),
                textCell("Running Balance")
            )
        )

        reports.dayBook.forEach { entry ->
            dayBookRows.add(
                listOf(
                    textCell(formatDate(entry.postingDate)),
                    textCell(entry.voucherNumber),
                    textCell(listOf(entry.ledgerName, entry.particulars, entry.narration).filter { it.isNotBlank() }.joinToString(" • ")),
                    moneyCell(entry.debitAmountPaise),
                    moneyCell(entry.creditAmountPaise),
                    moneyCell(entry.runningBalancePaise)
                )
            )
        }

        sheets.add(
            ReportSheet(
                name = "Day Book",
                rows = dayBookRows
            )
        )

        if (cashFlow != null) {
            sheets.add(
                buildCashFlowSheet(cashFlow, periodLabel)
            )
        }

        return sheets
    }

    private fun buildCashFlowSheet(
        cashFlow: CashFlowReport,
        periodLabel: String
    ): ReportSheet {
        val rows = mutableListOf<List<ExcelCell>>()

        rows.add(
            listOf(textCell("Report Period"), textCell(periodLabel))
        )
        rows.add(
            listOf(
                textCell("Particulars"),
                textCell("Inflow (INR)"),
                textCell("Outflow (INR)"),
                textCell("Net Movement (INR)")
            )
        )

        rows.add(
            listOf(
                textCell("Opening Cash Balance"),
                moneyCell(cashFlow.openingCashBalancePaise)
            )
        )

        fun addSection(
            title: String,
            inflow: Long,
            outflow: Long,
            net: Long
        ) {
            rows.add(
                listOf(
                    textCell(title),
                    moneyCell(inflow),
                    moneyCell(outflow),
                    moneyCell(net)
                )
            )
        }

        addSection(
            "Operating Activities",
            cashFlow.operating.totalInflowPaise,
            cashFlow.operating.totalOutflowPaise,
            cashFlow.operating.netFlowPaise
        )

        addSection(
            "Investing Activities",
            cashFlow.investing.totalInflowPaise,
            cashFlow.investing.totalOutflowPaise,
            cashFlow.investing.netFlowPaise
        )

        addSection(
            "Financing Activities",
            cashFlow.financing.totalInflowPaise,
            cashFlow.financing.totalOutflowPaise,
            cashFlow.financing.netFlowPaise
        )

        addSection(
            "Unclassified Activities",
            cashFlow.unclassified.totalInflowPaise,
            cashFlow.unclassified.totalOutflowPaise,
            cashFlow.unclassified.netFlowPaise
        )

        rows.add(
            listOf(
                textCell("Total"),
                moneyCell(cashFlow.totalInflowPaise),
                moneyCell(cashFlow.totalOutflowPaise),
                moneyCell(cashFlow.netCashMovementPaise)
            )
        )

        rows.add(
            listOf(
                textCell("Closing Cash Balance"),
                moneyCell(cashFlow.closingCashBalancePaise)
            )
        )

        rows.add(
            listOf(
                textCell("Reconciliation"),
                textCell(
                    if (cashFlow.isReconciled) {
                        "Balanced"
                    } else {
                        "Not Balanced"
                    }
                )
            )
        )

        return ReportSheet(
            name = "Cash Flow",
            rows = rows
        )
    }

    private fun ledgerCells(
        row: LedgerReportRow
    ): List<ExcelCell> {
        return listOf(
            textCell(row.ledgerName),
            textCell(row.accountType),
            moneyCell(row.totalDebitPaise),
            moneyCell(row.totalCreditPaise),
            moneyCell(row.closingDebitPaise),
            moneyCell(row.closingCreditPaise)
        )
    }

    private fun textCell(value: String): ExcelCell {
        return ExcelCell(value = value)
    }

    private fun moneyCell(paise: Long): ExcelCell {
        return ExcelCell(
            value = exactRupeesFromPaise(paise),
            numeric = true,
            currency = true
        )
    }

    private fun formatSignedRupees(paise: Long): String {
        if (paise == 0L) return "₹0.00"
        val side = if (paise > 0L) "Dr" else "Cr"
        val absolute = if (paise == Long.MIN_VALUE) {
            throw ArithmeticException("Balance amount is too large.")
        } else {
            kotlin.math.abs(paise)
        }
        return "${formatRupees(absolute)} $side"
    }

    private fun formatRupees(paise: Long): String {
        val formatter = java.text.DecimalFormat(
            "#,##0.00",
            java.text.DecimalFormatSymbols.getInstance(Locale.US)
        )
        return "₹" + formatter.format(BigDecimal.valueOf(paise, 2))
    }

    private fun formatDate(timestamp: Long): String = financialReportExportDate(timestamp)

    /**
     * All user-facing exports go through one SAF writer. Truncate any existing
     * destination, close the document stream before reporting success, and
     * reject providers that silently accept a write without storing bytes.
     */
    private fun writeToDocument(uri: Uri, format: String, write: (OutputStream) -> Unit) {
        val destination = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IllegalStateException("Android could not open the selected $format file for writing.")
        val counted = CountingOutputStream(destination)
        try {
            counted.use { output ->
                write(output)
            }
        } catch (exception: Exception) {
            throw IllegalStateException(
                "Unable to write the $format file. Please choose a writable folder and try again. ${exception.message.orEmpty()}",
                exception
            )
        }
        if (counted.bytesWritten <= 0L) {
            throw IllegalStateException("The $format export produced an empty file. No data was saved; please try again.")
        }
    }

    private class NonClosingOutputStream(output: OutputStream) : java.io.FilterOutputStream(output) {
        override fun close() {
            flush()
        }
    }

    private class CountingOutputStream(output: OutputStream) : java.io.FilterOutputStream(output) {
        var bytesWritten: Long = 0L
            private set

        override fun write(value: Int) {
            out.write(value)
            bytesWritten++
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            out.write(buffer, offset, length)
            bytesWritten += length.toLong()
        }
    }
    private fun writeWorkbook(
        output: OutputStream,
        sheets: List<ReportSheet>
    ) {
        ZipOutputStream(NonClosingOutputStream(output)).use { zip ->
            addZipEntry(
                zip,
                "[Content_Types].xml",
                contentTypesXml(sheets.size)
            )

            addZipEntry(
                zip,
                "_rels/.rels",
                rootRelationshipsXml()
            )

            addZipEntry(
                zip,
                "xl/workbook.xml",
                workbookXml(sheets)
            )

            addZipEntry(
                zip,
                "xl/_rels/workbook.xml.rels",
                workbookRelationshipsXml(sheets.size)
            )

            addZipEntry(
                zip,
                "xl/styles.xml",
                stylesXml()
            )

            require(sheets.isNotEmpty()) { "There are no report sheets to export." }
            require(sheets.all { it.rows.size.toLong() <= MAX_EXCEL_ROWS }) {
                "A report exceeds Excel's row limit. Apply a date filter and export a smaller period."
            }
            require(sheets.all { it.rows.all { row -> row.size <= MAX_EXCEL_COLUMNS } }) {
                "A report exceeds Excel's column limit."
            }
            sheets.forEachIndexed { index, sheet ->
                writeWorksheetEntry(zip, "xl/worksheets/sheet${index + 1}.xml", sheet)
            }
        }
    }

    private fun addZipEntry(
        zip: ZipOutputStream,
        name: String,
        content: String
    ) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun contentTypesXml(sheetCount: Int): String {
        val sheetOverrides = (1..sheetCount).joinToString("") {
            """<Override PartName="/xl/worksheets/sheet$it.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
        }

        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
              <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
              $sheetOverrides
            </Types>
        """.trimIndent()
    }

    private fun rootRelationshipsXml(): String {
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>
        """.trimIndent()
    }

    private fun workbookXml(sheets: List<ReportSheet>): String {
        val sheetXml = sheets.mapIndexed { index, sheet ->
            """<sheet name="${xmlEscape(sheet.name)}" sheetId="${index + 1}" r:id="rId${index + 1}"/>"""
        }.joinToString("")

        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets>$sheetXml</sheets>
            </workbook>
        """.trimIndent()
    }

    private fun workbookRelationshipsXml(sheetCount: Int): String {
        val relationships = (1..sheetCount).joinToString("") {
            """<Relationship Id="rId$it" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$it.xml"/>"""
        }

        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              $relationships
              <Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
            </Relationships>
        """.trimIndent()
    }

    private fun stylesXml(): String {
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <numFmts count="1">
                <numFmt numFmtId="164" formatCode="&quot;₹&quot;#,##0.00;[Red]-&quot;₹&quot;#,##0.00"/>
              </numFmts>
              <fonts count="2">
                <font><sz val="11"/><name val="Calibri"/></font>
                <font><b/><sz val="11"/><name val="Calibri"/></font>
              </fonts>
              <fills count="2">
                <fill><patternFill patternType="none"/></fill>
                <fill><patternFill patternType="gray125"/></fill>
              </fills>
              <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
              <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
              <cellXfs count="2">
                <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                <xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
              </cellXfs>
              <cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
            </styleSheet>
        """.trimIndent()
    }

    /**
     * Stream worksheet XML directly into the ZIP entry. Materializing one
     * enormous XML String for every report duplicated large ledgers in memory
     * and could cause Android to terminate the app during export.
     */
    private fun writeWorksheetEntry(
        zip: ZipOutputStream,
        entryName: String,
        sheet: ReportSheet
    ) {
        zip.putNextEntry(ZipEntry(entryName))
        val writer = java.io.OutputStreamWriter(zip, Charsets.UTF_8)
        writer.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        writer.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>")
        sheet.rows.forEachIndexed { rowIndex, row ->
            writer.append("<row r=\"").append((rowIndex + 1).toString()).append("\">")
            row.forEachIndexed { columnIndex, cell ->
                val reference = columnName(columnIndex + 1) + (rowIndex + 1)
                if (cell.numeric) {
                    writer.append("<c r=\"").append(reference).append("\"")
                    if (cell.currency) writer.append(" s=\"1\"")
                    writer.append("><v>").append(xmlEscape(cell.value)).append("</v></c>")
                } else {
                    writer.append("<c r=\"").append(reference)
                        .append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        .append(xmlEscape(cell.value))
                        .append("</t></is></c>")
                }
            }
            writer.append("</row>")
        }
        writer.append("</sheetData></worksheet>")
        writer.flush()
        zip.closeEntry()
    }

    private fun requireExcelRowCount(detailRows: Int) {
        require(detailRows.toLong() + 1L <= MAX_EXCEL_ROWS) {
            "This history has too many rows for one Excel sheet. Apply a date filter and export a smaller period."
        }
    }

    private companion object {
        const val MAX_EXCEL_ROWS = 1_048_576L
        const val MAX_EXCEL_COLUMNS = 16_384
        const val MAX_PDF_DETAIL_ROWS = 10_000L
    }
    private fun columnName(columnNumber: Int): String {
        var number = columnNumber
        val result = StringBuilder()

        while (number > 0) {
            val remainder = (number - 1) % 26
            result.insert(0, ('A'.code + remainder).toChar())
            number = (number - 1) / 26
        }

        return result.toString()
    }

    private fun xmlEscape(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
            .filter { character ->
                character == '\t' ||
                    character == '\n' ||
                    character == '\r' ||
                    character.code >= 0x20
            }
    }
}
