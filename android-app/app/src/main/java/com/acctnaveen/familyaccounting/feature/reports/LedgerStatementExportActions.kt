package com.acctnaveen.familyaccounting.feature.reports

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.core.diagnostics.AppCrashDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LEDGER_EXCEL_MIME =
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
private const val LEDGER_PDF_MIME = "application/pdf"
private const val LEDGER_CSV_MIME = "text/csv"

@Composable
fun LedgerStatementExportActions(
    ledgerName: String,
    periodLabel: String,
    openingBalancePaise: Long,
    rows: List<LedgerStatementExportRow>,
    closingBalancePaise: Long
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val service = remember(context) { FinancialReportExportService(context.applicationContext) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var exportedUri by remember { mutableStateOf<Uri?>(null) }
    var exportedMime by remember { mutableStateOf(LEDGER_EXCEL_MIME) }
    var exportedName by remember { mutableStateOf("") }

    fun safeName(extension: String): String {
        val ledger = ledgerName.replace(Regex("[^A-Za-z0-9-]+"), "-")
            .trim('-').ifBlank { "Ledger" }
        return "$ledger-Statement.$extension"
    }

    fun export(format: String) {
        message = null
        error = null
        exportedUri = null
        exporting = true
        val mime = when (format) {
            "pdf" -> LEDGER_PDF_MIME
            "csv" -> LEDGER_CSV_MIME
            else -> LEDGER_EXCEL_MIME
        }
        val fileName = safeName(format)
        scope.launch {
            try {
                val uri = withContext(Dispatchers.IO) {
                    val destination = ExportFileManager.createDestination(context, fileName, mime)
                    try {
                        when (format) {
                            "pdf" -> service.exportLedgerStatementPdf(
                                destination, ledgerName, periodLabel,
                                openingBalancePaise, rows, closingBalancePaise
                            )
                            "csv" -> service.exportLedgerStatementCsv(
                                destination, ledgerName, periodLabel,
                                openingBalancePaise, rows, closingBalancePaise
                            )
                            else -> service.exportLedgerStatementExcel(
                                destination, ledgerName, periodLabel,
                                openingBalancePaise, rows, closingBalancePaise
                            )
                        }
                        ExportFileManager.publish(context, destination)
                        destination
                    } catch (exception: Exception) {
                        ExportFileManager.delete(context, destination)
                        throw exception
                    }
                }
                exportedUri = uri
                exportedMime = mime
                exportedName = fileName
                message = "Ledger ${format.uppercase()} export saved."
                runCatching { ExportFileManager.open(context, uri, mime) }
                    .onFailure { exception ->
                        AppCrashDiagnostics.record(context, "Auto-open ledger export", exception)
                    }
            } catch (exception: Exception) {
                error = exception.message ?: "Unable to export this ledger report."
            } finally {
                exporting = false
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { export("pdf") }, enabled = !exporting, modifier = Modifier.weight(1f)) {
            Text("PDF")
        }
        OutlinedButton(onClick = { export("xlsx") }, enabled = !exporting, modifier = Modifier.weight(1f)) {
            Text("Excel")
        }
        OutlinedButton(onClick = { export("csv") }, enabled = !exporting, modifier = Modifier.weight(1f)) {
            Text("CSV")
        }
    }
    if (exporting) Text("Preparing ledger export...")
    ExportFileActions(exportedUri, exportedMime, exportedName, message)
    error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
}

/** Excel export action shared by voucher, journal and report transaction histories. */
@Composable
fun StandardHistoryExcelExportActions(
    reportTitle: String,
    rows: List<StandardLedgerHistoryRow>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val service = remember(context) { FinancialReportExportService(context.applicationContext) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var exportedUri by remember { mutableStateOf<Uri?>(null) }
    val fileName = reportTitle.replace(Regex("[^A-Za-z0-9-]+"), "-")
        .trim('-').ifBlank { "History" } + ".xlsx"

    fun export() {
        exporting = true
        message = null
        error = null
        exportedUri = null
        scope.launch {
            try {
                val uri = withContext(Dispatchers.IO) {
                    val destination = ExportFileManager.createDestination(context, fileName, LEDGER_EXCEL_MIME)
                    try {
                        service.exportStandardHistoryExcel(destination, reportTitle, rows)
                        ExportFileManager.publish(context, destination)
                        destination
                    } catch (exception: Exception) {
                        ExportFileManager.delete(context, destination)
                        throw exception
                    }
                }
                exportedUri = uri
                message = "Excel export saved."
                runCatching { ExportFileManager.open(context, uri, LEDGER_EXCEL_MIME) }
                    .onFailure { exception ->
                        AppCrashDiagnostics.record(context, "Auto-open transaction history export", exception)
                    }
            } catch (exception: Exception) {
                error = exception.message ?: "Unable to export this history."
            } finally {
                exporting = false
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { export() }, enabled = !exporting, modifier = Modifier.weight(1f)) {
            Text(if (exporting) "Preparing Excel..." else "Export Excel")
        }
    }
    ExportFileActions(exportedUri, LEDGER_EXCEL_MIME, fileName, message)
    error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
}

/** Excel action for summary reports whose rows are not journal transactions. */
@Composable
fun ReportTableExcelExportActions(
    reportTitle: String,
    headers: List<String>,
    rows: List<List<String>>,
    numericColumns: Set<Int> = emptySet(),
    currencyColumns: Set<Int> = emptySet()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val service = remember(context) { FinancialReportExportService(context.applicationContext) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var exportedUri by remember { mutableStateOf<Uri?>(null) }
    val fileName = reportTitle.replace(Regex("[^A-Za-z0-9-]+"), "-")
        .trim('-').ifBlank { "Report" } + ".xlsx"

    fun export() {
        exporting = true
        message = null
        error = null
        exportedUri = null
        scope.launch {
            try {
                val uri = withContext(Dispatchers.IO) {
                    val destination = ExportFileManager.createDestination(context, fileName, LEDGER_EXCEL_MIME)
                    try {
                        service.exportReportTableExcel(
                            destination, reportTitle, headers, rows, numericColumns, currencyColumns
                        )
                        ExportFileManager.publish(context, destination)
                        destination
                    } catch (exception: Exception) {
                        ExportFileManager.delete(context, destination)
                        throw exception
                    }
                }
                exportedUri = uri
                message = "Excel export saved."
                runCatching { ExportFileManager.open(context, uri, LEDGER_EXCEL_MIME) }
                    .onFailure { exception ->
                        AppCrashDiagnostics.record(context, "Auto-open report table export", exception)
                    }
            } catch (exception: Exception) {
                error = exception.message ?: "Unable to export this report."
            } finally {
                exporting = false
            }
        }
    }

    OutlinedButton(onClick = { export() }, enabled = !exporting) {
        Text(if (exporting) "Preparing Excel..." else "Export Excel")
    }
    ExportFileActions(exportedUri, LEDGER_EXCEL_MIME, fileName, message)
    error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
}
