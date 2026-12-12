
package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardPaymentAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardStatementEntity
import com.acctnaveen.familyaccounting.data.local.entity.AssetEntity
import com.acctnaveen.familyaccounting.data.local.entity.BudgetEntity
import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.FamilyMemberEntity
import com.acctnaveen.familyaccounting.data.local.entity.FinancialYearEntity
import com.acctnaveen.familyaccounting.data.local.entity.FinancialScheduleEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.MerchantCategoryRuleEntity
import com.acctnaveen.familyaccounting.data.local.entity.TransactionLearningFeedbackEntity
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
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

    @Query("SELECT * FROM financial_years")
    suspend fun getFinancialYears(): List<FinancialYearEntity>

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

    @Query("SELECT * FROM family_members")
    suspend fun getFamilyMembers(): List<FamilyMemberEntity>

    @Query("SELECT * FROM expense_allocations")
    suspend fun getExpenseAllocations(): List<ExpenseAllocationEntity>

    @Query("SELECT * FROM merchant_category_rules")
    suspend fun getMerchantCategoryRules(): List<MerchantCategoryRuleEntity>

    @Query("SELECT * FROM transaction_learning_feedback ORDER BY createdAt ASC")
    suspend fun getTransactionLearningFeedback(): List<TransactionLearningFeedbackEntity>

    @Query("SELECT * FROM personal_loan_accounts")
    suspend fun getPersonalLoanAccounts(): List<PersonalLoanAccountEntity>

    @Query("SELECT * FROM financial_schedules")
    suspend fun getFinancialSchedules(): List<FinancialScheduleEntity>

    @Query("SELECT * FROM credit_card_statements")
    suspend fun getCreditCardStatements(): List<CreditCardStatementEntity>

    @Query("SELECT * FROM credit_card_payment_allocations")
    suspend fun getCreditCardPaymentAllocations(): List<CreditCardPaymentAllocationEntity>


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
    suspend fun insertFinancialYears(items: List<FinancialYearEntity>)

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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFamilyMembers(items: List<FamilyMemberEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenseAllocations(items: List<ExpenseAllocationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMerchantCategoryRules(items: List<MerchantCategoryRuleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactionLearningFeedback(items: List<TransactionLearningFeedbackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPersonalLoanAccounts(items: List<PersonalLoanAccountEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFinancialSchedules(items: List<FinancialScheduleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCreditCardStatements(items: List<CreditCardStatementEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCreditCardPaymentAllocations(items: List<CreditCardPaymentAllocationEntity>)


    // -------------------- CLEAR RECORDS --------------------

    @Query("DELETE FROM bank_statement_transactions")
    suspend fun clearBankStatementTransactions()

    @Query("DELETE FROM bank_accounts")
    suspend fun clearBankAccounts()

    @Query("DELETE FROM assets")
    suspend fun clearAssets()

    @Query("DELETE FROM budgets")
    suspend fun clearBudgets()

    @Query("DELETE FROM expense_allocations")
    suspend fun clearExpenseAllocations()

    @Query("DELETE FROM merchant_category_rules")
    suspend fun clearMerchantCategoryRules()

    @Query("DELETE FROM transaction_learning_feedback")
    suspend fun clearTransactionLearningFeedback()

    @Query("DELETE FROM personal_loan_accounts")
    suspend fun clearPersonalLoanAccounts()

    @Query("DELETE FROM financial_schedules")
    suspend fun clearFinancialSchedules()

    @Query("DELETE FROM credit_card_payment_allocations")
    suspend fun clearCreditCardPaymentAllocations()

    @Query("DELETE FROM credit_card_statements")
    suspend fun clearCreditCardStatements()

    @Query("DELETE FROM family_members")
    suspend fun clearFamilyMembers()

    @Query("DELETE FROM journal_lines")
    suspend fun clearJournalLines()

    @Query("DELETE FROM financial_years")
    suspend fun clearFinancialYears()

    @Query("DELETE FROM journal_entries")
    suspend fun clearJournalEntries()

    @Query("DELETE FROM vouchers")
    suspend fun clearVouchers()

    @Query("DELETE FROM draft_transactions")
    suspend fun clearDraftTransactions()

    @Query("DELETE FROM ledgers")
    suspend fun clearLedgers()
}
