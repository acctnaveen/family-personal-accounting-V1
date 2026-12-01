package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Personal/family loan register. This is a tracking record, separate from
 * the accounting ledger. When linkedLedgerId is supplied, posted loan
 * vouchers can update the tracked outstanding balance.
 */
@Entity(
    tableName = "personal_loan_accounts",
    indices = [
        Index(value = ["linkedLedgerId"]),
        Index(value = ["loanDirection", "status"]),
        Index(value = ["partyName"])
    ]
)
data class PersonalLoanAccountEntity(
    @PrimaryKey val loanId: String,
    val partyName: String,
    // GIVEN means money lent by the household; TAKEN means borrowed by it.
    val loanDirection: String,
    val principalPaise: Long,
    val outstandingPaise: Long,
    // Decimal percentage stored as text to avoid floating-point rounding.
    val annualInterestRatePercent: String? = null,
    val startDate: Long,
    val nextDueDate: Long? = null,
    val emiAmountPaise: Long? = null,
    val linkedLedgerId: String? = null,
    val notes: String? = null,
    val status: String = "ACTIVE",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
