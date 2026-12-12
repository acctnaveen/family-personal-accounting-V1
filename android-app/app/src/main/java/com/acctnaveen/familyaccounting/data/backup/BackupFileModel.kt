
package com.acctnaveen.familyaccounting.data.backup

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

/**
 * Complete backup representation of the local accounting database.
 *
 * All monetary values remain stored in paise as Long values.
 * SMS drafts and imported bank statement transactions are
 * preserved as source records, without creating accounting entries.
 */
data class BackupFileModel(

    // Backup file format version.
    val backupFormatVersion: Int = 6,

    // Room database version at the time of export.
    val databaseVersion: Int = 30,

    // Backup creation time in Unix milliseconds.
    val exportedAt: Long = System.currentTimeMillis(),

    // Accounting database records.
    val ledgers: List<LedgerEntity> = emptyList(),

    val vouchers: List<VoucherEntity> = emptyList(),

    val journalEntries: List<JournalEntryEntity> = emptyList(),

    val journalLines: List<JournalLineEntity> = emptyList(),

    // Persisted Indian financial-year registry and close/opening links.
    val financialYears: List<FinancialYearEntity> = emptyList(),

    // SMS and other transaction review drafts.
    val draftTransactions: List<DraftTransactionEntity> = emptyList(),

    // Imported bank statement rows.
    val bankStatementTransactions: List<BankStatementTransactionEntity> =
        emptyList(),

    // Bank account metadata and SMS-reported balances.
    val bankAccounts: List<BankAccountEntity> = emptyList(),

    // Personal asset register records.
    val assets: List<AssetEntity> = emptyList(),

    // Category budgets and date ranges.
    val budgets: List<BudgetEntity> = emptyList(),

    // Family member records and expense ownership allocations.
    val familyMembers: List<FamilyMemberEntity> = emptyList(),
    val expenseAllocations: List<ExpenseAllocationEntity> = emptyList(),
    val merchantCategoryRules: List<MerchantCategoryRuleEntity> = emptyList(),
    val personalLoanAccounts: List<PersonalLoanAccountEntity> = emptyList(),
    val financialSchedules: List<FinancialScheduleEntity> = emptyList(),
    val creditCardStatements: List<CreditCardStatementEntity> = emptyList(),
    val creditCardPaymentAllocations: List<CreditCardPaymentAllocationEntity> = emptyList(),
    // User-confirmed classification decisions; raw SMS text is not duplicated here.
    val transactionLearningFeedback: List<TransactionLearningFeedbackEntity> = emptyList()
)
