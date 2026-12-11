package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.dao.BankStatementUnmatchedTotals
import com.acctnaveen.familyaccounting.domain.accounting.BankReconciliationCalculator
import com.acctnaveen.familyaccounting.domain.accounting.BankReconciliationResult
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerSelector
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class BankReconciliationOutcome(
    val result: BankReconciliationResult,
    val integrityIssueCount: Int,
    val unmatchedStatementTotals: BankStatementUnmatchedTotals
)

/**
 * Loads and reconciles a bank ledger from one transactionally consistent,
 * integrity-validated posted-GL snapshot. Unposted statement/SMS rows never
 * contribute to book balances.
 */
class BankReconciliationRepository(context: Context) {
    private val database = DatabaseProvider.getDatabase(context.applicationContext)
    private val integrityValidator = GeneralLedgerIntegrityValidator()
    private val calculator = BankReconciliationCalculator()

    suspend fun reconcile(
        ledgerId: String,
        statementDate: Long,
        statementBalancePaise: Long
    ): BankReconciliationOutcome = withContext(Dispatchers.IO) {
        require(ledgerId.isNotBlank()) { "Select a bank ledger." }
        require(statementDate >= 0L) { "Statement date is invalid." }
        // Negative balances are valid for bank overdrafts. Keep the signed
        // statement balance so it can reconcile to a credit balance in the
        // debit-normal bank ledger.

        database.withTransaction {
            val ledger = database.ledgerDao().getById(ledgerId)
                ?: throw IllegalArgumentException("Selected bank ledger was not found.")
            val allLedgers = database.ledgerDao().getAll()
            val linkedBankLedgerIds = database.bankAccountDao().getAllForLookup()
                .filter { it.isActive }
                .mapNotNull { it.ledgerId }
                .toSet()
            val eligibleBankLedgerIds = BankLedgerSelector.select(
                allLedgers,
                linkedBankLedgerIds
            ).map { it.ledgerId }.toSet()
            require(ledger.isActive && ledger.ledgerId in eligibleBankLedgerIds) {
                "Bank reconciliation is available only for active Bank asset ledgers. Check the ledger subtype or bank-account link."
            }

            val unmatchedStatementTotals = database.bankStatementTransactionDao()
                .getUnmatchedTotalsThroughDate(
                    ledgerId = ledgerId,
                    statementDate = statementDate
                )
            val projectedLines = database.generalLedgerDao().getPostedLines(
                toDateInclusive = statementDate
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                toDateInclusive = statementDate
            )
            val integrity = integrityValidator.validate(projectedLines, entriesWithoutLines)
            val bankEntryIds = integrity.validLines.asSequence()
                .filter { it.ledgerId == ledgerId }
                .map { it.entryId }
                .toSet()
            val entries = database.journalEntryDao()
                .getByPostingDateRange(toDateInclusive = statementDate)
                .filter { it.entryId in bankEntryIds }
            val entryIds = entries.map { it.entryId }.toSet()
            val validLines = integrity.validLines.filter { it.entryId in entryIds }
            val lines = validLines.map { line ->
                JournalLineEntity(
                    lineId = line.lineId,
                    entryId = line.entryId,
                    ledgerId = line.ledgerId,
                    debitAmountPaise = line.debitAmountPaise,
                    creditAmountPaise = line.creditAmountPaise
                )
            }
            val vouchers = entries.map { it.voucherId }.distinct().chunked(500).flatMap { chunk ->
                database.voucherDao().getByIds(chunk)
            }
            BankReconciliationOutcome(
                result = calculator.calculate(
                    ledger = ledger,
                    vouchers = vouchers,
                    entries = entries,
                    lines = lines,
                    statementDate = statementDate,
                    statementBalancePaise = statementBalancePaise,
                    bankClassificationValidated = true
                ),
                integrityIssueCount = integrity.quarantinedEntryIds.size,
                unmatchedStatementTotals = unmatchedStatementTotals
            )
        }
    }
}
