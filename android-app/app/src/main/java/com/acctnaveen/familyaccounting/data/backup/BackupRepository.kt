
package com.acctnaveen.familyaccounting.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Handles exporting and restoring the complete accounting database.
 *
 * Uses Android Storage Access Framework URIs.
 * No broad storage permission is required.
 *
 * Restore replaces existing database records.
 * Users should create a backup before restoring another backup.
 */
class BackupRepository(context: Context) {

    private val appContext = context.applicationContext

    private val database: AppDatabase =
        DatabaseProvider.getDatabase(appContext)

    private val backupDao
        get() = database.backupDao()

    data class BackupExportResult(
        val exportedAt: Long,
        val ledgerCount: Int,
        val voucherCount: Int,
        val journalEntryCount: Int,
        val journalLineCount: Int,
        val draftTransactionCount: Int,
        val bankStatementTransactionCount: Int = 0,
        val bankAccountCount: Int = 0,
        val assetCount: Int = 0,
        val budgetCount: Int = 0,
        val familyMemberCount: Int = 0,
        val expenseAllocationCount: Int = 0,
        val merchantCategoryRuleCount: Int = 0,
        val personalLoanAccountCount: Int = 0,
        val financialYearCount: Int = 0,
        val financialScheduleCount: Int = 0,
        val creditCardStatementCount: Int = 0,
        val creditCardPaymentAllocationCount: Int = 0,
        val transactionLearningFeedbackCount: Int = 0
    )

    data class BackupRestoreResult(
        val exportedAt: Long,
        val ledgerCount: Int,
        val voucherCount: Int,
        val journalEntryCount: Int,
        val journalLineCount: Int,
        val draftTransactionCount: Int,
        val bankStatementTransactionCount: Int = 0,
        val bankAccountCount: Int = 0,
        val assetCount: Int = 0,
        val budgetCount: Int = 0,
        val familyMemberCount: Int = 0,
        val expenseAllocationCount: Int = 0,
        val merchantCategoryRuleCount: Int = 0,
        val personalLoanAccountCount: Int = 0,
        val financialYearCount: Int = 0,
        val financialScheduleCount: Int = 0,
        val creditCardStatementCount: Int = 0,
        val creditCardPaymentAllocationCount: Int = 0,
        val transactionLearningFeedbackCount: Int = 0
    )

    /**
     * Exports a consistent snapshot of all database tables.
     */
    suspend fun exportToUri(uri: Uri, passphrase: CharArray): BackupExportResult =
        withContext(Dispatchers.IO) {

            val model = database.withTransaction {

                BackupFileModel(
                    backupFormatVersion = 6,
                    databaseVersion = 30,
                    exportedAt = System.currentTimeMillis(),

                    ledgers = backupDao.getLedgers(),

                    vouchers = backupDao.getVouchers(),

                    journalEntries = backupDao.getJournalEntries(),

                    journalLines = backupDao.getJournalLines(),
                    financialYears = backupDao.getFinancialYears(),

                    draftTransactions = backupDao.getDraftTransactions(),

                    bankStatementTransactions =
                        backupDao.getBankStatementTransactions(),

                    bankAccounts = backupDao.getBankAccounts(),
                    assets = backupDao.getAssets(),
                    budgets = backupDao.getBudgets(),
                    familyMembers = backupDao.getFamilyMembers(),
                    expenseAllocations = backupDao.getExpenseAllocations(),
                    merchantCategoryRules = backupDao.getMerchantCategoryRules(),
                    personalLoanAccounts = backupDao.getPersonalLoanAccounts(),
                    financialSchedules = backupDao.getFinancialSchedules(),
                    creditCardStatements = backupDao.getCreditCardStatements(),
                    creditCardPaymentAllocations = backupDao.getCreditCardPaymentAllocations(),
                    transactionLearningFeedback = backupDao.getTransactionLearningFeedback()
                )
            }

            val json = BackupJsonCodec.toJson(model)

            val encryptedBackup = BackupEncryptionCodec.encrypt(
                json.toByteArray(Charsets.UTF_8),
                passphrase
            )

            val outputStream = appContext.contentResolver
                .openOutputStream(uri, "wt")
                ?: throw IOException(
                    "Unable to open the selected backup file."
                )

            try {
                outputStream.use { stream ->
                    stream.write(encryptedBackup)
                    stream.flush()
                }
            } finally {
                encryptedBackup.fill(0)
            }

            BackupExportResult(
                exportedAt = model.exportedAt,
                ledgerCount = model.ledgers.size,
                voucherCount = model.vouchers.size,
                journalEntryCount = model.journalEntries.size,
                journalLineCount = model.journalLines.size,
                draftTransactionCount = model.draftTransactions.size,
                bankStatementTransactionCount =
                    model.bankStatementTransactions.size,
                bankAccountCount = model.bankAccounts.size,
                assetCount = model.assets.size,
                budgetCount = model.budgets.size,
                familyMemberCount = model.familyMembers.size,
                expenseAllocationCount = model.expenseAllocations.size,
                merchantCategoryRuleCount = model.merchantCategoryRules.size,
                personalLoanAccountCount = model.personalLoanAccounts.size,
                financialYearCount = model.financialYears.size,
                financialScheduleCount = model.financialSchedules.size,
                creditCardStatementCount = model.creditCardStatements.size,
                creditCardPaymentAllocationCount = model.creditCardPaymentAllocations.size,
                transactionLearningFeedbackCount = model.transactionLearningFeedback.size
            )
        }

