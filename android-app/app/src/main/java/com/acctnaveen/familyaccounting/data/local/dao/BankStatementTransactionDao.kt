
package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import kotlinx.coroutines.flow.Flow

data class BankStatementUnmatchedTotals(
    val unmatchedDepositPaise: Long,
    val unmatchedWithdrawalPaise: Long,
    val unmatchedDepositCount: Int,
    val unmatchedWithdrawalCount: Int
)

@Dao
interface BankStatementTransactionDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(
        transaction: BankStatementTransactionEntity
    )

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(
        transactions: List<BankStatementTransactionEntity>
    )

    @Update
    suspend fun update(
        transaction: BankStatementTransactionEntity
    )

    @Query("""
        SELECT * FROM bank_statement_transactions
        ORDER BY transactionDate DESC, createdAt DESC
    """)
    fun getAll(): Flow<List<BankStatementTransactionEntity>>

    @Query("""
        SELECT * FROM bank_statement_transactions
        WHERE importBatchId = :batchId
        ORDER BY sourceRowNumber ASC
    """)
    suspend fun getByBatch(
        batchId: String
    ): List<BankStatementTransactionEntity>

    @Query("""
        SELECT * FROM bank_statement_transactions
        WHERE statementRowId = :rowId
        LIMIT 1
    """)
    suspend fun getById(
        rowId: String
    ): BankStatementTransactionEntity?

    @Query("SELECT * FROM bank_statement_transactions")
    suspend fun getAllSnapshot(): List<BankStatementTransactionEntity>

    /**
     * Counts only imported, unconfirmed statement rows through the selected
     * statement date. Matched, ignored and possible-duplicate rows are kept
     * out of the outstanding summary until explicitly reviewed.
     */
    @Query("""
        SELECT
            COALESCE(SUM(CASE WHEN UPPER(direction) = 'CREDIT' THEN amountPaise ELSE 0 END), 0)
                AS unmatchedDepositPaise,
            COALESCE(SUM(CASE WHEN UPPER(direction) = 'DEBIT' THEN amountPaise ELSE 0 END), 0)
                AS unmatchedWithdrawalPaise,
            COALESCE(SUM(CASE WHEN UPPER(direction) = 'CREDIT' THEN 1 ELSE 0 END), 0)
                AS unmatchedDepositCount,
            COALESCE(SUM(CASE WHEN UPPER(direction) = 'DEBIT' THEN 1 ELSE 0 END), 0)
                AS unmatchedWithdrawalCount
        FROM bank_statement_transactions
        WHERE bankLedgerId = :ledgerId
          AND status = 'IMPORTED'
          AND transactionDate <= :statementDate
    """)
    suspend fun getUnmatchedTotalsThroughDate(
        ledgerId: String,
        statementDate: Long
    ): BankStatementUnmatchedTotals

    @Query("""
        SELECT * FROM bank_statement_transactions
        WHERE bankLedgerId = :ledgerId
          AND status = 'IMPORTED'
        ORDER BY transactionDate DESC, sourceRowNumber ASC
    """)
    suspend fun getUnmatchedByBankLedger(
        ledgerId: String
    ): List<BankStatementTransactionEntity>

    @Query("""
        SELECT * FROM bank_statement_transactions
        WHERE bankLedgerId = :ledgerId
        ORDER BY transactionDate DESC, sourceRowNumber ASC
    """)
    suspend fun getByBankLedgerSnapshot(
        ledgerId: String
    ): List<BankStatementTransactionEntity>

    @Query("""
        SELECT * FROM bank_statement_transactions
        WHERE bankLedgerId = :ledgerId
          AND status = 'POSSIBLE_DUPLICATE'
        ORDER BY transactionDate DESC, sourceRowNumber ASC
    """)
    suspend fun getPossibleDuplicatesByBankLedger(
        ledgerId: String
    ): List<BankStatementTransactionEntity>

    @Query("""
        SELECT COUNT(*) FROM bank_statement_transactions
        WHERE matchedJournalEntryId = :journalEntryId
          AND status = 'MATCHED'
    """)
    suspend fun getMatchedEntryUsageCount(
        journalEntryId: String
    ): Int

    @Query("""
        SELECT DISTINCT je.entryId
        FROM bank_statement_transactions AS bst
        INNER JOIN journal_entries AS je
            ON je.entryId = bst.matchedJournalEntryId
        WHERE bst.status = 'MATCHED'
          AND bst.matchedJournalEntryId IS NOT NULL
          AND (:fromDateInclusive IS NULL OR je.postingDate >= :fromDateInclusive)
          AND (:toDateInclusive IS NULL OR je.postingDate <= :toDateInclusive)
    """)
    suspend fun getMatchedJournalEntryIdsForPostingDateRange(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null
    ): List<String>

    /**
     * Finds a statement row that may describe the same movement as an SMS.
     * Matching is deliberately strict: exact reference, amount, direction and
     * a bounded date window. The caller only adds a review hint; it never posts.
     */
    @Query("""
        SELECT * FROM bank_statement_transactions
        WHERE UPPER(REPLACE(TRIM(transactionReference), ' ', '')) = :normalizedReference
          AND amountPaise = :amountPaise
          AND UPPER(direction) = UPPER(:direction)
          AND transactionDate BETWEEN :fromDateInclusive AND :toDateInclusive
          AND status IN ('IMPORTED', 'MATCHED', 'POSSIBLE_DUPLICATE')
        ORDER BY ABS(transactionDate - :transactionDate) ASC, createdAt DESC
    """)
    suspend fun findPotentialSmsMatches(
        normalizedReference: String,
        amountPaise: Long,
        direction: String,
        transactionDate: Long,
        fromDateInclusive: Long,
        toDateInclusive: Long
    ): List<BankStatementTransactionEntity>

    /**
     * Candidate statement rows for an already-posted voucher reference.
     * The matcher still verifies bank ledger, amount and direction against
     * the actual journal lines before linking a row.
     */
    @Query("""
        SELECT * FROM bank_statement_transactions
        WHERE UPPER(REPLACE(TRIM(transactionReference), ' ', '')) = :normalizedReference
          AND transactionDate BETWEEN :fromDateInclusive AND :toDateInclusive
          AND status IN ('IMPORTED', 'POSSIBLE_DUPLICATE')
          AND matchedJournalEntryId IS NULL
        ORDER BY ABS(transactionDate - :transactionDate) ASC, createdAt ASC, statementRowId ASC
    """)
    suspend fun getUnmatchedByNormalizedReference(
        normalizedReference: String,
        transactionDate: Long,
        fromDateInclusive: Long,
        toDateInclusive: Long
    ): List<BankStatementTransactionEntity>

    @Query("""
        UPDATE bank_statement_transactions
        SET status = 'MATCHED',
            matchedJournalEntryId = :journalEntryId
        WHERE statementRowId = :rowId
          AND bankLedgerId = :bankLedgerId
          AND status IN ('IMPORTED', 'POSSIBLE_DUPLICATE')
          AND matchedJournalEntryId IS NULL
          AND NOT EXISTS (
              SELECT 1 FROM bank_statement_transactions AS existing
              WHERE existing.matchedJournalEntryId = :journalEntryId
                AND existing.bankLedgerId = :bankLedgerId
                AND existing.status = 'MATCHED'
          )
    """)
    suspend fun markMatchedIfUnmatched(
        rowId: String,
        bankLedgerId: String,
        journalEntryId: String
    ): Int

    @Query("SELECT sourceFingerprint FROM bank_statement_transactions WHERE sourceFingerprint IN (:fingerprints)")
    suspend fun getExistingFingerprints(
        fingerprints: List<String>
    ): List<String>

    @Query("""
        SELECT * FROM bank_statement_transactions
        WHERE sourceFingerprint = :fingerprint
        ORDER BY createdAt DESC
    """)
    suspend fun findByFingerprint(
        fingerprint: String
    ): List<BankStatementTransactionEntity>

    @Query("""
        SELECT * FROM bank_statement_transactions
        WHERE bankLedgerId = :ledgerId
        ORDER BY transactionDate DESC, createdAt DESC
    """)
    fun getByBankLedger(
        ledgerId: String
    ): Flow<List<BankStatementTransactionEntity>>

    @Query("""
        SELECT * FROM bank_statement_transactions
        WHERE status = :status
        ORDER BY transactionDate DESC
    """)
    fun getByStatus(
        status: String
    ): Flow<List<BankStatementTransactionEntity>>

    @Query("""
        SELECT COUNT(*) FROM bank_statement_transactions
        WHERE importBatchId = :batchId
    """)
    suspend fun getBatchCount(
        batchId: String
    ): Int

    @Query("""
        SELECT COUNT(*) FROM bank_statement_transactions
        WHERE importBatchId = :batchId
        AND status = 'IMPORTED'
    """)
    suspend fun getUnmatchedCount(
        batchId: String
    ): Int

    @Query("""
        UPDATE bank_statement_transactions
        SET status = :status
        WHERE statementRowId = :rowId
    """)
    suspend fun updateStatus(
        rowId: String,
        status: String
    )

    @Query("""
        UPDATE bank_statement_transactions
        SET bankLedgerId = :ledgerId
        WHERE statementRowId = :rowId
    """)
    suspend fun assignBankLedger(
        rowId: String,
        ledgerId: String
    )

    @Query("""
        UPDATE bank_statement_transactions
        SET status = 'MATCHED',
            matchedJournalEntryId = :journalEntryId
        WHERE statementRowId = :rowId
    """)
    suspend fun markMatched(
        rowId: String,
        journalEntryId: String
    )

    @Query("""
        UPDATE bank_statement_transactions
        SET status = 'MATCHED',
            matchedJournalEntryId = :journalEntryId
        WHERE statementRowId = :rowId
          AND bankLedgerId = :bankLedgerId
          AND status = 'IMPORTED'
          AND EXISTS (
              SELECT 1 FROM journal_lines
              WHERE journal_lines.entryId = :journalEntryId
                AND journal_lines.ledgerId = :bankLedgerId
          )
          AND NOT EXISTS (
              SELECT 1 FROM bank_statement_transactions
              WHERE matchedJournalEntryId = :journalEntryId
                AND bankLedgerId = :bankLedgerId
                AND status = 'MATCHED'
          )
    """)
    suspend fun confirmMatchIfAvailable(
        rowId: String,
        bankLedgerId: String,
        journalEntryId: String
    ): Int

    @Query("""
        UPDATE bank_statement_transactions
        SET status = 'IMPORTED',
            matchedJournalEntryId = NULL
        WHERE statementRowId = :rowId
          AND status = 'MATCHED'
          AND matchedJournalEntryId IS NOT NULL
    """)
    suspend fun unmatchIfMatched(rowId: String): Int

    /** Release every statement row linked to the journal entries being reversed. */
    @Query("""
        UPDATE bank_statement_transactions
        SET status = 'IMPORTED',
            matchedJournalEntryId = NULL
        WHERE status = 'MATCHED'
          AND matchedJournalEntryId IN (:journalEntryIds)
    """)
    suspend fun unmatchByJournalEntryIds(journalEntryIds: List<String>): Int

    @Query("""
        DELETE FROM bank_statement_transactions
        WHERE importBatchId = :batchId
    """)
    suspend fun deleteBatch(
        batchId: String
    )

    @Query("""
        DELETE FROM bank_statement_transactions
        WHERE statementRowId = :rowId
    """)
    suspend fun deleteById(
        rowId: String
    )

    @Query("""
        SELECT COUNT(*) FROM bank_statement_transactions
        WHERE status = 'IMPORTED'
    """)
    fun observeImportedCount(): Flow<Int>

    @Query("""
        SELECT COUNT(*) FROM bank_statement_transactions
        WHERE status = 'POSSIBLE_DUPLICATE'
    """)
    fun getPossibleDuplicateCount(): Flow<Int>
}
