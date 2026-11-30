
package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity

@Dao
interface LedgerDao {

    @Insert
    suspend fun insert(
        ledger: LedgerEntity
    )

    @Update
    suspend fun update(
        ledger: LedgerEntity
    )

    @Query("SELECT * FROM ledgers")
    suspend fun getAll(): List<LedgerEntity>

    @Query(
        """
        SELECT ledgerId FROM ledgers
        WHERE isActive = 1
          AND ledgerId IN (:ledgerIds)
          AND ledgerId NOT IN (
              SELECT parentLedgerId FROM ledgers
              WHERE parentLedgerId IS NOT NULL
          )
        """
    )
    suspend fun getActivePostableLedgerIds(
        ledgerIds: List<String>
    ): List<String>

    @Query("SELECT * FROM ledgers WHERE ledgerId = :ledgerId LIMIT 1")
    suspend fun getById(
        ledgerId: String
    ): LedgerEntity?
}
