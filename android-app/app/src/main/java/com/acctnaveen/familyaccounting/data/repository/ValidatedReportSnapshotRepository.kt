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
    val ledgerId: String,
    val ledgerName: String,
    val debitPaise: Long,
    val creditPaise: Long
)

data class ValidatedReportDrillDownRow(
    val voucher: VoucherEntity,
    val reportDebitPaise: Long,
    val reportCreditPaise: Long,
    val allLines: List<ValidatedReportDrillDownLine>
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

            val postedDrafts = if (fromDateInclusive != null && toDateInclusive != null) {
                database.draftTransactionDao().getPostedForReportDateRange(
                    fromDateInclusive, toDateInclusive
                )
            } else {
                database.draftTransactionDao().getPostedForCategoryLearning()
            }
            val sourceByVoucher = linkedMapOf<String, String>()
            postedDrafts.forEach { draft ->
                val voucherId = draft.postedVoucherId
                if (!voucherId.isNullOrBlank()) {
                    sourceByVoucher.putIfAbsent(voucherId, draft.sourceType.uppercase())
                }
            }
            val matchedEntryIds = if (fromDateInclusive != null && toDateInclusive != null) {
                database.bankStatementTransactionDao()
                    .getMatchedJournalEntryIdsForPostingDateRange(fromDateInclusive, toDateInclusive)
                    .toSet()
            } else {
                emptySet()
            }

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
    ): List<ValidatedReportDrillDownRow> {
        val snapshot = load(fromDateInclusive, toDateInclusive)
        val candidates = snapshot.lines.filter { line ->
            (entryIds == null || line.entryId in entryIds) &&
                (voucherIds == null || line.voucherId in voucherIds) &&
                (!excludeYearEndClose || !com.acctnaveen.familyaccounting.domain.accounting.AccountingVoucherClassification
                    .isYearEndClosingVoucher(line.voucherType, line.voucherNarration))
        }
        val selectedEntryIds = if (entryIds != null || voucherIds != null || ledgerIds.isEmpty()) {
            candidates.map { it.entryId }.toSet()
        } else {
            candidates.filter { it.ledgerId in ledgerIds }.map { it.entryId }.toSet()
        }
        val selectedLines = candidates.filter { it.entryId in selectedEntryIds }
        val rows = selectedLines.groupBy { it.voucherId ?: return@groupBy "" }
            .filterKeys { it.isNotBlank() }
        return rows.mapNotNull { (voucherId, voucherLines) ->
            val voucher = snapshot.vouchers[voucherId] ?: return@mapNotNull null
            val reportLines = if (entryIds != null || voucherIds != null || ledgerIds.isEmpty()) {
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
                    ValidatedReportDrillDownLine(
                        ledgerId = line.ledgerId,
                        ledgerName = snapshot.ledgers[line.ledgerId]?.ledgerName ?: "Unknown ledger",
                        debitPaise = line.debitAmountPaise,
                        creditPaise = line.creditAmountPaise
                    )
                }
            )
        }.sortedByDescending { it.voucher.voucherDate }
    }

    private companion object {
        const val SQLITE_IN_CLAUSE_CHUNK = 500
    }
}
