package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonalLoanAccountDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: PersonalLoanAccountEntity)

    @Update
    suspend fun update(account: PersonalLoanAccountEntity)

    @Query("SELECT * FROM personal_loan_accounts ORDER BY status ASC, startDate DESC")
    fun observeAll(): Flow<List<PersonalLoanAccountEntity>>

    @Query("SELECT * FROM personal_loan_accounts WHERE loanId = :loanId LIMIT 1")
    suspend fun getById(loanId: String): PersonalLoanAccountEntity?

    @Query("SELECT * FROM personal_loan_accounts WHERE linkedLedgerId = :ledgerId AND status = 'ACTIVE' LIMIT 1")
    suspend fun findActiveByLedgerId(ledgerId: String): PersonalLoanAccountEntity?

    @Query("""
        SELECT * FROM personal_loan_accounts
        WHERE linkedLedgerId = :ledgerId AND status = 'ACTIVE'
        ORDER BY startDate DESC
    """)
    suspend fun findAllActiveByLedgerId(ledgerId: String): List<PersonalLoanAccountEntity>

    @Query("""
        SELECT * FROM personal_loan_accounts
        WHERE linkedLedgerId = :ledgerId
          AND LOWER(TRIM(partyName)) = LOWER(TRIM(:partyName))
          AND status = 'ACTIVE'
        ORDER BY startDate DESC
        LIMIT 1
    """)
    suspend fun findActiveByLedgerIdAndPartyName(
        ledgerId: String,
        partyName: String
    ): PersonalLoanAccountEntity?

    @Query("""
        SELECT * FROM personal_loan_accounts
        WHERE linkedLedgerId = :ledgerId
          AND LOWER(TRIM(partyName)) = LOWER(TRIM(:partyName))
        ORDER BY startDate DESC, createdAt ASC, loanId ASC
    """)
    suspend fun findAllByLedgerIdAndPartyName(
        ledgerId: String,
        partyName: String
    ): List<PersonalLoanAccountEntity>

    @Query("""
        SELECT * FROM personal_loan_accounts
        WHERE linkedLedgerId = :ledgerId
        ORDER BY startDate DESC, createdAt ASC, loanId ASC
    """)
    suspend fun findAllByLedgerId(ledgerId: String): List<PersonalLoanAccountEntity>

    @Query("SELECT * FROM personal_loan_accounts WHERE status = 'ACTIVE' ORDER BY nextDueDate ASC")
    fun observeActive(): Flow<List<PersonalLoanAccountEntity>>
}
