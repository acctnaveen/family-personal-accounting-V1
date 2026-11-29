package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "family_members",
    indices = [Index(value = ["displayName"], unique = true)]
)
data class FamilyMemberEntity(
    @PrimaryKey
    val memberId: String,
    val displayName: String,
    val relationship: String,
    val isHousehold: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
