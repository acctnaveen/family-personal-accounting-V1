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
    private val postingService = VoucherPostingService()

    suspend fun correctVoucher(
        context: Context,
        originalVoucherId: String,
        correctedNarration: String,
        correctedLines: List<JournalLineEntity>,
        correctionDate: Long = System.currentTimeMillis(),
        allowOpeningBalance: Boolean = false,
        correctedVoucherDate: Long? = null,
        correctedExternalReference: String? = null,
        correctedReferenceNumber: String? = null,
        correctedReferenceDate: Long? = null,
        correctedVoucherMode: String? = null,
        correctedBookName: String? = null,
        correctedPreparedBy: String? = null,
        correctedApprovedBy: String? = null
    ): VoucherCorrectionResult {
        if (originalVoucherId.isBlank()) return failure("Original voucher is required.")
        if (correctedNarration.isBlank()) return failure("Narration is required.")
        if (correctionDate < 0L) return failure("Invalid correction date.")
        if (correctedVoucherDate != null && correctedVoucherDate < 0L) return failure("Invalid corrected transaction date.")
        if (correctedLines.isEmpty()) return failure("At least two balanced journal lines are required.")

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
                    return@withTransaction failure("A reversal voucher cannot be edited.")
                }
                if (effectiveSourceType == "YEAR_END_CLOSE") {
                    return@withTransaction failure(
                        "Year-end close vouchers are system-generated. Reopen the financial year and run the close workflow again."
                    )
                }
                if (effectiveSourceType == "OPENING_BALANCE" && !allowOpeningBalance) {
                    return@withTransaction failure("Use the dedicated opening-balance correction workflow.")
                }
                val reversalMarker = "Reversal of ${original.voucherNumber} |"
                if (voucherDao.getReversalForOriginalVoucherId(originalVoucherId) != null ||
                    voucherDao.getReversalForOriginalVoucher(reversalMarker) != null) {
                    return@withTransaction failure("This voucher has already been corrected or reversed.")
                }

                val originalEntries = database.journalEntryDao().getByVoucherId(originalVoucherId)
                if (originalEntries.isEmpty()) {
                    return@withTransaction failure("No journal entry exists for this voucher.")
                }
                val originalSourceTypes = originalEntries.map { it.sourceType }.distinct()
                if (originalSourceTypes.size != 1) {
                    return@withTransaction failure(
                        "The original voucher has inconsistent journal source metadata. Reconcile its posting history before correcting it."
                    )
                }
                val originalSourceType = originalSourceTypes.single()

                val originalPostingDates = originalEntries.map { it.postingDate }.distinct()
                if (originalPostingDates.size != 1) {
                    return@withTransaction failure(
                        "This voucher has multiple journal posting dates. Reconcile its original posting history before correcting it."
                    )
                }
                val originalPostingDate = originalPostingDates.single()
                val replacementDate = correctedVoucherDate ?: correctionDate
                val replacementFinancialYear = database.financialYearDao()
                    .findContaining(replacementDate)
                if (replacementFinancialYear?.status == "CLOSED") {
                    return@withTransaction failure(
                        "The corrected transaction date falls in a closed financial year. Reopen that year through the approved workflow before changing the date."
                    )
                }
                val originalFinancialYear = database.financialYearDao()
                    .findContaining(originalPostingDate)
                if (originalFinancialYear?.status == "CLOSED") {
                    return@withTransaction failure(
                        "This voucher belongs to a closed financial year. Reopen that year through an approved year-reopen workflow before correcting it; no entries were changed."
                    )
                }
                val originalLines = database.journalLineDao()
                    .getByEntryIds(originalEntries.map { it.entryId })
                val linkedSmsDrafts = database.draftTransactionDao()
                    .getPostedByVoucherId(originalVoucherId)
                    .filter { it.sourceType.equals("SMS", ignoreCase = true) }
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
                // Reverse on the original effective date so historical balances
                // remain correct when the replacement date is moved earlier/later.
                val reversalDate = originalPostingDate
                val reversalStem = VoucherNumberGenerator.numberStem("REVERSAL", reversalDate)
                val reversalNumber = VoucherNumberGenerator.nextNumber(
                    "REVERSAL",
                    reversalDate,
                    voucherDao.getByVoucherNumberPrefix(reversalStem)
                )
                val reversalVoucher = VoucherEntity(
                    voucherId = reversalVoucherId,
                    voucherNumber = reversalNumber,
                    voucherType = "REVERSAL",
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
                    return@withTransaction failure("Reversal failed accounting validation.")
                }

                val replacementVoucherId = UUID.randomUUID().toString()
                val replacementStem = VoucherNumberGenerator.numberStem(original.voucherType, replacementDate)
                val replacementNumber = VoucherNumberGenerator.nextNumber(
                    original.voucherType,
                    replacementDate,
                    voucherDao.getByVoucherNumberPrefix(replacementStem)
                )
                val replacementVoucher = VoucherEntity(
                    voucherId = replacementVoucherId,
                    voucherNumber = replacementNumber,
                    voucherType = original.voucherType,
                    voucherDate = replacementDate,
                    narration = "Corrected from ${original.voucherNumber} | ${correctedNarration.trim()}",
                    externalReference = correctedExternalReference ?: original.externalReference,
                    referenceNumber = correctedReferenceNumber ?: original.referenceNumber,
                    referenceDate = correctedReferenceDate ?: original.referenceDate,
                    voucherMode = correctedVoucherMode ?: original.voucherMode,
                    bookName = correctedBookName ?: original.bookName,
                    preparedBy = correctedPreparedBy ?: original.preparedBy,
                    approvedBy = correctedApprovedBy ?: original.approvedBy
                )
                val replacementEntry = JournalEntryEntity(
                    entryId = replacementEntryId,
                    voucherId = replacementVoucherId,
                    postingDate = replacementDate,
                    correctsVoucherId = originalVoucherId,
                    sourceType = originalSourceType
                )

                // Both records use the canonical validated posting boundary.
                // The enclosing transaction rolls back the reversal if the
                // corrected replacement cannot be posted.
                if (!original.externalReference.isNullOrBlank()) {
                    voucherDao.clearExternalReference(originalVoucherId)
                }
                // Release old statement matches before posting the replacement;
                // the canonical posting boundary can then match the new entry.
                VoucherLinkedSideEffectCoordinator.unmatchBankStatementRows(
                    database = database,
                    originalEntryIds = originalEntries.map { it.entryId }
                )
                postingService.postVoucherInTransaction(
                    database, reversalVoucher, reversalEntry, reversalLines
                )
                postingService.postVoucherInTransaction(
                    database, replacementVoucher, replacementEntry, replacementLines
                )

                val correctedLoanAmounts = VoucherLinkedSideEffectCoordinator.correct(
                    database = database,
                    originalVoucherId = originalVoucherId,
                    originalLines = originalLines,
                    replacementVoucherId = replacementVoucherId,
                    replacementVoucherType = replacementVoucher.voucherType,
                    replacementLines = replacementLines
                )

                // Learn only a real category-ledger correction on a previously posted SMS
                // draft. Narration-only edits, non-SMS vouchers and split/ambiguous categories
                // are not training signals.
                val bankLedgerIds = database.bankAccountDao().getAllForLookup()
                    .mapNotNull { it.ledgerId }.toSet() +
                    allLedgers.filter { it.accountSubType.equals("BANK", ignoreCase = true) }
                        .map { it.ledgerId }.toSet()
                linkedSmsDrafts.forEach { draft ->
                    val purpose = draft.confirmedPurpose
                        ?: draft.suggestedPurpose.takeIf { !draft.requiresPurposeConfirmation }
                    val normalizedPurpose = purpose?.trim()?.uppercase()
                    val categoryType = when (normalizedPurpose) {
                        "LOAN_GIVEN", "LOAN_RECOVERY", "CASH_WITHDRAWAL", "CASH_DEPOSIT" -> "ASSET"
                        "LOAN_RECEIVED", "LOAN_REPAYMENT", "LOAN_REPAYMENT_WITH_INTEREST",
                        "EMI_PAYMENT", "CARD_BILL_SETTLEMENT", "CARD_PURCHASE" -> "LIABILITY"
                        "PERSONAL_EXPENSE", "BUSINESS_EXPENSE", "UTILITY_BILL", "RECHARGE",
                        "SHOPPING", "FOOD", "TRAVEL" -> "EXPENSE"
                        "SALARY_OR_INCOME", "OTHER_INCOME", "REFUND" -> "INCOME"
                        else -> when (draft.direction.trim().uppercase()) {
                            "DEBIT" -> "EXPENSE"
                            "CREDIT" -> "INCOME"
                            else -> ""
                        }
                    }
                    val merchantKey = TransactionIntelligenceEngine.normalizeMerchant(draft.merchantOrParty)
                    if (merchantKey.isBlank() || normalizedPurpose.isNullOrBlank() ||
                        normalizedPurpose == "UNKNOWN" || categoryType.isBlank()
                    ) return@forEach

                    val ledgerById = allLedgers.associateBy { it.ledgerId }
                    val oldCategoryIds = originalLines
                        .filter { it.ledgerId !in bankLedgerIds }
                        .filter { ledgerById[it.ledgerId]?.accountType.equals(categoryType, ignoreCase = true) }
                        .map { it.ledgerId }.distinct()
                    val newCategoryIds = replacementLines
                        .filter { it.ledgerId !in bankLedgerIds }
                        .filter { ledgerById[it.ledgerId]?.accountType.equals(categoryType, ignoreCase = true) }
                        .map { it.ledgerId }.distinct()
                    val oldCategory = oldCategoryIds.singleOrNull() ?: return@forEach
                    val newCategory = newCategoryIds.singleOrNull() ?: return@forEach
                    if (oldCategory == newCategory) return@forEach

                    database.transactionLearningFeedbackDao().insert(
                        com.acctnaveen.familyaccounting.data.local.entity.TransactionLearningFeedbackEntity(
                            feedbackId = UUID.randomUUID().toString(),
                            draftId = draft.draftId,
                            voucherId = replacementVoucherId,
                            merchantKey = merchantKey,
                            merchantDisplayName = draft.merchantOrParty.orEmpty(),
                            direction = draft.direction.trim().uppercase(),
                            purpose = normalizedPurpose,
                            originalSuggestedLedgerId = oldCategory,
                            selectedLedgerId = newCategory,
                            outcome = "CORRECTED",
                            sourceType = "POSTED_VOUCHER_CORRECTION"
                        )
                    )
                }

                // Keep source drill-downs and posted-SMS metadata attached to the
                // live corrected voucher while retaining the original journal as audit history.
                database.draftTransactionDao().relinkPostedVoucherAfterCorrection(
                    originalVoucherId = originalVoucherId,
                    replacementVoucherId = replacementVoucherId
                )
                correctedLoanAmounts.forEach { (draftId, effect) ->
                    database.draftTransactionDao().updatePostedDraftLoanEffect(
                        draftId = draftId,
                        loanId = effect.loanId,
                        draftAmountPaise = effect.draftAmountPaise,
                        effectAmountPaise = effect.effectAmountPaise,
                        previousStatus = effect.previousStatus
                    )
                }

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
