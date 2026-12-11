package com.acctnaveen.familyaccounting.data.local.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.MerchantCategoryRuleEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppDatabaseRoomMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun cleanup() {
        context.deleteDatabase(TEST_DATABASE_NAME)
    }

    @Test
    fun roomValidatesVersion17To23MigrationAndPreservesPostedRows() = runBlocking {
        context.deleteDatabase(TEST_DATABASE_NAME)
        val initial = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            TEST_DATABASE_NAME
        ).allowMainThreadQueries().build()

        val postingDate = 1_735_689_600_000L
        initial.voucherDao().insert(
            VoucherEntity(
                voucherId = "VOUCHER-17",
                voucherNumber = "PAY-17-001",
                voucherType = "PAYMENT",
                voucherDate = postingDate,
                narration = "Legacy voucher before reference migration"
            )
        )
        initial.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = "ENTRY-17",
                voucherId = "VOUCHER-17",
                postingDate = postingDate
            )
        )
        initial.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("LINE-17-DR", "ENTRY-17", "EXPENSE-1", 12_500L, 0L),
                JournalLineEntity("LINE-17-CR", "ENTRY-17", "BANK-1", 0L, 12_500L)
            )
        )
        initial.merchantCategoryRuleDao().insert(
            MerchantCategoryRuleEntity(
                ruleId = "RULE-17",
                merchantKey = "merchant",
                merchantDisplayName = "Merchant",
                direction = "DEBIT",
                categoryLedgerId = "EXPENSE-1",
                purpose = "PERSONAL_EXPENSE"
            )
        )
        initial.voucherDao().insert(
            VoucherEntity(
                voucherId = "VOUCHER-OB",
                voucherNumber = "OB-17-001",
                voucherType = "OPENING BALANCE",
                voucherDate = postingDate,
                narration = "Legacy opening position"
            )
        )
        initial.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = "ENTRY-OB",
                voucherId = "VOUCHER-OB",
                postingDate = postingDate
            )
        )
        initial.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("LINE-OB-DR", "ENTRY-OB", "EXPENSE-1", 5_000L, 0L),
                JournalLineEntity("LINE-OB-CR", "ENTRY-OB", "BANK-1", 0L, 5_000L)
            )
        )
        initial.close()

        // Reconstruct the version-17 voucher, journal-line and journal-entry tables
        // so every migration in the 17→24 chain is exercised against its real prior shape.
        val raw = SQLiteDatabase.openDatabase(
            context.getDatabasePath(TEST_DATABASE_NAME).absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE
        )
        raw.execSQL("DROP INDEX IF EXISTS index_journal_lines_entryId")
        raw.execSQL("DROP INDEX IF EXISTS index_journal_lines_ledgerId")
        raw.execSQL("ALTER TABLE vouchers RENAME TO vouchers_v19")
        raw.execSQL(
            """CREATE TABLE vouchers (
                voucherId TEXT NOT NULL PRIMARY KEY,
                voucherNumber TEXT NOT NULL,
                voucherType TEXT NOT NULL,
                voucherDate INTEGER NOT NULL,
                narration TEXT NOT NULL
            )"""
        )
        raw.execSQL(
            """INSERT INTO vouchers (voucherId, voucherNumber, voucherType, voucherDate, narration)
               SELECT voucherId, voucherNumber, voucherType, voucherDate, narration
               FROM vouchers_v19"""
        )
        raw.execSQL("DROP TABLE vouchers_v19")
        raw.execSQL("ALTER TABLE journal_lines RENAME TO journal_lines_v23")
        raw.execSQL(
            """CREATE TABLE journal_lines (
                lineId TEXT NOT NULL PRIMARY KEY,
                entryId TEXT NOT NULL,
                ledgerId TEXT NOT NULL,
                debitAmountPaise INTEGER NOT NULL,
                creditAmountPaise INTEGER NOT NULL
            )"""
        )
        raw.execSQL(
            """INSERT INTO journal_lines (lineId, entryId, ledgerId, debitAmountPaise, creditAmountPaise)
               SELECT lineId, entryId, ledgerId, debitAmountPaise, creditAmountPaise
               FROM journal_lines_v23"""
        )
        raw.execSQL("DROP TABLE journal_lines_v23")
        // Reconstruct the pre-24 journal_entries shape so MIGRATION_23_24
        // genuinely adds and backfills sourceType instead of seeing a new-schema column.
        raw.execSQL("ALTER TABLE journal_entries RENAME TO journal_entries_v24")
        raw.execSQL(
            """CREATE TABLE journal_entries (
                entryId TEXT NOT NULL PRIMARY KEY,
                voucherId TEXT NOT NULL,
                postingDate INTEGER NOT NULL,
                financialYearId TEXT,
                postingSequence INTEGER,
                reversalOfVoucherId TEXT,
                correctsVoucherId TEXT
            )"""
        )
        raw.execSQL(
            """INSERT INTO journal_entries
               (entryId, voucherId, postingDate, financialYearId, postingSequence, reversalOfVoucherId, correctsVoucherId)
               SELECT entryId, voucherId, postingDate, financialYearId, postingSequence, reversalOfVoucherId, correctsVoucherId
               FROM journal_entries_v24"""
        )
        raw.execSQL("DROP TABLE journal_entries_v24")
        raw.execSQL("CREATE INDEX index_journal_entries_financialYearId ON journal_entries(financialYearId)")
        raw.execSQL("CREATE UNIQUE INDEX index_journal_entries_postingSequence ON journal_entries(postingSequence)")
        raw.execSQL("CREATE INDEX index_journal_entries_reversalOfVoucherId ON journal_entries(reversalOfVoucherId)")
        raw.execSQL("CREATE INDEX index_journal_entries_correctsVoucherId ON journal_entries(correctsVoucherId)")
        raw.execSQL("DROP INDEX IF EXISTS index_merchant_category_rules_merchantKey_direction")
        raw.execSQL("ALTER TABLE merchant_category_rules RENAME TO merchant_category_rules_v20")
        raw.execSQL(
            """CREATE TABLE merchant_category_rules (
                ruleId TEXT NOT NULL PRIMARY KEY,
                merchantKey TEXT NOT NULL,
                merchantDisplayName TEXT NOT NULL,
                direction TEXT NOT NULL,
                categoryLedgerId TEXT NOT NULL,
                isEnabled INTEGER NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL
            )"""
        )
        raw.execSQL(
            """INSERT INTO merchant_category_rules
               (ruleId, merchantKey, merchantDisplayName, direction, categoryLedgerId, isEnabled, createdAt, updatedAt)
               SELECT ruleId, merchantKey, merchantDisplayName, direction, categoryLedgerId, isEnabled, createdAt, updatedAt
               FROM merchant_category_rules_v20"""
        )
        raw.execSQL("DROP TABLE merchant_category_rules_v20")
        raw.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_merchant_category_rules_merchantKey_direction " +
                "ON merchant_category_rules (merchantKey, direction)"
        )
        raw.version = 17
        raw.close()

        // Room runs the full migration chain through version 27 and validates the generated schema.
        val migrated = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            TEST_DATABASE_NAME
        )
             .addMigrations(
                AppDatabase.MIGRATION_17_18,
                AppDatabase.MIGRATION_18_19,
                AppDatabase.MIGRATION_19_20,
                AppDatabase.MIGRATION_20_21,
                AppDatabase.MIGRATION_21_22,
                AppDatabase.MIGRATION_22_23,
                AppDatabase.MIGRATION_23_24,
                AppDatabase.MIGRATION_24_25,
                AppDatabase.MIGRATION_25_26,
                AppDatabase.MIGRATION_26_27
            )
            .allowMainThreadQueries()
            .build()

        val voucher = migrated.voucherDao().getAll().first { it.voucherId == "VOUCHER-17" }
        assertEquals("VOUCHER-17", voucher.voucherId)
        assertNull(voucher.externalReference)
        assertNull(voucher.referenceNumber)
        assertEquals("ACCOUNTING", voucher.voucherMode)
        assertEquals(1, migrated.journalEntryDao().getByVoucherId("VOUCHER-17").size)
        assertEquals("VOUCHER", migrated.journalEntryDao().getByVoucherId("VOUCHER-17").single().sourceType)
        assertEquals("OPENING_BALANCE", migrated.journalEntryDao().getByVoucherId("VOUCHER-OB").single().sourceType)
        assertTrue(
            migrated.generalLedgerDao().getPostedLines()
                .filter { it.entryId == "ENTRY-OB" }
                .all { it.sourceType == "OPENING_BALANCE" }
        )
        val migratedLines = migrated.journalLineDao().getByEntryIds(listOf("ENTRY-17"))
        assertEquals(2, migratedLines.size)
        assertNull(migratedLines.first().billReference)
        assertNull(migratedLines.first().costCentre)
        val legacyRule = migrated.merchantCategoryRuleDao()
            .getRulesForMerchantDirection("merchant", "DEBIT").singleOrNull()
        assertNotNull(legacyRule)
        assertEquals("EXPENSE-1", legacyRule?.categoryLedgerId)
        assertEquals("", legacyRule?.purpose)

        migrated.voucherDao().insert(
            voucher.copy(
                voucherId = "VOUCHER-19-A",
                voucherNumber = "PAY-19-001",
                externalReference = "UTR-ROOM-123456"
            )
        )
        val duplicateFailure = runCatching {
            migrated.voucherDao().insert(
                voucher.copy(
                    voucherId = "VOUCHER-19-B",
                    voucherNumber = "PAY-19-002",
                    externalReference = "UTR-ROOM-123456"
                )
            )
        }.exceptionOrNull()
        assertNotNull(duplicateFailure)
        migrated.close()
    }

    private companion object {
        const val TEST_DATABASE_NAME = "room-migration-17-to-24.db"
    }
}