    /**
     * Reads and validates the backup before changing existing records.
     *
     * Restore replaces existing records.
     *
     * All database deletion and insertion operations happen
     * inside one Room transaction. If an insertion fails,
     * Room rolls back the complete restore operation.
     */
    suspend fun restoreFromUri(uri: Uri, passphrase: CharArray? = null): BackupRestoreResult =
        withContext(Dispatchers.IO) {

            val inputStream = appContext.contentResolver
                .openInputStream(uri)
                ?: throw IOException(
                    "Unable to open the selected backup file."
                )

            val backupBytes = inputStream.use { it.readBytes() }
            require(backupBytes.size <= 100 * 1024 * 1024) { "Backup file is larger than the supported 100 MB limit." }
            val plainBytes = if (BackupEncryptionCodec.isEncrypted(backupBytes)) {
                val password = passphrase ?: throw IllegalArgumentException("This backup is encrypted. Enter its backup password to continue.")
                BackupEncryptionCodec.decrypt(backupBytes, password)
            } else {
                backupBytes // Backward compatibility for older plain JSON backups.
            }
            val json = plainBytes.toString(Charsets.UTF_8)
            val decodedModel = try {
                BackupJsonCodec.fromJson(json)
            } finally {
                plainBytes.fill(0)
                backupBytes.fill(0)
            }
            // Older backup files predate the persisted FY registry. Rebuild
            // only missing FY metadata from journal posting dates before any
            // live records are cleared; conflicting saved links fail safely.
            val model = FinancialYearBackupNormalizer.normalize(decodedModel)

            // Validate the complete backup before deleting existing records.

            // Save a device-keystore encrypted snapshot of the current app data before any restore write.
            // If snapshot creation fails, the restore is aborted and the live database is untouched.
            createRecoverySnapshot()
            restoreModel(model)
        }
    suspend fun hasRecoverySnapshot(): Boolean = withContext(Dispatchers.IO) {
        RestoreRecoveryStore.exists(appContext)
    }

    /** Restores the encrypted local snapshot created immediately before the last restore. */
    suspend fun restorePreRestoreRecoverySnapshot(): BackupRestoreResult = withContext(Dispatchers.IO) {
        val plainBytes = RestoreRecoveryStore.read(appContext)
        val json = try {
            plainBytes.toString(Charsets.UTF_8)
        } finally {
            plainBytes.fill(0)
        }
        val decoded = BackupJsonCodec.fromJson(json)
        restoreModel(FinancialYearBackupNormalizer.normalize(decoded))
    }

    private suspend fun createRecoverySnapshot() {
        val model = database.withTransaction {
            BackupFileModel(
                backupFormatVersion = 6,
                databaseVersion = 30,
                exportedAt = System.currentTimeMillis(),
                ledgers = backupDao.getLedgers(),
                vouchers = backupDao.getVouchers(),
                journalEntries = backupDao.getJournalEntries(),
                journalLines = backupDao.getJournalLines(),
                financialYears = backupDao.getFinancialYears(),
                draftTransactions = backupDao.getDraftTransactions(),
                bankStatementTransactions = backupDao.getBankStatementTransactions(),
                bankAccounts = backupDao.getBankAccounts(),
                assets = backupDao.getAssets(),
                budgets = backupDao.getBudgets(),
                familyMembers = backupDao.getFamilyMembers(),
                expenseAllocations = backupDao.getExpenseAllocations(),
                merchantCategoryRules = backupDao.getMerchantCategoryRules(),
                personalLoanAccounts = backupDao.getPersonalLoanAccounts(),
                financialSchedules = backupDao.getFinancialSchedules(),
                creditCardStatements = backupDao.getCreditCardStatements(),
                creditCardPaymentAllocations = backupDao.getCreditCardPaymentAllocations(),
                transactionLearningFeedback = backupDao.getTransactionLearningFeedback()
            )
        }
        val plainBytes = BackupJsonCodec.toJson(model).toByteArray(Charsets.UTF_8)
        try {
            RestoreRecoveryStore.write(appContext, plainBytes)
        } finally {
            plainBytes.fill(0)
        }
    }

