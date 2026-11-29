
package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bank_accounts",
    indices = [
        Index(
            value = ["bankName", "accountLast4"],
            unique = true
        )
    ]
)
data class BankAccountEntity(

    @PrimaryKey
    val accountId: String,

    // Example: HDFC Bank, State Bank of India
    val bankName: String,

    // Store only the last four digits, never the full account number.
    val accountLast4: String,

    // Linked accounting ledger, to be connected in a later step.
    val ledgerId: String? = null,

    // Null means the user has not entered an opening balance.
    val openingBalancePaise: Long? = null,

    val openingBalanceDate: Long? = null,

    // Latest balance explicitly reported by a bank SMS, if available.
    val lastSmsBalancePaise: Long? = null,

    val lastSmsBalanceDate: Long? = null,

    val isActive: Boolean = true,

    val createdAt: Long = System.currentTimeMillis(),

    val updatedAt: Long = System.currentTimeMillis()
)
