package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
import com.acctnaveen.familyaccounting.domain.accounting.FamilyExpenseAllocationValidator
import com.acctnaveen.familyaccounting.domain.accounting.FamilyExpenseShare
import java.util.UUID

/**
 * Keeps subsidiary records in step with the posted-voucher lifecycle.
 *
 * Call only from the caller's existing Room transaction. Any unsafe or
 * ambiguous loan-register association throws so the complete voucher
 * reversal/correction is rolled back rather than leaving partial state.
 */
internal object VoucherLinkedSideEffectCoordinator {

    private val loanPurposes = setOf("LOAN_REPAYMENT", "LOAN_RECOVERY", "EMI_PAYMENT", "LOAN_REPAYMENT_WITH_INTEREST")

    suspend fun reverse(
        database: AppDatabase,
        originalVoucherId: String,
        originalEntryIds: List<String>,
        originalLines: List<JournalLineEntity>
    ) {
        restoreLoanRegisterEffects(
            database = database,
            voucherId = originalVoucherId,
            lines = originalLines
        )
        if (originalEntryIds.isNotEmpty()) {
            database.bankStatementTransactionDao()
                .unmatchByJournalEntryIds(originalEntryIds)
        }
        database.creditCardStatementDao()
            .deactivateActiveAllocationsForVoucher(originalVoucherId)
        database.expenseAllocationDao()
            .deactivateActiveAllocationsByVoucher(originalVoucherId)
    }

    suspend fun unmatchBankStatementRows(
        database: AppDatabase,
        originalEntryIds: List<String>
    ) {
        if (originalEntryIds.isNotEmpty()) {
            database.bankStatementTransactionDao()
                .unmatchByJournalEntryIds(originalEntryIds)
        }
    }

    /**
     * Restores the original loan-register effect and applies the replacement
     * effect using the replacement's actual posted GL line amount. Card
     * allocations are moved only when the replacement remains a valid payment
     * against the same card liability; otherwise they are safely deactivated.
     *
     * Returns corrected amounts keyed by SMS draft so its posted metadata
     * continues to describe the replacement voucher.
     */
    suspend fun correct(
        database: AppDatabase,
        originalVoucherId: String,
        originalLines: List<JournalLineEntity>,
        replacementVoucherId: String,
        replacementVoucherType: String,
        replacementLines: List<JournalLineEntity>
    ): Map<String, LoanEffectUpdate> {
        val correctedDraftAmounts = restoreAndApplyLoanRegisterEffects(
            database = database,
            originalVoucherId = originalVoucherId,
            originalLines = originalLines,
            replacementLines = replacementLines
        )
        relinkOrDeactivateCardAllocations(
            database = database,
            originalVoucherId = originalVoucherId,
            replacementVoucherId = replacementVoucherId,
            replacementVoucherType = replacementVoucherType,
            replacementLines = replacementLines
        )
        relinkOrDeactivateFamilyExpenseAllocations(
            database = database,
            originalVoucherId = originalVoucherId,
            replacementVoucherId = replacementVoucherId,
            replacementLines = replacementLines
        )
        return correctedDraftAmounts
    }

    private suspend fun restoreLoanRegisterEffects(
        database: AppDatabase,
        voucherId: String,
        lines: List<JournalLineEntity>
    ) {
        val drafts = database.draftTransactionDao().getPostedByVoucherId(voucherId)
        for (draft in drafts) {
            val purpose = (draft.confirmedPurpose ?: draft.suggestedPurpose)
                .trim().uppercase()
            if (purpose !in loanPurposes) continue
            val partyName = draft.merchantOrParty?.trim().orEmpty()

            if (!draft.loanRegisterEffectChecked) {
                val possibleLegacyEffect = if (partyName.isBlank()) {
                    hasAnyLoanRegisterForLines(database, lines)
                } else {
                    findLoanEffect(database, lines, partyName, purpose) != null
                }
                check(!possibleLegacyEffect) {
                    "This is a legacy loan voucher without an auditable register-effect link. Reconcile the loan register manually before reversing it."
                }
                continue
            }
            if (!draft.loanRegisterEffectApplied) continue

            val loanId = draft.loanRegisterEffectLoanId
                ?: throw IllegalStateException("The posted loan voucher is missing its loan-register link.")
            val loan = database.personalLoanAccountDao().getById(loanId)
                ?: throw IllegalStateException("The linked personal-loan register no longer exists.")
            validateLoanLink(loan, lines, partyName, purpose)
            val postedAmount = amountOnLoanLedger(lines, loan.linkedLedgerId!!, purpose)
            check(postedAmount == draft.loanRegisterEffectAmountPaise) {
                "Loan register link for voucher $voucherId does not match its posted amount. Reconcile the loan entry before reversing."
            }
            restoreLoan(loan, postedAmount, draft.loanRegisterPreviousStatus, database)
        }
    }

