package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity

@Dao
interface JournalEntryDao {

    @Insert
    suspend fun insert(
        entry: JournalEntryEntity
    )

    @Query("SELECT * FROM journal_entries")
    suspend fun getAll(): List<JournalEntryEntity>

    /** Fetch only the accounting history required by a report cutoff. */
    @Query(
        """
        SELECT * FROM journal_entries
        WHERE (:fromDateInclusive IS NULL OR postingDate >= :fromDateInclusive)
          AND (:toDateInclusive IS NULL OR postingDate <= :toDateInclusive)
        ORDER BY postingDate ASC, COALESCE(postingSequence, 0) ASC, entryId ASC
        """
    )
    suspend fun getByPostingDateRange(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null
    ): List<JournalEntryEntity>

    @Query("SELECT MAX(postingSequence) FROM journal_entries")
    suspend fun getMaxPostingSequence(): Long?

    /** New posted entries since the last UI observation checkpoint. */
    @Query("""
        SELECT * FROM journal_entries
        WHERE postingSequence > :lastSeenSequence
        ORDER BY postingSequence ASC, entryId ASC
    """)
    suspend fun getAfterPostingSequence(lastSeenSequence: Long): List<JournalEntryEntity>

    @Query("SELECT * FROM journal_entries WHERE voucherId = :voucherId")
    suspend fun getByVoucherId(voucherId: String): List<JournalEntryEntity>

    /** Returns opening-balance batches that contain the selected ledger. */
    @Query(
        """
        SELECT DISTINCT journal_entries.voucherId
        FROM journal_entries
        INNER JOIN journal_lines
            ON journal_lines.entryId = journal_entries.entryId
        INNER JOIN vouchers
            ON vouchers.voucherId = journal_entries.voucherId
        WHERE journal_lines.ledgerId = :ledgerId
          AND UPPER(journal_entries.sourceType) = 'OPENING_BALANCE'
        ORDER BY journal_entries.postingDate DESC, journal_entries.entryId DESC
        """
    )
    suspend fun getOpeningBalanceVoucherIdsForLedger(ledgerId: String): List<String>

    @Query("SELECT * FROM journal_entries WHERE financialYearId = :financialYearId ORDER BY postingDate, entryId")
    suspend fun getByFinancialYearId(financialYearId: String): List<JournalEntryEntity>

    @Query(
        """
        SELECT DISTINCT journal_entries.*
        FROM journal_entries
        INNER JOIN journal_lines
            ON journal_lines.entryId = journal_entries.entryId
        WHERE journal_lines.ledgerId = :bankLedgerId
          AND journal_entries.postingDate BETWEEN :startDate AND :endDate
          AND NOT EXISTS (
              SELECT 1
              FROM bank_statement_transactions AS matched_rows
              WHERE matched_rows.matchedJournalEntryId = journal_entries.entryId
                AND matched_rows.bankLedgerId = :bankLedgerId
                AND matched_rows.status = 'MATCHED'
          )
        """
    )
    suspend fun getByBankLedgerAndDateRange(
        bankLedgerId: String,
        startDate: Long,
        endDate: Long
    ): List<JournalEntryEntity>
    @Query(
        """
        SELECT DISTINCT journal_entries.*
        FROM journal_entries
        INNER JOIN journal_lines
            ON journal_lines.entryId = journal_entries.entryId
        INNER JOIN vouchers
            ON vouchers.voucherId = journal_entries.voucherId
        WHERE journal_lines.ledgerId = :bankLedgerId
          AND (
              journal_entries.postingDate <= :statementDate
              OR UPPER(journal_entries.sourceType) = 'OPENING_BALANCE'
          )
        """
    )
    suspend fun getForBankReconciliation(
        bankLedgerId: String,
        statementDate: Long
    ): List<JournalEntryEntity>

}
