package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.AccountingVoucherClassification
import com.acctnaveen.familyaccounting.domain.accounting.VoucherCorrectionService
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

private data class DrillDownVoucher(
    val voucher: VoucherEntity,
    val reportDebitPaise: Long,
    val reportCreditPaise: Long,
    val allLines: List<DrillDownLine>
)

private data class DrillDownLine(
    val ledgerId: String,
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
    val correctionService = remember { VoucherCorrectionService() }
    var rows by remember(request) { mutableStateOf<List<DrillDownVoucher>>(emptyList()) }
    var loading by remember(request) { mutableStateOf(true) }
    var error by remember(request) { mutableStateOf<String?>(null) }
    var pendingEdit by remember { mutableStateOf<DrillDownVoucher?>(null) }
    var editNarration by remember { mutableStateOf("") }
    var editLines by remember { mutableStateOf<List<CorrectionLineDraft>>(emptyList()) }
    var availableLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var openLedgerMenuIndex by remember { mutableStateOf<Int?>(null) }
    var workingVoucherId by remember { mutableStateOf<String?>(null) }
    var isCorrecting by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(pendingEdit?.voucher?.voucherId) {
        availableLedgers = if (pendingEdit == null) emptyList() else withContext(Dispatchers.IO) {
            val db = DatabaseProvider.getDatabase(context.applicationContext)
            val all = db.ledgerDao().getAll()
            val parentIds = all.mapNotNull { it.parentLedgerId }.toSet()
            all.filter { it.isActive && it.ledgerId !in parentIds }.sortedBy { it.ledgerCode }
        }
    }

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
                            (request.toDateInclusive == null || entry.postingDate <= request.toDateInclusive) &&
                            (!request.excludeYearEndClose ||
                                !AccountingVoucherClassification.isYearEndClosingVoucher(
                                    vouchers[entry.voucherId]?.voucherType,
                                    vouchers[entry.voucherId]?.narration
                                ))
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
                            ledgerId = line.ledgerId,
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
                                            onClick = {
                                                pendingEdit = row
                                                editNarration = row.voucher.narration
                                                editLines = row.allLines.map { line ->
                                                    CorrectionLineDraft(
                                                        ledgerId = line.ledgerId,
                                                        debitText = drillDecimal(line.debitPaise),
                                                        creditText = drillDecimal(line.creditPaise)
                                                    )
                                                }
                                            }
                                        ) {
                                            Text("Edit voucher")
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
