package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A statement cycle from a personal credit card. It is a tracking record only:
 * the purchase and payment accounting remains in posted vouchers.
 */
@Entity(
    tableName = "credit_card_statements",
    indices = [
        Index(value = ["cardLedgerId", "statementDate"], unique = true),
        Index(value = ["dueDate"])
    ]
)
data class CreditCardStatementEntity(
    @PrimaryKey val statementId: String,
    val cardLedgerId: String,
    val statementDate: Long,
    val dueDate: Long,
    val totalDuePaise: Long,
    val minimumDuePaise: Long? = null,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
