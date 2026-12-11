package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "journal_lines",
    indices = [Index(value = ["entryId"]), Index(value = ["ledgerId"]), Index(value = ["ledgerId", "entryId"])]
)
data class JournalLineEntity(

    @PrimaryKey
    val lineId: String,

    val entryId: String,

    val ledgerId: String,

    val debitAmountPaise: Long,

    val creditAmountPaise: Long,
    val billReferenceType: String? = null,
    val billReference: String? = null,
    val costCentre: String? = null
)
