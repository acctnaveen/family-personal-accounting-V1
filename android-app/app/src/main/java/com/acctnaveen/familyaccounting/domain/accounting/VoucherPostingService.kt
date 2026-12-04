
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.CancellationException

data class VoucherPostingResult(
    val success: Boolean,
    val message: String
)

class VoucherPostingService {

    private val validator = AccountingValidator()

    fun validateVoucher(
        lines: List<JournalLineEntity>
    ): Boolean {
        return validator.validate(lines)
    }

    suspend fun postVoucher(
        context: Context,
        voucher: VoucherEntity,
        entry: JournalEntryEntity,
        lines: List<JournalLineEntity>,
        afterPost: (suspend (AppDatabase) -> Unit)? = null
    ): VoucherPostingResult {

        if (voucher.voucherId.isBlank()) {
            return rejected("Voucher ID is required.")
        }

        if (voucher.voucherNumber != voucher.voucherNumber.trim()) {
            return rejected("Voucher number cannot have leading or trailing spaces.")
        }

        if (voucher.voucherType.isBlank()) {
            return rejected("Voucher type is required.")
        }

        if (voucher.narration.isBlank()) {
            return rejected("Voucher narration is required.")
        }

        if (entry.entryId.isBlank()) {
            return rejected("Journal entry ID is required.")
        }

        if (entry.voucherId != voucher.voucherId) {
            return rejected("Journal entry does not belong to this voucher.")
        }

        if (entry.postingDate < 0L || voucher.voucherDate < 0L) {
            return rejected("Invalid voucher or posting date.")
        }

        if (lines.any { it.entryId != entry.entryId }) {
            return rejected("All journal lines must belong to this journal entry.")
        }

        if (!validator.validate(lines)) {
            return rejected(
                "Invalid accounting entry. Debit and credit must be equal and non-zero."
            )
        }

        val database = DatabaseProvider.getDatabase(
            context.applicationContext
        )

        var postedVoucherNumber = ""
        return try {
            database.withTransaction {

                // Resolve and persist the Indian FY in the same transaction as
                // the voucher. Legacy journal rows are intentionally not backfilled.
                val period = FinancialYearResolver.periodForEpochMillis(entry.postingDate)
                val proposedYear = FinancialYearResolver.entityFor(period)
                database.financialYearDao().insertIfAbsent(proposedYear)
                val persistedYear = database.financialYearDao()
                    .findContaining(entry.postingDate)
                    ?: throw IllegalStateException("Financial year could not be registered.")

                if (persistedYear.status != "OPEN") {
                    throw IllegalArgumentException(
                        "This financial year is closed. Select an open financial year before posting."
                    )
                }
                if (
                    entry.financialYearId != null &&
                    entry.financialYearId != persistedYear.financialYearId
                ) {
                    throw IllegalArgumentException(
                        "Journal entry financial year does not match its posting date."
                    )
                }
                // SQLite serializes write transactions; MAX + 1 inside this
                // transaction gives every new posted entry a stable book-wide order.
                val postingSequence = Math.addExact(
                    database.journalEntryDao().getMaxPostingSequence() ?: 0L,
                    1L
                )
                val entryToPersist = entry.copy(
                    financialYearId = persistedYear.financialYearId,
                    postingSequence = postingSequence
                )

                // Allocate a sequential number inside this DB transaction.
                // This prevents simultaneous posts from receiving the same number.
                val voucherDao = database.voucherDao()
                val finalVoucher = if (voucher.voucherNumber.isBlank()) {
                    val numberStem = VoucherNumberGenerator.numberStem(
                        voucherType = voucher.voucherType,
                        voucherDateMillis = voucher.voucherDate
                    )
                    val existingVouchers = voucherDao.getByVoucherNumberPrefix(
                        numberStem
                    )
                    voucher.copy(
                        voucherNumber = VoucherNumberGenerator.nextNumber(
                            voucherType = voucher.voucherType,
                            voucherDateMillis = voucher.voucherDate,
                            existingVouchers = existingVouchers
                        )
                    )
                } else {
                    voucher
                }
                val duplicateExists = voucherDao.getByVoucherNumber(
                    finalVoucher.voucherNumber
                ) != null

                if (duplicateExists) {
                    throw IllegalArgumentException(
                        "Voucher number already exists. Please use a unique number."
                    )
                }

                // Validate only the selected ledgers in SQL rather than
                // loading the complete chart of accounts for every voucher.
                val requestedLedgerIds = lines.map { it.ledgerId }.distinct()
                val availableLedgerIds = database.ledgerDao()
                    .getActivePostableLedgerIds(requestedLedgerIds)
                    .toSet()

                val missingLedgers = requestedLedgerIds
                    .filter { it !in availableLedgerIds }

                if (missingLedgers.isNotEmpty()) {
                    throw IllegalArgumentException(
                        "One or more selected accounts do not exist or are inactive."
                    )
                }

                // Save all accounting records atomically.
                postedVoucherNumber = finalVoucher.voucherNumber
                database.voucherDao().insert(finalVoucher)
                database.journalEntryDao().insert(entryToPersist)
                database.journalLineDao().insertAll(lines)
                afterPost?.invoke(database)
            }

            VoucherPostingResult(
                success = true,
                message = "Voucher $postedVoucherNumber posted successfully."
            )

        } catch (exception: CancellationException) {
            throw exception

        } catch (exception: Exception) {
            VoucherPostingResult(
                success = false,
                message = exception.message
                    ?: "Voucher posting failed. No partial entry was saved."
            )
        }
    }

    private fun rejected(
        message: String
    ): VoucherPostingResult {
        return VoucherPostingResult(
            success = false,
            message = message
        )
    }
}
