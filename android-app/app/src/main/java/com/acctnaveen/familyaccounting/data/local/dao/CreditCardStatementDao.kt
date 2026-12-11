package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardPaymentAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardStatementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CreditCardStatementDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStatement(statement: CreditCardStatementEntity)

    @Update
    suspend fun updateStatement(statement: CreditCardStatementEntity)

    @Query("SELECT * FROM credit_card_statements ORDER BY dueDate ASC, statementDate DESC")
    fun observeStatements(): Flow<List<CreditCardStatementEntity>>

    @Query("SELECT * FROM credit_card_statements WHERE cardLedgerId = :ledgerId ORDER BY statementDate DESC")
    suspend fun getStatementsForLedger(ledgerId: String): List<CreditCardStatementEntity>

    @Query("SELECT * FROM credit_card_statements WHERE statementId = :statementId LIMIT 1")
    suspend fun getStatementById(statementId: String): CreditCardStatementEntity?

    @Query("SELECT * FROM credit_card_statements WHERE cardLedgerId = :ledgerId AND statementDate = :statementDate LIMIT 1")
    suspend fun getStatementForCycle(ledgerId: String, statementDate: Long): CreditCardStatementEntity?

    @Query("SELECT * FROM credit_card_statements")
    suspend fun getAllStatements(): List<CreditCardStatementEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllocation(allocation: CreditCardPaymentAllocationEntity)

    @Query("SELECT * FROM credit_card_payment_allocations WHERE statementId = :statementId AND isActive = 1 ORDER BY createdAt ASC, allocationId ASC")
    suspend fun getAllocationsForStatement(statementId: String): List<CreditCardPaymentAllocationEntity>

    @Query("SELECT * FROM credit_card_payment_allocations")
    suspend fun getAllAllocations(): List<CreditCardPaymentAllocationEntity>

    @Query("SELECT COALESCE(SUM(allocatedAmountPaise), 0) FROM credit_card_payment_allocations WHERE statementId = :statementId AND isActive = 1")
    suspend fun getAllocatedAmountForStatement(statementId: String): Long

    @Query("SELECT COALESCE(SUM(allocatedAmountPaise), 0) FROM credit_card_payment_allocations WHERE voucherId = :voucherId AND isActive = 1")
    suspend fun getAllocatedAmountForVoucher(voucherId: String): Long

    @Query("SELECT * FROM credit_card_payment_allocations WHERE statementId = :statementId AND voucherId = :voucherId AND isActive = 1 LIMIT 1")
    suspend fun getActiveAllocationForStatementAndVoucher(statementId: String, voucherId: String): CreditCardPaymentAllocationEntity?

    @Query("SELECT * FROM credit_card_payment_allocations WHERE voucherId = :voucherId AND isActive = 1 ORDER BY createdAt ASC, allocationId ASC")
    suspend fun getActiveAllocationsForVoucher(voucherId: String): List<CreditCardPaymentAllocationEntity>

    @Query("UPDATE credit_card_payment_allocations SET voucherId = :replacementVoucherId WHERE voucherId = :originalVoucherId AND isActive = 1")
    suspend fun relinkActiveAllocations(originalVoucherId: String, replacementVoucherId: String): Int

    @Query("UPDATE credit_card_payment_allocations SET isActive = 0, removedAt = :removedAt WHERE voucherId = :voucherId AND isActive = 1")
    suspend fun deactivateActiveAllocationsForVoucher(voucherId: String, removedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE credit_card_payment_allocations SET isActive = 0, removedAt = :removedAt WHERE allocationId = :allocationId AND isActive = 1")
    suspend fun deactivateAllocation(allocationId: String, removedAt: Long = System.currentTimeMillis()): Int

    @Query("DELETE FROM credit_card_payment_allocations")
    suspend fun clearAllAllocations()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllocationsForRestore(items: List<CreditCardPaymentAllocationEntity>)

    @Query("DELETE FROM credit_card_statements")
    suspend fun clearAllStatements()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStatementsForRestore(items: List<CreditCardStatementEntity>)
}
