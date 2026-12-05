package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityIssue
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ValidatedReportSnapshot(
    val ledgers: Map<String, LedgerEntity>,
    val vouchers: Map<String, VoucherEntity>,
    val lines: List<PostedGlLine>,
    val sourceByVoucher: Map<String, String>,
    val matchedEntryIds: Set<String>,
    val integrityIssues: List<GeneralLedgerIntegrityIssue>
)

data class ValidatedReportDrillDownLine(
    val lineId: String,
    val entryId: String,
    val voucherId: String,
    val ledgerId: String,
    val ledgerName: String,
    val voucherNumber: String,
    val postingDate: Long,
    val postingSequence: Long?,
    val particulars: String,
    val debitPaise: Long,
    val creditPaise: Long,
    val runningBalancePaise: Long
)

data class ValidatedReportDrillDownRow(
    val voucher: VoucherEntity,
    val reportDebitPaise: Long,
    val reportCreditPaise: Long,
    val allLines: List<ValidatedReportDrillDownLine>
)

data class ValidatedReportDrillDownResult(
    val rows: List<ValidatedReportDrillDownRow>,
    val integrityIssueCount: Int
)

/**
 * Single-snapshot read boundary for report drill-downs. Financial values are
 * sourced only from integrity-validated posted journal lines. SMS and bank
 * statement rows are used only to label the source, never to calculate money.
 */
class ValidatedReportSnapshotRepository(context: Context) {
    private val database = DatabaseProvider.getDatabase(context.applicationContext)
    private val integrityValidator = GeneralLedgerIntegrityValidator()

    suspend fun load(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null
    ): ValidatedReportSnapshot = withContext(Dispatchers.IO) {
        require(fromDateInclusive == null || toDateInclusive == null ||
            fromDateInclusive <= toDateInclusive) { "Start date cannot be after end date." }

        database.withTransaction {
            val ledgers = database.ledgerDao().getAll().associateBy { it.ledgerId }
            val projectedLines = database.generalLedgerDao().getPostedLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val integrity = integrityValidator.validate(projectedLines, entriesWithoutLines)
            val validLines = integrity.validLines
            val voucherIds = validLines.mapNotNull { it.voucherId }.distinct()
            val vouchers = voucherIds.chunked(SQLITE_IN_CLAUSE_CHUNK).flatMap { chunk ->
                database.voucherDao().getByIds(chunk)
            }.associateBy { it.voucherId }

            val postedDrafts = database.draftTransactionDao().getPostedForReportDateRange(
                fromDateInclusive, toDateInclusive
            )
            val sourceByVoucher = linkedMapOf<String, String>()
            postedDrafts.forEach { draft ->
                val voucherId = draft.postedVoucherId
                if (!voucherId.isNullOrBlank()) {
                    sourceByVoucher.putIfAbsent(voucherId, draft.sourceType.uppercase())
                }
            }
            val matchedEntryIds = database.bankStatementTransactionDao()
                .getMatchedJournalEntryIdsForPostingDateRange(fromDateInclusive, toDateInclusive)
                .toSet()

            ValidatedReportSnapshot(
                ledgers = ledgers,
                vouchers = vouchers,
                lines = validLines,
                sourceByVoucher = sourceByVoucher,
                matchedEntryIds = matchedEntryIds,
                integrityIssues = integrity.issues
            )
        }
    }

    suspend fun getActivePostableLedgers(): List<LedgerEntity> = withContext(Dispatchers.IO) {
        database.ledgerDao().getAll().let { all ->
            val parentIds = all.mapNotNull { it.parentLedgerId }.toSet()
            all.filter { it.isActive && it.ledgerId !in parentIds }
                .sortedBy { it.ledgerCode }
        }
    }

