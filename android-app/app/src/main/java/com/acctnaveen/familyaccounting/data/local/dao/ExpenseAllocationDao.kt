package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity

@Dao
interface ExpenseAllocationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(allocation: ExpenseAllocationEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(allocations: List<ExpenseAllocationEntity>)

    @Query("DELETE FROM expense_allocations WHERE voucherId = :voucherId")
    suspend fun deleteByVoucher(voucherId: String)

    @Query("SELECT * FROM expense_allocations ORDER BY createdAt DESC")
    suspend fun getAll(): List<ExpenseAllocationEntity>

    @Query("SELECT * FROM expense_allocations WHERE isActive = 1 ORDER BY createdAt DESC")
    suspend fun getAllActive(): List<ExpenseAllocationEntity>

    @Query("SELECT * FROM expense_allocations WHERE voucherId = :voucherId AND isActive = 1 ORDER BY createdAt ASC")
    suspend fun getActiveByVoucher(voucherId: String): List<ExpenseAllocationEntity>

    @Query("UPDATE expense_allocations SET voucherId = :replacementVoucherId WHERE voucherId = :originalVoucherId AND isActive = 1")
    suspend fun relinkActiveAllocations(originalVoucherId: String, replacementVoucherId: String): Int

    @Query("UPDATE expense_allocations SET isActive = 0, removedAt = :removedAt WHERE voucherId = :voucherId AND isActive = 1")
    suspend fun deactivateActiveAllocationsByVoucher(
        voucherId: String,
        removedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("SELECT * FROM expense_allocations WHERE voucherId = :voucherId")
    suspend fun getByVoucher(voucherId: String): List<ExpenseAllocationEntity>

    @Query("SELECT * FROM expense_allocations WHERE memberId = :memberId ORDER BY createdAt DESC")
    suspend fun getByMember(memberId: String): List<ExpenseAllocationEntity>
}
