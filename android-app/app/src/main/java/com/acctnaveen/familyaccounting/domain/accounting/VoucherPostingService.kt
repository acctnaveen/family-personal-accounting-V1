
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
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

    /**
     * Validates debit and credit lines.
     */
    fun validateVoucher(
        lines: List<JournalLineEntity>
    ): Boolean {
        return validator.validate(lines)
    }

    /**
     * Saves voucher, journal entry and journal lines
     * inside one atomic Room database transaction.
     *
     * Returns success only after all records are saved.
     */
    suspend fun postVoucher(
        context: Context,
        voucher: VoucherEntity,
        entry: JournalEntryEntity,
        lines: List<JournalLineEntity>
    ): VoucherPostingResult {

        // Validate voucher details.
        if (voucher.voucherId.isBlank()) {
            return rejected("Voucher ID is required.")
        }

        if (voucher.voucherNumber.isBlank()) {
            return rejected("Voucher number is required.")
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

        // Validate double-entry accounting rules.
        if (!validator.validate(lines)) {
            return rejected(
                "Invalid accounting entry. Debit and credit must be equal and non-zero."
            )
        }

        val database = DatabaseProvider.getDatabase(
            context.applicationContext
        )

        return try {

            database.withTransaction {

                // Verify that every ledger exists and is active.
                val availableLedgers = database.ledgerDao()
                    .getAll()
                    .filter { it.isActive }
                    .map { it.ledgerId }
                    .toSet()

                val missingLedgers = lines
                    .map { it.ledgerId }
                    .distinct()
                    .filter { it !in availableLedgers }

                if (missingLedgers.isNotEmpty()) {
                    throw IllegalArgumentException(
                        "One or more selected accounts do not exist or are inactive."
                    )
                }

                // Save parent record first.
                database.voucherDao().insert(voucher)

                // Save journal entry.
                database.journalEntryDao().insert(entry)

                // Save all debit and credit lines.
                database.journalLineDao().insertAll(lines)
            }

            VoucherPostingResult(
                success = true,
                message = "Voucher posted successfully."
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
