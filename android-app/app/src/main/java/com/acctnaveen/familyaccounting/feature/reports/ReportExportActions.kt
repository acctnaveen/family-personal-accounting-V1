
package com.acctnaveen.familyaccounting.feature.reports

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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

    var isExporting by remember {
        mutableStateOf(false)
    }

    var exportMessage by remember {
        mutableStateOf<String?>(null)
    }

    var exportError by remember {
        mutableStateOf<String?>(null)
    }

    fun safeFileName(): String {
        return periodLabel
            .replace(Regex("[^A-Za-z0-9-]+"), "-")
            .trim('-')
            .ifBlank { "All-Dates" }
    }

    fun performExport(
        uri: Uri?,
        isPdf: Boolean
    ) {
        if (uri == null) {
            exportMessage = "Export cancelled."
            return
        }

        exportMessage = null
        exportError = null
        isExporting = true

        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (isPdf) {
                        exportService.exportPdf(
                            uri = uri,
                            reports = reports,
                            cashFlow = cashFlow,
                            periodLabel = periodLabel
                        )
                    } else {
                        exportService.exportExcel(
                            uri = uri,
                            reports = reports,
                            cashFlow = cashFlow,
                            periodLabel = periodLabel
                        )
                    }
                }

                exportMessage = if (isPdf) {
                    "PDF report saved successfully."
                } else {
                    "Excel report saved successfully."
                }

                if (cashFlow == null) {
                    exportMessage =
                        exportMessage +
                            " Cash Flow sheet was omitted because it was unavailable."
                }
            } catch (exception: Exception) {
                exportError = exception.message
                    ?: "Unable to export the report."
            } finally {
                isExporting = false
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        AppCrashDiagnostics.recordEvent(context, "Financial Reports PDF picker returned: ${if (uri == null) "cancelled" else "URI received"}")
        performExport(uri, true)
    }

    val excelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        AppCrashDiagnostics.recordEvent(context, "Financial Reports Excel picker returned: ${if (uri == null) "cancelled" else "URI received"}")
        performExport(uri, false)
    }

    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Export Financial Reports",
                style = MaterialTheme.typography.titleLarge
            )

            Text(
                text = "Selected period: $periodLabel",
                style = MaterialTheme.typography.bodyMedium
            )

            Text(
                text = "Save your reports as a printable PDF or an " +
                    "Excel workbook containing separate report sheets.",
                style = MaterialTheme.typography.bodySmall
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        exportMessage = null
                        exportError = null
                        AppCrashDiagnostics.recordEvent(context, "Financial Reports PDF picker launch requested")
                        runCatching {
                            pdfLauncher.launch("Financial-Reports-${safeFileName()}.pdf")
                        }.onFailure { exception ->
                            AppCrashDiagnostics.record(context, "Financial Reports PDF save-picker launch", exception)
                            exportError = exception.message ?: "Android could not open the PDF save screen."
                        }
                    },
                    enabled = !isBusy && !isExporting,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Export PDF")
                }

                OutlinedButton(
                    onClick = {
                        exportMessage = null
                        exportError = null
                        AppCrashDiagnostics.recordEvent(context, "Financial Reports Excel picker launch requested")
                        runCatching {
                            excelLauncher.launch(
                                "Financial-Reports-${safeFileName()}.xlsx"
                            )
                        }.onFailure { exception ->
                            AppCrashDiagnostics.record(context, "Financial Reports Excel save-picker launch", exception)
                            exportError = exception.message
                                ?: "Android could not open the Save file screen. Check that a Files app is enabled."
                        }
                    },
                    enabled = !isBusy && !isExporting,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Export Excel")
                }
            }

            if (isExporting) {
                CircularProgressIndicator()
                Text("Preparing your report...")
            }

            if (exportMessage != null) {
                Text(
                    text = exportMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (exportError != null) {
                Text(
                    text = exportError.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (isBusy) {
                Text(
                    text = "Please wait until report calculations finish.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
