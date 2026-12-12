
package com.acctnaveen.familyaccounting.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

import com.acctnaveen.familyaccounting.data.local.dao.CreditCardStatementDao
import com.acctnaveen.familyaccounting.data.local.dao.AssetDao
import com.acctnaveen.familyaccounting.data.local.dao.BudgetDao
import com.acctnaveen.familyaccounting.data.local.dao.ExpenseAllocationDao
import com.acctnaveen.familyaccounting.data.local.dao.FamilyMemberDao
import com.acctnaveen.familyaccounting.data.local.dao.FinancialYearDao
import com.acctnaveen.familyaccounting.data.local.dao.FinancialScheduleDao
import com.acctnaveen.familyaccounting.data.local.dao.GeneralLedgerDao
import com.acctnaveen.familyaccounting.data.local.dao.BackupDao
import com.acctnaveen.familyaccounting.data.local.dao.BankAccountDao
import com.acctnaveen.familyaccounting.data.local.dao.BankStatementTransactionDao
import com.acctnaveen.familyaccounting.data.local.dao.DraftTransactionDao
import com.acctnaveen.familyaccounting.data.local.dao.JournalEntryDao
import com.acctnaveen.familyaccounting.data.local.dao.JournalLineDao
import com.acctnaveen.familyaccounting.data.local.dao.LedgerDao
import com.acctnaveen.familyaccounting.data.local.dao.MerchantCategoryRuleDao
import com.acctnaveen.familyaccounting.data.local.dao.TransactionLearningFeedbackDao
import com.acctnaveen.familyaccounting.data.local.dao.PersonalLoanAccountDao
import com.acctnaveen.familyaccounting.data.local.dao.VoucherDao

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
        PersonalLoanAccountEntity::class,
        FinancialYearEntity::class,
        FinancialScheduleEntity::class,
        CreditCardStatementEntity::class,
        CreditCardPaymentAllocationEntity::class,
        TransactionLearningFeedbackEntity::class
    ],
    version = 30,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun ledgerDao(): LedgerDao

    abstract fun merchantCategoryRuleDao(): MerchantCategoryRuleDao

    abstract fun transactionLearningFeedbackDao(): TransactionLearningFeedbackDao

    abstract fun personalLoanAccountDao(): PersonalLoanAccountDao

    abstract fun voucherDao(): VoucherDao

    abstract fun journalEntryDao(): JournalEntryDao

    abstract fun journalLineDao(): JournalLineDao

    abstract fun draftTransactionDao(): DraftTransactionDao

    abstract fun bankStatementTransactionDao(): BankStatementTransactionDao

    abstract fun bankAccountDao(): BankAccountDao

    abstract fun assetDao(): AssetDao

    abstract fun budgetDao(): BudgetDao

    abstract fun familyMemberDao(): FamilyMemberDao

    abstract fun financialYearDao(): FinancialYearDao

    abstract fun financialScheduleDao(): FinancialScheduleDao

    abstract fun creditCardStatementDao(): CreditCardStatementDao

    abstract fun generalLedgerDao(): GeneralLedgerDao

    abstract fun expenseAllocationDao(): ExpenseAllocationDao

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

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS financial_schedules (
                        scheduleId TEXT NOT NULL PRIMARY KEY,
                        scheduleType TEXT NOT NULL,
                        title TEXT NOT NULL,
                        amountPaise INTEGER NOT NULL,
                        direction TEXT NOT NULL,
                        frequency TEXT NOT NULL,
                        nextDueDate INTEGER NOT NULL,
                        endDate INTEGER,
                        linkedLedgerId TEXT,
                        categoryLedgerId TEXT,
                        bankLedgerId TEXT,
                        principalOutstandingPaise INTEGER,
                        annualInterestRateBps INTEGER,
                        statementDay INTEGER,
                        dueDay INTEGER,
                        notes TEXT,
                        isActive INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL("CREATE INDEX IF NOT EXISTS index_financial_schedules_scheduleType_isActive ON financial_schedules(scheduleType, isActive)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_financial_schedules_nextDueDate_isActive ON financial_schedules(nextDueDate, isActive)")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE journal_entries ADD COLUMN reversalOfVoucherId TEXT")
                database.execSQL("ALTER TABLE journal_entries ADD COLUMN correctsVoucherId TEXT")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_reversalOfVoucherId ON journal_entries(reversalOfVoucherId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_correctsVoucherId ON journal_entries(correctsVoucherId)")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE financial_schedules ADD COLUMN minimumDuePaise INTEGER")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS credit_card_statements (
                        statementId TEXT NOT NULL PRIMARY KEY,
                        cardLedgerId TEXT NOT NULL,
                        statementDate INTEGER NOT NULL,
                        dueDate INTEGER NOT NULL,
                        totalDuePaise INTEGER NOT NULL,
                        minimumDuePaise INTEGER,
                        notes TEXT,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_credit_card_statements_cardLedgerId_statementDate ON credit_card_statements(cardLedgerId, statementDate)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_credit_card_statements_dueDate ON credit_card_statements(dueDate)"
                )
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS credit_card_payment_allocations (
                        allocationId TEXT NOT NULL PRIMARY KEY,
                        statementId TEXT NOT NULL,
                        voucherId TEXT NOT NULL,
                        allocatedAmountPaise INTEGER NOT NULL,
                        isActive INTEGER NOT NULL DEFAULT 1,
                        removedAt INTEGER,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_credit_card_payment_allocations_statementId_voucherId ON credit_card_payment_allocations(statementId, voucherId)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_credit_card_payment_allocations_voucherId ON credit_card_payment_allocations(voucherId)"
                )
            }
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // These indexes support the two dominant journal-line access paths:
                // voucher detail loads by entryId; ledger statements load by ledgerId.
                // Index-only migration: no financial rows are rewritten or discarded.
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_journal_lines_entryId ON journal_lines(entryId)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_journal_lines_ledgerId ON journal_lines(ledgerId)"
                )
            }
        }

        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Keep invoice/cheque reference numbers distinct from bank UTR deduplication keys.
                database.execSQL("ALTER TABLE vouchers ADD COLUMN referenceNumber TEXT")
            }
        }

        val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // OpeningBalanceScreen historically relied on JournalEntryEntity's
                // default sourceType='VOUCHER'. Its voucherType is fixed by the
                // Opening Balance workflow (not editable in the common voucher form),
                // so repair those genuine opening-position rows before reports read them.
                // Ordinary PAYMENT/JOURNAL vouchers are left untouched.
                database.execSQL(
                    """
                    UPDATE journal_entries
                    SET sourceType = 'OPENING_BALANCE'
                    WHERE sourceType = 'VOUCHER'
                      AND EXISTS (
                          SELECT 1
                          FROM vouchers AS v
                          WHERE v.voucherId = journal_entries.voucherId
                            AND UPPER(
                                REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
                                    TRIM(v.voucherType), ' ', ''), '-', ''), '_', ''), '.', ''), '/', ''), ':', '')
                            ) = 'OPENINGBALANCE'
                      )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_29_30 = object : Migration(29, 30) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Append-only user-decision history. Existing financial records are untouched.
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transaction_learning_feedback` (
                        `feedbackId` TEXT NOT NULL,
                        `draftId` TEXT,
                        `voucherId` TEXT,
                        `merchantKey` TEXT NOT NULL,
                        `merchantDisplayName` TEXT NOT NULL,
                        `direction` TEXT NOT NULL,
                        `purpose` TEXT NOT NULL,
                        `originalSuggestedLedgerId` TEXT,
                        `selectedLedgerId` TEXT NOT NULL,
                        `outcome` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`feedbackId`)
                    )
                    """.trimIndent()
                )
                database.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_learning_feedback_merchantKey_direction_createdAt ON transaction_learning_feedback(merchantKey, direction, createdAt)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_learning_feedback_draftId ON transaction_learning_feedback(draftId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_learning_feedback_selectedLedgerId ON transaction_learning_feedback(selectedLedgerId)")
            }
        }

        val MIGRATION_28_29 = object : Migration(28, 29) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Older opening-balance corrections created a REVERSAL voucher
                // whose journal sourceType inherited the then-default VOUCHER.
                // The reversal/correction links are stable and point to the
                // original voucher, whose sourceType was repaired in 27->28.
                // Propagate only known balance-sheet baseline origins; ordinary
                // payments and unrelated reversals remain unchanged.
                database.execSQL(
                    """
                    WITH RECURSIVE baseline_entries(voucherId, sourceType) AS (
                        SELECT voucherId, sourceType
                        FROM journal_entries
                        WHERE sourceType IN ('OPENING_BALANCE', 'YEAR_END_CLOSE')
                        UNION
                        SELECT child.voucherId, baseline.sourceType
                        FROM journal_entries AS child
                        INNER JOIN baseline_entries AS baseline
                            ON COALESCE(child.reversalOfVoucherId, child.correctsVoucherId) = baseline.voucherId
                        WHERE child.sourceType = 'VOUCHER'
                    )
                    UPDATE journal_entries
                    SET sourceType = (
                        SELECT baseline.sourceType
                        FROM baseline_entries AS baseline
                        WHERE baseline.voucherId = journal_entries.voucherId
                        LIMIT 1
                    )
                    WHERE sourceType = 'VOUCHER'
                      AND voucherId IN (SELECT voucherId FROM baseline_entries)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE ledgers ADD COLUMN cashFlowCategory TEXT NOT NULL DEFAULT 'AUTO'")
                // Historical year-end closes used JOURNAL plus a stable system narration.
                // Backfill that legacy system origin once; future report logic uses sourceType.
                database.execSQL(
                    """
                    UPDATE journal_entries
                    SET sourceType = 'YEAR_END_CLOSE'
                    WHERE sourceType = 'VOUCHER'
                      AND EXISTS (
                          SELECT 1 FROM vouchers AS v
                          WHERE v.voucherId = journal_entries.voucherId
                            AND UPPER(TRIM(v.voucherType)) = 'JOURNAL'
                            AND LOWER(TRIM(v.narration)) LIKE 'year-end p&l closing for%'
                      )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Record exact subsidiary-register effects so reversal/correction can safely undo them.
                database.execSQL("ALTER TABLE draft_transactions ADD COLUMN loanRegisterEffectChecked INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE draft_transactions ADD COLUMN loanRegisterEffectApplied INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE draft_transactions ADD COLUMN loanRegisterEffectLoanId TEXT")
                database.execSQL("ALTER TABLE draft_transactions ADD COLUMN loanRegisterEffectAmountPaise INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE draft_transactions ADD COLUMN loanRegisterPreviousStatus TEXT")
                database.execSQL("ALTER TABLE expense_allocations ADD COLUMN isActive INTEGER NOT NULL DEFAULT 1")
                database.execSQL("ALTER TABLE expense_allocations ADD COLUMN removedAt INTEGER")
            }
        }

        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Query-path indexes only; no financial rows or balances are changed.
                database.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_postingDate ON journal_entries (postingDate)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_voucherId ON journal_entries (voucherId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_journal_lines_ledgerId_entryId ON journal_lines (ledgerId, entryId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_vouchers_voucherNumber ON vouchers (voucherNumber)")
            }
        }

        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Persist the origin on the journal entry, not in a user-editable voucher label.
                // Legacy rows are backfilled from their existing voucher type exactly once.
                database.execSQL(
                    "ALTER TABLE journal_entries ADD COLUMN sourceType TEXT NOT NULL DEFAULT 'VOUCHER'"
                )
                database.execSQL(
                    """
                    UPDATE journal_entries
                    SET sourceType = 'OPENING_BALANCE'
                    WHERE EXISTS (
                        SELECT 1
                        FROM vouchers AS v
                        WHERE v.voucherId = journal_entries.voucherId
                          AND UPPER(
                              REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
                                  TRIM(v.voucherType), ' ', ''), '-', ''), '_', ''), '.', ''), '/', ''), ':', '')
                          ) = 'OPENINGBALANCE'
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    UPDATE journal_entries
                    SET sourceType = 'YEAR_END_CLOSE'
                    WHERE EXISTS (
                        SELECT 1
                        FROM vouchers AS v
                        WHERE v.voucherId = journal_entries.voucherId
                          AND UPPER(
                              REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
                                  TRIM(v.voucherType), ' ', ''), '-', ''), '_', ''), '.', ''), '/', ''), ':', '')
                          ) IN ('YEARENDCLOSE', 'YEARENDCLOSING')
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Optional line-level allocation details; existing postings remain unchanged.
                database.execSQL("ALTER TABLE journal_lines ADD COLUMN billReferenceType TEXT")
                database.execSQL("ALTER TABLE journal_lines ADD COLUMN billReference TEXT")
                database.execSQL("ALTER TABLE journal_lines ADD COLUMN costCentre TEXT")
            }
        }

        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Optional voucher header details. Defaults preserve every existing voucher.
                database.execSQL("ALTER TABLE vouchers ADD COLUMN referenceDate INTEGER")
                database.execSQL("ALTER TABLE vouchers ADD COLUMN voucherMode TEXT NOT NULL DEFAULT 'ACCOUNTING'")
                database.execSQL("ALTER TABLE vouchers ADD COLUMN bookName TEXT")
                database.execSQL("ALTER TABLE vouchers ADD COLUMN preparedBy TEXT")
                database.execSQL("ALTER TABLE vouchers ADD COLUMN approvedBy TEXT")
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Existing merchant rules remain active; an empty purpose means
                // category-only legacy automation and still requires purpose review.
                database.execSQL(
                    "ALTER TABLE merchant_category_rules ADD COLUMN purpose TEXT NOT NULL DEFAULT ''"
                )
                database.execSQL(
                    "DROP INDEX IF EXISTS index_merchant_category_rules_merchantKey_direction"
                )
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_merchant_category_rules_merchantKey_direction_purpose " +
                        "ON merchant_category_rules (merchantKey, direction, purpose)"
                )
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Nullable external reference preserves every legacy voucher.
                // The index supports cross-source idempotency lookups.
                database.execSQL("ALTER TABLE vouchers ADD COLUMN externalReference TEXT")
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_vouchers_externalReference ON vouchers(externalReference)"
                )
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE ledgers ADD COLUMN accountSubType TEXT NOT NULL DEFAULT 'GENERAL'")
                database.execSQL("ALTER TABLE ledgers ADD COLUMN normalBalance TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Historical rows retain NULL sequence; only new posts are sequenced.
                database.execSQL("ALTER TABLE journal_entries ADD COLUMN postingSequence INTEGER")
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_journal_entries_postingSequence ON journal_entries(postingSequence)"
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Additive migration. Historical journal amounts and IDs are
                // preserved; FY metadata is assigned by the Indian posting date.
                // No opening vouchers or balances are fabricated.
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS financial_years (
                        financialYearId TEXT NOT NULL PRIMARY KEY,
                        label TEXT NOT NULL,
                        startDate INTEGER NOT NULL,
                        endDate INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        previousFinancialYearId TEXT,
                        closingEntryId TEXT,
                        openingEntryId TEXT,
                        createdAt INTEGER NOT NULL,
                        closedAt INTEGER
                    )
                    """.trimIndent()
                )
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_financial_years_label ON financial_years(label)")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_financial_years_startDate_endDate ON financial_years(startDate, endDate)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_financial_years_status ON financial_years(status)")
                database.execSQL("ALTER TABLE journal_entries ADD COLUMN financialYearId TEXT")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_financialYearId ON journal_entries(financialYearId)")

                // Create only FY metadata rows evidenced by actual historical
                // journal posting dates. Indian FY boundaries use Asia/Kolkata
                // (+05:30), independent of the device time zone.
                database.execSQL(
                    """
                    INSERT OR IGNORE INTO financial_years (
                        financialYearId, label, startDate, endDate, status,
                        previousFinancialYearId, closingEntryId, openingEntryId,
                        createdAt, closedAt
                    )
                    SELECT
                        'FY-' || fyStart,
                        'FY ' || fyStart || '-' || substr(CAST(fyStart + 1 AS TEXT), 3, 2),
                        CAST(strftime('%s', printf('%04d-04-01 00:00:00', fyStart)) AS INTEGER) * 1000 - 19800000,
                        CAST(strftime('%s', printf('%04d-04-01 00:00:00', fyStart + 1)) AS INTEGER) * 1000 - 19800000 - 1,
                        'OPEN', NULL, NULL, NULL,
                        CAST(strftime('%s', 'now') AS INTEGER) * 1000, NULL
                    FROM (
                        SELECT DISTINCT
                            CAST(strftime('%Y', postingDate / 1000, 'unixepoch', '+5 hours', '+30 minutes') AS INTEGER)
                            - CASE
                                WHEN CAST(strftime('%m', postingDate / 1000, 'unixepoch', '+5 hours', '+30 minutes') AS INTEGER) < 4
                                THEN 1 ELSE 0
                              END AS fyStart
                        FROM journal_entries
                        WHERE postingDate IS NOT NULL AND postingDate >= 0
                    )
                    WHERE fyStart BETWEEN 1900 AND 9998
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    UPDATE journal_entries
                    SET financialYearId = (
                        SELECT financialYearId
                        FROM financial_years
                        WHERE journal_entries.postingDate BETWEEN startDate AND endDate
                        LIMIT 1
                    )
                    WHERE financialYearId IS NULL
                      AND EXISTS (
                        SELECT 1 FROM financial_years
                        WHERE journal_entries.postingDate BETWEEN startDate AND endDate
                      )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS personal_loan_accounts (
                        loanId TEXT NOT NULL,
                        partyName TEXT NOT NULL,
                        loanDirection TEXT NOT NULL,
                        principalPaise INTEGER NOT NULL,
                        outstandingPaise INTEGER NOT NULL,
                        annualInterestRatePercent TEXT,
                        startDate INTEGER NOT NULL,
                        nextDueDate INTEGER,
                        emiAmountPaise INTEGER,
                        linkedLedgerId TEXT,
                        notes TEXT,
                        status TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(loanId)
                    )
                    """.trimIndent()
                )
                database.execSQL("CREATE INDEX IF NOT EXISTS index_personal_loan_accounts_linkedLedgerId ON personal_loan_accounts (linkedLedgerId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_personal_loan_accounts_loanDirection_status ON personal_loan_accounts (loanDirection, status)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_personal_loan_accounts_partyName ON personal_loan_accounts (partyName)")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE draft_transactions ADD COLUMN eventKind TEXT NOT NULL DEFAULT 'UNKNOWN'")
                database.execSQL("ALTER TABLE draft_transactions ADD COLUMN suggestedPurpose TEXT NOT NULL DEFAULT 'UNKNOWN'")
                database.execSQL("ALTER TABLE draft_transactions ADD COLUMN counterpartyType TEXT NOT NULL DEFAULT 'UNKNOWN'")
                database.execSQL("ALTER TABLE draft_transactions ADD COLUMN requiresPurposeConfirmation INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE draft_transactions ADD COLUMN confirmedPurpose TEXT")
                database.execSQL("ALTER TABLE draft_transactions ADD COLUMN classificationReason TEXT")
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
    }
}
