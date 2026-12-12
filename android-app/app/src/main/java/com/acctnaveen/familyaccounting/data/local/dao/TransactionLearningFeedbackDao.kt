package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.entity.TransactionLearningFeedbackEntity

@Dao
interface TransactionLearningFeedbackDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(feedback: TransactionLearningFeedbackEntity): Long

    @Query("""
        SELECT * FROM transaction_learning_feedback
        WHERE merchantKey = :merchantKey AND direction = :direction
        ORDER BY createdAt DESC
    """)
    suspend fun getForMerchantDirection(
        merchantKey: String,
        direction: String
    ): List<TransactionLearningFeedbackEntity>

    @Query("""
        SELECT COUNT(*) FROM transaction_learning_feedback
        WHERE merchantKey = :merchantKey
          AND direction = :direction
          AND selectedLedgerId = :ledgerId
          AND outcome IN ('CONFIRMED', 'CORRECTED')
    """)
    suspend fun countPositiveFeedback(
        merchantKey: String,
        direction: String,
        ledgerId: String
    ): Int

    @Query("""
        SELECT COUNT(*) FROM transaction_learning_feedback
        WHERE merchantKey = :merchantKey
          AND direction = :direction
          AND selectedLedgerId != :ledgerId
          AND outcome = 'CORRECTED'
    """)
    suspend fun countCorrectionsAwayFromLedger(
        merchantKey: String,
        direction: String,
        ledgerId: String
    ): Int
}
