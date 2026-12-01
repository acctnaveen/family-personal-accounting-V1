
package com.acctnaveen.familyaccounting.data.local.entity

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
    val accountSubType: String = "GENERAL",
    val normalBalance: String = ""
)
