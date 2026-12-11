
package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ledgers")
data class LedgerEntity(
    @PrimaryKey
    val ledgerId: String,

    val ledgerCode: String,
    val ledgerName: String,
    val accountType: String,
    val parentLedgerId: String? = null,
    val isActive: Boolean = true,
    @ColumnInfo(defaultValue = "'GENERAL'")
    val accountSubType: String = "GENERAL",
    @ColumnInfo(defaultValue = "''")
    val normalBalance: String = "",
    @ColumnInfo(defaultValue = "'AUTO'")
    val cashFlowCategory: String = "AUTO"
)
