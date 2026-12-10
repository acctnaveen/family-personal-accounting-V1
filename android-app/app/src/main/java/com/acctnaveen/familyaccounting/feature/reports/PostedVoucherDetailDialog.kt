package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.repository.ValidatedReportSnapshotRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class PostedVoucherDetailState(
    val voucherNumber: String,
    val voucherType: String,
    val voucherDate: Long,
    val narration: String,
    val bookName: String?,
    val externalReference: String?,
    val referenceNumber: String?,
    val referenceDate: Long?,
    val voucherMode: String,
    val preparedBy: String?,
    val approvedBy: String?,
    val rows: List<StandardLedgerHistoryRow>,
    val integrityIssueCount: Int
)

/**
 * The single post-success receipt used by every posting flow. The app shell
 * observes committed journal entries, so manual, SMS, loan, opening-balance,
 * correction and reversal posts all arrive here after their Room transaction
 * has completed.
 */
@Composable
fun PostedVoucherDetailDialog(
    voucherId: String,
    onDismiss: () -> Unit,
    onReverseRequested: (() -> Unit)? = null,
    onEditRequested: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var detail by remember(voucherId) { mutableStateOf<PostedVoucherDetailState?>(null) }
    var loading by remember(voucherId) { mutableStateOf(true) }
    var error by remember(voucherId) { mutableStateOf<String?>(null) }

    LaunchedEffect(voucherId) {
        loading = true
        error = null
        detail = null
        try {
            val result = withContext(Dispatchers.IO) {
                ValidatedReportSnapshotRepository(context.applicationContext)
                    .getDrillDownRows(voucherIds = setOf(voucherId))
            }
            val voucherRow = result.rows.firstOrNull()
            if (voucherRow == null) {
                error = if (result.integrityIssueCount > 0) {
                    "This voucher has no integrity-validated journal lines. Review Settings → Data Integrity."
                } else {
                    "The posted voucher could not be found. Refresh the history and try again."
                }
            } else {
                val rows = voucherRow.allLines.map { line ->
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
                detail = PostedVoucherDetailState(
                    voucherNumber = voucherRow.voucher.voucherNumber,
                    voucherType = voucherRow.voucher.voucherType,
                    voucherDate = voucherRow.voucher.voucherDate,
                    narration = voucherRow.voucher.narration,
                    bookName = voucherRow.voucher.bookName,
                    externalReference = voucherRow.voucher.externalReference,
                    referenceNumber = voucherRow.voucher.referenceNumber,
                    referenceDate = voucherRow.voucher.referenceDate,
                    voucherMode = voucherRow.voucher.voucherMode,
                    preparedBy = voucherRow.voucher.preparedBy,
                    approvedBy = voucherRow.voucher.approvedBy,
                    rows = rows,
                    integrityIssueCount = result.integrityIssueCount
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to load the posted voucher details."
        } finally {
            loading = false
        }
    }

    val canEdit = detail != null && detail?.voucherType?.uppercase() !in setOf(
        "REVERSAL", "YEAR_END_CLOSE"
    )
    val canReverse = detail != null && detail?.voucherType?.uppercase() !in setOf(
        "REVERSAL", "OPENING_BALANCE", "YEAR_END_CLOSE"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Voucher details", style = MaterialTheme.typography.titleLarge)
                        Text(
                            detail?.voucherNumber ?: if (loading) "Loading voucher..." else "Voucher",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                androidx.compose.material3.HorizontalDivider()
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator()
                        Text("Loading validated journal lines...")
                    } else if (error != null) {
                        Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    } else {
                        detail?.let { voucher ->
                            Text(
                                "${voucher.voucherType} • ${historyDate(voucher.voucherDate)}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(voucher.narration, style = MaterialTheme.typography.bodyMedium)
                            voucher.bookName?.takeIf { it.isNotBlank() }?.let { Text("Book: $it", style = MaterialTheme.typography.bodySmall) }
                            Text("Mode: ${voucher.voucherMode.replace('_', ' ')}", style = MaterialTheme.typography.bodySmall)
                            voucher.referenceNumber?.takeIf { it.isNotBlank() }?.let { Text("Document reference: $it", style = MaterialTheme.typography.bodySmall) }
                            voucher.externalReference?.takeIf { it.isNotBlank() }?.let { Text("Bank / UTR reference: $it", style = MaterialTheme.typography.bodySmall) }
                            voucher.referenceDate?.let {
                                Text("Reference date: ${historyDate(it)}", style = MaterialTheme.typography.bodySmall)
                            }
                            voucher.preparedBy?.takeIf { it.isNotBlank() }?.let { Text("Prepared by: $it", style = MaterialTheme.typography.bodySmall) }
                            voucher.approvedBy?.takeIf { it.isNotBlank() }?.let { Text("Approved by: $it", style = MaterialTheme.typography.bodySmall) }
                            if (voucher.integrityIssueCount > 0) {
                                Text(
                                    "${voucher.integrityIssueCount} other integrity issue(s) were found in the books.",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            StandardHistoryExcelExportActions(
                                reportTitle = "Voucher-${voucher.voucherNumber}",
                                rows = voucher.rows
                            )
                            Text("Posted journal lines", style = MaterialTheme.typography.titleSmall)
                            StandardLedgerHistoryTable(rows = voucher.rows, maxHeight = 420.dp)
                        }
                    }
                }
                androidx.compose.material3.HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (onEditRequested != null && canEdit && !loading && error == null) {
                        TextButton(onClick = onEditRequested) { Text("Edit / Correct") }
                    }
                    if (onReverseRequested != null && canReverse && !loading && error == null) {
                        TextButton(onClick = onReverseRequested) { Text("Reverse voucher") }
                    }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
        }
    }
}
}