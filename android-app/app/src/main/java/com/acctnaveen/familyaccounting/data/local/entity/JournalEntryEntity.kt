package com.acctnaveen.familyaccounting.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "journal_entries")
data class JournalEntryEntity(

    @PrimaryKey
    val entryId: String,

    val voucherId: String,

    val postingDate: Long
)
