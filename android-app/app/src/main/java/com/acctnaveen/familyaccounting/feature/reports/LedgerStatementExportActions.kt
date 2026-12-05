package com.acctnaveen.familyaccounting.feature.reports

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    fun safeName(extension: String): String {
        val ledger = ledgerName.replace(Regex("[^A-Za-z0-9-]+"), "-").trim('-').ifBlank { "Ledger" }
        return "$ledger-Statement.$extension"
    }

    fun export(uri: Uri?, format: String) {
        if (uri == null) return
        message = null
        error = null
        exporting = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    when (format) {
                        "pdf" -> service.exportLedgerStatementPdf(uri, ledgerName, periodLabel, openingBalancePaise, rows, closingBalancePaise)
                        "csv" -> service.exportLedgerStatementCsv(uri, ledgerName, periodLabel, openingBalancePaise, rows, closingBalancePaise)
                        else -> service.exportLedgerStatementExcel(uri, ledgerName, periodLabel, openingBalancePaise, rows, closingBalancePaise)
                    }
                }
                message = when (format) {
                    "pdf" -> "Ledger PDF saved."
                    "csv" -> "Ledger CSV saved."
                    else -> "Ledger Excel file saved."
                }
            } catch (exception: Exception) {
                error = exception.message ?: "Unable to export this ledger report."
            } finally {
                exporting = false
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        export(it, "pdf")
    }
    val excelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) {
        export(it, "excel")
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        export(it, "csv")
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { pdfLauncher.launch(safeName("pdf")) }, enabled = !exporting, modifier = Modifier.weight(1f)) {
            Text("PDF")
        }
        OutlinedButton(onClick = { excelLauncher.launch(safeName("xlsx")) }, enabled = !exporting, modifier = Modifier.weight(1f)) {
            Text("Excel")
        }
        OutlinedButton(onClick = { csvLauncher.launch(safeName("csv")) }, enabled = !exporting, modifier = Modifier.weight(1f)) {
            Text("CSV")
        }
    }
    if (exporting) Text("Preparing ledger export...")
    message?.let { Text(it) }
    error?.let { Text(it) }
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

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            exporting = true
            message = null
            error = null
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        service.exportStandardHistoryExcel(uri, reportTitle, rows)
                    }
                    message = "Excel export saved."
                } catch (exception: Exception) {
                    error = exception.message ?: "Unable to export this history."
                } finally {
                    exporting = false
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = {
                val safeName = reportTitle.replace(Regex("[^A-Za-z0-9-]+"), "-")
                    .trim('-').ifBlank { "History" }
                launcher.launch("$safeName.xlsx")
            },
            enabled = !exporting,
            modifier = Modifier.weight(1f)
        ) {
            Text(if (exporting) "Preparing Excel..." else "Export Excel")
        }
    }
    message?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.primary) }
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

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            exporting = true
            message = null
            error = null
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        service.exportReportTableExcel(
                            uri = uri,
                            reportTitle = reportTitle,
                            headers = headers,
                            rows = rows,
                            numericColumns = numericColumns,
                            currencyColumns = currencyColumns
                        )
                    }
                    message = "Excel export saved."
                } catch (exception: Exception) {
                    error = exception.message ?: "Unable to export this report."
                } finally {
                    exporting = false
                }
            }
        }
    }

    OutlinedButton(
        onClick = {
            val safeName = reportTitle.replace(Regex("[^A-Za-z0-9-]+"), "-")
                .trim('-').ifBlank { "Report" }
            launcher.launch("$safeName.xlsx")
        },
        enabled = !exporting
    ) {
        Text(if (exporting) "Preparing Excel..." else "Export Excel")
    }
    message?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.primary) }
    error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
}
