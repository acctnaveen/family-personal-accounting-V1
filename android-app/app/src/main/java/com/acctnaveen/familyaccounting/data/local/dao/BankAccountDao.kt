
package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BankAccountDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNotExists(
        account: BankAccountEntity
    ): Long

    @Update
    suspend fun update(
        account: BankAccountEntity
    )

    @Query("""
        SELECT * FROM bank_accounts
        ORDER BY bankName ASC, accountLast4 ASC
    """)
    fun getAll(): Flow<List<BankAccountEntity>>

    @Query("""
        SELECT * FROM bank_accounts
        WHERE isActive = 1
        ORDER BY bankName ASC, accountLast4 ASC
    """)
    fun getActiveAccounts(): Flow<List<BankAccountEntity>>

    @Query("""
        SELECT * FROM bank_accounts
        ORDER BY bankName ASC, accountLast4 ASC
    """)
    suspend fun getAllForLookup(): List<BankAccountEntity>

    @Query("""
        SELECT * FROM bank_accounts
        WHERE accountId = :accountId
        LIMIT 1
    """)
    suspend fun getById(
        accountId: String
    ): BankAccountEntity?

    @Query("""
        SELECT * FROM bank_accounts
        WHERE bankName = :bankName
        AND accountLast4 = :accountLast4
        LIMIT 1
    """)
    suspend fun findByBankAndLast4(
        bankName: String,
        accountLast4: String
    ): BankAccountEntity?

    @Query("""
        SELECT * FROM bank_accounts
        WHERE bankName = :bankName
        ORDER BY accountLast4 ASC
    """)
    suspend fun findByBankName(
        bankName: String
    ): List<BankAccountEntity>

    // Update only when the incoming SMS is not older
    // than the latest balance SMS already stored.
    @Query("""
        UPDATE bank_accounts
        SET lastSmsBalancePaise = :balancePaise,
            lastSmsBalanceDate = :balanceDate,
            updatedAt = :updatedAt
        WHERE accountId = :accountId
        AND (
            lastSmsBalanceDate IS NULL
            OR lastSmsBalanceDate <= :balanceDate
        )
    """)
    suspend fun updateSmsBalance(
        accountId: String,
        balancePaise: Long,
        balanceDate: Long,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("""
        UPDATE bank_accounts
        SET openingBalancePaise = :balancePaise,
            openingBalanceDate = :balanceDate,
            updatedAt = :updatedAt
        WHERE accountId = :accountId
    """)
    suspend fun updateOpeningBalance(
        accountId: String,
        balancePaise: Long,
        balanceDate: Long,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("""
        UPDATE bank_accounts
        SET ledgerId = :ledgerId,
            updatedAt = :updatedAt
        WHERE accountId = :accountId
    """)
    suspend fun linkLedger(
        accountId: String,
        ledgerId: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("""
        UPDATE bank_accounts
        SET isActive = :isActive,
            updatedAt = :updatedAt
        WHERE accountId = :accountId
    """)
    suspend fun setActive(
        accountId: String,
        isActive: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("""
        SELECT COUNT(*) FROM bank_accounts
    """)
    fun getAccountCount(): Flow<Int>
}
