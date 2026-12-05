package com.acctnaveen.familyaccounting.feature.transactions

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.VoucherReversalService
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class VoucherHistoryData(
    val vouchers: List<VoucherEntity>,
    val linesByVoucher: Map<String, List<JournalLineEntity>>,
    val reversedVoucherNumbers: Set<String>,
    val ledgerNames: Map<String, String>
)

@Composable
fun VoucherHistoryScreen(externalRefreshKey: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reversalService = remember { VoucherReversalService() }

    var vouchers by remember { mutableStateOf<List<VoucherEntity>>(emptyList()) }
    var linesByVoucher by remember { mutableStateOf<Map<String, List<JournalLineEntity>>>(emptyMap()) }
    var reversedVoucherNumbers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var ledgerNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf("") }
    var resultMessage by remember { mutableStateOf("") }
    var refreshKey by remember { mutableIntStateOf(0) }
    var pendingReversal by remember { mutableStateOf<VoucherEntity?>(null) }
    var reversingVoucherId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(externalRefreshKey) { refreshKey++ }

    LaunchedEffect(refreshKey) {
        loading = true
        errorMessage = ""
        try {
            val loaded = withContext(Dispatchers.IO) {
                val database = DatabaseProvider.getDatabase(context.applicationContext)
                val loadedVouchers = database.voucherDao().getAll()
                    .sortedByDescending { it.voucherDate }
                val entriesByVoucher = database.journalEntryDao().getAll().groupBy { it.voucherId }
                val linesByEntry = database.journalLineDao().getAll().groupBy { it.entryId }
                val groupedLines = loadedVouchers.associate { item ->
                    val entryIds = entriesByVoucher[item.voucherId].orEmpty().map { it.entryId }
                    item.voucherId to entryIds.flatMap { entryId -> linesByEntry[entryId].orEmpty() }
                }
                val reversedNumbers = loadedVouchers
                    .filter { it.voucherType.equals("REVERSAL", true) }
                    .mapNotNull { it.narration.removePrefix("Reversal of ").substringBefore(" |").takeIf(String::isNotBlank) }
                    .toSet()
                val names = database.ledgerDao().getAll().associate { it.ledgerId to it.ledgerName }
                VoucherHistoryData(loadedVouchers, groupedLines, reversedNumbers, names)
            }
            vouchers = loaded.vouchers
            linesByVoucher = loaded.linesByVoucher
            reversedVoucherNumbers = loaded.reversedVoucherNumbers
            ledgerNames = loaded.ledgerNames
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Voucher History", style = MaterialTheme.typography.headlineMedium)
                Button(onClick = { refreshKey++ }, enabled = !loading) { Text("Refresh") }
            }
        }
        item { Text("Posted vouchers are retained. Use reversal to correct a posted transaction without deleting its original record.") }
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
        if (!loading && errorMessage.isBlank() && vouchers.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No vouchers found", style = MaterialTheme.typography.titleMedium)
                        Text("Posted vouchers will appear here.")
                    }
                }
            }
        }
        if (!loading && errorMessage.isBlank()) {
            items(vouchers, key = { it.voucherId }) { item ->
                VoucherHistoryCard(
                    voucher = item,
                    voucherLines = linesByVoucher[item.voucherId].orEmpty(),
                    ledgerNames = ledgerNames,
                    isReversed = item.voucherNumber in reversedVoucherNumbers,
                    reversing = reversingVoucherId == item.voucherId,
                    onReverse = { pendingReversal = item }
                )
            }
        }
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

@Composable
private fun VoucherHistoryCard(
    voucher: VoucherEntity,
    voucherLines: List<JournalLineEntity>,
    ledgerNames: Map<String, String>,
    isReversed: Boolean,
    reversing: Boolean,
    onReverse: () -> Unit
) {
    val debitTotal = safeTotal(voucherLines.map { it.debitAmountPaise })
    val creditTotal = safeTotal(voucherLines.map { it.creditAmountPaise })
    val canReverse = !voucher.voucherType.equals("REVERSAL", true) &&
        !voucher.voucherType.equals("OPENING_BALANCE", true) &&
        !voucher.voucherType.equals("YEAR_END_CLOSE", true)
    val voucherTypeLabel = if (voucher.voucherType.equals("YEAR_END_CLOSE", true)) {
        "Year-end Close"
    } else {
        voucher.voucherType
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(voucher.voucherNumber, style = MaterialTheme.typography.titleMedium)
            Text(voucherTypeLabel, style = MaterialTheme.typography.labelMedium)
            Text("Date: ${formatVoucherDate(voucher.voucherDate)}", style = MaterialTheme.typography.bodySmall)
            Text(voucher.narration, style = MaterialTheme.typography.bodyMedium)

            if (voucherLines.isEmpty()) {
                Text("No journal entries found for this voucher.", color = MaterialTheme.colorScheme.error)
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total Debit")
                    Text(debitTotal?.let(::formatPaise) ?: "Amount overflow")
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total Credit")
                    Text(creditTotal?.let(::formatPaise) ?: "Amount overflow")
                }
                if (debitTotal != null && creditTotal != null) {
                    val balanced = debitTotal > 0L && debitTotal == creditTotal
                    Text(
                        if (balanced) "Balanced" else "Unbalanced",
                        color = if (balanced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }

                Text("Ledger-wise debit / credit", style = MaterialTheme.typography.titleSmall)
                voucherLines.forEach { line ->
                    val name = ledgerNames[line.ledgerId] ?: "Unknown ledger"
                    if (line.debitAmountPaise > 0L) {
                        Text("Dr  $name  ${formatPaise(line.debitAmountPaise)}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (line.creditAmountPaise > 0L) {
                        Text("Cr  $name  ${formatPaise(line.creditAmountPaise)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            when {
                isReversed -> Text("Reversed — a reversal voucher is recorded in this history.", color = MaterialTheme.colorScheme.error)
                canReverse -> Button(onClick = onReverse, enabled = !reversing && voucherLines.isNotEmpty()) {
                    Text(if (reversing) "Reversing..." else "Reverse Voucher")
                }
            }
        }
    }
}

private fun safeTotal(amounts: List<Long>): Long? =
    try {
        amounts.fold(0L) { total, amount -> Math.addExact(total, amount) }
    } catch (_: ArithmeticException) {
        null
    }

private fun formatPaise(value: Long): String =
    "₹" + BigDecimal.valueOf(value, 2).toPlainString()

private fun formatVoucherDate(value: Long): String =
    try {
        Instant.ofEpochMilli(value).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    } catch (_: Exception) {
        "Invalid date"
    }
