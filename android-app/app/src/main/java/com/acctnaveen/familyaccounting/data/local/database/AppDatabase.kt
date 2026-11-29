
package com.acctnaveen.familyaccounting.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

import com.acctnaveen.familyaccounting.data.local.dao.BackupDao
import com.acctnaveen.familyaccounting.data.local.dao.DraftTransactionDao
import com.acctnaveen.familyaccounting.data.local.dao.JournalEntryDao
import com.acctnaveen.familyaccounting.data.local.dao.JournalLineDao
import com.acctnaveen.familyaccounting.data.local.dao.LedgerDao
import com.acctnaveen.familyaccounting.data.local.dao.VoucherDao

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity

@Database(
    entities = [
        LedgerEntity::class,
        VoucherEntity::class,
        JournalEntryEntity::class,
        JournalLineEntity::class,
        DraftTransactionEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun ledgerDao(): LedgerDao

    abstract fun voucherDao(): VoucherDao

    abstract fun journalEntryDao(): JournalEntryDao

    abstract fun journalLineDao(): JournalLineDao

    abstract fun draftTransactionDao(): DraftTransactionDao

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
    }
}
