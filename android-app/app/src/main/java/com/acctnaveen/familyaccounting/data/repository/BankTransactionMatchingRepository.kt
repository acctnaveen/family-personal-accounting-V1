package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.domain.accounting.BankTransactionMatchSuggestion
import com.acctnaveen.familyaccounting.domain.accounting.BankTransactionMatcher
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class BankTransactionMatchingOutcome(
    val suggestions: List<BankTransactionMatchSuggestion>,
    val integrityIssueCount: Int
)

/**
 * Builds bank-statement match suggestions from one consistent snapshot of
 * integrity-validated posted journal entries. Suggestions never post or alter
 * accounting entries; confirmation remains a separate explicit action.
 */
class BankTransactionMatchingRepository(context: Context) {
    private val database = DatabaseProvider.getDatabase(context.applicationContext)
    private val integrityValidator = GeneralLedgerIntegrityValidator()
    private val matcher = BankTransactionMatcher()

    suspend fun getSuggestions(
        bankLedgerId: String,
        statementRows: List<com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity>,
        dateToleranceDays: Long = 3L
    ): BankTransactionMatchingOutcome = withContext(Dispatchers.IO) {
        require(bankLedgerId.isNotBlank()) { "Select a bank ledger." }
        require(dateToleranceDays >= 0L) { "Date tolerance cannot be negative." }

        val importedRows = statementRows.filter {
            it.status == "IMPORTED" && it.bankLedgerId == bankLedgerId
        }
        if (importedRows.isEmpty()) {
            return@withContext BankTransactionMatchingOutcome(emptyList(), 0)
        }

        val toleranceMillis = Math.multiplyExact(dateToleranceDays, 86_400_000L)
        val earliestDate = importedRows.minOf { it.transactionDate }
        val latestDate = importedRows.maxOf { it.transactionDate }
        val fromDate = if (earliestDate < Long.MIN_VALUE + toleranceMillis) {
            Long.MIN_VALUE
        } else {
            earliestDate - toleranceMillis
        }
        val toDate = if (latestDate > Long.MAX_VALUE - toleranceMillis) {
            Long.MAX_VALUE
        } else {
            latestDate + toleranceMillis
        }

        database.withTransaction {
            val lines = database.generalLedgerDao().getPostedLines(
                fromDateInclusive = fromDate,
                toDateInclusive = toDate
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                fromDateInclusive = fromDate,
                toDateInclusive = toDate
            )
            val integrity = integrityValidator.validate(lines, entriesWithoutLines)

            val validBankEntryIds = integrity.validLines.asSequence()
                .filter { it.ledgerId == bankLedgerId }
                .map { it.entryId }
                .toSet()
            val entries = database.journalEntryDao()
                .getByBankLedgerAndDateRange(bankLedgerId, fromDate, toDate)
                .filter { it.entryId in validBankEntryIds }
            val entryIds = entries.map { it.entryId }.toSet()
            val validLines = integrity.validLines.filter { it.entryId in entryIds }
            val journalLines = validLines.map { line ->
                JournalLineEntity(
                    lineId = line.lineId,
                    entryId = line.entryId,
                    ledgerId = line.ledgerId,
                    debitAmountPaise = line.debitAmountPaise,
                    creditAmountPaise = line.creditAmountPaise
                )
            }
            val voucherIds = entries.map { it.voucherId }.distinct()
            val vouchers = voucherIds.chunked(500).flatMap { chunk ->
                database.voucherDao().getByIds(chunk)
            }
            BankTransactionMatchingOutcome(
                suggestions = matcher.suggestMatches(
                    statementRows = statementRows,
                    vouchers = vouchers,
                    entries = entries,
                    lines = journalLines,
                    dateToleranceDays = dateToleranceDays
                ),
                integrityIssueCount = integrity.quarantinedEntryIds.size
            )
        }
    }
}
