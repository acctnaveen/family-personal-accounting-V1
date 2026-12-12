package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Append-only record of an explicit user decision. It stores classification metadata only;
 * raw SMS text, full account numbers and bank credentials are never copied here.
 */
@Entity(
    tableName = "transaction_learning_feedback",
    indices = [
        Index(value = ["merchantKey", "direction", "createdAt"]),
        Index(value = ["draftId"]),
        Index(value = ["selectedLedgerId"])
    ]
)
data class TransactionLearningFeedbackEntity(
    @PrimaryKey val feedbackId: String,
    val draftId: String?,
    val voucherId: String?,
    val merchantKey: String,
    val merchantDisplayName: String,
    val direction: String,
    val purpose: String,
    val originalSuggestedLedgerId: String?,
    val selectedLedgerId: String,
    /** CONFIRMED or CORRECTED. Rejections are intentionally not inferred from draft dismissal. */
    val outcome: String,
    val sourceType: String,
    val createdAt: Long = System.currentTimeMillis()
)
