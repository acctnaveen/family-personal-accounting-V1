package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.AutonomousReconciliationCandidate
import com.acctnaveen.familyaccounting.domain.accounting.AutonomousReconciliationPolicy
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AutonomousReconciliationOutcome(
    val matchedCount: Int,
    val manualReviewCount: Int,
    val ambiguousCount: Int,
    val conflictingEntryCount: Int,
    val integrityIssueCount: Int
)

/**
 * Applies only the conservative Phase 3 policy to an integrity-validated,
 * transactionally consistent snapshot. It links statement rows to existing
 * posted GL entries; it never creates, edits, reverses or deletes accounting.
 */
class AutonomousBankReconciliationRepository(
    context: Context,
    databaseOverride: AppDatabase? = null
) {
    private val database = databaseOverride
        ?: DatabaseProvider.getDatabase(context.applicationContext)
    private val integrityValidator = GeneralLedgerIntegrityValidator()

    suspend fun matchExactReferences(bankLedgerId: String): AutonomousReconciliationOutcome =
        withContext(Dispatchers.IO) {
            require(bankLedgerId.isNotBlank()) { "Select a bank ledger first." }

            database.withTransaction {
                val ledger = database.ledgerDao().getById(bankLedgerId)
                    ?: throw IllegalArgumentException("Selected bank ledger was not found.")
                require(ledger.isActive) { "Only active bank ledgers can be reconciled." }

                val statementRows = database.bankStatementTransactionDao()
                    .getByBankLedgerSnapshot(bankLedgerId)
                    .filter {
                        it.status == "IMPORTED" &&
                            it.matchedJournalEntryId == null &&
                            it.amountPaise > 0L
                    }
                if (statementRows.isEmpty()) {
                    return@withTransaction AutonomousReconciliationOutcome(0, 0, 0, 0, 0)
                }

                val postedLines = database.generalLedgerDao().getPostedLines()
                val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines()
                val integrity = integrityValidator.validate(postedLines, entriesWithoutLines)
                val validEntryIds = integrity.validLines.asSequence()
                    .filter { it.ledgerId == bankLedgerId }
                    .map { it.entryId }
                    .toSet()
                val validLinesByEntry = integrity.validLines
                    .filter { it.entryId in validEntryIds }
                    .groupBy { it.entryId }
                val entries = database.journalEntryDao().getAll()
                    .filter {
                        it.entryId in validEntryIds &&
                            !it.sourceType.equals("OPENING_BALANCE", ignoreCase = true) &&
                            !it.sourceType.equals("YEAR_END_CLOSE", ignoreCase = true)
                    }
                val vouchers = database.voucherDao().getAll().associateBy { it.voucherId }

                fun normalize(value: String?): String? = value
                    ?.trim()
                    ?.replace(" ", "")
                    ?.uppercase(java.util.Locale.ROOT)
                    ?.takeIf { it.length >= 6 }

                val rowsByReference = statementRows.mapNotNull { row ->
                    normalize(row.transactionReference)?.let { it to row }
                }.groupBy({ it.first }, { it.second })
                val entriesByReference = entries.mapNotNull { entry ->
                    val voucher = vouchers[entry.voucherId] ?: return@mapNotNull null
                    normalize(voucher.externalReference)?.let { it to entry }
                }.groupBy({ it.first }, { it.second })

                val candidates = mutableListOf<AutonomousReconciliationCandidate>()
                rowsByReference.forEach { (reference, rows) ->
                    val matchingEntries = entriesByReference[reference].orEmpty()
                    rows.forEach { row ->
                        matchingEntries.forEach entryLoop@ { entry ->
                            val gap = if (row.transactionDate >= entry.postingDate) {
                                row.transactionDate - entry.postingDate
                            } else {
                                entry.postingDate - row.transactionDate
                            }
                            if (gap > AutonomousReconciliationPolicy.MAX_REFERENCE_MATCH_DATE_GAP_MILLIS) {
                                return@entryLoop
                            }
                            val bankLines = validLinesByEntry[entry.entryId].orEmpty()
                                .filter { it.ledgerId == bankLedgerId }
                            val debitPaise = bankLines.fold(0L) { total, line ->
                                Math.addExact(total, line.debitAmountPaise)
                            }
                            val creditPaise = bankLines.fold(0L) { total, line ->
                                Math.addExact(total, line.creditAmountPaise)
                            }
                            val movementPaise = Math.subtractExact(debitPaise, creditPaise)
                            val exactAmountMatch = movementPaise != Long.MIN_VALUE &&
                                kotlin.math.abs(movementPaise) == row.amountPaise
                            val expectedMovementSign = when (row.direction.trim().uppercase(java.util.Locale.ROOT)) {
                                "DEBIT" -> -1
                                "CREDIT" -> 1
                                else -> 0
                            }
                            val exactDirectionMatch = when (expectedMovementSign) {
                                -1 -> movementPaise < 0L
                                1 -> movementPaise > 0L
                                else -> false
                            }
                            candidates += AutonomousReconciliationCandidate(
                                statementRowId = row.statementRowId,
                                journalEntryId = entry.entryId,
                                bankLedgerId = bankLedgerId,
                                exactReferenceMatch = true,
                                exactAmountMatch = exactAmountMatch,
                                exactDirectionMatch = exactDirectionMatch,
                                postedEntryBalanced = entry.entryId !in integrity.quarantinedEntryIds &&
                                    validLinesByEntry[entry.entryId].orEmpty().size >= 2,
                                dateDifferenceMillis = gap
                            )
                        }
                    }
                }

                val decision = AutonomousReconciliationPolicy.decide(candidates)
                var matched = 0
                decision.approvedMatches.forEach { candidate ->
                    // Conditional update protects against stale/repeated requests.
                    val changed = database.bankStatementTransactionDao().markMatchedIfUnmatched(
                        rowId = candidate.statementRowId,
                        bankLedgerId = candidate.bankLedgerId,
                        journalEntryId = candidate.journalEntryId
                    )
                    if (changed == 1) matched++
                }

                AutonomousReconciliationOutcome(
                    matchedCount = matched,
                    manualReviewCount = (statementRows.size - matched).coerceAtLeast(0),
                    ambiguousCount = decision.ambiguousStatementRowIds.size,
                    conflictingEntryCount = decision.conflictingJournalEntryIds.size,
                    integrityIssueCount = integrity.quarantinedEntryIds.size
                )
            }
        }
}
