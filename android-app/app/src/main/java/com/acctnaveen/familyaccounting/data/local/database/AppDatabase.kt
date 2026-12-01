
package com.acctnaveen.familyaccounting.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

import com.acctnaveen.familyaccounting.data.local.dao.AssetDao
import com.acctnaveen.familyaccounting.data.local.dao.BudgetDao
import com.acctnaveen.familyaccounting.data.local.dao.ExpenseAllocationDao
import com.acctnaveen.familyaccounting.data.local.dao.FinancialScheduleDao
import com.acctnaveen.familyaccounting.data.local.dao.FamilyMemberDao
import com.acctnaveen.familyaccounting.data.local.dao.BackupDao
import com.acctnaveen.familyaccounting.data.local.dao.BankAccountDao
import com.acctnaveen.familyaccounting.data.local.dao.BankStatementTransactionDao
import com.acctnaveen.familyaccounting.data.local.dao.DraftTransactionDao
import com.acctnaveen.familyaccounting.data.local.dao.JournalEntryDao
import com.acctnaveen.familyaccounting.data.local.dao.JournalLineDao
import com.acctnaveen.familyaccounting.data.local.dao.LedgerDao
import com.acctnaveen.familyaccounting.data.local.dao.MerchantCategoryRuleDao
import com.acctnaveen.familyaccounting.data.local.dao.VoucherDao

import com.acctnaveen.familyaccounting.data.local.entity.AssetEntity
import com.acctnaveen.familyaccounting.data.local.entity.BudgetEntity
import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.FinancialScheduleEntity
import com.acctnaveen.familyaccounting.data.local.entity.FamilyMemberEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.MerchantCategoryRuleEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity

@Database(
    entities = [
        LedgerEntity::class,
        VoucherEntity::class,
        JournalEntryEntity::class,
        JournalLineEntity::class,
        DraftTransactionEntity::class,
        BankStatementTransactionEntity::class,
        BankAccountEntity::class,
        AssetEntity::class,
        BudgetEntity::class,
        FamilyMemberEntity::class,
        ExpenseAllocationEntity::class,
        MerchantCategoryRuleEntity::class,
        FinancialScheduleEntity::class
    ],
    version = 10,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun ledgerDao(): LedgerDao

    abstract fun merchantCategoryRuleDao(): MerchantCategoryRuleDao

    abstract fun voucherDao(): VoucherDao

    abstract fun journalEntryDao(): JournalEntryDao

    abstract fun journalLineDao(): JournalLineDao

    abstract fun draftTransactionDao(): DraftTransactionDao

    abstract fun bankStatementTransactionDao(): BankStatementTransactionDao

    abstract fun bankAccountDao(): BankAccountDao

    abstract fun assetDao(): AssetDao

    abstract fun budgetDao(): BudgetDao

    abstract fun familyMemberDao(): FamilyMemberDao

    abstract fun expenseAllocationDao(): ExpenseAllocationDao

    abstract fun financialScheduleDao(): FinancialScheduleDao

    abstract fun backupDao(): BackupDao

    companion object {

        val MIGRATION_1_2 = object : Migration(1, 2) {

            override fun migrate(
                database: SupportSQLiteDatabase
            ) {

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `draft_transactions` (
                        `draftId` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `sourceFingerprint` TEXT,
                        `originalMessage` TEXT,
                        `senderAddress` TEXT,
                        `bankName` TEXT,
                        `accountLast4` TEXT,
                        `transactionReference` TEXT,
                        `transactionDate` INTEGER NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `currencyCode` TEXT NOT NULL,
                        `direction` TEXT NOT NULL,
                        `merchantOrParty` TEXT,
                        `narration` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `confidenceScore` INTEGER NOT NULL,
                        `duplicateOfDraftId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `postedVoucherId` TEXT,
                        PRIMARY KEY(`draftId`)
                    )
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    `index_draft_transactions_sourceFingerprint`
                    ON `draft_transactions` (`sourceFingerprint`)
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    `index_draft_transactions_status`
                    ON `draft_transactions` (`status`)
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    `index_draft_transactions_transactionDate`
                    ON `draft_transactions` (`transactionDate`)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {

            override fun migrate(
                database: SupportSQLiteDatabase
            ) {

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bank_statement_transactions` (
                        `statementRowId` TEXT NOT NULL,
                        `importBatchId` TEXT NOT NULL,
                        `sourceFileName` TEXT NOT NULL,
                        `bankLedgerId` TEXT,
                        `transactionDate` INTEGER NOT NULL,
                        `narration` TEXT NOT NULL,
                        `direction` TEXT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `transactionReference` TEXT,
                        `balancePaise` INTEGER,
                        `sourceRowNumber` INTEGER NOT NULL,
                        `sourceFingerprint` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `matchedJournalEntryId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`statementRowId`)
                    )
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    `index_bank_statement_transactions_importBatchId`
                    ON `bank_statement_transactions` (`importBatchId`)
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    `index_bank_statement_transactions_bankLedgerId_transactionDate`
                    ON `bank_statement_transactions` (`bankLedgerId`, `transactionDate`)
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    `index_bank_statement_transactions_transactionReference`
                    ON `bank_statement_transactions` (`transactionReference`)
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    `index_bank_statement_transactions_sourceFingerprint`
                    ON `bank_statement_transactions` (`sourceFingerprint`)
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    `index_bank_statement_transactions_status`
                    ON `bank_statement_transactions` (`status`)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `assets` (
                        `assetId` TEXT NOT NULL,
                        `assetName` TEXT NOT NULL,
                        `assetCategory` TEXT NOT NULL,
                        `linkedLedgerId` TEXT,
                        `purchaseDate` INTEGER NOT NULL,
                        `purchaseCostPaise` INTEGER NOT NULL,
                        `currentValuePaise` INTEGER NOT NULL,
                        `notes` TEXT,
                        `isActive` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`assetId`)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_assets_linkedLedgerId` ON `assets` (`linkedLedgerId`)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `budgets` (
                        `budgetId` TEXT NOT NULL,
                        `budgetName` TEXT NOT NULL,
                        `categoryLedgerId` TEXT NOT NULL,
                        `periodStart` INTEGER NOT NULL,
                        `periodEnd` INTEGER NOT NULL,
                        `limitPaise` INTEGER NOT NULL,
                        `alertPercent` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`budgetId`)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_budgets_categoryLedgerId` ON `budgets` (`categoryLedgerId`)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_budgets_periodStart_periodEnd` ON `budgets` (`periodStart`, `periodEnd`)"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `merchant_category_rules` (
                        `ruleId` TEXT NOT NULL,
                        `merchantKey` TEXT NOT NULL,
                        `merchantDisplayName` TEXT NOT NULL,
                        `direction` TEXT NOT NULL,
                        `categoryLedgerId` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`ruleId`)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_merchant_category_rules_merchantKey_direction` ON `merchant_category_rules` (`merchantKey`, `direction`)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `family_members` (
                        `memberId` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `relationship` TEXT NOT NULL,
                        `isHousehold` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`memberId`)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_family_members_displayName` ON `family_members` (`displayName`)"
                )
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `expense_allocations` (
                        `allocationId` TEXT NOT NULL,
                        `voucherId` TEXT NOT NULL,
                        `memberId` TEXT NOT NULL,
                        `allocatedAmountPaise` INTEGER NOT NULL,
                        `allocationType` TEXT NOT NULL,
                        `notes` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`allocationId`)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_expense_allocations_voucherId` ON `expense_allocations` (`voucherId`)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_expense_allocations_memberId` ON `expense_allocations` (`memberId`)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {

            override fun migrate(
                database: SupportSQLiteDatabase
            ) {

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bank_accounts` (
                        `accountId` TEXT NOT NULL,
                        `bankName` TEXT NOT NULL,
                        `accountLast4` TEXT NOT NULL,
                        `ledgerId` TEXT,
                        `openingBalancePaise` INTEGER,
                        `openingBalanceDate` INTEGER,
                        `lastSmsBalancePaise` INTEGER,
                        `lastSmsBalanceDate` INTEGER,
                        `isActive` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`accountId`)
                    )
                    """.trimIndent()
                )

                database.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    `index_bank_accounts_bankName_accountLast4`
                    ON `bank_accounts` (`bankName`, `accountLast4`)
                    """.trimIndent()
                )
            }
        }
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `financial_schedules` (
                        `scheduleId` TEXT NOT NULL,
                        `scheduleType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `direction` TEXT NOT NULL,
                        `frequency` TEXT NOT NULL,
                        `nextDueDate` INTEGER NOT NULL,
                        `endDate` INTEGER,
                        `linkedLedgerId` TEXT,
                        `categoryLedgerId` TEXT,
                        `bankLedgerId` TEXT,
                        `principalOutstandingPaise` INTEGER,
                        `annualInterestRateBps` INTEGER,
                        `statementDay` INTEGER,
                        `dueDay` INTEGER,
                        `notes` TEXT,
                        `isActive` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`scheduleId`)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_financial_schedules_scheduleType_isActive` ON `financial_schedules` (`scheduleType`, `isActive`)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_financial_schedules_nextDueDate_isActive` ON `financial_schedules` (`nextDueDate`, `isActive`)"
                )
            }
        }
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE ledgers ADD COLUMN accountSubType TEXT NOT NULL DEFAULT 'GENERAL'")
                database.execSQL("ALTER TABLE ledgers ADD COLUMN normalBalance TEXT NOT NULL DEFAULT ''")
                database.execSQL("""
                    UPDATE ledgers SET normalBalance = CASE UPPER(TRIM(accountType))
                    WHEN 'ASSET' THEN 'DEBIT' WHEN 'EXPENSE' THEN 'DEBIT'
                    WHEN 'LIABILITY' THEN 'CREDIT' WHEN 'EQUITY' THEN 'CREDIT' WHEN 'INCOME' THEN 'CREDIT' ELSE '' END,
                    accountSubType = CASE
                    WHEN UPPER(accountType)='ASSET' AND (ledgerCode='1010' OR LOWER(ledgerName) LIKE '%cash in hand%') THEN 'CASH'
                    WHEN UPPER(accountType)='ASSET' AND (ledgerCode IN ('1020','1030') OR LOWER(ledgerName) LIKE '%bank%') THEN 'BANK'
                    WHEN UPPER(accountType)='ASSET' AND (ledgerCode='1040' OR LOWER(ledgerName) LIKE '%wallet%' OR LOWER(ledgerName) LIKE '%upi%') THEN 'WALLET'
                    WHEN UPPER(accountType)='ASSET' AND (ledgerCode='1120' OR LOWER(ledgerName) LIKE '%receivable%') THEN 'RECEIVABLE'
                    WHEN UPPER(accountType)='LIABILITY' AND (ledgerCode='2010' OR LOWER(ledgerName) LIKE '%credit card%') THEN 'CREDIT_CARD'
                    WHEN UPPER(accountType)='LIABILITY' AND (ledgerCode IN ('2020','2030','2040','2050') OR LOWER(ledgerName) LIKE '%loan%') THEN 'LOAN'
                    WHEN UPPER(accountType)='LIABILITY' AND (ledgerCode IN ('2060','2070','2080') OR LOWER(ledgerName) LIKE '%payable%' OR LOWER(ledgerName) LIKE '%borrowed%') THEN 'PAYABLE'
                    WHEN UPPER(accountType)='INCOME' THEN 'INCOME' WHEN UPPER(accountType)='EXPENSE' THEN 'EXPENSE'
                    WHEN UPPER(accountType)='EQUITY' THEN 'CAPITAL' ELSE 'GENERAL' END
                """.trimIndent())
            }
        }
    }
}
