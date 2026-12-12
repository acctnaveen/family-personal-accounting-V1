package com.acctnaveen.familyaccounting.data.local.database

import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Read-only pre-migration audit for accounting relationships.
 *
 * This deliberately reports legacy defects instead of deleting or repairing
 * historical accounting rows. Call before enabling stricter foreign keys or
 * unique indexes in a future migration.
 */
data class DatabaseIntegrityReport(
    val orphanJournalEntries: Long,
    val orphanJournalLines: Long,
    val journalLinesWithUnknownLedgers: Long,
    val duplicateVoucherNumberGroups: Long,
    val invalidJournalLines: Long,
    val unbalancedJournalEntries: Long,
    val ambiguousFinancialEventMatches: Long = 0L,
    val financialEventsWithMultipleVouchers: Long = 0L,
    val vouchersLinkedToMultipleFinancialEvents: Long = 0L
) {
    val isClean: Boolean
        get() = orphanJournalEntries == 0L &&
            orphanJournalLines == 0L &&
            journalLinesWithUnknownLedgers == 0L &&
            duplicateVoucherNumberGroups == 0L &&
            invalidJournalLines == 0L &&
            unbalancedJournalEntries == 0L &&
            ambiguousFinancialEventMatches == 0L &&
            financialEventsWithMultipleVouchers == 0L &&
            vouchersLinkedToMultipleFinancialEvents == 0L

    val totalFindings: Long
        get() = orphanJournalEntries + orphanJournalLines +
            journalLinesWithUnknownLedgers + duplicateVoucherNumberGroups +
            invalidJournalLines + unbalancedJournalEntries +
            ambiguousFinancialEventMatches + financialEventsWithMultipleVouchers +
            vouchersLinkedToMultipleFinancialEvents
}

object DatabaseIntegrityAuditor {

    /** Runs the read-only audit against the app's current Room database. */
    fun inspect(database: AppDatabase): DatabaseIntegrityReport =
        inspect(database.openHelper.readableDatabase)

    /**
     * Extends the SQL audit with cross-source event identity checks.
     * The event graph is built from a consistent Room snapshot and is read-only.
     */
    suspend fun inspectFull(database: AppDatabase): DatabaseIntegrityReport =
        database.withTransaction {
            val base = inspect(database.openHelper.readableDatabase)
            val eventAudit = com.acctnaveen.familyaccounting.data.repository.FinancialEventGraphRepository()
                .audit(database)
            base.copy(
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
        }

    /**
     * Executes read-only SQL checks against the supplied database.
     * No rows are changed and no migration is attempted.
     */
    fun inspect(database: SupportSQLiteDatabase): DatabaseIntegrityReport =
        DatabaseIntegrityReport(
            orphanJournalEntries = count(
                database,
                """
                SELECT COUNT(*)
                FROM journal_entries je
                LEFT JOIN vouchers v ON v.voucherId = je.voucherId
                WHERE v.voucherId IS NULL
                """.trimIndent()
            ),
            orphanJournalLines = count(
                database,
                """
                SELECT COUNT(*)
                FROM journal_lines jl
                LEFT JOIN journal_entries je ON je.entryId = jl.entryId
                WHERE je.entryId IS NULL
                """.trimIndent()
            ),
            journalLinesWithUnknownLedgers = count(
                database,
                """
                SELECT COUNT(*)
                FROM journal_lines jl
                LEFT JOIN ledgers l ON l.ledgerId = jl.ledgerId
                WHERE l.ledgerId IS NULL
                """.trimIndent()
            ),
            duplicateVoucherNumberGroups = count(
                database,
                """
                SELECT COUNT(*)
                FROM (
                    SELECT voucherNumber
                    FROM vouchers
                    GROUP BY voucherNumber
                    HAVING COUNT(*) > 1
                )
                """.trimIndent()
            ),
            invalidJournalLines = count(
                database,
                """
                SELECT COUNT(*)
                FROM journal_lines
                WHERE debitAmountPaise < 0
                   OR creditAmountPaise < 0
                   OR (debitAmountPaise = 0 AND creditAmountPaise = 0)
                   OR (debitAmountPaise > 0 AND creditAmountPaise > 0)
                """.trimIndent()
            ),
            unbalancedJournalEntries = count(
                database,
                """
                SELECT COUNT(*)
                FROM (
                    SELECT je.entryId
                    FROM journal_entries je
                    LEFT JOIN journal_lines jl ON jl.entryId = je.entryId
                    GROUP BY je.entryId
                    HAVING COUNT(jl.lineId) = 0
                        OR COALESCE(SUM(jl.debitAmountPaise), 0)
                           != COALESCE(SUM(jl.creditAmountPaise), 0)
                )
                """.trimIndent()
            )
        )

    private fun count(database: SupportSQLiteDatabase, sql: String): Long =
        database.query(sql).use { cursor ->
            check(cursor.moveToFirst()) { "Integrity audit query returned no result." }
            cursor.getLong(0)
        }
}
