package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Links an already-posted card-liability payment voucher to a statement.
 * Allocations never create or alter accounting vouchers.
 */
@Entity(
    tableName = "credit_card_payment_allocations",
    indices = [
        Index(value = ["statementId", "voucherId"]),
        Index(value = ["voucherId"])
    ]
)
data class CreditCardPaymentAllocationEntity(
    @PrimaryKey val allocationId: String,
    val statementId: String,
    val voucherId: String,
    val allocatedAmountPaise: Long,
    @ColumnInfo(defaultValue = "1") val isActive: Boolean = true,
    val removedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)
