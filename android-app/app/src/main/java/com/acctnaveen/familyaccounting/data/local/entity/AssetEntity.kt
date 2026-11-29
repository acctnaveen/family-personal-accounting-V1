package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "assets",
    indices = [Index(value = ["linkedLedgerId"])]
)
data class AssetEntity(
    @PrimaryKey
    val assetId: String,
    val assetName: String,
    val assetCategory: String,
    val linkedLedgerId: String? = null,
    val purchaseDate: Long,
    val purchaseCostPaise: Long,
    val currentValuePaise: Long,
    val notes: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
