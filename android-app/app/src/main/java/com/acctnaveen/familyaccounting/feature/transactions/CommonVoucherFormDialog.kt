package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

private data class CommonVoucherLineState(
    val lineId: String,
    val ledgerId: String,
    val debit: String,
    val credit: String,
    val billReferenceType: String,
    val billReference: String,
    val costCentre: String
)

@Composable
fun CommonVoucherFormDialog(
    voucher: VoucherEntity,
    entry: JournalEntryEntity,
    journalLines: List<JournalLineEntity>,
    ledgers: List<LedgerEntity>,
    title: String = "Review and post voucher",
    confirmLabel: String = "Save and Post",
    allowAddRemove: Boolean = true,
    onDismiss: () -> Unit,
    onSave: (VoucherEntity, JournalEntryEntity, List<JournalLineEntity>) -> Unit
) {
    var voucherNumber by remember(voucher.voucherId) { mutableStateOf(voucher.voucherNumber) }
    var voucherDate by remember(voucher.voucherId) {
        mutableStateOf(
            Instant.ofEpochMilli(voucher.voucherDate)
                .atZone(IndianDateTime.zone).toLocalDate().toString()
        )
    }
    var narration by remember(voucher.voucherId) { mutableStateOf(voucher.narration) }
    var bookName by remember(voucher.voucherId) { mutableStateOf(voucher.bookName.orEmpty()) }
    var externalReference by remember(voucher.voucherId) { mutableStateOf(voucher.externalReference.orEmpty()) }
    var referenceNumber by remember(voucher.voucherId) { mutableStateOf(voucher.referenceNumber.orEmpty()) }
    var referenceDate by remember(voucher.voucherId) {
        mutableStateOf(voucher.referenceDate?.let {
            Instant.ofEpochMilli(it).atZone(IndianDateTime.zone).toLocalDate().toString()
        }.orEmpty())
    }
    var preparedBy by remember(voucher.voucherId) { mutableStateOf(voucher.preparedBy.orEmpty()) }
    var approvedBy by remember(voucher.voucherId) { mutableStateOf(voucher.approvedBy.orEmpty()) }
    var error by remember(voucher.voucherId) { mutableStateOf("") }
    val lines = remember(voucher.voucherId) {
        mutableStateListOf<CommonVoucherLineState>().apply {
            journalLines.forEach { line ->
                add(
                    CommonVoucherLineState(
                        lineId = line.lineId,
                        ledgerId = line.ledgerId,
                        debit = if (line.debitAmountPaise == 0L) "" else moneyText(line.debitAmountPaise),
                        credit = if (line.creditAmountPaise == 0L) "" else moneyText(line.creditAmountPaise),
                        billReferenceType = line.billReferenceType.orEmpty(),
                        billReference = line.billReference.orEmpty(),
                        costCentre = line.costCentre.orEmpty()
                    )
                )
            }
        }
    }
    val debitPaise = lines.sumOf { parseMoneyPaise(it.debit) ?: 0L }
    val creditPaise = lines.sumOf { parseMoneyPaise(it.credit) ?: 0L }
    val balanced = debitPaise > 0L && debitPaise == creditPaise &&
        lines.all { (it.debit.isBlank()) xor (it.credit.isBlank()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text("Voucher Type: ${voucher.voucherType.replace('_', ' ')}", style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = voucherNumber,
                    onValueChange = { voucherNumber = it; error = "" },
                    label = { Text("Voucher No.") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = voucherDate,
                    onValueChange = { voucherDate = it; error = "" },
                    label = { Text("Date (YYYY-MM-DD)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = narration,
                    onValueChange = { narration = it; error = "" },
                    label = { Text("Narration") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                OutlinedTextField(
                    value = bookName,
                    onValueChange = { bookName = it },
                    label = { Text("Book / Family Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = referenceNumber,
                    onValueChange = { referenceNumber = it },
                    label = { Text("Reference / Document No.") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = externalReference,
                    onValueChange = { externalReference = it },
                    label = { Text("Bank / UTR Reference") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = referenceDate,
                    onValueChange = { referenceDate = it },
                    label = { Text("Reference Date (YYYY-MM-DD)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = preparedBy,
                    onValueChange = { preparedBy = it },
                    label = { Text("Prepared By") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = approvedBy,
                    onValueChange = { approvedBy = it },
                    label = { Text("Approved By") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text("Dr / Cr | Particulars (Ledger) | Debit (₹) | Credit (₹)", style = MaterialTheme.typography.titleSmall)
                lines.forEachIndexed { index, line ->
                    var expanded by remember(voucher.voucherId, index) { mutableStateOf(false) }
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(if (line.debit.isNotBlank()) "Dr" else if (line.credit.isNotBlank()) "Cr" else "—",
                                modifier = Modifier.weight(0.35f), style = MaterialTheme.typography.labelSmall)
                            Column(modifier = Modifier.weight(1.35f)) {
                                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text(ledgers.firstOrNull { it.ledgerId == line.ledgerId }?.ledgerName ?: "Select ledger")
                                }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    val parentIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
                                    ledgers.filter { it.isActive && it.ledgerId !in parentIds }
                                        .sortedBy { it.ledgerName.lowercase() }.forEach { ledger ->
                                        DropdownMenuItem(
                                            text = { Text(ledger.ledgerName) },
                                            onClick = {
                                                lines[index] = lines[index].copy(ledgerId = ledger.ledgerId)
                                                expanded = false
                                                error = ""
                                            }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = line.debit,
                                onValueChange = { value -> lines[index] = line.copy(debit = value, credit = if (value.isNotBlank()) "" else line.credit); error = "" },
                                label = { Text("Dr") },
                                modifier = Modifier.weight(0.85f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = line.credit,
                                onValueChange = { value -> lines[index] = line.copy(credit = value, debit = if (value.isNotBlank()) "" else line.debit); error = "" },
                                label = { Text("Cr") },
                                modifier = Modifier.weight(0.85f),
                                singleLine = true
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(value = line.billReferenceType, onValueChange = { lines[index] = line.copy(billReferenceType = it) },
                                label = { Text("Bill Ref Type") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = line.billReference, onValueChange = { lines[index] = line.copy(billReference = it) },
                                label = { Text("Bill / Invoice Ref") }, modifier = Modifier.weight(1f), singleLine = true)
                            if (allowAddRemove) {
                                TextButton(onClick = { if (lines.size > 2) lines.removeAt(index) }, enabled = lines.size > 2) { Text("Remove") }
                            }
                        }
                        OutlinedTextField(value = line.costCentre, onValueChange = { lines[index] = line.copy(costCentre = it) },
                            label = { Text("Cost Centre (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    }
                }
                if (allowAddRemove) {
                    TextButton(onClick = {
                        lines.add(CommonVoucherLineState(UUID.randomUUID().toString(), "", "", "", "", "", ""))
                    }) { Text("＋ Add Ledger Line") }
                }
                Text("Total Debit: ₹${moneyText(debitPaise)}     Total Credit: ₹${moneyText(creditPaise)}",
                    style = MaterialTheme.typography.titleSmall)
                Text(
                    if (balanced) "Debit and Credit are balanced." else "Debit and Credit must match and be non-zero.",
                    color = if (balanced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(
                enabled = balanced && narration.isNotBlank() && voucherDate.isNotBlank() &&
                    lines.all { it.ledgerId.isNotBlank() },
                onClick = {
                    try {
                        val dateMillis = IndianDateTime.startOfDay(LocalDate.parse(voucherDate))
                        val referenceDateMillis = referenceDate.trim().takeIf { it.isNotBlank() }
                            ?.let { IndianDateTime.startOfDay(LocalDate.parse(it)) }
                        val updatedVoucher = voucher.copy(
                            voucherNumber = voucherNumber.trim(),
                            voucherDate = dateMillis,
                            narration = narration.trim(),
                            externalReference = externalReference.trim().ifBlank { null },
                            referenceNumber = referenceNumber.trim().ifBlank { null },
                            referenceDate = referenceDateMillis,
                            bookName = bookName.trim().ifBlank { null },
                            preparedBy = preparedBy.trim().ifBlank { null },
                            approvedBy = approvedBy.trim().ifBlank { null }
                        )
                        val updatedEntry = entry.copy(postingDate = dateMillis)
                        val updatedLines = lines.map { line ->
                            val debit = parseMoneyPaise(line.debit) ?: 0L
                            val credit = parseMoneyPaise(line.credit) ?: 0L
                            require((debit > 0L) xor (credit > 0L)) { "Each line must have either a debit or credit amount." }
                            JournalLineEntity(
                                lineId = line.lineId.ifBlank { UUID.randomUUID().toString() },
                                entryId = entry.entryId,
                                ledgerId = line.ledgerId,
                                debitAmountPaise = debit,
                                creditAmountPaise = credit,
                                billReferenceType = line.billReferenceType.trim().ifBlank { null },
                                billReference = line.billReference.trim().ifBlank { null },
                                costCentre = line.costCentre.trim().ifBlank { null }
                            )
                        }
                        onSave(updatedVoucher, updatedEntry, updatedLines)
                    } catch (exception: Exception) {
                        error = exception.message ?: "Please check the voucher details."
                    }
                }
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun parseMoneyPaise(value: String): Long? = try {
    if (value.isBlank()) 0L else BigDecimal(value.trim())
        .setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
} catch (_: Exception) { null }

private fun moneyText(paise: Long): String =
    BigDecimal.valueOf(paise, 2).toPlainString()
