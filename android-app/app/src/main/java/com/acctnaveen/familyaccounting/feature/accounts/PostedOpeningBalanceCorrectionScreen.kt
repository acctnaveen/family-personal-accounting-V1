package com.acctnaveen.familyaccounting.feature.accounts

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.OpeningBalanceCorrectionPreview
import com.acctnaveen.familyaccounting.domain.accounting.OpeningBalanceCorrectionService
import com.acctnaveen.familyaccounting.data.repository.ValidatedReportSnapshotRepository
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import com.acctnaveen.familyaccounting.feature.reports.StandardLedgerHistoryRow
import com.acctnaveen.familyaccounting.feature.reports.StandardLedgerHistoryTable
import com.acctnaveen.familyaccounting.feature.reports.StandardHistoryExcelExportActions
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime

private data class EditableOpeningLine(
    val original: JournalLineEntity,
    val ledgerName: String,
    val amountText: String,
    val isDebit: Boolean,
    val billReferenceType: String,
    val billReference: String,
    val costCentre: String
)

@Composable
fun PostedOpeningBalanceCorrectionScreen(initialLedgerId: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember(context) { DatabaseProvider.getDatabase(context.applicationContext) }
    val correctionService = remember { OpeningBalanceCorrectionService() }
    val rows = remember { mutableStateListOf<EditableOpeningLine>() }
    val openingVouchers = remember { mutableStateListOf<VoucherEntity>() }
    var historyRows by remember { mutableStateOf<List<StandardLedgerHistoryRow>>(emptyList()) }

    var voucher by remember { mutableStateOf<VoucherEntity?>(null) }
    var voucherDate by remember { mutableStateOf("") }
    var referenceNo by remember { mutableStateOf("") }
    var bankReference by remember { mutableStateOf("") }
    var referenceDate by remember { mutableStateOf("") }
    var voucherMode by remember { mutableStateOf("ACCOUNTING_DOUBLE") }
    var bookName by remember { mutableStateOf("") }
    var preparedBy by remember { mutableStateOf("") }
    var approvedBy by remember { mutableStateOf("") }
    var voucherNarration by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var alreadyCorrected by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<OpeningBalanceCorrectionPreview?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    suspend fun selectOpeningVoucher(openingVoucher: VoucherEntity) {
        loading = true
        try {
            voucher = openingVoucher
            voucherNarration = openingVoucher.narration
            voucherDate = Instant.ofEpochMilli(openingVoucher.voucherDate)
                .atZone(IndianDateTime.zone).toLocalDate().toString()
            referenceNo = openingVoucher.referenceNumber.orEmpty()
            bankReference = openingVoucher.externalReference.orEmpty()
            referenceDate = openingVoucher.referenceDate?.let {
                Instant.ofEpochMilli(it).atZone(IndianDateTime.zone).toLocalDate().toString()
            }.orEmpty()
            voucherMode = openingVoucher.voucherMode
            bookName = openingVoucher.bookName.orEmpty()
            preparedBy = openingVoucher.preparedBy.orEmpty()
            approvedBy = openingVoucher.approvedBy.orEmpty()
            rows.clear()
            preview = null
            // The immutable voucher ID relationship is authoritative. Keep
            // the narration fallback for older reversals created before the link
            // was persisted, so historic corrections cannot be repeated.
            val voucherDao = database.voucherDao()
            val linkedReversal = voucherDao
                .getReversalForOriginalVoucherId(openingVoucher.voucherId)
            val legacyNarrationMarker = "Reversal of ${openingVoucher.voucherNumber} |"
            alreadyCorrected = linkedReversal != null ||
                voucherDao.getReversalForOriginalVoucher(legacyNarrationMarker) != null
            val entries = database.journalEntryDao().getByVoucherId(openingVoucher.voucherId)
            val lines = database.journalLineDao().getByEntryIds(entries.map { it.entryId })
            val ledgers = database.ledgerDao().getAll().associateBy { it.ledgerId }
            rows.addAll(lines.mapNotNull { line ->
                val ledger = ledgers[line.ledgerId] ?: return@mapNotNull null
                val debit = line.debitAmountPaise > 0L
                val paise = if (debit) line.debitAmountPaise else line.creditAmountPaise
                EditableOpeningLine(
                    original = line,
                    ledgerName = ledger.ledgerName,
                    amountText = BigDecimal.valueOf(paise, 2).toPlainString(),
                    isDebit = debit,
                    billReferenceType = line.billReferenceType.orEmpty(),
                    billReference = line.billReference.orEmpty(),
                    costCentre = line.costCentre.orEmpty()
                )
            })
            status = null
            error = false
        } catch (exception: Exception) {
            status = exception.message ?: "Unable to load the selected opening-balance batch."
            error = true
        } finally {
            loading = false
        }
    }

    fun load() {
        scope.launch {
            loading = true
            try {
                val allBatches = database.voucherDao().getAll()
                    .filter { it.voucherType.equals("OPENING_BALANCE", true) }
                    .sortedByDescending { it.voucherDate }
                val ledgerBatchIds = initialLedgerId
                    ?.takeIf { it.isNotBlank() }
                    ?.let { database.journalEntryDao().getOpeningBalanceVoucherIdsForLedger(it).toSet() }
                val batches = if (ledgerBatchIds == null) {
                    allBatches
                } else {
                    allBatches.filter { it.voucherId in ledgerBatchIds }
                }
                openingVouchers.clear()
                openingVouchers.addAll(batches)
                val snapshot = ValidatedReportSnapshotRepository(context.applicationContext).load()
                val allowedVoucherIds = batches.map { it.voucherId }.toSet()
                val linesByEntry = snapshot.lines.groupBy { it.entryId }
                val runningByLedger = mutableMapOf<String, Long>()
                val balanceByLine = mutableMapOf<String, Long>()
                snapshot.lines.sortedWith(
                    compareBy<PostedGlLine> { it.postingDate ?: Long.MIN_VALUE }
                        .thenBy { it.postingSequence ?: Long.MAX_VALUE }
                        .thenBy { it.entryId }
                        .thenBy { it.lineId }
                ).forEach { line ->
                    val movement = Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                    val balance = Math.addExact(runningByLedger[line.ledgerId] ?: 0L, movement)
                    runningByLedger[line.ledgerId] = balance
                    balanceByLine[line.lineId] = balance
                }
                historyRows = snapshot.lines.filter { it.voucherId != null && it.voucherId in allowedVoucherIds }
                    .mapNotNull { line ->
                        val voucherId = line.voucherId ?: return@mapNotNull null
                        val date = line.postingDate ?: return@mapNotNull null
                        val counterpart = linesByEntry[line.entryId].orEmpty()
                            .filter { it.ledgerId != line.ledgerId }
                            .mapNotNull { snapshot.ledgers[it.ledgerId]?.ledgerName }
                            .distinct()
                            .joinToString(", ")
                        StandardLedgerHistoryRow(
                            id = line.lineId,
                            voucherId = voucherId,
                            date = date,
                            voucherNo = line.voucherNumber.orEmpty(),
                            particulars = listOf(
                                snapshot.ledgers[line.ledgerId]?.ledgerName.orEmpty(),
                                counterpart,
                                line.voucherNarration.orEmpty()
                            ).filter { it.isNotBlank() }.joinToString(" • ")
                                .ifBlank { line.voucherType ?: "Opening balance" },
                            debitPaise = line.debitAmountPaise,
                            creditPaise = line.creditAmountPaise,
                            runningBalancePaise = balanceByLine[line.lineId] ?: 0L,
                            postingSequence = line.postingSequence ?: Long.MIN_VALUE
                        )
                    }
                    .sortedWith(compareByDescending<StandardLedgerHistoryRow> { it.date }.thenByDescending { it.postingSequence }.thenByDescending { it.id })
                if (batches.isNotEmpty()) {
                    selectOpeningVoucher(batches.first())
                } else {
                    voucher = null
                    rows.clear()
                    alreadyCorrected = false
                }
            } catch (exception: Exception) {
                status = exception.message ?: "Unable to load posted opening balances."
                error = true
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(database, initialLedgerId) { load() }

    fun buildCorrectedLines(): List<JournalLineEntity>? {
        return try {
            rows.map { row ->
                val paise = BigDecimal(row.amountText.trim())
                    .setScale(2, RoundingMode.UNNECESSARY)
                    .movePointRight(2)
                    .longValueExact()
                require(paise > 0L) { "Every opening-balance line must have an amount greater than zero." }
                row.original.copy(
                    lineId = "preview-${row.original.lineId}",
                    debitAmountPaise = if (row.isDebit) paise else 0L,
                    creditAmountPaise = if (row.isDebit) 0L else paise,
                    billReferenceType = row.billReferenceType.trim().ifBlank { null },
                    billReference = row.billReference.trim().ifBlank { null },
                    costCentre = row.costCentre.trim().ifBlank { null }
                )
            }
        } catch (_: Exception) {
            status = "Enter a valid positive amount with up to 2 decimal places for every line."
            error = true
            null
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FinanceScreenHero(
            eyebrow = "EXISTING ENTRIES • EDIT / CORRECT",
            title = "Find & Edit Existing Opening Balances",
            description = "Choose the posted opening-balance voucher you want to correct. The original entry stays in audit history; a linked reversal and replacement are posted."
        )

        if (loading) {
            Text("Loading posted opening balances…")
        } else if (voucher == null) {
            Text(if (initialLedgerId.isNullOrBlank()) "No opening-balance voucher has been posted yet. Enter the starting balances above." else "No opening-balance voucher contains this ledger yet. You can enter its starting balance above.")
        } else {
            Text(
                "Step 1 — Select the opening balance you want to edit",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "${openingVouchers.size} posted opening-balance voucher(s). Tap the button on the correct voucher; the newest one is selected by default.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                openingVouchers.forEach { batch ->
                    val selected = batch.voucherId == voucher?.voucherId
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Voucher ${batch.voucherNumber.ifBlank { "Opening Balance" }}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                Instant.ofEpochMilli(batch.voucherDate)
                                    .atZone(IndianDateTime.zone).toLocalDate().toString() +
                                    " • " + batch.narration,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    if (!busy && !loading && !selected) {
                                        scope.launch { selectOpeningVoucher(batch) }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !busy && !loading
                            ) {
                                Text(if (selected) "✓ Selected — Edit this voucher below" else "Select this voucher to edit")
                            }
                        }
                    }
                }
            }
            Text("Step 2 — Review history and make corrections", style = MaterialTheme.typography.titleMedium)
            StandardHistoryExcelExportActions("Opening Balance History", historyRows)
            StandardLedgerHistoryTable(
                rows = historyRows,
                maxHeight = 280.dp,
                onRowClick = { historyRow ->
                    val selected = openingVouchers.firstOrNull { it.voucherId == historyRow.voucherId }
                    if (selected != null && selected.voucherId != voucher?.voucherId && !busy) {
                        scope.launch { selectOpeningVoucher(selected) }
                    }
                }
            )

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Voucher ${voucher!!.voucherNumber}", style = MaterialTheme.typography.titleMedium)
                    Text(voucher!!.narration, style = MaterialTheme.typography.bodyMedium)
                    if (alreadyCorrected) {
                        Text(
                            "This opening balance has already been corrected. The original and correction vouchers remain in your audit history.",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Text("Step 3 — Edit the selected voucher", style = MaterialTheme.typography.titleMedium)
                        Text("Change the date, account balance, Debit / Credit side or reference details below. Then select Review Correction to check the changes before confirming.")
                        OutlinedTextField(value = voucherDate, onValueChange = { voucherDate = it }, label = { Text("Opening Voucher Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = referenceNo, onValueChange = { referenceNo = it }, label = { Text("Reference / Document No.") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = bankReference, onValueChange = { bankReference = it }, label = { Text("Bank / UTR Reference") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = referenceDate, onValueChange = { referenceDate = it }, label = { Text("Reference Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = voucherMode, onValueChange = { voucherMode = it }, label = { Text("Voucher Mode") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = bookName, onValueChange = { bookName = it }, label = { Text("Book / Family Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = preparedBy, onValueChange = { preparedBy = it }, label = { Text("Prepared By") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = approvedBy, onValueChange = { approvedBy = it }, label = { Text("Approved By") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = voucherNarration, onValueChange = { voucherNarration = it }, label = { Text("Narration") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    }
                }
            }

            if (!alreadyCorrected) {
                // This screen is hosted inside the Accounts screen's parent
                // LazyColumn. Render rows as ordinary Column children so Compose
                // never measures a second vertical scroller with infinite height.
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEachIndexed { index, row ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text(row.ledgerName, style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = row.billReferenceType,
                                    onValueChange = { value -> rows[index] = row.copy(billReferenceType = value) },
                                    label = { Text("Bill Reference Type (New Ref / Agst Ref)") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = row.billReference,
                                    onValueChange = { value -> rows[index] = row.copy(billReference = value) },
                                    label = { Text("Bill / Invoice Reference") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = row.costCentre,
                                    onValueChange = { value -> rows[index] = row.copy(costCentre = value) },
                                    label = { Text("Cost Centre (optional)") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = row.amountText,
                                    onValueChange = { value ->
                                        rows[index] = row.copy(amountText = value.filter { it.isDigit() || it == '.' })
                                    },
                                    label = { Text("Correct amount (₹)") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { rows[index] = row.copy(isDebit = true) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text(if (row.isDebit) "✓ Debit" else "Debit") }
                                    OutlinedButton(
                                        onClick = { rows[index] = row.copy(isDebit = false) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text(if (!row.isDebit) "✓ Credit" else "Credit") }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val original = voucher ?: return@Button
                        val corrected = buildCorrectedLines() ?: return@Button
                        busy = true
                        scope.launch {
                            try {
                                val result = correctionService.preview(context, original.voucherId, corrected)
                                if (result.success) {
                                    preview = result
                                    error = false
                                    status = null
                                } else {
                                    status = result.message
                                    error = true
                                }
                            } catch (exception: Exception) {
                                status = exception.message ?: "Unable to prepare correction preview."
                                error = true
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && rows.isNotEmpty()
                ) { Text(if (busy) "Preparing review…" else "Review Correction") }
            }
        }

        if (status != null) {
            Text(status.orEmpty(), color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
        TextButton(onClick = { load() }, enabled = !loading && !busy) { Text("Refresh Posted Opening Balance") }
    }

    preview?.let { review ->
        AlertDialog(
            onDismissRequest = { if (!busy) preview = null },
            title = { Text("Confirm Opening Balance Correction") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Original voucher: ${review.originalVoucherNumber}")
                    Text("Original totals — Dr ₹${BigDecimal.valueOf(review.oldDebitPaise, 2)} / Cr ₹${BigDecimal.valueOf(review.oldCreditPaise, 2)}")
                    Text("Corrected totals — Dr ₹${BigDecimal.valueOf(review.newDebitPaise, 2)} / Cr ₹${BigDecimal.valueOf(review.newCreditPaise, 2)}")
                    Text("The app will post a reversal and a replacement voucher together. The original entry will remain in history.")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val original = voucher ?: return@Button
                        val corrected = buildCorrectedLines() ?: return@Button
                        busy = true
                        scope.launch {
                            try {
                                val correctedDateMillis = LocalDate.parse(voucherDate.trim())
                                    .atStartOfDay(IndianDateTime.zone).toInstant().toEpochMilli()
                                val correctedReferenceDateMillis = referenceDate.trim().takeIf { it.isNotBlank() }?.let {
                                    LocalDate.parse(it).atStartOfDay(IndianDateTime.zone).toInstant().toEpochMilli()
                                }
                                val result = correctionService.correct(
                                    context = context,
                                    originalVoucherId = original.voucherId,
                                    correctedNarration = voucherNarration.trim().ifBlank { "Opening balance correction" },
                                    correctedLines = corrected,
                                    correctedVoucherDate = correctedDateMillis,
                                    correctedExternalReference = bankReference.trim().ifBlank { null },
                                    correctedReferenceNumber = referenceNo.trim().ifBlank { null },
                                    correctedReferenceDate = correctedReferenceDateMillis,
                                    correctedVoucherMode = voucherMode.trim().ifBlank { "ACCOUNTING_DOUBLE" },
                                    correctedBookName = bookName.trim().ifBlank { null },
                                    correctedPreparedBy = preparedBy.trim().ifBlank { null },
                                    correctedApprovedBy = approvedBy.trim().ifBlank { null }
                                )
                                status = result.message
                                error = !result.success
                                preview = null
                                if (result.success) load()
                            } catch (exception: Exception) {
                                status = exception.message ?: "Correction failed."
                                error = true
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy
                ) { Text(if (busy) "Saving…" else "Confirm Correction") }
            },
            dismissButton = {
                TextButton(onClick = { preview = null }, enabled = !busy) { Text("Cancel") }
            }
        )
    }
}
