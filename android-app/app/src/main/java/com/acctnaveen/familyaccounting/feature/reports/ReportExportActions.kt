package com.acctnaveen.familyaccounting.feature.reports

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.acctnaveen.familyaccounting.domain.accounting.CashFlowReport
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReports
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val EXCEL_MIME =
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
private const val PDF_MIME = "application/pdf"

@Composable
internal fun ExportFileActions(
    uri: Uri?,
    mimeType: String,
    fileName: String,
    message: String?
) {
    val context = LocalContext.current
    if (uri != null) {
        Text(
            text = "${message.orEmpty()} Saved in ${ExportFileManager.FOLDER_LABEL}.",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                runCatching { ExportFileManager.open(context, uri, mimeType) }
                    .onFailure { exception ->
                        AppCrashDiagnostics.record(context, "Open exported file", exception)
                    }
            }) { Text("Open") }
            Button(onClick = {
                runCatching { ExportFileManager.share(context, uri, mimeType, fileName) }
                    .onFailure { exception ->
                        AppCrashDiagnostics.record(context, "Share exported file", exception)
                    }
            }) { Text("Share") }
        }
    } else if (message != null) {
        Text(message, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun ReportExportActions(
    reports: FinancialReports,
    cashFlow: CashFlowReport?,
    periodLabel: String,
    isBusy: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportService = remember(context) {
        FinancialReportExportService(context.applicationContext)
    }
    var isExporting by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var exportedUri by remember { mutableStateOf<Uri?>(null) }
    var exportedMime by remember { mutableStateOf(PDF_MIME) }
    var exportedName by remember { mutableStateOf("") }

    fun safeFileName(): String = periodLabel
        .replace(Regex("[^A-Za-z0-9-]+"), "-")
        .trim('-')
        .ifBlank { "All-Dates" }

    fun performExport(isPdf: Boolean) {
        exportMessage = null
        exportError = null
        exportedUri = null
        isExporting = true
        val fileName = "Financial-Reports-${safeFileName()}.${if (isPdf) "pdf" else "xlsx"}"
        val mimeType = if (isPdf) PDF_MIME else EXCEL_MIME
        scope.launch {
            try {
                val uri = withContext(Dispatchers.IO) {
                    val destination = ExportFileManager.createDestination(
                        context, fileName, mimeType
                    )
                    try {
                        if (isPdf) {
                            exportService.exportPdf(destination, reports, cashFlow, periodLabel)
                        } else {
                            exportService.exportExcel(destination, reports, cashFlow, periodLabel)
                        }
                        ExportFileManager.publish(context, destination)
                        destination
                    } catch (exception: Exception) {
                        ExportFileManager.delete(context, destination)
                        throw exception
                    }
                }
                exportedUri = uri
                exportedMime = mimeType
                exportedName = fileName
                exportMessage = if (isPdf) "PDF report exported." else "Excel report exported."
                if (cashFlow == null) {
                    exportMessage += " Cash Flow sheet was omitted because it was unavailable."
                }
                runCatching { ExportFileManager.open(context, uri, mimeType) }
                    .onFailure { exception ->
                        AppCrashDiagnostics.record(context, "Auto-open financial report export", exception)
                    }
            } catch (exception: Exception) {
                exportError = exception.message ?: "Unable to export the report."
            } finally {
                isExporting = false
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Export Financial Reports", style = MaterialTheme.typography.titleLarge)
            Text("Selected period: $periodLabel", style = MaterialTheme.typography.bodyMedium)
            Text(
                "Files are saved automatically in Downloads/Family Accounting, then opened. You can share the same file from here.",
                style = MaterialTheme.typography.bodySmall
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { performExport(true) },
                    enabled = !isBusy && !isExporting,
                    modifier = Modifier.weight(1f)
                ) { Text("Export PDF") }
                OutlinedButton(
                    onClick = { performExport(false) },
                    enabled = !isBusy && !isExporting,
                    modifier = Modifier.weight(1f)
                ) { Text("Export Excel") }
            }
            if (isExporting) {
                CircularProgressIndicator()
                Text("Preparing your report...")
            }
            ExportFileActions(exportedUri, exportedMime, exportedName, exportMessage)
            exportError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            if (isBusy) {
                Text("Please wait until report calculations finish.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
