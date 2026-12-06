package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "merchant_category_rules",
    indices = [Index(value = ["merchantKey", "direction", "purpose"], unique = true)]
)
data class MerchantCategoryRuleEntity(
    @PrimaryKey
    val ruleId: String,
    val merchantKey: String,
    val merchantDisplayName: String,
    val direction: String,
    val categoryLedgerId: String,
    // Purpose is part of the user's approval, not inferred from money direction.
    // Empty preserves legacy category-only rules created before purpose-aware automation.
    @ColumnInfo(defaultValue = "''") val purpose: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
