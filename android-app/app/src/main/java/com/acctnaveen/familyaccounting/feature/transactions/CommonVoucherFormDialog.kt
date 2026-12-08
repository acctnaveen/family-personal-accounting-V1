package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.DialogProperties
import android.view.WindowManager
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
 * Mobile layout: a full-screen, Tally-inspired voucher page. Voucher
 * identity, date and narration come first; journal lines follow as ledger
 * rows with Debit and Credit fields. Secondary voucher metadata is grouped
 * under Additional details, while bill/cost-centre fields remain per line.
 *
 * Accounting validation, journal mapping and the save/post callback contract
 * are intentionally unchanged by this presentation-only layout.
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
    allowVoucherModeEdit: Boolean = false,
    voucherNumberEditable: Boolean = true,
    isSaving: Boolean = false,
    saveError: String? = null,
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
    var voucherMode by remember(voucher.voucherId) { mutableStateOf(voucher.voucherMode) }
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
    var additionalDetailsOpen by remember(voucher.voucherId) { mutableStateOf(false) }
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
    val validLines = lines.all { hasValidVoucherLineAmounts(it.debit, it.credit) }
    val debitPaise = lines.sumOf { parseVoucherAmountPaise(it.debit) ?: 0L }
    val creditPaise = lines.sumOf { parseVoucherAmountPaise(it.credit) ?: 0L }
    val balanced = validLines && debitPaise > 0L && debitPaise == creditPaise
    val validDates = runCatching { LocalDate.parse(voucherDate) }.isSuccess &&
        (referenceDate.isBlank() || runCatching { LocalDate.parse(referenceDate) }.isSuccess)
    val canSave = balanced && validDates && narration.isNotBlank() &&
        lines.all { it.ledgerId.isNotBlank() }
    val validationMessage = when {
        !validLines -> "Enter exactly one positive Debit or Credit amount per line (maximum 2 decimal places)."
        debitPaise <= 0L || debitPaise != creditPaise -> "Total Debit and Credit must match."
        !validDates -> "Enter valid dates in YYYY-MM-DD format."
        narration.isBlank() -> "Narration is required."
        lines.any { it.ledgerId.isBlank() } -> "Select a ledger for every line."
        else -> "Debit and credit are balanced. Ready to save."
    }

    fun submitVoucher() {
        if (!canSave || isSaving) return
        try {
            val dateMillis = IndianDateTime.startOfDay(LocalDate.parse(voucherDate))
            val referenceDateMillis = referenceDate.trim().takeIf { it.isNotBlank() }
                ?.let { IndianDateTime.startOfDay(LocalDate.parse(it)) }
            val updatedVoucher = voucher.copy(
                voucherNumber = voucherNumber.trim(),
                voucherDate = dateMillis,
                narration = narration.trim(),
                voucherMode = voucherMode,
                externalReference = externalReference.trim().ifBlank { null },
                referenceNumber = referenceNumber.trim().ifBlank { null },
                referenceDate = referenceDateMillis,
                bookName = bookName.trim().ifBlank { null },
                preparedBy = preparedBy.trim().ifBlank { null },
                approvedBy = approvedBy.trim().ifBlank { null }
            )
            val updatedEntry = entry.copy(postingDate = dateMillis)
            val updatedLines = lines.map { line ->
                val debit = parseVoucherAmountPaise(line.debit)
                    ?: throw IllegalArgumentException("Enter a valid debit amount.")
                val credit = parseVoucherAmountPaise(line.credit)
                    ?: throw IllegalArgumentException("Enter a valid credit amount.")
                require(hasValidVoucherLineAmounts(line.debit, line.credit)) {
                    "Each line must have exactly one positive debit or credit amount, with up to 2 decimal places."
                }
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // A Compose Dialog owns a separate Android Window. The Activity's
        // manifest soft-input setting does not configure this Window.
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            // Apply IME insets to the dialog as a whole. This keeps the header
            // action and footer above the keyboard while the middle form scrolls.
            Column(modifier = Modifier.fillMaxSize().imePadding()) {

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
                        Text(
                            if (canSave) "Ready to save" else validationMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (canSave) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            maxLines = 2
                        )
                    }
                    Button(
                        enabled = canSave && !isSaving,
                        onClick = { submitVoucher() }
                    ) {
                        Text(
                            when {
                                isSaving -> "Saving..."
                                confirmLabel.contains("correction", ignoreCase = true) -> "Save"
                                else -> "Post"
                            }
                        )
                    }
                    TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") }
                }
                Separator()

                // Body (scrolls; footer stays visible)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Classic voucher header: essential identity and narration first.
                    SectionTitle("Voucher details")
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        if (maxWidth < 480.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FormField(voucherNumber, { voucherNumber = it; error = "" }, "Voucher number", enabled = voucherNumberEditable)
                                FormField(voucherDate, { voucherDate = it; error = "" }, "Date (YYYY-MM-DD)")
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FormField(voucherNumber, { voucherNumber = it; error = "" }, "Voucher number", Modifier.weight(1f), enabled = voucherNumberEditable)
                                FormField(voucherDate, { voucherDate = it; error = "" }, "Date (YYYY-MM-DD)", Modifier.weight(1f))
                            }
                        }
                    }
                    FormField(narration, { narration = it; error = "" }, "Narration", minLines = 2)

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

                    // Keep secondary voucher metadata available without crowding the mobile entry flow.
                    OutlinedButton(
                        onClick = { additionalDetailsOpen = !additionalDetailsOpen },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (additionalDetailsOpen) "Hide additional details" else "Additional voucher details")
                    }
                    if (additionalDetailsOpen) {
                        if (allowVoucherModeEdit) {
                            SectionTitle("Voucher mode")
                            val invoiceMode = voucherMode.startsWith("INVOICE", ignoreCase = true)
                            val singleMode = !voucherMode.endsWith("_DOUBLE", ignoreCase = true)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FilterChip(
                                    selected = !invoiceMode,
                                    onClick = { voucherMode = "ACCOUNTING" + if (singleMode) "_SINGLE" else "_DOUBLE" },
                                    label = { Text("Accounting") }
                                )
                                FilterChip(
                                    selected = invoiceMode,
                                    onClick = { voucherMode = "INVOICE" + if (singleMode) "_SINGLE" else "_DOUBLE" },
                                    label = { Text("Invoice") }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FilterChip(
                                    selected = singleMode,
                                    onClick = { voucherMode = (if (invoiceMode) "INVOICE" else "ACCOUNTING") + "_SINGLE" },
                                    label = { Text("Single entry") }
                                )
                                FilterChip(
                                    selected = !singleMode,
                                    onClick = { voucherMode = (if (invoiceMode) "INVOICE" else "ACCOUNTING") + "_DOUBLE" },
                                    label = { Text("Double entry") }
                                )
                            }
                        }
                        SectionTitle("Bank and reference")
                        FormField(externalReference, { externalReference = it }, "Bank / UTR reference")
                        FormField(referenceNumber, { referenceNumber = it }, "Reference / document no.")
                        FormField(referenceDate, { referenceDate = it }, "Reference date (YYYY-MM-DD)")
                        FormField(bookName, { bookName = it }, "Book / family name")

                        SectionTitle("Approval")
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            if (maxWidth < 480.dp) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FormField(preparedBy, { preparedBy = it }, "Prepared by")
                                    FormField(approvedBy, { approvedBy = it }, "Approved by")
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    FormField(preparedBy, { preparedBy = it }, "Prepared by", Modifier.weight(1f))
                                    FormField(approvedBy, { approvedBy = it }, "Approved by", Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                Separator()

                // Footer: totals, status and the primary action
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Dr ₹ ${moneyText(debitPaise)}", style = MaterialTheme.typography.titleSmall)
                        Text("Total Cr ₹ ${moneyText(creditPaise)}", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        validationMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (canSave) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    if (error.isNotBlank() || !saveError.isNullOrBlank()) {
                        Text(
                            error.ifBlank { saveError.orEmpty() },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Button(
                        enabled = canSave && !isSaving,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { submitVoucher() }
                    ) {
                        Text(if (isSaving) "Saving..." else confirmLabel)
                    }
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
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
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
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = line.credit,
                    onValueChange = { value ->
                        onChange(line.copy(credit = value, debit = if (value.isNotBlank()) "" else line.debit))
                    },
                    label = { Text("Credit (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }

            TextButton(onClick = onToggleMore) {
                Text(if (showMore) "Hide details" else "More details (bill, cost centre)")
            }
            if (showMore) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    if (maxWidth < 480.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = line.billReferenceType,
                                onValueChange = { onChange(line.copy(billReferenceType = it)) },
                                label = { Text("Bill ref type") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = line.billReference,
                                onValueChange = { onChange(line.copy(billReference = it)) },
                                label = { Text("Bill / invoice") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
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
                    }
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
            Column(modifier = Modifier.fillMaxSize().imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        Separator()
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
    minLines: Int = 1,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = minLines == 1,
        minLines = minLines,
        enabled = enabled,
        modifier = modifier
    )
}

/** A 1 dp separator, used instead of HorizontalDivider to avoid a material3 version dependency. */
@Composable
private fun Separator() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

internal fun parseVoucherAmountPaise(value: String): Long? = try {
    if (value.isBlank()) 0L else BigDecimal(value.trim())
        .setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
} catch (_: Exception) { null }

internal fun isValidVoucherAmountInput(value: String): Boolean {
    if (value.isBlank()) return true
    if (!value.matches(Regex("(?:\\d+(?:\\.\\d{0,2})?|\\.\\d{1,2})"))) return false
    return parseVoucherAmountPaise(value)?.let { it >= 0L } == true
}

internal fun hasValidVoucherLineAmounts(debit: String, credit: String): Boolean {
    if (!isValidVoucherAmountInput(debit) || !isValidVoucherAmountInput(credit)) return false
    val debitPaise = parseVoucherAmountPaise(debit) ?: return false
    val creditPaise = parseVoucherAmountPaise(credit) ?: return false
    return (debitPaise > 0L) xor (creditPaise > 0L)
}

private fun moneyText(paise: Long): String =
    BigDecimal.valueOf(paise, 2).toPlainString()
