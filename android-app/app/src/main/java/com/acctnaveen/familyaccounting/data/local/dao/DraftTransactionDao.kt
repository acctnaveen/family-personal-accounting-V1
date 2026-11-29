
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

    @Query("SELECT * FROM draft_transactions ORDER BY transactionDate DESC")
    fun getAll(): Flow<List<DraftTransactionEntity>>

    @Query("""
        SELECT * FROM draft_transactions
        WHERE status = :status
        ORDER BY transactionDate DESC
    """)
    fun getByStatus(status: String): Flow<List<DraftTransactionEntity>>

    @Query("""
        SELECT * FROM draft_transactions
        WHERE draftId = :draftId
        LIMIT 1
    """)
    suspend fun getById(draftId: String): DraftTransactionEntity?

    @Query("""
        SELECT * FROM draft_transactions
        WHERE sourceFingerprint = :fingerprint
        ORDER BY createdAt DESC
    """)
    suspend fun findByFingerprint(
        fingerprint: String
    ): List<DraftTransactionEntity>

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