    suspend fun getDrillDownRows(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null,
        entryIds: Set<String>? = null,
        voucherIds: Set<String>? = null,
        ledgerIds: Set<String> = emptySet(),
        excludeYearEndClose: Boolean = false
    ): ValidatedReportDrillDownResult {
        // Load all history through the report end date so each selected row's
        // running balance remains cumulative even when the report has a start date.
        val snapshot = load(fromDateInclusive = null, toDateInclusive = toDateInclusive)
        val linesByEntry = snapshot.lines.groupBy { it.entryId }
        val runningByLedger = mutableMapOf<String, Long>()
        val balanceByLine = mutableMapOf<String, Long>()
        snapshot.lines.sortedWith(
            compareBy<PostedGlLine> { it.postingDate ?: Long.MIN_VALUE }
                .thenBy { it.postingSequence ?: Long.MAX_VALUE }
                .thenBy { it.entryId }
                .thenBy { it.lineId }
        ).forEach { line ->
            val movement = Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
            val balance = Math.addExact(runningByLedger[line.ledgerId] ?: 0L, movement)
            runningByLedger[line.ledgerId] = balance
            balanceByLine[line.lineId] = balance
        }
        val candidates = snapshot.lines.filter { line ->
            val date = line.postingDate ?: Long.MIN_VALUE
            (fromDateInclusive == null || date >= fromDateInclusive) &&
                (toDateInclusive == null || date <= toDateInclusive) &&
                (entryIds == null || line.entryId in entryIds) &&
                (voucherIds == null || line.voucherId in voucherIds) &&
                (!excludeYearEndClose || !com.acctnaveen.familyaccounting.domain.accounting.AccountingVoucherClassification
                    .isYearEndClosingVoucher(line.voucherType, line.voucherNarration))
        }
        val hasExplicitVoucherScope = entryIds != null || voucherIds != null
        val selectedEntryIds = if (hasExplicitVoucherScope) {
            candidates.map { it.entryId }.toSet()
        } else {
            candidates.filter { it.ledgerId in ledgerIds }.map { it.entryId }.toSet()
        }
        val selectedLines = candidates.filter { it.entryId in selectedEntryIds }
        val rows = selectedLines.groupBy { it.voucherId ?: return@groupBy "" }
            .filterKeys { it.isNotBlank() }
        val resultRows = rows.mapNotNull { (voucherId, voucherLines) ->
            val voucher = snapshot.vouchers[voucherId] ?: return@mapNotNull null
            val reportLines = if (hasExplicitVoucherScope) {
                voucherLines
            } else {
                voucherLines.filter { it.ledgerId in ledgerIds }
            }
            if (reportLines.isEmpty()) return@mapNotNull null
            ValidatedReportDrillDownRow(
                voucher = voucher,
                reportDebitPaise = reportLines.fold(0L) { total, line ->
                    Math.addExact(total, line.debitAmountPaise)
                },
                reportCreditPaise = reportLines.fold(0L) { total, line ->
                    Math.addExact(total, line.creditAmountPaise)
                },
                allLines = voucherLines.map { line ->
                    val counterpart = linesByEntry[line.entryId].orEmpty()
                        .filter { it.ledgerId != line.ledgerId }
                        .mapNotNull { snapshot.ledgers[it.ledgerId]?.ledgerName }
                        .distinct()
                        .joinToString(", ")
                    ValidatedReportDrillDownLine(
                        lineId = line.lineId,
                        entryId = line.entryId,
                        voucherId = voucherId,
                        ledgerId = line.ledgerId,
                        ledgerName = snapshot.ledgers[line.ledgerId]?.ledgerName ?: "Unknown ledger",
                        voucherNumber = line.voucherNumber ?: voucher.voucherNumber,
                        postingDate = line.postingDate ?: voucher.voucherDate,
                        postingSequence = line.postingSequence,
                        particulars = listOf(line.ledgerName.orEmpty(), counterpart, line.voucherNarration.orEmpty())
                            .filter { it.isNotBlank() }.joinToString(" • ")
                            .ifBlank { line.voucherType ?: "Journal entry" },
                        debitPaise = line.debitAmountPaise,
                        creditPaise = line.creditAmountPaise,
                        runningBalancePaise = balanceByLine[line.lineId] ?: 0L
                    )
                }
            )
        }.sortedByDescending { it.voucher.voucherDate }
        return ValidatedReportDrillDownResult(
            rows = resultRows,
            integrityIssueCount = snapshot.integrityIssues.size
        )
    }

    private companion object {
        const val SQLITE_IN_CLAUSE_CHUNK = 500
    }
}
