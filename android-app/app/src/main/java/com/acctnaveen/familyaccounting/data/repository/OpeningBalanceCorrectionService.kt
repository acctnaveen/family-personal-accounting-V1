package com.acctnaveen.familyaccounting.data.repository

import com.acctnaveen.familyaccounting.domain.accounting.*

import android.content.Context
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity

data class OpeningBalanceCorrectionPreview(
    val success: Boolean,
    val message: String,
    val originalVoucherNumber: String? = null,
    val oldDebitPaise: Long = 0L,
    val oldCreditPaise: Long = 0L,
    val newDebitPaise: Long = 0L,
    val newCreditPaise: Long = 0L,
    val debitChangePaise: Long = 0L,
    val creditChangePaise: Long = 0L
)

/**
 * Dedicated opening-balance correction entry point.
 *
 * The original voucher is never edited or deleted. A successful correction
 * creates a reversal and a replacement atomically through VoucherCorrectionService.
 * Call preview() first and require an explicit user confirmation in the UI.
 */
class OpeningBalanceCorrectionService(
    private val databaseProvider: (Context) -> AppDatabase = {
        DatabaseProvider.getDatabase(it.applicationContext)
    }
) {
    private val validator = AccountingValidator()
    private val correctionService = VoucherCorrectionService(databaseProvider)

    suspend fun preview(
        context: Context,
        originalVoucherId: String,
        correctedLines: List<JournalLineEntity>
    ): OpeningBalanceCorrectionPreview {
        if (originalVoucherId.isBlank()) return failure("Select an opening-balance voucher.")
        if (correctedLines.isEmpty()) return failure("Enter the corrected opening balances.")

        return try {
            val database = databaseProvider(context.applicationContext)
            val voucher = database.voucherDao().getById(originalVoucherId)
                ?: return failure("Opening-balance voucher was not found.")
            if (!voucher.voucherType.equals("OPENING_BALANCE", ignoreCase = true)) {
                return failure("The selected voucher is not an opening-balance voucher.")
            }
            val entries = database.journalEntryDao().getByVoucherId(originalVoucherId)
            if (entries.isEmpty()) return failure("The original voucher has no journal entry.")
            val originalLines = database.journalLineDao().getByEntryIds(entries.map { it.entryId })
            if (!validator.validate(originalLines)) {
                return failure("The original opening balance is not balanced; correction is blocked.")
            }
            if (!validator.validate(correctedLines)) {
                return failure("Corrected debit and credit totals must be equal and non-zero.")
            }
            val allLedgers = database.ledgerDao().getAll()
            val parentIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
            val ledgerById = allLedgers.associateBy { it.ledgerId }
            for (line in correctedLines) {
                val ledger = ledgerById[line.ledgerId]
                    ?: return failure("A corrected ledger no longer exists.")
                if (!ledger.isActive || ledger.ledgerId in parentIds) {
                    return failure("Corrected opening balances must use active postable ledgers.")
                }
                if (ledger.accountType.uppercase() !in setOf("ASSET", "LIABILITY", "EQUITY")) {
                    return failure("Opening balances can only use Asset, Liability or Equity ledgers.")
                }
            }

            val oldDebit = total(originalLines) { it.debitAmountPaise }
            val oldCredit = total(originalLines) { it.creditAmountPaise }
            val newDebit = total(correctedLines) { it.debitAmountPaise }
            val newCredit = total(correctedLines) { it.creditAmountPaise }

            OpeningBalanceCorrectionPreview(
                success = true,
                message = "Review the old and corrected balances before confirming.",
                originalVoucherNumber = voucher.voucherNumber,
                oldDebitPaise = oldDebit,
                oldCreditPaise = oldCredit,
                newDebitPaise = newDebit,
                newCreditPaise = newCredit,
                debitChangePaise = Math.subtractExact(newDebit, oldDebit),
                creditChangePaise = Math.subtractExact(newCredit, oldCredit)
            )
        } catch (exception: ArithmeticException) {
            failure("The opening-balance total is too large to calculate safely.")
        } catch (exception: Exception) {
            failure(exception.message ?: "Unable to prepare the correction preview.")
        }
    }

    suspend fun correct(
        context: Context,
        originalVoucherId: String,
        correctedNarration: String,
        correctedLines: List<JournalLineEntity>,
        correctionDate: Long = System.currentTimeMillis(),
        correctedVoucherDate: Long? = null,
        correctedExternalReference: String? = null,
        correctedReferenceNumber: String? = null,
        correctedReferenceDate: Long? = null,
        correctedVoucherMode: String? = null,
        correctedBookName: String? = null,
        correctedPreparedBy: String? = null,
        correctedApprovedBy: String? = null
    ): VoucherCorrectionResult {
        val preview = preview(context, originalVoucherId, correctedLines)
        if (!preview.success) {
            return VoucherCorrectionResult(false, preview.message)
        }
        return correctionService.correctVoucher(
            context = context,
            originalVoucherId = originalVoucherId,
            correctedNarration = correctedNarration,
            correctedLines = correctedLines,
            correctionDate = correctionDate,
            allowOpeningBalance = true,
            correctedVoucherDate = correctedVoucherDate,
            correctedExternalReference = correctedExternalReference,
            correctedReferenceNumber = correctedReferenceNumber,
            correctedReferenceDate = correctedReferenceDate,
            correctedVoucherMode = correctedVoucherMode,
            correctedBookName = correctedBookName,
            correctedPreparedBy = correctedPreparedBy,
            correctedApprovedBy = correctedApprovedBy
        )
    }

    private fun total(
        lines: List<JournalLineEntity>,
        amount: (JournalLineEntity) -> Long
    ): Long = lines.fold(0L) { sum, line -> Math.addExact(sum, amount(line)) }

    private fun failure(message: String) = OpeningBalanceCorrectionPreview(
        success = false,
        message = message
    )
}
