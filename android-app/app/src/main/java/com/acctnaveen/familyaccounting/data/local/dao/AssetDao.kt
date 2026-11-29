package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.acctnaveen.familyaccounting.data.local.entity.AssetEntity

@Dao
interface AssetDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(asset: AssetEntity)

    @Update
    suspend fun update(asset: AssetEntity)

    @Query("SELECT * FROM assets ORDER BY purchaseDate DESC")
    suspend fun getAll(): List<AssetEntity>

    @Query("SELECT * FROM assets WHERE assetId = :assetId LIMIT 1")
    suspend fun getById(assetId: String): AssetEntity?

    @Query("SELECT * FROM assets WHERE isActive = 1 ORDER BY purchaseDate DESC")
    suspend fun getActive(): List<AssetEntity>
}
