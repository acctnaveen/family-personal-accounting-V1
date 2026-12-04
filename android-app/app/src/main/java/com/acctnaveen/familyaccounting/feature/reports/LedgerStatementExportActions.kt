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

    fun export(uri: Uri?, pdf: Boolean) {
        if (uri == null) return
        message = null
        error = null
        exporting = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (pdf) {
                        service.exportLedgerStatementPdf(uri, ledgerName, periodLabel, openingBalancePaise, rows, closingBalancePaise)
                    } else {
                        service.exportLedgerStatementExcel(uri, ledgerName, periodLabel, openingBalancePaise, rows, closingBalancePaise)
                    }
                }
                message = if (pdf) "Ledger PDF saved." else "Ledger Excel file saved."
            } catch (exception: Exception) {
                error = exception.message ?: "Unable to export this ledger report."
            } finally {
                exporting = false
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        export(it, true)
    }
    val excelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) {
        export(it, false)
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { pdfLauncher.launch(safeName("pdf")) }, enabled = !exporting, modifier = Modifier.weight(1f)) {
            Text("Export PDF")
        }
        OutlinedButton(onClick = { excelLauncher.launch(safeName("xlsx")) }, enabled = !exporting, modifier = Modifier.weight(1f)) {
            Text("Export Excel")
        }
    }
    if (exporting) Text("Preparing ledger export...")
    message?.let { Text(it) }
    error?.let { Text(it) }
}
