package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * User-managed reminders/templates for recurring transactions, loan EMIs
 * and credit-card statement due dates. Schedules never post vouchers silently.
 */
@Entity(
    tableName = "financial_schedules",
    indices = [
        Index(value = ["scheduleType", "isActive"]),
        Index(value = ["nextDueDate", "isActive"])
    ]
)
data class FinancialScheduleEntity(
    @PrimaryKey val scheduleId: String,
    /** RECURRING, EMI or CREDIT_CARD */
    val scheduleType: String,
    val title: String,
    /** Expected payment/receipt in paise. */
    val amountPaise: Long,
    /** INCOME, EXPENSE or PAYMENT */
    val direction: String,
    /** WEEKLY, MONTHLY, QUARTERLY, YEARLY or ONE_TIME */
    val frequency: String,
    /** Next reminder date, epoch milliseconds. */
    val nextDueDate: Long,
    val endDate: Long? = null,
    val linkedLedgerId: String? = null,
    val categoryLedgerId: String? = null,
    val bankLedgerId: String? = null,
    /** EMI metadata; rate stored in basis points (e.g. 950 = 9.50%). */
    val principalOutstandingPaise: Long? = null,
    val annualInterestRateBps: Int? = null,
    /** Credit-card cycle day fields, 1..31. */
    val statementDay: Int? = null,
    val dueDay: Int? = null,
    /** Minimum amount payable on a credit-card statement, stored in paise. */
    val minimumDuePaise: Long? = null,
    val notes: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
