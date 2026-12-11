package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "journal_entries", indices = [Index(value = ["financialYearId"]), Index(value = ["postingSequence"], unique = true), Index(value = ["reversalOfVoucherId"]), Index(value = ["correctsVoucherId"]), Index(value = ["postingDate"]), Index(value = ["voucherId"])])
data class JournalEntryEntity(

    @PrimaryKey
    val entryId: String,

    val voucherId: String,

    val postingDate: Long,

    /** Null only for legacy rows that predate persisted FY assignment. */
    val financialYearId: String? = null,

    /** Monotonic book-wide posting order; NULL is retained for historical rows. */
    val postingSequence: Long? = null,

    /** Stable link from a reversal journal entry to its original voucher. */
    val reversalOfVoucherId: String? = null,

    /** Stable link from a corrected replacement entry to its original voucher. */
    val correctsVoucherId: String? = null,

    /** Persisted origin of this journal entry; independent of editable voucher labels. */
    @ColumnInfo(defaultValue = "'VOUCHER'")
    val sourceType: String = "VOUCHER"
)
