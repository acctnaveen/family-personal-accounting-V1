package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.acctnaveen.familyaccounting.data.local.entity.FinancialScheduleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FinancialScheduleDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: FinancialScheduleEntity)

    @Update
    suspend fun update(item: FinancialScheduleEntity)

    @Query("SELECT * FROM financial_schedules ORDER BY nextDueDate ASC, title COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<FinancialScheduleEntity>>

    @Query("SELECT * FROM financial_schedules WHERE isActive = 1 ORDER BY nextDueDate ASC")
    suspend fun getActive(): List<FinancialScheduleEntity>

    @Query("SELECT * FROM financial_schedules WHERE scheduleId = :id LIMIT 1")
    suspend fun getById(id: String): FinancialScheduleEntity?

    @Query("UPDATE financial_schedules SET isActive = 0, updatedAt = :updatedAt WHERE scheduleId = :id")
    suspend fun deactivate(id: String, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE financial_schedules SET nextDueDate = :nextDueDate, updatedAt = :updatedAt WHERE scheduleId = :id")
    suspend fun updateNextDueDate(id: String, nextDueDate: Long, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("DELETE FROM financial_schedules")
    suspend fun clearAll()
}
