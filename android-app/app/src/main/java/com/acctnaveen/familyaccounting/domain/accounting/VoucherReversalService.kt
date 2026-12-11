package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import java.util.UUID

data class VoucherReversalResult(
    val success: Boolean,
    val message: String,
    val reversalVoucherId: String? = null,
    val reversalVoucherNumber: String? = null
)

class VoucherReversalService(
    private val databaseProvider: (Context) -> AppDatabase = {
        DatabaseProvider.getDatabase(it.applicationContext)
    }
) {
    private val validator = AccountingValidator()
    private val postingService = VoucherPostingService()

    suspend fun reverseVoucher(
        context: Context,
        originalVoucherId: String,
        reversalDate: Long = System.currentTimeMillis()
    ): VoucherReversalResult {
        if (originalVoucherId.isBlank()) return failure("Original voucher is required.")
        if (reversalDate < 0L) return failure("Invalid reversal date.")

        val database = databaseProvider(context.applicationContext)
        return try {
            database.withTransaction {
                val voucherDao = database.voucherDao()
                val original = voucherDao.getById(originalVoucherId)
                    ?: return@withTransaction failure("Original voucher was not found.")
                val persistedSourceTypes = database.journalEntryDao()
                    .getByVoucherId(originalVoucherId)
                    .map { it.sourceType.trim().uppercase() }
                    .distinct()
                val effectiveSourceType = persistedSourceTypes.singleOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: original.voucherType.trim().uppercase()

                if (effectiveSourceType == "REVERSAL") {
                    return@withTransaction failure("A reversal voucher cannot be reversed.")
                }
                if (effectiveSourceType == "YEAR_END_CLOSE") {
                    return@withTransaction failure(
                        "Year-end close vouchers are system-generated and cannot be reversed manually."
                    )
                }
                if (effectiveSourceType == "OPENING_BALANCE") {
                    return@withTransaction failure(
                        "Opening balances cannot be reversed here. Correct opening balances through a controlled opening-balance workflow."
                    )
                }

                val marker = "Reversal of ${original.voucherNumber} |"
                if (voucherDao.getReversalForOriginalVoucherId(originalVoucherId) != null ||
                    voucherDao.getReversalForOriginalVoucher(marker) != null) {
                    return@withTransaction failure("This voucher has already been reversed.")
                }

                val originalEntries = database.journalEntryDao()
                    .getByVoucherId(originalVoucherId)
                if (originalEntries.isEmpty()) {
                    return@withTransaction failure("No journal entry exists for this voucher.")
                }
                val originalSourceTypes = originalEntries.map { it.sourceType }.distinct()
                if (originalSourceTypes.size != 1) {
                    return@withTransaction failure(
                        "The original voucher has inconsistent journal source metadata. Reconcile its posting history before reversing it."
                    )
                }
                val originalSourceType = originalSourceTypes.single()

                val originalLines = database.journalLineDao()
                    .getByEntryIds(originalEntries.map { it.entryId })
                if (!validator.validate(originalLines)) {
                    return@withTransaction failure(
                        "The original voucher is missing valid balanced journal lines. Reversal cancelled."
                    )
                }

                val allLedgers = database.ledgerDao().getAll()
                val parentIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
                val activeLeafIds = allLedgers
                    .filter { it.isActive && it.ledgerId !in parentIds }
                    .map { it.ledgerId }
                    .toSet()
                if (originalLines.any { it.ledgerId !in activeLeafIds }) {
                    return@withTransaction failure(
                        "One or more original accounts are inactive or unavailable. Reversal cancelled."
                    )
                }

                val reversalVoucherId = UUID.randomUUID().toString()
                val reversalEntryId = UUID.randomUUID().toString()
                val voucherType = "REVERSAL"
                val stem = VoucherNumberGenerator.numberStem(voucherType, reversalDate)
                val reversalNumber = VoucherNumberGenerator.nextNumber(
                    voucherType,
                    reversalDate,
                    voucherDao.getByVoucherNumberPrefix(stem)
                )
                val reversalVoucher = VoucherEntity(
                    voucherId = reversalVoucherId,
                    voucherNumber = reversalNumber,
                    voucherType = voucherType,
                    voucherDate = reversalDate,
                    narration = "Reversal of ${original.voucherNumber} | ${original.narration}"
                )
                val reversalEntry = JournalEntryEntity(
                    entryId = reversalEntryId,
                    voucherId = reversalVoucherId,
                    postingDate = reversalDate,
                    reversalOfVoucherId = originalVoucherId,
                    sourceType = originalSourceType
                )
                val reversalLines = originalLines.map { line ->
                    JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = reversalEntryId,
                        ledgerId = line.ledgerId,
                        debitAmountPaise = line.creditAmountPaise,
                        creditAmountPaise = line.debitAmountPaise
                    )
                }
                if (!validator.validate(reversalLines)) {
                    return@withTransaction failure("Reversal entry failed accounting validation.")
                }

                postingService.postVoucherInTransaction(
                    database, reversalVoucher, reversalEntry, reversalLines
                )

                // Reverse subsidiary-register effects and release every linked
                // bank/card allocation inside the same transaction as the GL reversal.
                VoucherLinkedSideEffectCoordinator.reverse(
                    database = database,
                    originalVoucherId = originalVoucherId,
                    originalEntryIds = originalEntries.map { it.entryId },
                    originalLines = originalLines
                )

                VoucherReversalResult(
                    success = true,
                    message = "Voucher ${original.voucherNumber} reversed by ${reversalNumber}.",
                    reversalVoucherId = reversalVoucherId,
                    reversalVoucherNumber = reversalNumber
                )
            }
        } catch (exception: kotlinx.coroutines.CancellationException) {
            throw exception
        } catch (exception: Exception) {
            failure(exception.message ?: "Unable to reverse voucher. No partial entry was saved.")
        }
    }

    private fun failure(message: String) = VoucherReversalResult(false, message)
}
