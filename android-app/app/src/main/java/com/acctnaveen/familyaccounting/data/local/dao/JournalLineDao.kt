package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity

@Dao
interface JournalLineDao {

    @Insert
    suspend fun insertAll(
        lines: List<JournalLineEntity>
    )

    @Query("SELECT * FROM journal_lines")
    suspend fun getAll(): List<JournalLineEntity>

    @Query("SELECT * FROM journal_lines WHERE entryId IN (:entryIds)")
    suspend fun getByEntryIds(
        entryIds: List<String>
    ): List<JournalLineEntity>

    @Query(
        "SELECT COUNT(*) FROM journal_lines WHERE ledgerId = :ledgerId"
    )
    suspend fun getUsageCount(
        ledgerId: String
    ): Int
}
