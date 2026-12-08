package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.domain.accounting.VoucherCorrectionService
import com.acctnaveen.familyaccounting.domain.accounting.OpeningBalanceCorrectionService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate

private data class EditableVoucherLine(
    val ledgerId: String,
    val debit: String,
    val credit: String,
    val billReferenceType: String,
    val billReference: String,
    val costCentre: String
)

@Composable
fun VoucherCorrectionDialog(
    voucherId: String,
    onDismiss: () -> Unit,
    onCorrected: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lines = remember(voucherId) { mutableStateListOf<EditableVoucherLine>() }
    var ledgers by remember(voucherId) { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var narration by remember(voucherId) { mutableStateOf("") }
    var originalVoucherNumber by remember(voucherId) { mutableStateOf("") }
    var originalVoucherType by remember(voucherId) { mutableStateOf("") }
    var voucherDate by remember(voucherId) { mutableStateOf("") }
    var referenceNo by remember(voucherId) { mutableStateOf("") }
    var bankReference by remember(voucherId) { mutableStateOf("") }
    var referenceDate by remember(voucherId) { mutableStateOf("") }
    var voucherMode by remember(voucherId) { mutableStateOf("ACCOUNTING") }
    var bookName by remember(voucherId) { mutableStateOf("") }
    var preparedBy by remember(voucherId) { mutableStateOf("") }
    var approvedBy by remember(voucherId) { mutableStateOf("") }
    var loading by remember(voucherId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var loaded by remember(voucherId) { mutableStateOf(false) }

    LaunchedEffect(voucherId) {
        try {
            val data = withContext(Dispatchers.IO) {
                val db = DatabaseProvider.getDatabase(context.applicationContext)
                val voucher = db.voucherDao().getById(voucherId)
                    ?: kotlin.error("Voucher not found.")
                val entries = db.journalEntryDao().getByVoucherId(voucherId)
                if (entries.isEmpty()) kotlin.error("No posted journal entry exists for this voucher.")
                val originalLines = db.journalLineDao().getByEntryIds(entries.map { it.entryId })
                val allLedgers = db.ledgerDao().getAll()
                Triple(voucher, originalLines, allLedgers)
            }
            if (data.first.voucherType.equals("REVERSAL", true) ||
                data.first.voucherType.equals("YEAR_END_CLOSE", true)
            ) {
                error = "System-generated reversal and year-end vouchers cannot be edited."
            } else {
                originalVoucherNumber = data.first.voucherNumber
                originalVoucherType = data.first.voucherType
                narration = data.first.narration.substringAfter(" | ", data.first.narration)
                voucherDate = Instant.ofEpochMilli(data.first.voucherDate)
                    .atZone(IndianDateTime.zone).toLocalDate().toString()
                referenceNo = data.first.referenceNumber.orEmpty()
                bankReference = data.first.externalReference.orEmpty()
                referenceDate = data.first.referenceDate?.let {
                    Instant.ofEpochMilli(it).atZone(IndianDateTime.zone).toLocalDate().toString()
                }.orEmpty()
                voucherMode = data.first.voucherMode
                bookName = data.first.bookName.orEmpty()
                preparedBy = data.first.preparedBy.orEmpty()
                approvedBy = data.first.approvedBy.orEmpty()
                lines.clear()
                lines.addAll(data.second.map {
                    EditableVoucherLine(
                        ledgerId = it.ledgerId,
                        debit = if (it.debitAmountPaise == 0L) "" else BigDecimal.valueOf(it.debitAmountPaise, 2).toPlainString(),
                        credit = if (it.creditAmountPaise == 0L) "" else BigDecimal.valueOf(it.creditAmountPaise, 2).toPlainString(),
                        billReferenceType = it.billReferenceType.orEmpty(),
                        billReference = it.billReference.orEmpty(),
                        costCentre = it.costCentre.orEmpty()
                    )
                })
                val parentIds = data.third.mapNotNull { it.parentLedgerId }.toSet()
                ledgers = data.third.filter { it.isActive && it.ledgerId !in parentIds }
                if (data.second.any { line -> ledgers.none { it.ledgerId == line.ledgerId } }) {
                    error = "A ledger used by this voucher is inactive or unavailable. Reactivate it before correcting the voucher."
                }
            }
            loaded = true
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to load voucher for correction."
        } finally {
            loading = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Correct posted voucher") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (loading) {
                    CircularProgressIndicator()
                    Text("Loading original journal lines...")
                } else if (loaded && error.isBlank()) {
                    Text("The original voucher remains in history. Saving creates a linked reversal and corrected replacement.", style = MaterialTheme.typography.bodySmall)
                    Text("Voucher details", style = MaterialTheme.typography.titleSmall)
                    Text("Voucher No.: $originalVoucherNumber  •  Type: $originalVoucherType", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = voucherDate,
                        onValueChange = { voucherDate = it; error = "" },
                        label = { Text("Voucher Date — editable (YYYY-MM-DD)") },
                        supportingText = { Text("Change this date to correct the transaction date. The corrected voucher and its ledger posting will use this date.") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = bookName,
                        onValueChange = { bookName = it; error = "" },
                        label = { Text("Book / Family Name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text("Voucher Mode", style = MaterialTheme.typography.labelMedium)
                    val isInvoiceMode = voucherMode.startsWith("INVOICE", ignoreCase = true)
                    val isSingleMode = !voucherMode.endsWith("_DOUBLE", ignoreCase = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isInvoiceMode,
                            onClick = { voucherMode = "ACCOUNTING" + if (isSingleMode) "_SINGLE" else "_DOUBLE"; error = "" },
                            label = { Text("Accounting Voucher") }
                        )
                        FilterChip(
                            selected = isInvoiceMode,
                            onClick = { voucherMode = "INVOICE" + if (isSingleMode) "_SINGLE" else "_DOUBLE"; error = "" },
                            label = { Text("As Invoice") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isSingleMode,
                            onClick = { voucherMode = (if (isInvoiceMode) "INVOICE" else "ACCOUNTING") + "_SINGLE"; error = "" },
                            label = { Text("Single Entry") }
                        )
                        FilterChip(
                            selected = !isSingleMode,
                            onClick = { voucherMode = (if (isInvoiceMode) "INVOICE" else "ACCOUNTING") + "_DOUBLE"; error = "" },
                            label = { Text("Double Entry") }
                        )
                    }
                    OutlinedTextField(
                        value = referenceNo,
                        onValueChange = { referenceNo = it; error = "" },
                        label = { Text("Reference / Invoice / Cheque / UTR No.") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = bankReference,
                        onValueChange = { bankReference = it; error = "" },
                        label = { Text("Bank / UTR Reference (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = referenceDate,
                        onValueChange = { referenceDate = it; error = "" },
                        label = { Text("Reference Date (YYYY-MM-DD, optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = narration,
                        onValueChange = { narration = it; error = "" },
                        label = { Text("Narration / Particulars") },
                        placeholder = { Text("What is this voucher for?") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    OutlinedTextField(
                        value = preparedBy,
                        onValueChange = { preparedBy = it; error = "" },
                        label = { Text("Prepared By (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = approvedBy,
                        onValueChange = { approvedBy = it; error = "" },
                        label = { Text("Approved By (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text("Dr / Cr • Particulars (Ledger) • Debit (₹) • Credit (₹)", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Dr / Cr", modifier = Modifier.weight(0.55f), style = MaterialTheme.typography.labelSmall)
                        Text("Particulars (Ledger)", modifier = Modifier.weight(1.5f), style = MaterialTheme.typography.labelSmall)
                        Text("Debit ₹", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                        Text("Credit ₹", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                    }
                    lines.forEachIndexed { index, line ->
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(if (line.debit.isNotBlank()) "Dr" else if (line.credit.isNotBlank()) "Cr" else "—",
                                    modifier = Modifier.weight(0.55f), style = MaterialTheme.typography.bodySmall)
                                Column(modifier = Modifier.weight(1.5f)) {
                                    CorrectionLedgerPicker(
                                        selected = ledgers.firstOrNull { it.ledgerId == line.ledgerId }?.ledgerName ?: "Select ledger",
                                        ledgers = ledgers,
                                        onSelect = { selected -> lines[index] = line.copy(ledgerId = selected.ledgerId); error = "" }
                                    )
                                }
                                OutlinedTextField(
                                    value = line.debit,
                                    onValueChange = { value -> lines[index] = line.copy(debit = value, credit = if (value.isNotBlank()) "" else line.credit); error = "" },
                                    label = { Text("Dr") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = line.credit,
                                    onValueChange = { value -> lines[index] = line.copy(credit = value, debit = if (value.isNotBlank()) "" else line.debit); error = "" },
                                    label = { Text("Cr") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = line.billReferenceType,
                                    onValueChange = { value -> lines[index] = line.copy(billReferenceType = value); error = "" },
                                    label = { Text("Bill Ref Type") }, modifier = Modifier.weight(1f), singleLine = true
                                )
                                OutlinedTextField(
                                    value = line.billReference,
                                    onValueChange = { value -> lines[index] = line.copy(billReference = value); error = "" },
                                    label = { Text("Bill / Invoice Ref") }, modifier = Modifier.weight(1f), singleLine = true
                                )
                                OutlinedTextField(
                                    value = line.costCentre,
                                    onValueChange = { value -> lines[index] = line.copy(costCentre = value); error = "" },
                                    label = { Text("Cost Centre") }, modifier = Modifier.weight(1f), singleLine = true
                                )
                                if (lines.size > 2) TextButton(onClick = { lines.removeAt(index); error = "" }) { Text("Remove") }
                            }
                        }
                    }
                    val debitTotalPaise = lines.sumOf { line ->
                        runCatching { BigDecimal(line.debit.ifBlank { "0" }).movePointRight(2).longValueExact() }.getOrDefault(0L)
                    }
                    val creditTotalPaise = lines.sumOf { line ->
                        runCatching { BigDecimal(line.credit.ifBlank { "0" }).movePointRight(2).longValueExact() }.getOrDefault(0L)
                    }
                    Text("Total Debit: ₹${BigDecimal.valueOf(debitTotalPaise, 2).toPlainString()}    Total Credit: ₹${BigDecimal.valueOf(creditTotalPaise, 2).toPlainString()}",
                        style = MaterialTheme.typography.titleSmall)
                    Text(if (debitTotalPaise == creditTotalPaise && debitTotalPaise > 0L) "Debit and Credit are balanced." else "Debit and Credit must match and be non-zero.",
                        color = if (debitTotalPaise == creditTotalPaise && debitTotalPaise > 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(
                        onClick = {
                            lines.add(EditableVoucherLine("", "", "", "", "", ""))
                            error = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("＋ Add ledger line") }
                    Text(
                        "The corrected voucher receives a new system-generated voucher number. The original posted voucher remains in the audit trail.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(
                enabled = loaded && !loading && !saving,
                onClick = {
                    val parsedDate = runCatching { LocalDate.parse(voucherDate.trim()) }.getOrNull()
                    if (parsedDate == null) {
                        error = "Enter a valid date in YYYY-MM-DD format."
                        return@Button
                    }
                    val correctedLines = runCatching {
                        lines.map { line ->
                            val debit = line.debit.trim().takeIf { it.isNotEmpty() }?.let {
                                BigDecimal(it).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
                            } ?: 0L
                            val credit = line.credit.trim().takeIf { it.isNotEmpty() }?.let {
                                BigDecimal(it).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
                            } ?: 0L
                            JournalLineEntity(
                                lineId = "preview",
                                entryId = "preview",
                                ledgerId = line.ledgerId,
                                debitAmountPaise = debit,
                                creditAmountPaise = credit,
                                billReferenceType = line.billReferenceType.trim().ifBlank { null },
                                billReference = line.billReference.trim().ifBlank { null },
                                costCentre = line.costCentre.trim().ifBlank { null }
                            )
                        }
                    }.getOrElse {
                        error = "Enter valid positive INR amounts with up to two decimal places."
                        return@Button
                    }
                    val correctionMillis = parsedDate.atStartOfDay(IndianDateTime.zone).toInstant().toEpochMilli()
                    val parsedReferenceDate = runCatching {
                        referenceDate.trim().takeIf { it.isNotBlank() }?.let {
                            LocalDate.parse(it).atStartOfDay(IndianDateTime.zone).toInstant().toEpochMilli()
                        }
                    }.getOrElse {
                        error = "Enter a valid reference date in YYYY-MM-DD format."
                        return@Button
                    }
                    saving = true
                    error = ""
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) {
                                val correctionArgs = mapOf(
                                    "voucherId" to voucherId,
                                    "narration" to narration.trim(),
                                    "lines" to correctedLines,
                                    "correctionDate" to System.currentTimeMillis(),
                                    "voucherDate" to correctionMillis,
                                    "externalReference" to bankReference.trim().ifBlank { null },
                                    "referenceNumber" to referenceNo.trim().ifBlank { null },
                                    "referenceDate" to parsedReferenceDate,
                                    "voucherMode" to voucherMode.trim().ifBlank { "ACCOUNTING" },
                                    "bookName" to bookName.trim().ifBlank { null },
                                    "preparedBy" to preparedBy.trim().ifBlank { null },
                                    "approvedBy" to approvedBy.trim().ifBlank { null }
                                )
                                if (originalVoucherType.equals("OPENING_BALANCE", true)) {
                                    OpeningBalanceCorrectionService().correct(
                                        context = context,
                                        originalVoucherId = correctionArgs["voucherId"] as String,
                                        correctedNarration = correctionArgs["narration"] as String,
                                        correctedLines = correctionArgs["lines"] as List<JournalLineEntity>,
                                        correctionDate = correctionArgs["correctionDate"] as Long,
                                        correctedVoucherDate = correctionArgs["voucherDate"] as Long,
                                        correctedExternalReference = correctionArgs["externalReference"] as String?,
                                        correctedReferenceNumber = correctionArgs["referenceNumber"] as String?,
                                        correctedReferenceDate = correctionArgs["referenceDate"] as Long?,
                                        correctedVoucherMode = correctionArgs["voucherMode"] as String,
                                        correctedBookName = correctionArgs["bookName"] as String?,
                                        correctedPreparedBy = correctionArgs["preparedBy"] as String?,
                                        correctedApprovedBy = correctionArgs["approvedBy"] as String?
                                    )
                                } else {
                                    VoucherCorrectionService().correctVoucher(
                                        context = context,
                                        originalVoucherId = voucherId,
                                        correctedNarration = narration.trim(),
                                        correctedLines = correctedLines,
                                        correctionDate = System.currentTimeMillis(),
                                        correctedVoucherDate = correctionMillis,
                                        correctedExternalReference = bankReference.trim().ifBlank { null },
                                        correctedReferenceNumber = referenceNo.trim().ifBlank { null },
                                        correctedReferenceDate = parsedReferenceDate,
                                        correctedVoucherMode = voucherMode.trim().ifBlank { "ACCOUNTING" },
                                        correctedBookName = bookName.trim().ifBlank { null },
                                        correctedPreparedBy = preparedBy.trim().ifBlank { null },
                                        correctedApprovedBy = approvedBy.trim().ifBlank { null }
                                    )
                                }
                            }
                            if (result.success) onCorrected(result.message) else error = result.message
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            error = exception.message ?: "Unable to correct voucher."
                        } finally {
                            saving = false
                        }
                    }
                }
            ) { Text(if (saving) "Saving..." else "Save correction") }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CorrectionLedgerPicker(
    selected: String,
    ledgers: List<LedgerEntity>,
    onSelect: (LedgerEntity) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        TextButton(onClick = { expanded = true }) { Text(selected) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ledgers.forEach { ledger ->
                DropdownMenuItem(
                    text = { Text(ledger.ledgerName) },
                    onClick = { expanded = false; onSelect(ledger) }
                )
            }
        }
    }
}
