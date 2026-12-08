package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "expense_allocations",
    indices = [
        Index(value = ["voucherId"]),
        Index(value = ["memberId"])
    ]
)
data class ExpenseAllocationEntity(
    @PrimaryKey
    val allocationId: String,
    val voucherId: String,
    val memberId: String,
    val allocatedAmountPaise: Long,
    val allocationType: String = "INDIVIDUAL",
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    @androidx.room.ColumnInfo(defaultValue = "1") val isActive: Boolean = true,
    val removedAt: Long? = null
)
