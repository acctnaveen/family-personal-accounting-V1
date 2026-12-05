package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "journal_entries", indices = [Index(value = ["financialYearId"]), Index(value = ["postingSequence"], unique = true)])
data class JournalEntryEntity(

    @PrimaryKey
    val entryId: String,

    val voucherId: String,

    val postingDate: Long,

    /** Null only for legacy rows that predate persisted FY assignment. */
    val financialYearId: String? = null,

    /** Monotonic book-wide posting order; NULL is retained for historical rows. */
    val postingSequence: Long? = null
)
