
package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DraftTransactionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(draft: DraftTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(drafts: List<DraftTransactionEntity>)

    @Update
    suspend fun update(draft: DraftTransactionEntity)

    @Query("""
        SELECT * FROM draft_transactions
        ORDER BY transactionDate DESC
    """)
    fun getAll(): Flow<List<DraftTransactionEntity>>

    @Query("""
        SELECT * FROM draft_transactions
        WHERE sourceType = 'SMS'
          AND amountPaise = :amountPaise
          AND UPPER(direction) = UPPER(:direction)
          AND transactionDate BETWEEN :fromDateInclusive AND :toDateInclusive
          AND status IN ('PENDING_REVIEW', 'READY', 'POSTED')
        ORDER BY transactionDate DESC, draftId ASC
    """)
    suspend fun getPotentialCrossChannelDuplicates(
        amountPaise: Long,
        direction: String,
        fromDateInclusive: Long,
        toDateInclusive: Long
    ): List<DraftTransactionEntity>

    /**
     * Finds SMS evidence sharing a bank-statement transaction reference.
     * The caller verifies amount, direction and date before flagging a match.
     */
    @Query("""
        SELECT * FROM draft_transactions
        WHERE sourceType = 'SMS'
          AND UPPER(REPLACE(TRIM(transactionReference), ' ', '')) IN (:normalizedReferences)
          AND status IN ('PENDING_REVIEW', 'READY', 'POSTED')
        ORDER BY transactionDate DESC, draftId ASC
    """)
    suspend fun getByNormalizedTransactionReferences(
        normalizedReferences: List<String>
    ): List<DraftTransactionEntity>

    @Query("""
        SELECT * FROM draft_transactions
        WHERE status = :status
        ORDER BY transactionDate DESC
    """)
    fun getByStatus(status: String): Flow<List<DraftTransactionEntity>>

    @Query("""
        SELECT * FROM draft_transactions
        WHERE status IN ('PENDING_REVIEW', 'READY')
        ORDER BY transactionDate DESC
    """)
    fun getPendingForReview(): Flow<List<DraftTransactionEntity>>

    @Query("""
        SELECT * FROM draft_transactions
        WHERE draftId = :draftId
        LIMIT 1
    """)
    suspend fun getById(draftId: String): DraftTransactionEntity?

    // Previously posted SMS drafts are the learning source for merchant category suggestions.
    @Query("""
        SELECT * FROM draft_transactions
        WHERE status = 'POSTED'
          AND sourceType = 'SMS'
          AND postedVoucherId IS NOT NULL
          AND TRIM(postedVoucherId) != ''
          AND merchantOrParty IS NOT NULL
          AND TRIM(merchantOrParty) != ''
        ORDER BY updatedAt DESC
    """)
    suspend fun getPostedForCategoryLearning(): List<DraftTransactionEntity>

    @Query("""
        SELECT * FROM draft_transactions
        WHERE sourceFingerprint = :fingerprint
        ORDER BY createdAt DESC
    """)
    suspend fun findByFingerprint(
        fingerprint: String
    ): List<DraftTransactionEntity>

    /**
     * Exact Android inbox-row identity. This remains stable when the user edits
     * the accounting date, amount, merchant or narration of the imported draft.
     */
    @Query("""
        SELECT * FROM draft_transactions
        WHERE sourceType = 'SMS'
          AND sourceInboxMessageId = :sourceInboxMessageId
          AND sourceInboxReceivedAtMillis = :sourceInboxReceivedAtMillis
          AND senderAddress IS :senderAddress
          AND originalMessage = :originalMessage
        ORDER BY createdAt ASC, draftId ASC
        LIMIT 1
    """)
    suspend fun findByInboxIdentity(
        sourceInboxMessageId: Long,
        sourceInboxReceivedAtMillis: Long,
        senderAddress: String?,
        originalMessage: String
    ): DraftTransactionEntity?

    @Query("""
        SELECT * FROM draft_transactions
        WHERE sourceType = 'SMS'
          AND UPPER(REPLACE(TRIM(transactionReference), ' ', '')) = :normalizedReference
          AND status = 'POSTED'
          AND postedVoucherId IS NOT NULL
          AND TRIM(postedVoucherId) != ''
        ORDER BY updatedAt DESC, draftId ASC
        LIMIT 1
    """)
    suspend fun findPostedByNormalizedTransactionReference(
        normalizedReference: String
    ): DraftTransactionEntity?

    @Query("""
        SELECT * FROM draft_transactions
        WHERE sourceType = 'SMS'
          AND originalMessage = :originalMessage
          AND senderAddress IS :senderAddress
          AND status = 'POSTED'
          AND postedVoucherId IS NOT NULL
          AND TRIM(postedVoucherId) != ''
        ORDER BY updatedAt DESC, draftId ASC
        LIMIT 1
    """)
    suspend fun findPostedByOriginalSms(
        originalMessage: String,
        senderAddress: String?
    ): DraftTransactionEntity?

    // Use indexed existence checks during posting instead of loading every
    // draft sharing a fingerprint into memory.
    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM draft_transactions
            WHERE sourceFingerprint = :fingerprint
              AND draftId != :draftId
              AND (
                  status = 'POSTED'
                  OR (postedVoucherId IS NOT NULL AND TRIM(postedVoucherId) != '')
              )
        )
    """)
    suspend fun hasOtherPostedFingerprint(
        fingerprint: String,
        draftId: String
    ): Boolean

    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM draft_transactions
            WHERE sourceFingerprint = :fingerprint
              AND draftId != :draftId
              AND status != 'IGNORED'
        )
    """)
    suspend fun hasOtherNonIgnoredFingerprint(
        fingerprint: String,
        draftId: String
    ): Boolean


    @Query("""
        SELECT * FROM draft_transactions
        WHERE status = 'POSTED'
          AND sourceType = 'SMS'
          AND postedVoucherId IS NOT NULL
          AND TRIM(postedVoucherId) != ''
          AND merchantOrParty IS NOT NULL
          AND TRIM(merchantOrParty) != ''
          AND postedVoucherId IN (
              SELECT DISTINCT voucherId
              FROM journal_entries
              WHERE postingDate BETWEEN :fromDateInclusive AND :toDateInclusive
              UNION
              SELECT DISTINCT reversalOfVoucherId
              FROM journal_entries
              WHERE reversalOfVoucherId IS NOT NULL
                AND postingDate BETWEEN :fromDateInclusive AND :toDateInclusive
              UNION
              SELECT DISTINCT correctsVoucherId
              FROM journal_entries
              WHERE correctsVoucherId IS NOT NULL
                AND postingDate BETWEEN :fromDateInclusive AND :toDateInclusive
          )
        ORDER BY updatedAt DESC, draftId ASC
    """)
    suspend fun getPostedForCategoryLearningForPostingDateRange(
        fromDateInclusive: Long,
        toDateInclusive: Long
    ): List<DraftTransactionEntity>


    // Source labels for report drill-downs are date-bounded by their posted
    // journal voucher; SMS metadata never contributes accounting amounts.
    @Query("""
        SELECT * FROM draft_transactions AS d
        WHERE d.status = 'POSTED'
          AND d.postedVoucherId IS NOT NULL
          AND TRIM(d.postedVoucherId) != ''
          AND EXISTS (
              SELECT 1 FROM journal_entries AS je
              WHERE je.voucherId = d.postedVoucherId
                AND (:fromDateInclusive IS NULL OR je.postingDate >= :fromDateInclusive)
                AND (:toDateInclusive IS NULL OR je.postingDate <= :toDateInclusive)
          )
        ORDER BY d.updatedAt DESC, d.draftId ASC
    """)
    suspend fun getPostedForReportDateRange(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null
    ): List<DraftTransactionEntity>

    // All imported transactions for one specific bank account.
    @Query("""
        SELECT * FROM draft_transactions
        WHERE bankName = :bankName
        AND accountLast4 = :accountLast4
        ORDER BY transactionDate DESC
    """)
    fun getByBankAccount(
        bankName: String,
        accountLast4: String
    ): Flow<List<DraftTransactionEntity>>

    // Transactions for one bank account with a selected status.
    @Query("""
        SELECT * FROM draft_transactions
        WHERE bankName = :bankName
        AND accountLast4 = :accountLast4
        AND status = :status
        ORDER BY transactionDate DESC
    """)
    fun getByBankAccountAndStatus(
        bankName: String,
        accountLast4: String,
        status: String
    ): Flow<List<DraftTransactionEntity>>

    // Count transactions for a particular bank account.
    @Query("""
        SELECT COUNT(*) FROM draft_transactions
        WHERE bankName = :bankName
        AND accountLast4 = :accountLast4
    """)
    fun getBankAccountTransactionCount(
        bankName: String,
        accountLast4: String
    ): Flow<Int>

    @Query("""
        SELECT COUNT(*) FROM draft_transactions
        WHERE status = 'PENDING_REVIEW'
    """)
    fun getPendingCount(): Flow<Int>

    @Query("""
        DELETE FROM draft_transactions
        WHERE draftId = :draftId
    """)
    suspend fun deleteById(draftId: String)

    /**
     * Removes only imported SMS review rows that have not produced a posted
     * voucher. Posted accounting history is never deleted by an SMS reset.
     * Returns the number of removed rows for an auditable UI confirmation.
     */
    @Query("""
        DELETE FROM draft_transactions
        WHERE sourceType = 'SMS'
          AND status != 'POSTED'
          AND (postedVoucherId IS NULL OR TRIM(postedVoucherId) = '')
          AND (
              (
                  sourceInboxReceivedAtMillis IS NOT NULL
                  AND (:startDateMillis IS NULL OR sourceInboxReceivedAtMillis >= :startDateMillis)
                  AND (:endDateMillis IS NULL OR sourceInboxReceivedAtMillis <= :endDateMillis)
              )
              OR (
                  :startDateMillis IS NULL
                  AND :endDateMillis IS NULL
                  AND sourceInboxReceivedAtMillis IS NULL
              )
          )
    """)
    suspend fun deleteUnpostedSmsDrafts(
        startDateMillis: Long? = null,
        endDateMillis: Long? = null
    ): Int

    @Query("""
        UPDATE draft_transactions
        SET postedVoucherId = :replacementVoucherId,
            updatedAt = :updatedAt
        WHERE postedVoucherId = :originalVoucherId
          AND status = 'POSTED'
    """)
    suspend fun relinkPostedVoucherAfterCorrection(
        originalVoucherId: String,
        replacementVoucherId: String,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("""
        UPDATE draft_transactions
        SET status = :status,
            updatedAt = :updatedAt
        WHERE draftId = :draftId
    """)
    suspend fun updateStatus(
        draftId: String,
        status: String,
        updatedAt: Long = System.currentTimeMillis()
    )
}
