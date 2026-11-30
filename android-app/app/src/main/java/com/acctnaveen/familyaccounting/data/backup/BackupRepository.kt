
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
        val financialScheduleCount: Int = 0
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
        val financialScheduleCount: Int = 0
    )

    /**
     * Exports a consistent snapshot of all database tables.
     */
    suspend fun exportToUri(uri: Uri, passphrase: String? = null): BackupExportResult =
        withContext(Dispatchers.IO) {

            val model = database.withTransaction {

                BackupFileModel(
                    backupFormatVersion = 1,
                    databaseVersion = 9,
                    exportedAt = System.currentTimeMillis(),

                    ledgers = backupDao.getLedgers(),

                    vouchers = backupDao.getVouchers(),

                    journalEntries = backupDao.getJournalEntries(),

                    journalLines = backupDao.getJournalLines(),

                    draftTransactions = backupDao.getDraftTransactions(),

                    bankStatementTransactions =
                        backupDao.getBankStatementTransactions(),

                    bankAccounts = backupDao.getBankAccounts(),
                    assets = backupDao.getAssets(),
                    budgets = backupDao.getBudgets(),
                    familyMembers = backupDao.getFamilyMembers(),
                    expenseAllocations = backupDao.getExpenseAllocations(),
                    merchantCategoryRules = backupDao.getMerchantCategoryRules(),
                    financialSchedules = backupDao.getFinancialSchedules()
                )
            }

            val json = BackupJsonCodec.toJson(model)
            val payload = if (passphrase.isNullOrBlank()) {
                json.toByteArray(Charsets.UTF_8)
            } else {
                EncryptedBackupCodec.encrypt(json, passphrase)
            }

            val outputStream = appContext.contentResolver
                .openOutputStream(uri, "wt")
                ?: throw IOException(
                    "Unable to open the selected backup file."
                )

            outputStream.use { stream ->
                stream.write(payload)
                stream.flush()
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
                financialScheduleCount = model.financialSchedules.size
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
    suspend fun restoreFromUri(uri: Uri, passphrase: String? = null): BackupRestoreResult =
        withContext(Dispatchers.IO) {

            val inputStream = appContext.contentResolver
                .openInputStream(uri)
                ?: throw IOException(
                    "Unable to open the selected backup file."
                )

            val payload = inputStream.use { it.readBytes() }
            val json = if (EncryptedBackupCodec.isEncrypted(payload)) {
                EncryptedBackupCodec.decrypt(
                    payload,
                    passphrase ?: throw IllegalArgumentException("Enter the passphrase used to encrypt this backup.")
                )
            } else {
                String(payload, Charsets.UTF_8)
            }

            // Validate the complete backup before deleting existing records.
            val model = BackupJsonCodec.fromJson(json)

            val restoredMerchantCategoryRuleCount = database.withTransaction {

                // First remove records that depend on other records.
                backupDao.clearBankStatementTransactions()
                backupDao.clearBankAccounts()
                backupDao.clearAssets()
                backupDao.clearBudgets()
                backupDao.clearExpenseAllocations()
                backupDao.clearMerchantCategoryRules()
                backupDao.clearFinancialSchedules()
                backupDao.clearFamilyMembers()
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

                if (model.financialSchedules.isNotEmpty()) {
                    backupDao.insertFinancialSchedules(model.financialSchedules)
                }

                if (model.vouchers.isNotEmpty()) {
                    backupDao.insertVouchers(model.vouchers)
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

                // Report the number actually persisted, not merely the input count.
                backupDao.countMerchantCategoryRules()
            }

            BackupRestoreResult(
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
                merchantCategoryRuleCount = restoredMerchantCategoryRuleCount,
                financialScheduleCount = model.financialSchedules.size
            )
        }
}
