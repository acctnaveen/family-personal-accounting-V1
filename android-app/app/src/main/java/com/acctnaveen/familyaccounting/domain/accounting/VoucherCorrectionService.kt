package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import java.util.UUID

data class VoucherCorrectionResult(
    val success: Boolean,
    val message: String,
    val reversalVoucherNumber: String? = null,
    val replacementVoucherNumber: String? = null
)

/**
 * Atomically corrects a posted voucher without mutating its history:
 * one reversal and one corrected replacement are committed in the same
 * Room transaction. If either posting fails, neither is saved.
 */
class VoucherCorrectionService(
    private val databaseProvider: (Context) -> AppDatabase = {
        DatabaseProvider.getDatabase(it.applicationContext)
    }
) {
    private val validator = AccountingValidator()

    suspend fun correctVoucher(
        context: Context,
        originalVoucherId: String,
        correctedNarration: String,
        correctedLines: List<JournalLineEntity>,
        correctionDate: Long = System.currentTimeMillis(),
        allowOpeningBalance: Boolean = false
    ): VoucherCorrectionResult {
        if (originalVoucherId.isBlank()) return failure("Original voucher is required.")
        if (correctedNarration.isBlank()) return failure("Narration is required.")
        if (correctionDate < 0L) return failure("Invalid correction date.")
        if (correctedLines.isEmpty()) return failure("At least two balanced journal lines are required.")

        val database = databaseProvider(context.applicationContext)
        return try {
            database.withTransaction {
                val voucherDao = database.voucherDao()
                val original = voucherDao.getById(originalVoucherId)
                    ?: return@withTransaction failure("Original voucher was not found.")

                if (original.voucherType.equals("REVERSAL", true)) {
                    return@withTransaction failure("A reversal voucher cannot be edited.")
                }
                if (original.voucherType.equals("OPENING_BALANCE", true) && !allowOpeningBalance) {
                    return@withTransaction failure("Use the dedicated opening-balance correction workflow.")
                }
                val reversalMarker = "Reversal of ${original.voucherNumber} |"
                if (database.journalEntryDao().getReversalForOriginalVoucherId(originalVoucherId) != null ||
                    voucherDao.getReversalForOriginalVoucher(reversalMarker) != null) {
                    return@withTransaction failure("This voucher has already been corrected or reversed.")
                }

                val originalEntries = database.journalEntryDao().getByVoucherId(originalVoucherId)
                if (originalEntries.isEmpty()) {
                    return@withTransaction failure("No journal entry exists for this voucher.")
                }
                val originalLines = database.journalLineDao()
                    .getByEntryIds(originalEntries.map { it.entryId })
                if (!validator.validate(originalLines)) {
                    return@withTransaction failure("Original voucher is not balanced; correction cancelled.")
                }

                val allLedgers = database.ledgerDao().getAll()
                val parentIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
                val activeLeafIds = allLedgers
                    .filter { it.isActive && it.ledgerId !in parentIds }
                    .map { it.ledgerId }
                    .toSet()
                if (originalLines.any { it.ledgerId !in activeLeafIds }) {
                    return@withTransaction failure("An original account is inactive or unavailable; reactivate it before correcting this voucher.")
                }

                val replacementEntryId = UUID.randomUUID().toString()
                val replacementLines = correctedLines.map { line ->
                    line.copy(
                        lineId = UUID.randomUUID().toString(),
                        entryId = replacementEntryId
                    )
                }
                if (!validator.validate(replacementLines)) {
                    return@withTransaction failure("Corrected debit and credit totals must be equal and non-zero.")
                }
                val invalidLedgerIds = replacementLines.map { it.ledgerId }.distinct()
                    .filter { it !in activeLeafIds }
                if (invalidLedgerIds.isNotEmpty()) {
                    return@withTransaction failure("Select active postable ledgers only; group accounts cannot receive entries.")
                }

                val reversalVoucherId = UUID.randomUUID().toString()
                val reversalEntryId = UUID.randomUUID().toString()
                val reversalStem = VoucherNumberGenerator.numberStem("REVERSAL", correctionDate)
                val reversalNumber = VoucherNumberGenerator.nextNumber(
                    "REVERSAL",
                    correctionDate,
                    voucherDao.getByVoucherNumberPrefix(reversalStem)
                )
                val reversalVoucher = VoucherEntity(
                    voucherId = reversalVoucherId,
                    voucherNumber = reversalNumber,
                    voucherType = "REVERSAL",
                    voucherDate = correctionDate,
                    narration = "Reversal of ${original.voucherNumber} | ${original.narration}"
                )
                // Allocate two consecutive posting positions in one transaction:
                // reversal first, corrected replacement second.
                val postingMetadata = PostingMetadataAllocator.allocate(
                    database = database,
                    postingDate = correctionDate,
                    entryCount = 2
                )
                val reversalEntry = JournalEntryEntity(
                    entryId = reversalEntryId,
                    voucherId = reversalVoucherId,
                    postingDate = correctionDate,
                    financialYearId = postingMetadata[0].financialYearId,
                    postingSequence = postingMetadata[0].postingSequence,
                    reversalOfVoucherId = originalVoucherId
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
                    return@withTransaction failure("Reversal failed accounting validation.")
                }

                val replacementVoucherId = UUID.randomUUID().toString()
                val replacementStem = VoucherNumberGenerator.numberStem(original.voucherType, correctionDate)
                val replacementNumber = VoucherNumberGenerator.nextNumber(
                    original.voucherType,
                    correctionDate,
                    voucherDao.getByVoucherNumberPrefix(replacementStem)
                )
                val replacementVoucher = VoucherEntity(
                    voucherId = replacementVoucherId,
                    voucherNumber = replacementNumber,
                    voucherType = original.voucherType,
                    voucherDate = correctionDate,
                    narration = "Corrected from ${original.voucherNumber} | ${correctedNarration.trim()}"
                )
                val replacementEntry = JournalEntryEntity(
                    entryId = replacementEntryId,
                    voucherId = replacementVoucherId,
                    postingDate = correctionDate,
                    financialYearId = postingMetadata[1].financialYearId,
                    postingSequence = postingMetadata[1].postingSequence,
                    correctsVoucherId = originalVoucherId
                )

                // Both records and all lines are saved atomically.
                voucherDao.insert(reversalVoucher)
                database.journalEntryDao().insert(reversalEntry)
                database.journalLineDao().insertAll(reversalLines)
                voucherDao.insert(replacementVoucher)
                database.journalEntryDao().insert(replacementEntry)
                database.journalLineDao().insertAll(replacementLines)

                VoucherCorrectionResult(
                    success = true,
                    message = "Voucher ${original.voucherNumber} corrected. Reversal ${reversalNumber}; replacement ${replacementNumber}.",
                    reversalVoucherNumber = reversalNumber,
                    replacementVoucherNumber = replacementNumber
                )
            }
        } catch (exception: kotlinx.coroutines.CancellationException) {
            throw exception
        } catch (exception: Exception) {
            failure(exception.message ?: "Correction failed. Original voucher was not changed.")
        }
    }

    private fun failure(message: String) = VoucherCorrectionResult(false, message)
}
