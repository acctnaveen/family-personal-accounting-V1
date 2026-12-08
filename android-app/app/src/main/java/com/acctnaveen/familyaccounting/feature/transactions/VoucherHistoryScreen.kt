package com.acctnaveen.familyaccounting.feature.transactions

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.VoucherReversalService
import com.acctnaveen.familyaccounting.data.repository.ValidatedReportSnapshotRepository
import com.acctnaveen.familyaccounting.feature.reports.PostedVoucherDetailDialog
import com.acctnaveen.familyaccounting.feature.reports.VoucherCorrectionDialog
import com.acctnaveen.familyaccounting.feature.reports.StandardLedgerHistoryRow
import com.acctnaveen.familyaccounting.feature.reports.StandardLedgerHistoryTable
import com.acctnaveen.familyaccounting.feature.reports.StandardHistoryExcelExportActions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class VoucherHistoryData(
    val vouchersById: Map<String, VoucherEntity>,
    val historyRows: List<StandardLedgerHistoryRow>,
    val integrityIssueCount: Int
)

@Composable
fun VoucherHistoryScreen(externalRefreshKey: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reversalService = remember { VoucherReversalService() }

    var historyRows by remember { mutableStateOf<List<StandardLedgerHistoryRow>>(emptyList()) }
    var vouchersById by remember { mutableStateOf<Map<String, VoucherEntity>>(emptyMap()) }
    var integrityIssueCount by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf("") }
    var resultMessage by remember { mutableStateOf("") }
    var refreshKey by remember { mutableIntStateOf(0) }
    var pendingReversal by remember { mutableStateOf<VoucherEntity?>(null) }
    var selectedVoucherId by remember { mutableStateOf<String?>(null) }
    var editingVoucherId by remember { mutableStateOf<String?>(null) }
    var reversingVoucherId by remember { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val filteredHistoryRows = remember(historyRows, searchQuery) {
        val query = searchQuery.trim()
        if (query.isBlank()) historyRows else historyRows.filter { row ->
            row.voucherNo.contains(query, ignoreCase = true) ||
                row.particulars.contains(query, ignoreCase = true)
        }
    }

    LaunchedEffect(externalRefreshKey) { refreshKey++ }

    LaunchedEffect(refreshKey) {
        loading = true
        errorMessage = ""
        try {
            val loaded = withContext(Dispatchers.IO) {
                val snapshot = ValidatedReportSnapshotRepository(context.applicationContext).load()
                val linesByEntry = snapshot.lines.groupBy { it.entryId }
                val runningByLedger = mutableMapOf<String, Long>()
                val historyRows = snapshot.lines
                    .sortedWith(
                        compareBy<com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine> { it.postingDate ?: Long.MIN_VALUE }
                            .thenBy { it.postingSequence ?: Long.MAX_VALUE }
                            .thenBy { it.entryId }
                            .thenBy { it.lineId }
                    )
                    .mapNotNull { line ->
                        val voucherId = line.voucherId ?: return@mapNotNull null
                        val date = line.postingDate ?: return@mapNotNull null
                        val movement = Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                        val balance = Math.addExact(runningByLedger[line.ledgerId] ?: 0L, movement)
                        runningByLedger[line.ledgerId] = balance
                        val counterpart = linesByEntry[line.entryId].orEmpty()
                            .filter { it.ledgerId != line.ledgerId }
                            .mapNotNull { snapshot.ledgers[it.ledgerId]?.ledgerName }
                            .distinct()
                            .joinToString(", ")
                        val particulars = listOf(snapshot.ledgers[line.ledgerId]?.ledgerName.orEmpty(), counterpart, line.voucherNarration.orEmpty())
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                            .ifBlank { line.voucherType ?: "Journal entry" }
                        StandardLedgerHistoryRow(
                            id = line.lineId,
                            voucherId = voucherId,
                            date = date,
                            voucherNo = line.voucherNumber.orEmpty(),
                            particulars = particulars,
                            debitPaise = line.debitAmountPaise,
                            creditPaise = line.creditAmountPaise,
                            runningBalancePaise = balance,
                            postingSequence = line.postingSequence ?: Long.MIN_VALUE
                        )
                    }
                    .sortedWith(compareByDescending<StandardLedgerHistoryRow> { it.date }.thenByDescending { it.postingSequence }.thenByDescending { it.id })
                VoucherHistoryData(
                    vouchersById = snapshot.vouchers,
                    historyRows = historyRows,
                    integrityIssueCount = snapshot.integrityIssues.size
                )
            }
            vouchersById = loaded.vouchersById
            historyRows = loaded.historyRows
            integrityIssueCount = loaded.integrityIssueCount
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            errorMessage = exception.message ?: "Unable to load voucher history."
        } finally {
            loading = false
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FinanceScreenHero(
                eyebrow = "POSTED JOURNALS • AUDIT TRAIL",
                title = "Voucher History",
                description = "Inspect posted personal transactions, every ledger line and running balance. Correct entries through linked reversals; originals are retained."
            )
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(onClick = { refreshKey++ }, enabled = !loading) { Text("Refresh") }
            }
        }
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search voucher history") },
                placeholder = { Text("Voucher number, ledger or description") },
                singleLine = true
            )
            Text(
                "${filteredHistoryRows.size} of ${historyRows.size} ledger rows",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (resultMessage.isNotBlank()) {
            item { Text(resultMessage, color = MaterialTheme.colorScheme.primary) }
        }
        if (loading) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator()
                    Text("Loading voucher records...")
                }
            }
        }
        if (errorMessage.isNotBlank()) {
            item { Text(errorMessage, color = MaterialTheme.colorScheme.error) }
        }
        if (!loading && errorMessage.isBlank()) {
            item {
                if (integrityIssueCount > 0) {
                    Text(
                        "$integrityIssueCount invalid or incomplete journal record(s) were excluded. Review Settings → Data Integrity.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                StandardHistoryExcelExportActions("Voucher History", filteredHistoryRows)
            }
            item {
                if (historyRows.isEmpty()) {
                    Text("No posted voucher history found. Post a valid voucher to see its ledger lines here.")
                } else if (filteredHistoryRows.isEmpty()) {
                    Text("No voucher history matches this search. Try a voucher number, ledger name or description.")
                } else {
                    StandardLedgerHistoryTable(
                        rows = filteredHistoryRows,
                        onRowClick = { row ->
                            selectedVoucherId = row.voucherId
                        }
                    )
                }
            }
        }
    }

    selectedVoucherId?.let { voucherId ->
        PostedVoucherDetailDialog(
            voucherId = voucherId,
            onDismiss = { selectedVoucherId = null },
            onReverseRequested = {
                pendingReversal = vouchersById[voucherId]
                selectedVoucherId = null
            },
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
                refreshKey++
            }
        )
    }

    pendingReversal?.let { item ->
        AlertDialog(
            onDismissRequest = { if (reversingVoucherId == null) pendingReversal = null },
            title = { Text("Reverse posted voucher?") },
            text = {
                Text(
                    "This will create a new voucher with debit and credit sides swapped. " +
                        "The original ${item.voucherNumber} will remain unchanged. " +
                        "This action cannot be undone from the app."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = reversingVoucherId == null,
                    onClick = {
                        scope.launch {
                            reversingVoucherId = item.voucherId
                            val result = withContext(Dispatchers.IO) {
                                reversalService.reverseVoucher(context, item.voucherId)
                            }
                            resultMessage = result.message
                            reversingVoucherId = null
                            pendingReversal = null
                            if (result.success) refreshKey++
                        }
                    }
                ) { Text(if (reversingVoucherId == item.voucherId) "Reversing..." else "Confirm reversal") }
            },
            dismissButton = {
                TextButton(enabled = reversingVoucherId == null, onClick = { pendingReversal = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