    private suspend fun restoreAndApplyLoanRegisterEffects(
        database: AppDatabase,
        originalVoucherId: String,
        originalLines: List<JournalLineEntity>,
        replacementLines: List<JournalLineEntity>
    ): Map<String, LoanEffectUpdate> {
        val drafts = database.draftTransactionDao().getPostedByVoucherId(originalVoucherId)
        val correctedDraftAmounts = linkedMapOf<String, LoanEffectUpdate>()
        for (draft in drafts) {
            val purpose = (draft.confirmedPurpose ?: draft.suggestedPurpose)
                .trim().uppercase()
            if (purpose !in loanPurposes) continue
            val partyName = draft.merchantOrParty?.trim().orEmpty()

            if (!draft.loanRegisterEffectChecked) {
                val possibleLegacyEffect = if (partyName.isBlank()) {
                    hasAnyLoanRegisterForLines(database, originalLines)
                } else {
                    findLoanEffect(database, originalLines, partyName, purpose) != null
                }
                check(!possibleLegacyEffect) {
                    "This is a legacy loan voucher without an auditable register-effect link. Reconcile the loan register manually before correcting it."
                }
                continue
            }
            if (!draft.loanRegisterEffectApplied) continue

            val originalLoanId = draft.loanRegisterEffectLoanId
                ?: throw IllegalStateException("The posted loan voucher is missing its loan-register link.")
            val originalLoan = database.personalLoanAccountDao().getById(originalLoanId)
                ?: throw IllegalStateException("The linked personal-loan register no longer exists.")
            validateLoanLink(originalLoan, originalLines, partyName, purpose)
            val originalAmount = amountOnLoanLedger(
                originalLines,
                originalLoan.linkedLedgerId!!,
                purpose
            )
            check(originalAmount == draft.loanRegisterEffectAmountPaise) {
                "Loan register link for voucher $originalVoucherId does not match its posted amount. Reconcile the loan entry before correcting it."
            }

            val replacementEffect = if (partyName.isBlank()) {
                if (originalLoan.linkedLedgerId?.let { linkedLedgerId ->
                        linkedLedgerId in replacementLines.map { it.ledgerId }
                    } == true
                ) {
                    LoanEffect(originalLoan)
                } else null
            } else {
                findLoanEffect(database, replacementLines, partyName, purpose)
            } ?: throw IllegalStateException(
                "The corrected voucher must retain a matching linked loan ledger for " +
                    (partyName.ifBlank { originalLoan.partyName }) + ". No changes were saved."
            )
            val replacementAmount = amountOnLoanLedger(
                replacementLines,
                replacementEffect.loan.linkedLedgerId!!,
                purpose
            )

            val originalStatus = draft.loanRegisterPreviousStatus
            restoreLoan(originalLoan, originalAmount, originalStatus, database)
            // Reload after restoring: the replacement may point to the same loan
            // account, in which case the pre-restore snapshot is stale.
            val currentReplacementLoan = database.personalLoanAccountDao()
                .getById(replacementEffect.loan.loanId)
                ?: throw IllegalStateException("The replacement personal-loan register no longer exists.")
            val replacementPreviousStatus = if (currentReplacementLoan.loanId == originalLoan.loanId) {
                originalStatus
            } else {
                currentReplacementLoan.status
            }
            applyLoanMovement(currentReplacementLoan, replacementAmount, replacementPreviousStatus, database)
            val correctedDraftAmount = replacementLines.fold(0L) { total, line ->
                Math.addExact(total, line.debitAmountPaise)
            }
            correctedDraftAmounts[draft.draftId] = LoanEffectUpdate(
                loanId = replacementEffect.loan.loanId,
                draftAmountPaise = correctedDraftAmount,
                effectAmountPaise = replacementAmount,
                previousStatus = replacementPreviousStatus
            )
        }
        return correctedDraftAmounts
    }

    private suspend fun hasAnyLoanRegisterForLines(
        database: AppDatabase,
        lines: List<JournalLineEntity>
    ): Boolean {
        val dao = database.personalLoanAccountDao()
        return lines.map { it.ledgerId }.distinct().any { ledgerId ->
            dao.findAllByLedgerId(ledgerId).isNotEmpty()
        }
    }

