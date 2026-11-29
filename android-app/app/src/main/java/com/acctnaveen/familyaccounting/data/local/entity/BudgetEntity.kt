package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "budgets",
    indices = [Index(value = ["categoryLedgerId"]), Index(value = ["periodStart", "periodEnd"])]
)
data class BudgetEntity(
    @PrimaryKey
    val budgetId: String,
    val budgetName: String,
    val categoryLedgerId: String,
    val periodStart: Long,
    val periodEnd: Long,
    val limitPaise: Long,
    val alertPercent: Int = 80,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
