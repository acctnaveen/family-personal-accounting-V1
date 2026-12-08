package com.acctnaveen.familyaccounting.data.repository

import com.acctnaveen.familyaccounting.data.local.database.AppDatabase

/**
 * Keeps non-GL records consistent with the canonical reversal/correction journal.
 * Must be called inside the same Room transaction that writes the reversal/replacement.
 */
object VoucherSideEffectReconciler {
    suspend fun reverseLinkedEffects(
        database: AppDatabase,
        originalVoucherId: String,
        originalJournalEntryIds: List<String>,
        affectedLedgerIds: Set<String>,
        effectiveAt: Long = System.currentTimeMillis()
    ) {
        if (originalJournalEntryIds.isNotEmpty()) {
            database.bankStatementTransactionDao().unmatchForReversedEntries(originalJournalEntryIds)
        }
        database.expenseAllocationDao().deactivateByVoucher(originalVoucherId, effectiveAt)
        database.creditCardStatementDao().deactivateAllocationsForVoucher(originalVoucherId, effectiveAt)
        database.draftTransactionDao().markPostedVoucherReversed(originalVoucherId, effectiveAt)
        recalculateLoanRegisters(database, affectedLedgerIds, effectiveAt)
    }

    suspend fun relinkLinkedEffectsAfterCorrection(
        database: AppDatabase,
        originalVoucherId: String,
        replacementVoucherId: String,
        originalJournalEntryIds: List<String>,
        affectedLedgerIds: Set<String>,
        effectiveAt: Long = System.currentTimeMillis()
    ) {
        if (originalJournalEntryIds.isNotEmpty()) {
            // Replacement posting will re-match eligible statement rows against its own journal entry.
            database.bankStatementTransactionDao().unmatchForReversedEntries(originalJournalEntryIds)
        }
        database.expenseAllocationDao().relinkActiveForCorrection(originalVoucherId, replacementVoucherId)
        database.creditCardStatementDao().relinkActiveAllocationsForCorrection(originalVoucherId, replacementVoucherId)
        database.draftTransactionDao().relinkPostedVoucherAfterCorrection(
            originalVoucherId = originalVoucherId,
            replacementVoucherId = replacementVoucherId,
            updatedAt = effectiveAt
        )
        recalculateLoanRegisters(database, affectedLedgerIds, effectiveAt)
    }

    private suspend fun recalculateLoanRegisters(
        database: AppDatabase,
        affectedLedgerIds: Set<String>,
        effectiveAt: Long
    ) {
        if (affectedLedgerIds.isEmpty()) return
        val linkedLoans = database.personalLoanAccountDao().getAllSnapshot()
            .filter { it.linkedLedgerId in affectedLedgerIds && it.status in setOf("ACTIVE", "SETTLED") }
        if (linkedLoans.isEmpty()) return

        val loanLedgerIds = linkedLoans.mapNotNull { it.linkedLedgerId }.toSet()
        val totals = database.journalLineDao().getAll()
            .asSequence()
            .filter { it.ledgerId in loanLedgerIds }
            .groupBy { it.ledgerId }
            .mapValues { (_, lines) ->
                lines.fold(0L) { total, line ->
                    Math.addExact(total, Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise))
                }
            }

        linkedLoans.forEach { loan ->
            val ledgerId = loan.linkedLedgerId ?: return@forEach
            val debitMinusCredit = totals[ledgerId] ?: 0L
            val outstanding = when (loan.loanDirection.trim().uppercase()) {
                "GIVEN" -> debitMinusCredit
                "TAKEN" -> Math.negateExact(debitMinusCredit)
                else -> throw IllegalStateException(
                    "Loan register " + loan.partyName + " has an unsupported direction; voucher correction was rolled back."
                )
            }
            require(outstanding >= 0L) {
                "Voucher reversal would create a negative outstanding balance for loan register " +
                    loan.partyName + "; correction was rolled back."
            }
            database.personalLoanAccountDao().update(
                loan.copy(
                    outstandingPaise = outstanding,
                    status = if (outstanding == 0L) "SETTLED" else "ACTIVE",
                    updatedAt = effectiveAt
                )
            )
        }
    }
}