    private suspend fun findLoanEffect(
        database: AppDatabase,
        lines: List<JournalLineEntity>,
        partyName: String,
        purpose: String
    ): LoanEffect? {
        val loanDao = database.personalLoanAccountDao()
        val expectedDirection = if (purpose in setOf("LOAN_REPAYMENT", "EMI_PAYMENT", "LOAN_REPAYMENT_WITH_INTEREST")) "TAKEN" else "GIVEN"
        val candidates = lines.map { it.ledgerId }.distinct().flatMap { ledgerId ->
            loanDao.findAllByLedgerIdAndPartyName(ledgerId, partyName)
        }.filter { it.loanDirection.equals(expectedDirection, ignoreCase = true) }

        check(candidates.size <= 1) {
            "More than one personal-loan register matches $partyName and this voucher. Resolve the duplicate loan-register link before continuing."
        }
        val loan = candidates.singleOrNull() ?: return null
        check(!loan.linkedLedgerId.isNullOrBlank()) {
            "The matched personal-loan register has no linked ledger."
        }
        return LoanEffect(loan)
    }

    private fun validateLoanLink(
        loan: PersonalLoanAccountEntity,
        lines: List<JournalLineEntity>,
        partyName: String,
        purpose: String
    ) {
        val expectedDirection = if (purpose in setOf("LOAN_REPAYMENT", "EMI_PAYMENT", "LOAN_REPAYMENT_WITH_INTEREST")) "TAKEN" else "GIVEN"
        check(loan.loanDirection.equals(expectedDirection, ignoreCase = true) &&
            (partyName.isBlank() || loan.partyName.trim().equals(partyName.trim(), ignoreCase = true)) &&
            loan.linkedLedgerId?.let { linkedLedgerId ->
                linkedLedgerId in lines.map { it.ledgerId }
            } == true
        ) {
            "The stored personal-loan register link no longer matches the posted voucher. Reconcile it before continuing."
        }
    }

    private fun amountOnLoanLedger(
        lines: List<JournalLineEntity>,
        ledgerId: String,
        purpose: String
    ): Long {
        val linkedLines = lines.filter { it.ledgerId == ledgerId }
        val debit = linkedLines.fold(0L) { total, line ->
            Math.addExact(total, line.debitAmountPaise)
        }
        val credit = linkedLines.fold(0L) { total, line ->
            Math.addExact(total, line.creditAmountPaise)
        }
        val amount = if (purpose in setOf("LOAN_REPAYMENT", "EMI_PAYMENT", "LOAN_REPAYMENT_WITH_INTEREST")) {
            check(debit > 0L && credit == 0L) {
                "Loan repayment must debit its linked loan liability ledger."
            }
            debit
        } else {
            check(credit > 0L && debit == 0L) {
                "Loan recovery must credit its linked loan receivable ledger."
            }
            credit
        }
        check(amount > 0L) { "Loan register movement must be greater than zero." }
        return amount
    }