    private suspend fun restoreModel(model: BackupFileModel): BackupRestoreResult {
            database.withTransaction {

                // First remove records that depend on other records.
                backupDao.clearBankStatementTransactions()
                backupDao.clearBankAccounts()
                backupDao.clearAssets()
                backupDao.clearBudgets()
                backupDao.clearExpenseAllocations()
                backupDao.clearMerchantCategoryRules()
                backupDao.clearTransactionLearningFeedback()
                backupDao.clearPersonalLoanAccounts()
                backupDao.clearCreditCardPaymentAllocations()
                backupDao.clearCreditCardStatements()
                backupDao.clearFinancialSchedules()
                backupDao.clearFamilyMembers()
                backupDao.clearFinancialYears()
                backupDao.clearJournalLines()
                backupDao.clearJournalEntries()
                backupDao.clearVouchers()
                backupDao.clearDraftTransactions()
                backupDao.clearLedgers()

                // Restore parent records first.
                if (model.ledgers.isNotEmpty()) {
                    backupDao.insertLedgers(model.ledgers)
                }

                if (model.bankAccounts.isNotEmpty()) {
                    backupDao.insertBankAccounts(model.bankAccounts)
                }

                if (model.assets.isNotEmpty()) {
                    backupDao.insertAssets(model.assets)
                }

                if (model.budgets.isNotEmpty()) {
                    backupDao.insertBudgets(model.budgets)
                }

                if (model.familyMembers.isNotEmpty()) {
                    backupDao.insertFamilyMembers(model.familyMembers)
                }

                if (model.expenseAllocations.isNotEmpty()) {
                    backupDao.insertExpenseAllocations(model.expenseAllocations)
                }

                if (model.merchantCategoryRules.isNotEmpty()) {
                    backupDao.insertMerchantCategoryRules(model.merchantCategoryRules)
                }
                if (model.transactionLearningFeedback.isNotEmpty()) {
                    backupDao.insertTransactionLearningFeedback(model.transactionLearningFeedback)
                }

                if (model.personalLoanAccounts.isNotEmpty()) {
                    backupDao.insertPersonalLoanAccounts(model.personalLoanAccounts)
                }

                if (model.financialSchedules.isNotEmpty()) {
                    backupDao.insertFinancialSchedules(model.financialSchedules)
                }

                if (model.creditCardStatements.isNotEmpty()) {
                    backupDao.insertCreditCardStatements(model.creditCardStatements)
                }

                if (model.vouchers.isNotEmpty()) {
                    backupDao.insertVouchers(model.vouchers)
                }

                if (model.creditCardPaymentAllocations.isNotEmpty()) {
                    backupDao.insertCreditCardPaymentAllocations(model.creditCardPaymentAllocations)
                }

                if (model.financialYears.isNotEmpty()) {
                    backupDao.insertFinancialYears(model.financialYears)
                }

                // Restore journal entries before their lines.
                if (model.journalEntries.isNotEmpty()) {
                    backupDao.insertJournalEntries(model.journalEntries)
                }

                if (model.journalLines.isNotEmpty()) {
                    backupDao.insertJournalLines(model.journalLines)
                }

                if (model.draftTransactions.isNotEmpty()) {
                    backupDao.insertDraftTransactions(
                        model.draftTransactions
                    )
                }

                // Bank statement records may reference ledgers
                // and journal entries, so restore them last.
                if (model.bankStatementTransactions.isNotEmpty()) {
                    backupDao.insertBankStatementTransactions(
                        model.bankStatementTransactions
                    )
                }
            }

            return BackupRestoreResult(
                exportedAt = model.exportedAt,
                ledgerCount = model.ledgers.size,
                voucherCount = model.vouchers.size,
                journalEntryCount = model.journalEntries.size,
                journalLineCount = model.journalLines.size,
                draftTransactionCount = model.draftTransactions.size,
                bankStatementTransactionCount =
                    model.bankStatementTransactions.size,
                bankAccountCount = model.bankAccounts.size,
                assetCount = model.assets.size,
                budgetCount = model.budgets.size,
                familyMemberCount = model.familyMembers.size,
                expenseAllocationCount = model.expenseAllocations.size,
                merchantCategoryRuleCount = model.merchantCategoryRules.size,
                personalLoanAccountCount = model.personalLoanAccounts.size,
                financialYearCount = model.financialYears.size,
                financialScheduleCount = model.financialSchedules.size,
                creditCardStatementCount = model.creditCardStatements.size,
                creditCardPaymentAllocationCount = model.creditCardPaymentAllocations.size,
                transactionLearningFeedbackCount = model.transactionLearningFeedback.size
            )
    }

}
