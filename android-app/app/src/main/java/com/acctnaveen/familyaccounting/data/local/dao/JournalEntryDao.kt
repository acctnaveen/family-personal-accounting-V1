package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity

@Dao
interface JournalEntryDao {

    @Insert
    suspend fun insert(
        entry: JournalEntryEntity
    )

    @Query("SELECT * FROM journal_entries")
    suspend fun getAll(): List<JournalEntryEntity>
}
