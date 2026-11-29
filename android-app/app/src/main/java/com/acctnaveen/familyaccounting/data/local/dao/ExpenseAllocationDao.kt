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

    @Query("SELECT * FROM expense_allocations ORDER BY createdAt DESC")
    suspend fun getAll(): List<ExpenseAllocationEntity>

    @Query("SELECT * FROM expense_allocations WHERE voucherId = :voucherId")
    suspend fun getByVoucher(voucherId: String): List<ExpenseAllocationEntity>

    @Query("SELECT * FROM expense_allocations WHERE memberId = :memberId ORDER BY createdAt DESC")
    suspend fun getByMember(memberId: String): List<ExpenseAllocationEntity>
}
