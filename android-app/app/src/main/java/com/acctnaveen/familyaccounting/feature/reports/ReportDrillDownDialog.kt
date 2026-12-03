package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.VoucherReversalService
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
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
    val voucherIds: Set<String>? = null
)

private data class DrillDownVoucher(
    val voucher: VoucherEntity,
    val reportDebitPaise: Long,
    val reportCreditPaise: Long,
    val allLines: List<DrillDownLine>
)

private data class DrillDownLine(
    val ledgerName: String,
    val debitPaise: Long,
    val creditPaise: Long
)

@Composable
fun ReportDrillDownDialog(
    request: ReportDrillDownRequest,
    onDismiss: () -> Unit,
    onDataChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reversalService = remember { VoucherReversalService() }
    var rows by remember(request) { mutableStateOf<List<DrillDownVoucher>>(emptyList()) }
    var loading by remember(request) { mutableStateOf(true) }
    var error by remember(request) { mutableStateOf<String?>(null) }
    var pendingReverse by remember { mutableStateOf<VoucherEntity?>(null) }
    var workingVoucherId by remember { mutableStateOf<String?>(null) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(request, reloadKey) {
        loading = true
        error = null
        try {
            rows = withContext(Dispatchers.IO) {
                val db = DatabaseProvider.getDatabase(context.applicationContext)
                val ledgers = db.ledgerDao().getAll().associateBy { it.ledgerId }
                val vouchers = db.voucherDao().getAll().associateBy { it.voucherId }
                val entries = db.journalEntryDao().getAll()
                val lines = db.journalLineDao().getAll()
                val entriesByVoucher = entries
                    .filter { entry ->
                        (request.entryIds == null || entry.entryId in request.entryIds) &&
                            (request.voucherIds == null || entry.voucherId in request.voucherIds) &&
                            (request.fromDateInclusive == null || entry.postingDate >= request.fromDateInclusive) &&
                            (request.toDateInclusive == null || entry.postingDate <= request.toDateInclusive)
                    }
                    .groupBy { it.voucherId }
                val linesByEntry = lines.groupBy { it.entryId }

                entriesByVoucher.mapNotNull { (voucherId, matchingEntries) ->
                    val voucher = vouchers[voucherId] ?: return@mapNotNull null
                    val entryIds = matchingEntries.map { it.entryId }.toSet()
                    val voucherLines = entryIds.flatMap { linesByEntry[it].orEmpty() }
                    val reportLines = if (request.entryIds != null || request.voucherIds != null) voucherLines else voucherLines.filter { it.ledgerId in request.ledgerIds }
                    if (reportLines.isEmpty()) return@mapNotNull null

                    val reportDebit = reportLines.fold(0L) { total, line ->
                        Math.addExact(total, line.debitAmountPaise)
                    }
                    val reportCredit = reportLines.fold(0L) { total, line ->
                        Math.addExact(total, line.creditAmountPaise)
                    }
                    val details = voucherLines.map { line ->
                        DrillDownLine(
                            ledgerName = ledgers[line.ledgerId]?.ledgerName ?: "Unknown ledger",
                            debitPaise = line.debitAmountPaise,
                            creditPaise = line.creditAmountPaise
                        )
                    }
                    DrillDownVoucher(voucher, reportDebit, reportCredit, details)
                }.sortedByDescending { it.voucher.voucherDate }
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to load transaction details."
        } finally {
            loading = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(request.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    request.helperText ?: "Transactions contributing to this report value. Open a voucher below to review its complete debit and credit lines.",
                    style = MaterialTheme.typography.bodySmall
                )
                resultMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary)
                }
                if (loading) {
                    CircularProgressIndicator()
                    Text("Loading transaction details...")
                } else if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                } else if (rows.isEmpty()) {
                    Text("No posted transactions found for this value and reporting period.")
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(rows, key = { it.voucher.voucherId }) { row ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(row.voucher.voucherNumber, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${row.voucher.voucherType} • ${formatDrillDate(row.voucher.voucherDate)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (row.voucher.narration.isNotBlank()) Text(row.voucher.narration)
                                    Text(
                                        "Selected report accounts — Dr ${formatDrillMoney(row.reportDebitPaise)} | Cr ${formatDrillMoney(row.reportCreditPaise)}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text("Complete voucher entries:", style = MaterialTheme.typography.labelLarge)
                                    row.allLines.forEach { line ->
                                        Text(
                                            "${line.ledgerName}: Dr ${formatDrillMoney(line.debitPaise)}  Cr ${formatDrillMoney(line.creditPaise)}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    val canCorrect = !row.voucher.voucherType.equals("REVERSAL", true) &&
                                        !row.voucher.voucherType.equals("OPENING_BALANCE", true)
                                    if (canCorrect) {
                                        TextButton(
                                            enabled = workingVoucherId == null,
                                            onClick = { pendingReverse = row.voucher }
                                        ) {
                                            Text(if (workingVoucherId == row.voucher.voucherId) "Processing..." else "Correct this voucher")
                                        }
                                    } else if (row.voucher.voucherType.equals("OPENING_BALANCE", true)) {
                                        Text(
                                            "Opening balances must be corrected through the opening-balance workflow.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Text("This is a reversal record.", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )

    pendingReverse?.let { voucher ->
        AlertDialog(
            onDismissRequest = { if (workingVoucherId == null) pendingReverse = null },
            title = { Text("Correct posted voucher?") },
            text = {
                Text(
                    "The posted voucher will not be overwritten. The app first creates an equal and opposite reversal for ${voucher.voucherNumber}; then create a replacement voucher with the corrected details from Transactions > Quick Add or Journal. The original and reversal remain in the audit trail."
                )
            },
            confirmButton = {
                Button(
                    enabled = workingVoucherId == null,
                    onClick = {
                        scope.launch {
                            workingVoucherId = voucher.voucherId
                            val result = withContext(Dispatchers.IO) {
                                reversalService.reverseVoucher(context, voucher.voucherId)
                            }
                            workingVoucherId = null
                            pendingReverse = null
                            resultMessage = result.message
                            if (result.success) {
                                onDataChanged()
                                reloadKey++
                            }
                        }
                    }
                ) { Text("Reverse voucher") }
            },
            dismissButton = {
                TextButton(
                    enabled = workingVoucherId == null,
                    onClick = { pendingReverse = null }
                ) { Text("Cancel") }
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
