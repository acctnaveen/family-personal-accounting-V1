
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import java.util.UUID

data class DraftPostingResult(
    val success: Boolean,
    val message: String,
    val voucherId: String? = null
)

class DraftTransactionPostingService {

    suspend fun postDraft(
        context: Context,
        draftId: String,
        bankLedgerId: String,
        categoryLedgerId: String
    ): DraftPostingResult {

        if (bankLedgerId.isBlank() || categoryLedgerId.isBlank()) {
            return DraftPostingResult(
                success = false,
                message = "Please select both bank and category ledgers."
            )
        }

        if (bankLedgerId == categoryLedgerId) {
            return DraftPostingResult(
                success = false,
                message = "Bank and category ledgers cannot be the same."
            )
        }

        val database = DatabaseProvider.getDatabase(
            context.applicationContext
        )

        return try {
            database.withTransaction {

                val draftDao = database.draftTransactionDao()
                val draft = draftDao.getById(draftId)

                if (draft == null) {
                    return@withTransaction DraftPostingResult(
                        success = false,
                        message = "SMS draft not found."
                    )
                }

                if (draft.status == "POSTED" ||
                    !draft.postedVoucherId.isNullOrBlank()
                ) {
                    return@withTransaction DraftPostingResult(
                        success = false,
                        message = "This SMS transaction has already been posted.",
                        voucherId = draft.postedVoucherId
                    )
                }

                if (draft.status == "IGNORED") {
                    return@withTransaction DraftPostingResult(
                        success = false,
                        message = "This SMS draft has already been ignored."
                    )
                }

                if (draft.amountPaise <= 0L) {
                    return@withTransaction DraftPostingResult(
                        success = false,
                        message = "Transaction amount must be greater than zero."
                    )
                }

                val bankLedger = database.ledgerDao()
                    .getById(bankLedgerId)

                val categoryLedger = database.ledgerDao()
                    .getById(categoryLedgerId)

                if (bankLedger == null || !bankLedger.isActive) {
                    return@withTransaction DraftPostingResult(
                        success = false,
                        message = "Selected bank ledger is unavailable or inactive."
                    )
                }

                if (categoryLedger == null || !categoryLedger.isActive) {
                    return@withTransaction DraftPostingResult(
                        success = false,
                        message = "Selected category ledger is unavailable or inactive."
                    )
                }

                val direction = draft.direction.uppercase()

                if (direction != "DEBIT" && direction != "CREDIT") {
                    return@withTransaction DraftPostingResult(
                        success = false,
                        message = "Transaction direction is unclear. Please review the SMS."
                    )
                }

                val now = System.currentTimeMillis()
                val voucherId = UUID.randomUUID().toString()
                val entryId = UUID.randomUUID().toString()

                val voucherType = if (direction == "DEBIT") {
                    "PAYMENT"
                } else {
                    "RECEIPT"
                }

                val voucherNumber = "SMS-${now}-${UUID.randomUUID().toString().take(6)}"

                val narration = buildString {
                    append(draft.narration)
                    if (!draft.merchantOrParty.isNullOrBlank()) {
                        append(" - ")
                        append(draft.merchantOrParty)
                    }
                    append(" [SMS Import]")
                }

                val voucher = VoucherEntity(
                    voucherId = voucherId,
                    voucherNumber = voucherNumber,
                    voucherType = voucherType,
                    voucherDate = draft.transactionDate,
                    narration = narration
                )

                val entry = JournalEntryEntity(
                    entryId = entryId,
                    voucherId = voucherId,
                    postingDate = now
                )

                val bankLine: JournalLineEntity
                val categoryLine: JournalLineEntity

                if (direction == "DEBIT") {
                    // Money went out:
                    // Debit expense/category, credit bank.

                    bankLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = bankLedgerId,
                        debitAmountPaise = 0L,
                        creditAmountPaise = draft.amountPaise
                    )

                    categoryLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = categoryLedgerId,
                        debitAmountPaise = draft.amountPaise,
                        creditAmountPaise = 0L
                    )

                } else {
                    // Money came in:
                    // Debit bank, credit income/category.

                    bankLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = bankLedgerId,
                        debitAmountPaise = draft.amountPaise,
                        creditAmountPaise = 0L
                    )

                    categoryLine = JournalLineEntity(
                        lineId = UUID.randomUUID().toString(),
                        entryId = entryId,
                        ledgerId = categoryLedgerId,
                        debitAmountPaise = 0L,
                        creditAmountPaise = draft.amountPaise
                    )
                }

                val totalDebit =
                    bankLine.debitAmountPaise +
                    categoryLine.debitAmountPaise

                val totalCredit =
                    bankLine.creditAmountPaise +
                    categoryLine.creditAmountPaise

                if (totalDebit != totalCredit) {
                    return@withTransaction DraftPostingResult(
                        success = false,
                        message = "Journal entry is not balanced. Posting cancelled."
                    )
                }

                // All writes are atomic because they run inside
                // the same Room database transaction.

                database.voucherDao().insert(voucher)

                database.journalEntryDao().insert(entry)

                database.journalLineDao().insertAll(
                    listOf(bankLine, categoryLine)
                )

                draftDao.update(
                    draft.copy(
                        status = "POSTED",
                        postedVoucherId = voucherId,
                        updatedAt = now
                    )
                )

                DraftPostingResult(
                    success = true,
                    message = "SMS transaction posted successfully.",
                    voucherId = voucherId
                )
            }

        } catch (exception: Exception) {
            DraftPostingResult(
                success = false,
                message = exception.message
                    ?: "Unable to post SMS transaction."
            )
        }
    }

    suspend fun ignoreDraft(
        context: Context,
        draftId: String
    ): DraftPostingResult {

        val database = DatabaseProvider.getDatabase(
            context.applicationContext
        )

        return try {
            database.withTransaction {

                val dao = database.draftTransactionDao()
                val draft = dao.getById(draftId)

                if (draft == null) {
                    return@withTransaction DraftPostingResult(
                        success = false,
                        message = "SMS draft not found."
                    )
                }

                if (draft.status == "POSTED" ||
                    !draft.postedVoucherId.isNullOrBlank()
                ) {
                    return@withTransaction DraftPostingResult(
                        success = false,
                        message = "A posted transaction cannot be ignored."
                    )
                }

                if (draft.status == "IGNORED") {
                    return@withTransaction DraftPostingResult(
                        success = true,
                        message = "This SMS draft is already ignored."
                    )
                }

                dao.update(
                    draft.copy(
                        status = "IGNORED",
                        updatedAt = System.currentTimeMillis()
                    )
                )

                DraftPostingResult(
                    success = true,
                    message = "SMS draft ignored. No voucher was created."
                )
            }

        } catch (exception: Exception) {
            DraftPostingResult(
                success = false,
                message = exception.message
                    ?: "Unable to ignore SMS draft."
            )
        }
    }
}
