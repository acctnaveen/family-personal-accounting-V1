package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

/**
 * Voucher posting and edit form.
 *
 * Mobile layout: a full-screen page instead of an AlertDialog. Each journal
 * line is a card: ledger on its own row (opens a searchable picker), then
 * Debit and Credit side by side with a decimal keyboard. Bill and cost-centre
 * fields are tucked behind "More details" so the common case stays short.
 *
 * Validation and the saved output are unchanged from the previous version.
 */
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
    var pickerLineIndex by remember(voucher.voucherId) { mutableStateOf<Int?>(null) }
    val moreOpen = remember(voucher.voucherId) { mutableStateMapOf<String, Boolean>() }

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
    val canSave = balanced && narration.isNotBlank() && voucherDate.isNotBlank() &&
        lines.all { it.ledgerId.isNotBlank() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {

                // Header
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Voucher type: ${voucher.voucherType.replace('_', ' ')}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
                Box1px()

                // Body (scrolls; footer stays visible)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionTitle("Voucher details")
                    FormField(voucherNumber, { voucherNumber = it; error = "" }, "Voucher number")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FormField(voucherDate, { voucherDate = it; error = "" }, "Date", Modifier.weight(1f), placeholder = "2026-12-08")
                        FormField(referenceDate, { referenceDate = it }, "Reference date", Modifier.weight(1f), placeholder = "2026-12-08")
                    }
                    FormField(narration, { narration = it; error = "" }, "Narration", minLines = 2)

                    SectionTitle("Bank and reference")
                    FormField(externalReference, { externalReference = it }, "Bank / UTR reference")
                    FormField(referenceNumber, { referenceNumber = it }, "Reference / document no.")
                    FormField(bookName, { bookName = it }, "Book / family name")

                    SectionTitle("Approval")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FormField(preparedBy, { preparedBy = it }, "Prepared by", Modifier.weight(1f))
                        FormField(approvedBy, { approvedBy = it }, "Approved by", Modifier.weight(1f))
                    }

                    SectionTitle("Ledger lines")
                    Text(
                        "Each line needs exactly one amount, either Debit or Credit. Total Debit must equal total Credit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    lines.forEachIndexed { index, line ->
                        LineCard(
                            index = index,
                            line = line,
                            ledgerName = ledgers.firstOrNull { it.ledgerId == line.ledgerId }?.ledgerName,
                            showMore = moreOpen[line.lineId] == true,
                            allowRemove = allowAddRemove && lines.size > 2,
                            onPickLedger = { pickerLineIndex = index },
                            onToggleMore = { moreOpen[line.lineId] = moreOpen[line.lineId] != true },
                            onChange = { updated -> lines[index] = updated; error = "" },
                            onRemove = { lines.removeAt(index) }
                        )
                    }
                    if (allowAddRemove) {
                        OutlinedButton(
                            onClick = {
                                lines.add(CommonVoucherLineState(UUID.randomUUID().toString(), "", "", "", "", "", ""))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("+ Add ledger line") }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                Box1px()

                // Footer: totals, status and the primary action
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Dr ₹ ${moneyText(debitPaise)}", style = MaterialTheme.typography.titleSmall)
                        Text("Total Cr ₹ ${moneyText(creditPaise)}", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        if (balanced) "Debit and credit are balanced." else "Debit and credit must match, and each line needs one amount.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (balanced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    if (error.isNotBlank()) {
                        Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        enabled = canSave,
                        modifier = Modifier.fillMaxWidth(),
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
                }
            }
        }
    }

    pickerLineIndex?.let { index ->
        LedgerPickerDialog(
            ledgers = ledgers,
            selectedId = lines.getOrNull(index)?.ledgerId.orEmpty(),
            onDismiss = { pickerLineIndex = null },
            onPick = { ledger ->
                if (index < lines.size) lines[index] = lines[index].copy(ledgerId = ledger.ledgerId)
                pickerLineIndex = null
                error = ""
            }
        )
    }
}

@Composable
private fun LineCard(
    index: Int,
    line: CommonVoucherLineState,
    ledgerName: String?,
    showMore: Boolean,
    allowRemove: Boolean,
    onPickLedger: () -> Unit,
    onToggleMore: () -> Unit,
    onChange: (CommonVoucherLineState) -> Unit,
    onRemove: () -> Unit
) {
    val side = when {
        line.debit.isNotBlank() -> "Dr"
        line.credit.isNotBlank() -> "Cr"
        else -> "—"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Line ${index + 1}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Text(side, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (allowRemove) {
                    TextButton(onClick = onRemove) { Text("Remove") }
                }
            }

            // Ledger on its own row, full width. Tapping opens the searchable picker.
            OutlinedButton(onClick = onPickLedger, modifier = Modifier.fillMaxWidth()) {
                Text(
                    ledgerName ?: "Select ledger",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Start
                )
            }

            // Debit and credit side by side, with a decimal keyboard.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = line.debit,
                    onValueChange = { value ->
                        onChange(line.copy(debit = value, credit = if (value.isNotBlank()) "" else line.credit))
                    },
                    label = { Text("Debit (₹)") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = line.credit,
                    onValueChange = { value ->
                        onChange(line.copy(credit = value, debit = if (value.isNotBlank()) "" else line.debit))
                    },
                    label = { Text("Credit (₹)") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }

            TextButton(onClick = onToggleMore) {
                Text(if (showMore) "Hide details" else "More details (bill, cost centre)")
            }
            if (showMore) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = line.billReferenceType,
                        onValueChange = { onChange(line.copy(billReferenceType = it)) },
                        label = { Text("Bill ref type") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = line.billReference,
                        onValueChange = { onChange(line.copy(billReference = it)) },
                        label = { Text("Bill / invoice") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = line.costCentre,
                    onValueChange = { onChange(line.copy(costCentre = it)) },
                    label = { Text("Cost centre (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun LedgerPickerDialog(
    ledgers: List<LedgerEntity>,
    selectedId: String,
    onDismiss: () -> Unit,
    onPick: (LedgerEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val parentIds = remember(ledgers) { ledgers.mapNotNull { it.parentLedgerId }.toSet() }
    val options = remember(ledgers, query) {
        ledgers
            .filter { it.isActive && it.ledgerId !in parentIds }
            .filter {
                query.isBlank() ||
                    it.ledgerName.contains(query, ignoreCase = true) ||
                    it.ledgerCode.contains(query, ignoreCase = true)
            }
            .sortedBy { it.ledgerName.lowercase() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Select ledger", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search by name or code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(options, key = { it.ledgerId }) { ledger ->
                        val selected = ledger.ledgerId == selectedId
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(ledger) }
                                .padding(vertical = 12.dp)
                        ) {
                            Text(
                                ledger.ledgerName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                ledger.ledgerCode,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box1px()
                    }
                    if (options.isEmpty()) {
                        item {
                            Text(
                                "No ledger matches this search.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun FormField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    placeholder: String? = null,
    minLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = minLines == 1,
        minLines = minLines,
        modifier = modifier
    )
}

/** A 1 dp separator. Used instead of HorizontalDivider to avoid a material3 version dependency. */
@Composable
private fun Box1px() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

private fun parseMoneyPaise(value: String): Long? = try {
    if (value.isBlank()) 0L else BigDecimal(value.trim())
        .setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
} catch (_: Exception) { null }

private fun moneyText(paise: Long): String =
    BigDecimal.valueOf(paise, 2).toPlainString()
