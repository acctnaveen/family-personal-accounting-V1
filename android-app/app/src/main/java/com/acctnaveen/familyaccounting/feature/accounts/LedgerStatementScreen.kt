package com.acctnaveen.familyaccounting.feature.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.repository.GeneralLedgerRepository
import com.acctnaveen.familyaccounting.feature.reports.ReportDrillDownDialog
import com.acctnaveen.familyaccounting.feature.reports.ReportDrillDownRequest
import com.acctnaveen.familyaccounting.feature.reports.LedgerStatementExportActions
import com.acctnaveen.familyaccounting.feature.reports.LedgerStatementExportRow
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class LedgerStatementRow(
    val lineId: String,
    val entryId: String,
    val voucherNumber: String,
    val voucherType: String,
    val date: Long,
    val narration: String,
    val ledgerName: String,
    val debit: Long,
    val credit: Long,
    val runningBalance: Long
)

private data class LedgerStatementResult(
    val openingBalance: Long,
    val closingBalance: Long,
    val rows: List<LedgerStatementRow>,
    val integrityWarnings: List<String> = emptyList()
)

@Composable
fun LedgerStatementScreen() {
    val context = LocalContext.current
    var ledgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var selectedLedgerId by rememberSaveable { mutableStateOf("") }
    var statement by remember { mutableStateOf<LedgerStatementResult?>(null) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var selectedFromDate by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedToDate by rememberSaveable { mutableStateOf<Long?>(null) }
    var appliedFromDate by rememberSaveable { mutableStateOf<Long?>(null) }
    var appliedToDate by rememberSaveable { mutableStateOf<Long?>(null) }
    var showFromPicker by rememberSaveable { mutableStateOf(false) }
    var showToPicker by rememberSaveable { mutableStateOf(false) }
    var filterError by rememberSaveable { mutableStateOf<String?>(null) }
    var drillDownRequest by remember { mutableStateOf<ReportDrillDownRequest?>(null) }

    LaunchedEffect(refreshKey) {
        loading = true
        errorMessage = null
        try {
            ledgers = withContext(Dispatchers.IO) {
                val db = DatabaseProvider.getDatabase(context.applicationContext)
                val all = db.ledgerDao().getAll()
                val parentIds = all.mapNotNull { it.parentLedgerId }.toSet()
                all.filter { it.isActive && it.ledgerId !in parentIds }
                    .sortedBy { it.ledgerName.lowercase(Locale.ROOT) }
            }
            if (selectedLedgerId.isNotBlank() && ledgers.none { it.ledgerId == selectedLedgerId }) {
                selectedLedgerId = ""
            }
        } catch (exception: Exception) {
            errorMessage = exception.message ?: "Unable to load ledgers."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(selectedLedgerId, appliedFromDate, appliedToDate, refreshKey, ledgers) {
        if (selectedLedgerId.isBlank() || ledgers.none { it.ledgerId == selectedLedgerId }) {
            statement = null
            return@LaunchedEffect
        }
        loading = true
        errorMessage = null
        try {
            statement = withContext(Dispatchers.IO) {
                val from = appliedFromDate?.let(::startOfSelectedDay)
                val to = appliedToDate?.let(::endOfSelectedDay)
                require(from == null || to == null || from <= to) { "From date cannot be after To date." }

                // Read a consistent, integrity-checked view of the posted general ledger.
                // Invalid entries are quarantined as a whole rather than partially shown.
                val integrity = GeneralLedgerRepository(context.applicationContext)
                    .getValidatedPostedLines(toDateInclusive = to)
                val linesByEntry = integrity.validLines.groupBy { it.entryId }
                val ledgerLines = integrity.validLines
                    .filter { it.ledgerId == selectedLedgerId }
                    .sortedWith(
                        compareBy<com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine> { it.postingDate ?: Long.MIN_VALUE }
                            .thenBy { it.postingSequence ?: Long.MAX_VALUE }
                            .thenBy { it.entryId }
                            .thenBy { it.lineId }
                    )

                val opening = ledgerLines.asSequence()
                    .filter { from != null && (it.postingDate ?: Long.MAX_VALUE) < from }
                    .fold(0L) { total, line ->
                        Math.addExact(total, Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise))
                    }

                val inRange = ledgerLines.filter { line ->
                    (from == null || (line.postingDate ?: Long.MIN_VALUE) >= from) &&
                        (to == null || (line.postingDate ?: Long.MAX_VALUE) <= to)
                }

                var running = opening
                val rows = inRange.map { line ->
                    running = Math.addExact(
                        running,
                        Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                    )
                    LedgerStatementRow(
                        lineId = line.lineId,
                        entryId = line.entryId,
                        voucherNumber = line.voucherNumber ?: line.voucherId.orEmpty(),
                        voucherType = line.voucherType ?: "UNKNOWN",
                        date = line.postingDate ?: 0L,
                        narration = line.voucherNarration.orEmpty(),
                        ledgerName = linesByEntry[line.entryId].orEmpty()
                            .asSequence()
                            .filter { it.ledgerId != selectedLedgerId }
                            .mapNotNull { it.ledgerName }
                            .distinct()
                            .joinToString(", ")
                            .ifBlank { line.voucherNarration.orEmpty().ifBlank { line.voucherType ?: "Journal entry" } },
                        debit = line.debitAmountPaise,
                        credit = line.creditAmountPaise,
                        runningBalance = running
                    )
                }
                LedgerStatementResult(
                    openingBalance = opening,
                    closingBalance = running,
                    rows = rows,
                    integrityWarnings = integrity.issues.map { it.message }.distinct()
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            statement = null
            errorMessage = exception.message ?: "Unable to calculate ledger statement."
        } finally {
            loading = false
        }
    }

    if (showFromPicker) {
        LedgerDatePickerDialog("Select From Date", selectedFromDate, { showFromPicker = false }) {
            selectedFromDate = it
            showFromPicker = false
        }
    }
    if (showToPicker) {
        LedgerDatePickerDialog("Select To Date", selectedToDate, { showToPicker = false }) {
            selectedToDate = it
            showToPicker = false
        }
    }

    val selectedLedger = ledgers.firstOrNull { it.ledgerId == selectedLedgerId }
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Ledger Report", style = MaterialTheme.typography.headlineMedium)
        Text("Account-wise posted transactions with debit-positive running balances.", style = MaterialTheme.typography.bodySmall)

        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), enabled = !loading && ledgers.isNotEmpty()) {
            Text(selectedLedger?.let { "${it.ledgerName} • ${it.accountType}" } ?: "Select Ledger")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ledgers.forEach { ledger ->
                DropdownMenuItem(
                    text = { Text("${ledger.ledgerName} • ${ledger.accountType}") },
                    onClick = { selectedLedgerId = ledger.ledgerId; expanded = false }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { showFromPicker = true }, modifier = Modifier.weight(1f)) {
                Text("From: ${selectedFromDate?.let(::formatSelectedDate) ?: "Beginning"}")
            }
            OutlinedButton(onClick = { showToPicker = true }, modifier = Modifier.weight(1f)) {
                Text("To: ${selectedToDate?.let(::formatSelectedDate) ?: "Latest"}")
            }
        }
        filterError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    if (selectedFromDate != null && selectedToDate != null && selectedFromDate!! > selectedToDate!!) {
                        filterError = "From date cannot be after To date."
                    } else {
                        filterError = null
                        appliedFromDate = selectedFromDate
                        appliedToDate = selectedToDate
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("Apply Dates") }
            OutlinedButton(
                onClick = {
                    selectedFromDate = null
                    selectedToDate = null
                    appliedFromDate = null
                    appliedToDate = null
                    filterError = null
                },
                modifier = Modifier.weight(1f)
            ) { Text("Clear") }
        }
        OutlinedButton(onClick = { refreshKey++ }, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
            Text("Refresh Ledger")
        }

        if (loading) CircularProgressIndicator()
        errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (!loading && ledgers.isEmpty() && errorMessage == null) Text("Create a ledger first in Accounts.")

        if (selectedLedger != null && statement != null && !loading) {
            val data = statement!!
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(selectedLedger.ledgerName, style = MaterialTheme.typography.titleLarge)
                    Text("Opening Balance  ${formatSignedBalance(data.openingBalance)}")
                    Text("Closing Balance  ${formatSignedBalance(data.closingBalance)}", style = MaterialTheme.typography.titleMedium)
                    Text("Transactions: ${data.rows.size}", style = MaterialTheme.typography.labelSmall)
                    if (data.integrityWarnings.isNotEmpty()) {
                        Text(
                            "Some posted entries were excluded because of accounting data issues (" +
                                data.integrityWarnings.size + "). Review Settings → Data Integrity.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            LedgerStatementExportActions(
                ledgerName = selectedLedger.ledgerName,
                periodLabel = "${appliedFromDate?.let(::formatSelectedDate) ?: "Beginning"} to ${appliedToDate?.let(::formatSelectedDate) ?: "Latest"}",
                openingBalancePaise = data.openingBalance,
                rows = data.rows.map { row ->
                    LedgerStatementExportRow(
                        date = row.date,
                        voucherNumber = row.voucherNumber,
                        voucherType = row.voucherType,
                        narration = row.narration,
                        ledgerName = row.ledgerName,
                        debitPaise = row.debit,
                        creditPaise = row.credit,
                        runningBalancePaise = row.runningBalance
                    )
                },
                closingBalancePaise = data.closingBalance
            )
            if (data.rows.isEmpty()) {
                Text("No posted transactions found for this ledger and date range.")
            } else {
                Column(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    Column(modifier = Modifier.width(760.dp)) {
                        Row(modifier = Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LedgerHeaderCell("Date", 92.dp)
                            LedgerHeaderCell("Ledger Name", 220.dp)
                            LedgerHeaderCell("Dr", 112.dp, true)
                            LedgerHeaderCell("Cr", 112.dp, true)
                            LedgerHeaderCell("Running Balance", 160.dp, true)
                        }
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
                            item {
                                LedgerSummaryRow("Opening Balance", data.openingBalance)
                            }
                            items(data.rows, key = { it.lineId }) { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        drillDownRequest = ReportDrillDownRequest(
                                            "${row.voucherNumber} transaction details",
                                            emptySet(),
                                            entryIds = setOf(row.entryId)
                                        )
                                    }.padding(vertical = 9.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(formatDate(row.date), modifier = Modifier.width(92.dp), style = MaterialTheme.typography.bodySmall)
                                    Column(modifier = Modifier.width(220.dp)) {
                                        Text(row.ledgerName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, maxLines = 2)
                                        Text("${row.voucherNumber} • ${row.voucherType}", style = MaterialTheme.typography.labelSmall)
                                        if (row.narration.isNotBlank()) Text(row.narration, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                    LedgerAmountCell(if (row.debit == 0L) "—" else formatMoney(row.debit), 112.dp)
                                    LedgerAmountCell(if (row.credit == 0L) "—" else formatMoney(row.credit), 112.dp)
                                    LedgerAmountCell(formatSignedBalance(row.runningBalance), 160.dp, true)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            item {
                                LedgerSummaryRow("Closing Balance", data.closingBalance)
                            }
                        }
                    }
                }
                Text("Select a transaction row to open its original voucher.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    drillDownRequest?.let { request ->
        ReportDrillDownDialog(request, onDismiss = { drillDownRequest = null }, onDataChanged = { refreshKey++ })
    }
}

@Composable
private fun LedgerSummaryRow(label: String, balance: Long) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(formatSignedBalance(balance), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun LedgerHeaderCell(label: String, cellWidth: androidx.compose.ui.unit.Dp, rightAligned: Boolean = false) {
    Text(label, modifier = Modifier.width(cellWidth), textAlign = if (rightAligned) TextAlign.End else TextAlign.Start, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LedgerAmountCell(value: String, cellWidth: androidx.compose.ui.unit.Dp, emphasized: Boolean = false) {
    Text(value, modifier = Modifier.width(cellWidth), textAlign = TextAlign.End, style = if (emphasized) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall, color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LedgerDatePickerDialog(title: String, initialDate: Long?, onDismiss: () -> Unit, onSelected: (Long) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initialDate)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let(onSelected) }) { Text("Select") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    ) {
        Column {
            Text(title, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
            DatePicker(state = state)
        }
    }
}

private fun formatMoney(amountPaise: Long): String =
    NumberFormat.getCurrencyInstance(Locale("en", "IN")).format(BigDecimal.valueOf(amountPaise, 2))

private fun formatSignedBalance(balancePaise: Long): String {
    if (balancePaise == 0L) return "₹0.00"
    val side = if (balancePaise > 0L) "Dr" else "Cr"
    val absolute = if (balancePaise == Long.MIN_VALUE) throw ArithmeticException("Balance amount is too large.") else kotlin.math.abs(balancePaise)
    return "${formatMoney(absolute)} $side"
}

private fun formatDate(timestamp: Long): String =
    runCatching {
        Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT))
    }.getOrDefault("-")

private fun formatSelectedDate(pickerDateMillis: Long): String =
    Instant.ofEpochMilli(pickerDateMillis).atZone(ZoneOffset.UTC).toLocalDate()
        .format(DateTimeFormatter.ofPattern("dd MMM yy", Locale("en", "IN")))

private fun startOfSelectedDay(pickerDateMillis: Long): Long {
    val date = Instant.ofEpochMilli(pickerDateMillis).atZone(ZoneOffset.UTC).toLocalDate()
    return date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

private fun endOfSelectedDay(pickerDateMillis: Long): Long {
    val date = Instant.ofEpochMilli(pickerDateMillis).atZone(ZoneOffset.UTC).toLocalDate()
    return date.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L
}
