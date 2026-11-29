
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
 * Files are accessed through Android's Storage Access Framework URIs.
 * No broad storage permission is required.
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
        val draftTransactionCount: Int
    )

    data class BackupRestoreResult(
        val exportedAt: Long,
        val ledgerCount: Int,
        val voucherCount: Int,
        val journalEntryCount: Int,
        val journalLineCount: Int,
        val draftTransactionCount: Int
    )

    /**
     * Exports a consistent snapshot of all database tables
     * to the URI selected by the user.
     */
    suspend fun exportToUri(uri: Uri): BackupExportResult =
        withContext(Dispatchers.IO) {

            val model = database.withTransaction {
                BackupFileModel(
                    backupFormatVersion = 1,
                    databaseVersion = 2,
                    exportedAt = System.currentTimeMillis(),
                    ledgers = backupDao.getLedgers(),
                    vouchers = backupDao.getVouchers(),
                    journalEntries = backupDao.getJournalEntries(),
                    journalLines = backupDao.getJournalLines(),
                    draftTransactions = backupDao.getDraftTransactions()
                )
            }

            val json = BackupJsonCodec.toJson(model)

            val outputStream = appContext.contentResolver
                .openOutputStream(uri, "wt")
                ?: throw IOException("Unable to open the selected backup file.")

            outputStream.use { stream ->
                stream.write(json.toByteArray(Charsets.UTF_8))
                stream.flush()
            }

            BackupExportResult(
                exportedAt = model.exportedAt,
                ledgerCount = model.ledgers.size,
                voucherCount = model.vouchers.size,
                journalEntryCount = model.journalEntries.size,
                journalLineCount = model.journalLines.size,
                draftTransactionCount = model.draftTransactions.size
            )
        }

    /**
     * Reads and validates the selected backup before changing
     * the existing database.
     *
     * All database replacement operations happen inside one
     * Room transaction. If an insertion fails, Room rolls back
     * the complete restore operation.
     */
    suspend fun restoreFromUri(uri: Uri): BackupRestoreResult =
        withContext(Dispatchers.IO) {

            val inputStream = appContext.contentResolver
                .openInputStream(uri)
                ?: throw IOException("Unable to open the selected backup file.")

            val json = inputStream.bufferedReader(Charsets.UTF_8).use {
                it.readText()
            }

            // Parse and validate everything before deleting existing records.
            val model = BackupJsonCodec.fromJson(json)

            database.withTransaction {

                // Remove existing records, starting with dependent records.
                backupDao.clearJournalLines()
                backupDao.clearJournalEntries()
                backupDao.clearVouchers()
                backupDao.clearDraftTransactions()
                backupDao.clearLedgers()

                // Restore parent records before dependent records.
                if (model.ledgers.isNotEmpty()) {
                    backupDao.insertLedgers(model.ledgers)
                }

                if (model.vouchers.isNotEmpty()) {
                    backupDao.insertVouchers(model.vouchers)
                }

                if (model.journalEntries.isNotEmpty()) {
                    backupDao.insertJournalEntries(model.journalEntries)
                }

                if (model.journalLines.isNotEmpty()) {
                    backupDao.insertJournalLines(model.journalLines)
                }

                if (model.draftTransactions.isNotEmpty()) {
                    backupDao.insertDraftTransactions(model.draftTransactions)
                }
            }

            BackupRestoreResult(
                exportedAt = model.exportedAt,
                ledgerCount = model.ledgers.size,
                voucherCount = model.vouchers.size,
                journalEntryCount = model.journalEntries.size,
                journalLineCount = model.journalLines.size,
                draftTransactionCount = model.draftTransactions.size
            )
        }
}
