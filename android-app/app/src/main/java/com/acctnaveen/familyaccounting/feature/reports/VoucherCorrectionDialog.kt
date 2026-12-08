package com.acctnaveen.familyaccounting.feature.reports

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
import androidx.compose.ui.platform.LocalContext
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
    var error by remember(voucherId) { mutableStateOf("") }

    LaunchedEffect(voucherId) {
        loading = true
        error = ""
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
            error = exception.message ?: "Unable to load voucher for correction."
        } finally {
            loading = false
        }
    }

    val loadedVoucher = voucher
    val loadedEntry = entry
    if (loadedVoucher != null && loadedEntry != null && error.isBlank()) {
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
            saveError = error,
            onDismiss = { if (!saving) onDismiss() },
            onSave = { updatedVoucher, _, updatedLines ->
                if (!saving) {
                    saving = true
                    error = ""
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
                                error = result.message
                            }
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            error = exception.message ?: "Unable to correct voucher."
                        } finally {
                            saving = false
                        }
                    }
                }
            }
        )
    } else if (loading || error.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { if (!loading && !saving) onDismiss() },
            title = { Text(if (loading) "Loading voucher" else "Unable to edit voucher") },
            text = {
                if (loading) {
                    CircularProgressIndicator()
                    Text("Loading original posted journal lines...")
                } else {
                    Text(error)
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss, enabled = !loading && !saving) {
                    Text("Close")
                }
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
