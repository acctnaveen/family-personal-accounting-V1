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
    fun roomValidatesVersion29To30MigrationAndCreatesLearningHistory() = runBlocking {
        context.deleteDatabase(TEST_DATABASE_NAME)
        val initial = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            TEST_DATABASE_NAME
        ).allowMainThreadQueries().build()
        initial.openHelper.writableDatabase
        initial.close()

        val raw = SQLiteDatabase.openDatabase(
            context.getDatabasePath(TEST_DATABASE_NAME).absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE
        )
        raw.execSQL("DROP TABLE IF EXISTS transaction_learning_feedback")
        raw.execSQL("DROP TABLE IF EXISTS room_master_table")
        raw.version = 29
        raw.close()

        val migrated = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            TEST_DATABASE_NAME
        )
            .addMigrations(AppDatabase.MIGRATION_29_30)
            .allowMainThreadQueries()
            .build()

        val tableCount = migrated.openHelper.writableDatabase.query(
            "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='transaction_learning_feedback'"
        ).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) }
        assertEquals(1, tableCount)

        migrated.transactionLearningFeedbackDao().insert(
            com.acctnaveen.familyaccounting.data.local.entity.TransactionLearningFeedbackEntity(
                feedbackId = "FEEDBACK-MIGRATION",
                draftId = "SMS-MIGRATION",
                voucherId = null,
                merchantKey = "merchant",
                merchantDisplayName = "Merchant",
                direction = "DEBIT",
                purpose = "PERSONAL_EXPENSE",
                originalSuggestedLedgerId = null,
                selectedLedgerId = "EXPENSE-1",
                outcome = "CONFIRMED",
                sourceType = "SMS_REVIEW",
                createdAt = 1234L
            )
        )
        assertEquals(
            1,
            migrated.transactionLearningFeedbackDao()
                .getForMerchantDirection("merchant", "DEBIT").size
        )
        migrated.close()
    }

    @Test
    fun roomValidatesVersion17To29MigrationAndPreservesPostedRows() = runBlocking {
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
        initial.voucherDao().insert(
            VoucherEntity(
                voucherId = "VOUCHER-OB-REV",
                voucherNumber = "RV-OB-17-001",
                voucherType = "REVERSAL",
                voucherDate = postingDate,
                narration = "Reversal of OB-17-001 | Legacy opening position"
            )
        )
        initial.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = "ENTRY-OB-REV",
                voucherId = "VOUCHER-OB-REV",
                postingDate = postingDate,
                reversalOfVoucherId = "VOUCHER-OB"
            )
        )
        initial.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("LINE-OB-REV-DR", "ENTRY-OB-REV", "BANK-1", 5_000L, 0L),
                JournalLineEntity("LINE-OB-REV-CR", "ENTRY-OB-REV", "EXPENSE-1", 0L, 5_000L)
            )
        )
        // Simulate a legacy correction chain whose intermediate replacement
        // used a generic JOURNAL label and default VOUCHER origin. The second
        // reversal must inherit the baseline origin transitively.
        initial.voucherDao().insert(
            VoucherEntity(
                voucherId = "VOUCHER-OB-REPLACEMENT",
                voucherNumber = "JV-OB-REPLACEMENT",
                voucherType = "JOURNAL",
                voucherDate = postingDate,
                narration = "Legacy corrected opening position"
            )
        )
        initial.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = "ENTRY-OB-REPLACEMENT",
                voucherId = "VOUCHER-OB-REPLACEMENT",
                postingDate = postingDate,
                correctsVoucherId = "VOUCHER-OB"
            )
        )
        initial.voucherDao().insert(
            VoucherEntity(
                voucherId = "VOUCHER-OB-REV2",
                voucherNumber = "RV-OB-17-002",
                voucherType = "REVERSAL",
                voucherDate = postingDate,
                narration = "Reversal of legacy corrected opening position"
            )
        )
        initial.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = "ENTRY-OB-REV2",
                voucherId = "VOUCHER-OB-REV2",
                postingDate = postingDate,
                reversalOfVoucherId = "VOUCHER-OB-REPLACEMENT"
            )
        )
        initial.close()

        // Reconstruct the version-17 voucher, journal-line and journal-entry tables
        // so every migration in the 17→27 chain is exercised against its real prior shape.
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
        // Reconstruct the version-25 draft and family-allocation tables so
        // MIGRATION_25_26 genuinely adds the new audit columns.
        raw.execSQL("DROP INDEX IF EXISTS index_draft_transactions_sourceFingerprint")
        raw.execSQL("DROP INDEX IF EXISTS index_draft_transactions_status")
        raw.execSQL("DROP INDEX IF EXISTS index_draft_transactions_transactionDate")
        raw.execSQL("ALTER TABLE draft_transactions RENAME TO draft_transactions_v26")
        raw.execSQL(
            """CREATE TABLE draft_transactions (
                draftId TEXT NOT NULL PRIMARY KEY,
                sourceType TEXT NOT NULL,
                sourceFingerprint TEXT,
                originalMessage TEXT,
                senderAddress TEXT,
                bankName TEXT,
                accountLast4 TEXT,
                transactionReference TEXT,
                transactionDate INTEGER NOT NULL,
                amountPaise INTEGER NOT NULL,
                currencyCode TEXT NOT NULL,
                direction TEXT NOT NULL,
                merchantOrParty TEXT,
                narration TEXT NOT NULL,
                status TEXT NOT NULL,
                confidenceScore INTEGER NOT NULL,
                duplicateOfDraftId TEXT,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                postedVoucherId TEXT,
                eventKind TEXT NOT NULL DEFAULT 'UNKNOWN',
                suggestedPurpose TEXT NOT NULL DEFAULT 'UNKNOWN',
                counterpartyType TEXT NOT NULL DEFAULT 'UNKNOWN',
                requiresPurposeConfirmation INTEGER NOT NULL DEFAULT 0,
                confirmedPurpose TEXT,
                classificationReason TEXT
            )"""
        )
        raw.execSQL(
            """INSERT INTO draft_transactions
               (draftId, sourceType, sourceFingerprint, originalMessage, senderAddress, bankName,
                accountLast4, transactionReference, transactionDate, amountPaise, currencyCode,
                direction, merchantOrParty, narration, status, confidenceScore, duplicateOfDraftId,
                createdAt, updatedAt, postedVoucherId, eventKind, suggestedPurpose, counterpartyType,
                requiresPurposeConfirmation, confirmedPurpose, classificationReason)
               SELECT draftId, sourceType, sourceFingerprint, originalMessage, senderAddress, bankName,
                accountLast4, transactionReference, transactionDate, amountPaise, currencyCode,
                direction, merchantOrParty, narration, status, confidenceScore, duplicateOfDraftId,
                createdAt, updatedAt, postedVoucherId, eventKind, suggestedPurpose, counterpartyType,
                requiresPurposeConfirmation, confirmedPurpose, classificationReason
               FROM draft_transactions_v26"""
        )
        raw.execSQL("DROP TABLE draft_transactions_v26")
        raw.execSQL("CREATE INDEX index_draft_transactions_sourceFingerprint ON draft_transactions(sourceFingerprint)")
        raw.execSQL("CREATE INDEX index_draft_transactions_status ON draft_transactions(status)")
        raw.execSQL("CREATE INDEX index_draft_transactions_transactionDate ON draft_transactions(transactionDate)")

        raw.execSQL("DROP INDEX IF EXISTS index_expense_allocations_voucherId")
        raw.execSQL("DROP INDEX IF EXISTS index_expense_allocations_memberId")
        raw.execSQL("ALTER TABLE expense_allocations RENAME TO expense_allocations_v26")
        raw.execSQL(
            """CREATE TABLE expense_allocations (
                allocationId TEXT NOT NULL PRIMARY KEY,
                voucherId TEXT NOT NULL,
                memberId TEXT NOT NULL,
                allocatedAmountPaise INTEGER NOT NULL,
                allocationType TEXT NOT NULL,
                notes TEXT,
                createdAt INTEGER NOT NULL
            )"""
        )
        raw.execSQL(
            """INSERT INTO expense_allocations
               (allocationId, voucherId, memberId, allocatedAmountPaise, allocationType, notes, createdAt)
               SELECT allocationId, voucherId, memberId, allocatedAmountPaise, allocationType, notes, createdAt
               FROM expense_allocations_v26"""
        )
        raw.execSQL("DROP TABLE expense_allocations_v26")
        raw.execSQL("CREATE INDEX index_expense_allocations_voucherId ON expense_allocations(voucherId)")
        raw.execSQL("CREATE INDEX index_expense_allocations_memberId ON expense_allocations(memberId)")

        // Reconstruct the version-26 ledger table so MIGRATION_26_27
        // genuinely adds cashFlowCategory rather than seeing a duplicate column.
        raw.execSQL("ALTER TABLE ledgers RENAME TO ledgers_v27")
        raw.execSQL(
            """CREATE TABLE ledgers (
                ledgerId TEXT NOT NULL PRIMARY KEY,
                ledgerCode TEXT NOT NULL,
                ledgerName TEXT NOT NULL,
                accountType TEXT NOT NULL,
                parentLedgerId TEXT,
                isActive INTEGER NOT NULL,
                accountSubType TEXT NOT NULL DEFAULT 'GENERAL',
                normalBalance TEXT NOT NULL DEFAULT ''
            )"""
        )
        raw.execSQL(
            """INSERT INTO ledgers
               (ledgerId, ledgerCode, ledgerName, accountType, parentLedgerId, isActive, accountSubType, normalBalance)
               SELECT ledgerId, ledgerCode, ledgerName, accountType, parentLedgerId, isActive, accountSubType, normalBalance
               FROM ledgers_v27"""
        )
        raw.execSQL("DROP TABLE ledgers_v27")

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

        // Room runs the full migration chain through version 30 and validates the generated schema.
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
                AppDatabase.MIGRATION_26_27,
                AppDatabase.MIGRATION_27_28,
                AppDatabase.MIGRATION_28_29,
                AppDatabase.MIGRATION_29_30
            )
            .allowMainThreadQueries()
            .build()

        // Version 30 already contains this table in the reconstructed fixture; this
        // full-history test focuses on preserving older financial records through 17→30.
        try {
            migrated.openHelper.writableDatabase
        } catch (exception: Exception) {
            throw AssertionError("FULL MIGRATION 17→30 ERROR: ${exception.message}", exception)
        }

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

        // Reproduce the defect introduced by OpeningBalanceScreen on a device
        // already past migration 23->24: the fixed OPENING_BALANCE voucher was
        // persisted with JournalEntryEntity's default sourceType='VOUCHER'.
        val legacyDeviceDb = SQLiteDatabase.openDatabase(
            context.getDatabasePath(TEST_DATABASE_NAME).absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE
        )
        legacyDeviceDb.execSQL(
            "UPDATE journal_entries SET sourceType = 'VOUCHER' WHERE entryId = 'ENTRY-OB'"
        )
        legacyDeviceDb.version = 27
        legacyDeviceDb.close()

        val repaired = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            TEST_DATABASE_NAME
        )
            .addMigrations(AppDatabase.MIGRATION_27_28, AppDatabase.MIGRATION_28_29, AppDatabase.MIGRATION_29_30)
            .allowMainThreadQueries()
            .build()
        assertEquals(
            "OPENING_BALANCE",
            repaired.journalEntryDao().getByVoucherId("VOUCHER-OB").single().sourceType
        )
        assertEquals(
            "VOUCHER",
            repaired.journalEntryDao().getByVoucherId("VOUCHER-17").single().sourceType
        )
        assertEquals(
            "OPENING_BALANCE",
            repaired.journalEntryDao().getByVoucherId("VOUCHER-OB-REV").single().sourceType
        )
        assertEquals(
            "OPENING_BALANCE",
            repaired.journalEntryDao().getByVoucherId("VOUCHER-OB-REPLACEMENT").single().sourceType
        )
        assertEquals(
            "OPENING_BALANCE",
            repaired.journalEntryDao().getByVoucherId("VOUCHER-OB-REV2").single().sourceType
        )
        assertTrue(
            repaired.generalLedgerDao().getPostedLines()
                .filter { it.entryId == "ENTRY-OB" }
                .all { it.sourceType == "OPENING_BALANCE" }
        )
        repaired.close()
    }

    private companion object {
        const val TEST_DATABASE_NAME = "room-migration-17-to-28.db"
    }
}
