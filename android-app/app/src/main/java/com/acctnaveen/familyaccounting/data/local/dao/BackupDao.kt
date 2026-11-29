
package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.entity.AssetEntity
import com.acctnaveen.familyaccounting.data.local.entity.BudgetEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity

@Dao
interface BackupDao {

    // -------------------- READ RECORDS --------------------

    @Query("SELECT * FROM ledgers")
    suspend fun getLedgers(): List<LedgerEntity>

    @Query("SELECT * FROM vouchers")
    suspend fun getVouchers(): List<VoucherEntity>

    @Query("SELECT * FROM journal_entries")
    suspend fun getJournalEntries(): List<JournalEntryEntity>

    @Query("SELECT * FROM journal_lines")
    suspend fun getJournalLines(): List<JournalLineEntity>

    @Query("SELECT * FROM draft_transactions")
    suspend fun getDraftTransactions(): List<DraftTransactionEntity>

    @Query("SELECT * FROM bank_statement_transactions")
    suspend fun getBankStatementTransactions():
        List<BankStatementTransactionEntity>

    @Query("SELECT * FROM bank_accounts")
    suspend fun getBankAccounts(): List<BankAccountEntity>

    @Query("SELECT * FROM assets")
    suspend fun getAssets(): List<AssetEntity>

    @Query("SELECT * FROM budgets")
    suspend fun getBudgets(): List<BudgetEntity>


    // -------------------- INSERT RECORDS --------------------

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLedgers(items: List<LedgerEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVouchers(items: List<VoucherEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournalEntries(items: List<JournalEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournalLines(items: List<JournalLineEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraftTransactions(items: List<DraftTransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBankStatementTransactions(
        items: List<BankStatementTransactionEntity>
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBankAccounts(items: List<BankAccountEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssets(items: List<AssetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgets(items: List<BudgetEntity>)


    // -------------------- CLEAR RECORDS --------------------

    @Query("DELETE FROM bank_statement_transactions")
    suspend fun clearBankStatementTransactions()

    @Query("DELETE FROM bank_accounts")
    suspend fun clearBankAccounts()

    @Query("DELETE FROM assets")
    suspend fun clearAssets()

    @Query("DELETE FROM budgets")
    suspend fun clearBudgets()

    @Query("DELETE FROM journal_lines")
    suspend fun clearJournalLines()

    @Query("DELETE FROM journal_entries")
    suspend fun clearJournalEntries()

    @Query("DELETE FROM vouchers")
    suspend fun clearVouchers()

    @Query("DELETE FROM draft_transactions")
    suspend fun clearDraftTransactions()

    @Query("DELETE FROM ledgers")
    suspend fun clearLedgers()
}
