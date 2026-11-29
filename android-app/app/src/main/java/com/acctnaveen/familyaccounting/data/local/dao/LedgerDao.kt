package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity

@Dao
interface LedgerDao {

    @Insert
    suspend fun insert(
        ledger: LedgerEntity
    )

    @Query("SELECT * FROM ledgers")
    suspend fun getAll(): List<LedgerEntity>
}
