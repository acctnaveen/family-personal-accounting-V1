package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One Indian financial year in the single personal/family accounting book.
 * Dates are inclusive epoch-millisecond boundaries at local midnight.
 */
@Entity(
    tableName = "financial_years",
    indices = [
        Index(value = ["label"], unique = true),
        Index(value = ["startDate", "endDate"], unique = true),
        Index(value = ["status"])
    ]
)
data class FinancialYearEntity(
    @PrimaryKey
    val financialYearId: String,
    val label: String,
    val startDate: Long,
    val endDate: Long,
    /** OPEN, CLOSING, or CLOSED. Legacy periods are not auto-created as closed. */
    val status: String = "OPEN",
    val previousFinancialYearId: String? = null,
    val closingEntryId: String? = null,
    val openingEntryId: String? = null,
    val createdAt: Long,
    val closedAt: Long? = null
)
