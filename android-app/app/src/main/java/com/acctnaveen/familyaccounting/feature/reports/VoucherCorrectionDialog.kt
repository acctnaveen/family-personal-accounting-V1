package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.OpeningBalanceCorrectionService
import com.acctnaveen.familyaccounting.domain.accounting.VoucherCorrectionService
import com.acctnaveen.familyaccounting.feature.transactions.CommonVoucherFormDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Edit a posted voucher.
 *
 * Behaviour:
 * - The form stays open for the whole edit. A failed save shows its message
 *   inside the form (as `saveError`) and keeps every field the user typed.
 *   Previously a save error replaced the form with an alert, which discarded
 *   the user's edits and hid the Save button.
 * - Load failures are the only errors that replace the form, and they use a
 *   separate `loadError` state.
 * - Loading and load-error dialogs put their children in a Column so the
 *   spinner and text no longer overlap.
 */
@Composable
fun VoucherCorrectionDialog(
    voucherId: String,
    onDismiss: () -> Unit,
    onCorrected: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var voucher by remember(voucherId) { mutableStateOf<VoucherEntity?>(null) }
    var entry by remember(voucherId) { mutableStateOf<JournalEntryEntity?>(null) }
    var journalLines by remember(voucherId) { mutableStateOf<List<JournalLineEntity>>(emptyList()) }
    var ledgers by remember(voucherId) { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var loading by remember(voucherId) { mutableStateOf(true) }
    var saving by remember(voucherId) { mutableStateOf(false) }
    var loadError by remember(voucherId) { mutableStateOf("") }
    var saveError by remember(voucherId) { mutableStateOf("") }

    LaunchedEffect(voucherId) {
        loading = true
        loadError = ""
        try {
            val loaded = withContext(Dispatchers.IO) {
                val db = DatabaseProvider.getDatabase(context.applicationContext)
                val originalVoucher = db.voucherDao().getById(voucherId)
                    ?: kotlin.error("Voucher not found.")
                require(
                    !originalVoucher.voucherType.equals("REVERSAL", true) &&
                        !originalVoucher.voucherType.equals("YEAR_END_CLOSE", true)
                ) { "System-generated reversal and year-end vouchers cannot be edited." }

                val entries = db.journalEntryDao().getByVoucherId(voucherId)
                require(entries.isNotEmpty()) { "No posted journal entry exists for this voucher." }
                val originalLines = db.journalLineDao().getByEntryIds(entries.map { it.entryId })
                require(originalLines.isNotEmpty()) { "No posted journal lines exist for this voucher." }

                val allLedgers = db.ledgerDao().getAll()
                val parentIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
                val activePostableLedgers = allLedgers.filter {
                    it.isActive && it.ledgerId !in parentIds
                }
                require(originalLines.all { line ->
                    activePostableLedgers.any { it.ledgerId == line.ledgerId }
                }) {
                    "A ledger used by this voucher is inactive or unavailable. Reactivate it before correcting the voucher."
                }

                val primaryEntry = entries.first()
                val normalizedLines = originalLines.map { line ->
                    line.copy(entryId = primaryEntry.entryId)
                }
                CorrectionFormData(
                    voucher = originalVoucher,
                    entry = primaryEntry,
                    lines = normalizedLines,
                    ledgers = activePostableLedgers
                )
            }
            voucher = loaded.voucher
            entry = loaded.entry
            journalLines = loaded.lines
            ledgers = loaded.ledgers
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            loadError = exception.message ?: "Unable to load voucher for correction."
        } finally {
            loading = false
        }
    }

    val loadedVoucher = voucher
    val loadedEntry = entry

    // The form stays mounted once loaded, so typed edits survive a failed save.
    if (loadedVoucher != null && loadedEntry != null) {
        CommonVoucherFormDialog(
            voucher = loadedVoucher,
            entry = loadedEntry,
            journalLines = journalLines,
            ledgers = ledgers,
            title = "Edit posted voucher",
            confirmLabel = "Save correction",
            allowAddRemove = true,
            allowVoucherModeEdit = true,
            voucherNumberEditable = false,
            isSaving = saving,
            saveError = saveError,
            onDismiss = { if (!saving) onDismiss() },
            onSave = { updatedVoucher, _, updatedLines ->
                if (!saving) {
                    saving = true
                    saveError = ""
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) {
                                if (loadedVoucher.voucherType.equals("OPENING_BALANCE", true)) {
                                    OpeningBalanceCorrectionService().correct(
                                        context = context,
                                        originalVoucherId = voucherId,
                                        correctedNarration = updatedVoucher.narration,
                                        correctedLines = updatedLines,
                                        correctionDate = System.currentTimeMillis(),
                                        correctedVoucherDate = updatedVoucher.voucherDate,
                                        correctedExternalReference = updatedVoucher.externalReference,
                                        correctedReferenceNumber = updatedVoucher.referenceNumber,
                                        correctedReferenceDate = updatedVoucher.referenceDate,
                                        correctedVoucherMode = updatedVoucher.voucherMode,
                                        correctedBookName = updatedVoucher.bookName,
                                        correctedPreparedBy = updatedVoucher.preparedBy,
                                        correctedApprovedBy = updatedVoucher.approvedBy
                                    )
                                } else {
                                    VoucherCorrectionService().correctVoucher(
                                        context = context,
                                        originalVoucherId = voucherId,
                                        correctedNarration = updatedVoucher.narration,
                                        correctedLines = updatedLines,
                                        correctionDate = System.currentTimeMillis(),
                                        correctedVoucherDate = updatedVoucher.voucherDate,
                                        correctedExternalReference = updatedVoucher.externalReference,
                                        correctedReferenceNumber = updatedVoucher.referenceNumber,
                                        correctedReferenceDate = updatedVoucher.referenceDate,
                                        correctedVoucherMode = updatedVoucher.voucherMode,
                                        correctedBookName = updatedVoucher.bookName,
                                        correctedPreparedBy = updatedVoucher.preparedBy,
                                        correctedApprovedBy = updatedVoucher.approvedBy
                                    )
                                }
                            }
                            if (result.success) {
                                onCorrected(result.message)
                            } else {
                                // Keep the form open; the message is shown inside it.
                                saveError = result.message.ifBlank { "Unable to save correction." }
                            }
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            saveError = exception.message ?: "Unable to correct voucher."
                        } finally {
                            saving = false
                        }
                    }
                }
            }
        )
    } else if (loading) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Loading voucher") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Text(
                        "  Loading original posted journal lines...",
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss, enabled = false) { Text("Close") }
            }
        )
    } else if (loadError.isNotBlank()) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Unable to edit voucher") },
            text = { Text(loadError) },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        )
    }
}

private data class CorrectionFormData(
    val voucher: VoucherEntity,
    val entry: JournalEntryEntity,
    val lines: List<JournalLineEntity>,
    val ledgers: List<LedgerEntity>
)
