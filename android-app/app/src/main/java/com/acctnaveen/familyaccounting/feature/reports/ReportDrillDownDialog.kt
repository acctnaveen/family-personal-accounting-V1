package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.VoucherCorrectionService
import com.acctnaveen.familyaccounting.data.repository.ValidatedReportSnapshotRepository
import com.acctnaveen.familyaccounting.feature.reports.StandardLedgerHistoryRow
import com.acctnaveen.familyaccounting.feature.reports.StandardLedgerHistoryTable
import com.acctnaveen.familyaccounting.feature.reports.StandardHistoryExcelExportActions
import com.acctnaveen.familyaccounting.data.repository.ValidatedReportDrillDownRow as DrillDownVoucher
import com.acctnaveen.familyaccounting.data.repository.ValidatedReportDrillDownLine as DrillDownLine
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ReportDrillDownRequest(
    val title: String,
    val ledgerIds: Set<String>,
    val fromDateInclusive: Long? = null,
    val toDateInclusive: Long? = null,
    val entryIds: Set<String>? = null,
    val helperText: String? = null,
    val voucherIds: Set<String>? = null,
    val excludeYearEndClose: Boolean = false
)

@Composable
fun ReportDrillDownDialog(
    request: ReportDrillDownRequest,
    onDismiss: () -> Unit,
    onDataChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val correctionService = remember { VoucherCorrectionService() }
    var rows by remember(request) { mutableStateOf<List<DrillDownVoucher>>(emptyList()) }
    var integrityIssueCount by remember(request) { mutableStateOf(0) }
    var loading by remember(request) { mutableStateOf(true) }
    var error by remember(request) { mutableStateOf<String?>(null) }
    var pendingEdit by remember { mutableStateOf<DrillDownVoucher?>(null) }
    var selectedVoucherId by remember { mutableStateOf<String?>(null) }
    var editingVoucherId by remember { mutableStateOf<String?>(null) }
    var editNarration by remember { mutableStateOf("") }
    var editLines by remember { mutableStateOf<List<CorrectionLineDraft>>(emptyList()) }
    var availableLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var openLedgerMenuIndex by remember { mutableStateOf<Int?>(null) }
    var workingVoucherId by remember { mutableStateOf<String?>(null) }
    var isCorrecting by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    val historyRows = remember(rows, request) {
        rows.flatMap { voucherRow ->
            // Ledger-scoped reports display only the ledger(s) that produced
            // the summary value. Explicit voucher/entry drill-downs continue
            // to show every journal line so the complete double entry is visible.
            val visibleLines = if (request.ledgerIds.isNotEmpty() &&
                request.entryIds == null && request.voucherIds == null
            ) {
                voucherRow.allLines.filter { it.ledgerId in request.ledgerIds }
            } else {
                voucherRow.allLines
            }
            visibleLines.map { line ->
                StandardLedgerHistoryRow(
                    id = line.lineId,
                    voucherId = line.voucherId,
                    date = line.postingDate,
                    voucherNo = line.voucherNumber,
                    particulars = line.particulars,
                    debitPaise = line.debitPaise,
                    creditPaise = line.creditPaise,
                    runningBalancePaise = line.runningBalancePaise,
                    postingSequence = line.postingSequence ?: Long.MIN_VALUE
                )
            }
        }.sortedWith(compareByDescending<StandardLedgerHistoryRow> { it.date }.thenByDescending { it.postingSequence }.thenByDescending { it.id })
    }

    LaunchedEffect(pendingEdit?.voucher?.voucherId) {
        availableLedgers = if (pendingEdit == null) emptyList() else withContext(Dispatchers.IO) {
            ValidatedReportSnapshotRepository(context).getActivePostableLedgers()
        }
    }

    LaunchedEffect(request, reloadKey) {
        loading = true
        error = null
        try {
            val result = ValidatedReportSnapshotRepository(context).getDrillDownRows(
                fromDateInclusive = request.fromDateInclusive,
                toDateInclusive = request.toDateInclusive,
                entryIds = request.entryIds,
                voucherIds = request.voucherIds,
                ledgerIds = request.ledgerIds,
                excludeYearEndClose = request.excludeYearEndClose
            )
            rows = result.rows
            integrityIssueCount = result.integrityIssueCount
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to load transaction details."
        } finally {
            loading = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(request.title, style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                androidx.compose.material3.HorizontalDivider()
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        request.helperText ?: "Transactions contributing to this report value. Open a voucher below to review its complete debit and credit lines.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    resultMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    if (integrityIssueCount > 0) {
                        Text(
                            "$integrityIssueCount invalid or incomplete journal record(s) were excluded from these details. Review Accounting Data Integrity in Settings.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (loading) {
                        CircularProgressIndicator()
                        Text("Loading transaction details...")
                    } else if (error != null) {
                        Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    } else if (rows.isEmpty()) {
                        Text("No posted transactions found for this value and reporting period.")
                    } else {
                        Text("Transaction details use the standard ledger columns. Select a row to open the voucher correction workflow where correction is allowed.", style = MaterialTheme.typography.bodySmall)
                        StandardHistoryExcelExportActions(request.title, historyRows)
                        StandardLedgerHistoryTable(
                            rows = historyRows,
                            maxHeight = 520.dp,
                            onRowClick = { historyRow -> selectedVoucherId = historyRow.voucherId }
                        )
                    }
                }
            }
        }
    }

    selectedVoucherId?.let { voucherId ->
        PostedVoucherDetailDialog(
            voucherId = voucherId,
            onDismiss = { selectedVoucherId = null },
            onEditRequested = {
                editingVoucherId = voucherId
                selectedVoucherId = null
            }
        )
    }

    editingVoucherId?.let { voucherId ->
        VoucherCorrectionDialog(
            voucherId = voucherId,
            onDismiss = { editingVoucherId = null },
            onCorrected = { message ->
                resultMessage = message
                editingVoucherId = null
                onDataChanged()
                reloadKey++
            }
        )
    }

    pendingEdit?.let { row ->
        AlertDialog(
            onDismissRequest = { if (!isCorrecting) pendingEdit = null },
            title = { Text("Edit ${row.voucher.voucherNumber}") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Saving creates a reversal and a corrected replacement atomically. The original voucher remains in the audit trail.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = editNarration,
                        onValueChange = { editNarration = it },
                        label = { Text("Narration") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    editLines.forEachIndexed { index, line ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Journal line ${index + 1}", style = MaterialTheme.typography.labelLarge)
                                OutlinedButton(
                                    onClick = { openLedgerMenuIndex = index },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(availableLedgers.firstOrNull { it.ledgerId == line.ledgerId }?.let {
                                        "${it.ledgerName} • ${it.ledgerCode}"
                                    } ?: "Select account")
                                }
                                DropdownMenu(
                                    expanded = openLedgerMenuIndex == index,
                                    onDismissRequest = { openLedgerMenuIndex = null }
                                ) {
                                    availableLedgers.forEach { ledger ->
                                        DropdownMenuItem(
                                            text = { Text("${ledger.ledgerName} • ${ledger.ledgerCode}") },
                                            onClick = {
                                                editLines = editLines.toMutableList().also {
                                                    it[index] = line.copy(ledgerId = ledger.ledgerId)
                                                }
                                                openLedgerMenuIndex = null
                                            }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = line.debitText,
                                        onValueChange = { value ->
                                            editLines = editLines.toMutableList().also {
                                                it[index] = line.copy(debitText = value.filter { ch -> ch.isDigit() || ch == '.' })
                                            }
                                        },
                                        label = { Text("Debit ₹") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = line.creditText,
                                        onValueChange = { value ->
                                            editLines = editLines.toMutableList().also {
                                                it[index] = line.copy(creditText = value.filter { ch -> ch.isDigit() || ch == '.' })
                                            }
                                        },
                                        label = { Text("Credit ₹") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            editLines = editLines + CorrectionLineDraft(
                                ledgerId = availableLedgers.firstOrNull()?.ledgerId.orEmpty(),
                                debitText = "0.00",
                                creditText = "0.00"
                            )
                        },
                        enabled = availableLedgers.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Add journal line") }
                    val debitTotal = editLines.mapNotNull { parseDrillPaise(it.debitText) }.sum()
                    val creditTotal = editLines.mapNotNull { parseDrillPaise(it.creditText) }.sum()
                    Text("Debit total: ₹${drillDecimal(debitTotal)}  |  Credit total: ₹${drillDecimal(creditTotal)}")
                    if (debitTotal != creditTotal) {
                        Text("Debit and credit must match before saving.", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isCorrecting && editNarration.isNotBlank() && availableLedgers.isNotEmpty(),
                    onClick = {
                        val parsedLines = editLines.mapNotNull { line ->
                            val debit = parseDrillPaise(line.debitText) ?: return@mapNotNull null
                            val credit = parseDrillPaise(line.creditText) ?: return@mapNotNull null
                            if ((debit > 0L) == (credit > 0L)) return@mapNotNull null
                            JournalLineEntity(
                                lineId = UUID.randomUUID().toString(),
                                entryId = "correction-preview",
                                ledgerId = line.ledgerId,
                                debitAmountPaise = debit,
                                creditAmountPaise = credit
                            )
                        }
                        val validInput = parsedLines.size == editLines.size &&
                            parsedLines.size >= 2 &&
                            parsedLines.sumOf { it.debitAmountPaise } == parsedLines.sumOf { it.creditAmountPaise } &&
                            parsedLines.sumOf { it.debitAmountPaise } > 0L
                        if (!validInput) {
                            resultMessage = "Enter valid Dr/Cr amounts. Each line must have only one positive side and totals must match."
                        } else {
                            scope.launch {
                                isCorrecting = true
                                workingVoucherId = row.voucher.voucherId
                                val result = withContext(Dispatchers.IO) {
                                    correctionService.correctVoucher(
                                        context = context,
                                        originalVoucherId = row.voucher.voucherId,
                                        correctedNarration = editNarration,
                                        correctedLines = parsedLines
                                    )
                                }
                                isCorrecting = false
                                workingVoucherId = null
                                resultMessage = result.message
                                if (result.success) {
                                    pendingEdit = null
                                    onDataChanged()
                                    reloadKey++
                                }
                            }
                        }
                    }
                ) { Text(if (isCorrecting) "Saving..." else "Save corrected voucher") }
            },
            dismissButton = {
                TextButton(enabled = !isCorrecting, onClick = { pendingEdit = null }) { Text("Cancel") }
            }
        )
    }

}

private fun formatDrillMoney(value: Long): String =
    "₹" + BigDecimal.valueOf(value, 2).toPlainString()

private fun formatDrillDate(value: Long): String =
    runCatching {
        Instant.ofEpochMilli(value).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN")))
    }.getOrDefault("-")

private data class CorrectionLineDraft(
    val ledgerId: String,
    val debitText: String,
    val creditText: String
)

private fun parseDrillPaise(value: String): Long? = try {
    BigDecimal(value.trim()).setScale(2, java.math.RoundingMode.UNNECESSARY)
        .movePointRight(2).longValueExact()
} catch (_: Exception) {
    null
}

private fun drillDecimal(value: Long): String =
    BigDecimal.valueOf(value, 2).toPlainString()