    private suspend fun restoreLoan(
        loan: PersonalLoanAccountEntity,
        amountPaise: Long,
        previousStatus: String?,
        database: AppDatabase
    ) {
        val restored = Math.addExact(loan.outstandingPaise, amountPaise)
        check(restored <= loan.principalPaise) {
            "Reversing this voucher would exceed the loan register's original principal. Reconcile the register before continuing."
        }
        database.personalLoanAccountDao().update(
            loan.copy(
                outstandingPaise = restored,
                status = previousStatus ?: if (loan.status.equals("SETTLED", true) && restored > 0L) "ACTIVE" else loan.status,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private suspend fun applyLoanMovement(
        loan: PersonalLoanAccountEntity,
        amountPaise: Long,
        previousStatus: String?,
        database: AppDatabase
    ) {
        check(amountPaise <= loan.outstandingPaise) {
            "The corrected loan movement exceeds the linked register's outstanding principal."
        }
        val remaining = Math.subtractExact(loan.outstandingPaise, amountPaise)
        database.personalLoanAccountDao().update(
            loan.copy(
                outstandingPaise = remaining,
                status = if (remaining == 0L) "SETTLED" else previousStatus?.takeUnless { it.equals("SETTLED", true) } ?: if (loan.status.equals("SETTLED", true)) "ACTIVE" else loan.status,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private suspend fun relinkOrDeactivateFamilyExpenseAllocations(
        database: AppDatabase,
        originalVoucherId: String,
        replacementVoucherId: String,
        replacementLines: List<JournalLineEntity>
    ) {
        val dao = database.expenseAllocationDao()
        val allocations = dao.getActiveByVoucher(originalVoucherId)
        if (allocations.isEmpty()) return

        val ledgers = database.ledgerDao().getAll().associateBy { it.ledgerId }
        val expenseAmount = replacementLines.fold(0L) { total, line ->
            val ledger = ledgers[line.ledgerId]
            if (ledger?.accountType.equals("EXPENSE", ignoreCase = true)) {
                Math.addExact(
                    total,
                    Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                )
            } else {
                total
            }
        }
        val validReplacement = runCatching {
            FamilyExpenseAllocationValidator.validate(
                expenseAmount,
                allocations.map { FamilyExpenseShare(it.memberId, it.allocatedAmountPaise) }
            )
        }.isSuccess

        if (validReplacement) {
            // Keep the old voucher/allocation link as an inactive audit record.
            dao.deactivateActiveAllocationsByVoucher(originalVoucherId)
            dao.insertAll(
                allocations.map { allocation ->
                    allocation.copy(
                        allocationId = UUID.randomUUID().toString(),
                        voucherId = replacementVoucherId,
                        createdAt = System.currentTimeMillis(),
                        isActive = true,
                        removedAt = null
                    )
                }
            )
        } else {
            dao.deactivateActiveAllocationsByVoucher(originalVoucherId)
        }
    }

    private suspend fun relinkOrDeactivateCardAllocations(
        database: AppDatabase,
        originalVoucherId: String,
        replacementVoucherId: String,
        replacementVoucherType: String,
        replacementLines: List<JournalLineEntity>
    ) {
        val dao = database.creditCardStatementDao()
        val allocations = dao.getActiveAllocationsForVoucher(originalVoucherId)
        if (allocations.isEmpty()) return

        val statements = dao.getAllStatements().associateBy { it.statementId }
        val ledgers = database.ledgerDao().getAll().associateBy { it.ledgerId }
        val allocationsByCard = allocations.groupBy { allocation ->
            statements[allocation.statementId]?.cardLedgerId
        }
        val validReplacement = replacementVoucherType.equals("PAYMENT", true) &&
            allocationsByCard.keys.none { it.isNullOrBlank() } &&
            allocationsByCard.all { (cardLedgerId, cardAllocations) ->
                val cardId = cardLedgerId ?: return@all false
                val cardDebit = replacementLines.filter { it.ledgerId == cardId }
                    .fold(0L) { total, line -> Math.addExact(total, line.debitAmountPaise) }
                val cardCredit = replacementLines.filter { it.ledgerId == cardId }
                    .fold(0L) { total, line -> Math.addExact(total, line.creditAmountPaise) }
                val counterpartLines = replacementLines.filter { it.ledgerId != cardId }
                val counterpartCredit = counterpartLines.fold(0L) { total, line ->
                    Math.addExact(total, line.creditAmountPaise)
                }
                val counterpartDebit = counterpartLines.fold(0L) { total, line ->
                    Math.addExact(total, line.debitAmountPaise)
                }
                val cashOrBankOnly = counterpartLines.isNotEmpty() && counterpartLines.all { line ->
                    val ledger = ledgers[line.ledgerId]
                    line.debitAmountPaise == 0L &&
                        line.creditAmountPaise > 0L &&
                        ledger != null &&
                        AccountingRules.groupOf(ledger) == AccountGroup.ASSET &&
                        AccountingRules.subTypeOf(ledger) in setOf(AccountSubType.CASH, AccountSubType.BANK)
                }
                val allocated = cardAllocations.fold(0L) { total, allocation ->
                    Math.addExact(total, allocation.allocatedAmountPaise)
                }
                cardDebit > 0L && cardCredit == 0L &&
                    counterpartDebit == 0L && counterpartCredit == cardDebit &&
                    cashOrBankOnly && allocated <= cardDebit
            }

        if (validReplacement) {
            // Preserve the original allocation record for audit; create a new
            // active allocation against the corrected payment voucher.
            dao.deactivateActiveAllocationsForVoucher(originalVoucherId)
            allocations.forEach { allocation ->
                dao.insertAllocation(
                    allocation.copy(
                        allocationId = UUID.randomUUID().toString(),
                        voucherId = replacementVoucherId,
                        createdAt = System.currentTimeMillis(),
                        isActive = true,
                        removedAt = null
                    )
                )
            }
        } else {
            dao.deactivateActiveAllocationsForVoucher(originalVoucherId)
        }
    }

    private data class LoanEffect(val loan: PersonalLoanAccountEntity)
    data class LoanEffectUpdate(
        val loanId: String,
        val draftAmountPaise: Long,
        val effectAmountPaise: Long,
        val previousStatus: String?
    )
}