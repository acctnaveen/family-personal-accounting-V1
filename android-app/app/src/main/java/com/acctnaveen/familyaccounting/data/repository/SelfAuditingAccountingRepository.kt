package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseIntegrityAuditor
import com.acctnaveen.familyaccounting.data.local.database.DatabaseIntegrityReport
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import com.acctnaveen.familyaccounting.domain.accounting.OpeningBalanceAuditEvidence
import com.acctnaveen.familyaccounting.domain.accounting.PostedDraftAuditEvidence
import com.acctnaveen.familyaccounting.domain.accounting.SelfAuditCount
import com.acctnaveen.familyaccounting.domain.accounting.SelfAuditInput
import com.acctnaveen.familyaccounting.domain.accounting.SelfAuditResult
import com.acctnaveen.familyaccounting.domain.accounting.SelfAuditingAccountingEngine
import com.acctnaveen.familyaccounting.domain.accounting.StatementAuditEvidence
import com.acctnaveen.familyaccounting.domain.accounting.FinancialEventAuditReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class SelfAuditingAccountingReport(
    val databaseIntegrity: DatabaseIntegrityReport,
    val eventAudit: FinancialEventAuditReport,
    val selfAudit: SelfAuditResult,
    val auditedJournalEntryCount: Int,
    val auditedJournalLineCount: Int,
    val quarantinedJournalEntryCount: Int
)

/**
 * Coordinates all self-audit controls over one consistent Room snapshot.
 * It is intentionally read-only: the audit never changes a voucher, source
 * draft, statement match, ledger or opening balance.
 */
class SelfAuditingAccountingRepository(context: Context) {
    private val database = DatabaseProvider.getDatabase(context.applicationContext)
    private val glValidator = GeneralLedgerIntegrityValidator()
    private val eventRepository = FinancialEventGraphRepository()

    suspend fun audit(): SelfAuditingAccountingReport = withContext(Dispatchers.IO) {
        database.withTransaction {
            val databaseIntegrity = DatabaseIntegrityAuditor.inspect(database)
            val projectedLines = database.generalLedgerDao().getPostedLines()
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines()
            val glIntegrity = glValidator.validate(projectedLines, entriesWithoutLines)

            val drafts = database.draftTransactionDao().getAll().first()
            val statementRows = database.bankStatementTransactionDao().getAllSnapshot()
            val vouchers = database.voucherDao().getAll()
            val entries = database.journalEntryDao().getAll()
            val lines = database.journalLineDao().getAll()
            val eventAudit = eventRepository.audit(database)
            val databaseIntegrityWithEvents = databaseIntegrity.copy(
                ambiguousFinancialEventMatches = eventAudit.findings.count {
                    it.code == "AMBIGUOUS_CROSS_SOURCE_MATCH"
                }.toLong(),
                financialEventsWithMultipleVouchers = eventAudit.findings.count {
                    it.code == "MULTIPLE_VOUCHERS_FOR_EVENT"
                }.toLong(),
                vouchersLinkedToMultipleFinancialEvents = eventAudit.findings.count {
                    it.code == "VOUCHER_LINKED_TO_MULTIPLE_EVENTS"
                }.toLong()
            )

            val entryLedgerIds = lines.groupBy { it.entryId }.mapValues { (_, entryLines) ->
                entryLines.map { it.ledgerId }.toSet()
            }
            val entryBankMovementPaise = mutableMapOf<String, Long>()
            lines.groupBy { it.entryId to it.ledgerId }.forEach { (key, movementLines) ->
                val movement = runCatching {
                    movementLines.fold(0L) { total, line ->
                        Math.addExact(total, Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise))
                    }
                }.getOrDefault(Long.MIN_VALUE)
                entryBankMovementPaise["${key.first}|${key.second}"] = movement
            }
            val entriesByVoucher = entries.groupBy { it.voucherId }
            val ledgerById = database.ledgerDao().getAll().associateBy { it.ledgerId }
            val openingBalanceLines = projectedLines.mapNotNull { line ->
                val source = line.sourceType.orEmpty().trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
                if (source != "OPENINGBALANCE") return@mapNotNull null
                OpeningBalanceAuditEvidence(
                    entryId = line.entryId,
                    ledgerId = line.ledgerId,
                    sourceType = line.sourceType.orEmpty(),
                    accountType = line.accountType ?: ledgerById[line.ledgerId]?.accountType.orEmpty()
                )
            }
            val databaseCounts = listOf(
                SelfAuditCount("ORPHAN_JOURNAL_ENTRIES", "Journal entries without vouchers", databaseIntegrity.orphanJournalEntries),
                SelfAuditCount("ORPHAN_JOURNAL_LINES", "Journal lines without entries", databaseIntegrity.orphanJournalLines),
                SelfAuditCount("UNKNOWN_LEDGER_LINES", "Journal lines with unknown ledgers", databaseIntegrity.journalLinesWithUnknownLedgers),
                SelfAuditCount("DUPLICATE_VOUCHER_NUMBERS", "Duplicate voucher-number groups", databaseIntegrity.duplicateVoucherNumberGroups),
                SelfAuditCount("INVALID_JOURNAL_LINES", "Invalid debit/credit journal lines", databaseIntegrity.invalidJournalLines),
                SelfAuditCount("UNBALANCED_JOURNAL_ENTRIES", "Unbalanced journal entries", databaseIntegrity.unbalancedJournalEntries)
            )
            val input = SelfAuditInput(
                databaseCounts = databaseCounts,
                generalLedgerIssues = glIntegrity.issues,
                financialEventFindings = eventAudit.findings,
                statementRows = statementRows.map { row ->
                    StatementAuditEvidence(
                        rowId = row.statementRowId,
                        bankLedgerId = row.bankLedgerId,
                        transactionDate = row.transactionDate,
                        amountPaise = row.amountPaise,
                        direction = row.direction,
                        status = row.status,
                        matchedJournalEntryId = row.matchedJournalEntryId
                    )
                },
                postedDrafts = drafts.filter {
                    it.status.equals("POSTED", true) || !it.postedVoucherId.isNullOrBlank()
                }.map { draft ->
                    PostedDraftAuditEvidence(
                        draftId = draft.draftId,
                        status = draft.status,
                        postedVoucherId = draft.postedVoucherId
                    )
                },
                existingVoucherIds = vouchers.map { it.voucherId }.toSet(),
                existingEntryIds = entries.map { it.entryId }.toSet(),
                entryLedgerIds = entryLedgerIds,
                entryBankMovementPaise = entryBankMovementPaise,
                voucherIdsWithEntries = entriesByVoucher.filterValues { it.isNotEmpty() }.keys,
                openingBalanceLines = openingBalanceLines
            )
            SelfAuditingAccountingReport(
                databaseIntegrity = databaseIntegrityWithEvents,
                eventAudit = eventAudit,
                selfAudit = SelfAuditingAccountingEngine.inspect(input),
                auditedJournalEntryCount = entries.size,
                auditedJournalLineCount = lines.size,
                quarantinedJournalEntryCount = glIntegrity.quarantinedEntryIds.size
            )
        }
    }
}
