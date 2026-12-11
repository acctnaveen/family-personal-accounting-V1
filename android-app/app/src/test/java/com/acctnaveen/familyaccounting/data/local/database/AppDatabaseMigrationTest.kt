package com.acctnaveen.familyaccounting.data.local.database

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppDatabaseMigrationTest {
    private val migrations = listOf(
        AppDatabase.MIGRATION_1_2,
        AppDatabase.MIGRATION_2_3,
        AppDatabase.MIGRATION_3_4,
        AppDatabase.MIGRATION_4_5,
        AppDatabase.MIGRATION_5_6,
        AppDatabase.MIGRATION_6_7,
        AppDatabase.MIGRATION_7_8,
        AppDatabase.MIGRATION_8_9,
        AppDatabase.MIGRATION_9_10,
        AppDatabase.MIGRATION_10_11,
        AppDatabase.MIGRATION_11_12,
        AppDatabase.MIGRATION_12_13,
        AppDatabase.MIGRATION_13_14,
        AppDatabase.MIGRATION_14_15,
        AppDatabase.MIGRATION_15_16,
        AppDatabase.MIGRATION_16_17,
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
    ).associateBy { it.startVersion }

    @Test
    fun everySupportedStartingVersionOneThroughTwentySixUpgradesToTwentySevenWithoutLosingCoreRows() {
        for (startVersion in 1..26) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "migration-${startVersion}-to-27.db"
            context.deleteDatabase(name)

            val legacyHelper = helper(
                context,
                name,
                object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createVersionOneSchema(db)
                        db.execSQL("INSERT INTO ledgers VALUES ('L1','1010','Cash in Hand','ASSET',NULL,1)")
                        db.execSQL("INSERT INTO vouchers VALUES ('V1','PAY-001','PAYMENT',1000,'Opening cash')")
                        db.execSQL("INSERT INTO journal_entries VALUES ('E1','V1',1000)")
                        db.execSQL("INSERT INTO journal_lines VALUES ('J1','E1','L1',5000,0)")
                        db.execSQL("INSERT INTO vouchers VALUES ('VOB','OB-001','OPENING BALANCE',1000,'Legacy opening position')")
                        db.execSQL("INSERT INTO journal_entries VALUES ('EOB','VOB',1000)")
                        db.execSQL("INSERT INTO journal_lines VALUES ('JOB','EOB','L1',7000,0)")
                        db.execSQL("INSERT INTO vouchers VALUES ('VYC','JV-CLOSE','JOURNAL',1000,'Year-end P&L closing for FY 2025-2026')")
                        db.execSQL("INSERT INTO journal_entries VALUES ('EYC','VYC',1000)")
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int
                    ) {
                        error("The legacy test database must start at version 1.")
                    }
                }
            )

            val legacyDb = legacyHelper.writableDatabase
            migrations.values.sortedBy { it.startVersion }
                .filter { it.endVersion <= startVersion }
                .forEach { it.migrate(legacyDb) }
            if (startVersion >= 8) {
                legacyDb.execSQL(
                    "INSERT INTO merchant_category_rules (ruleId, merchantKey, merchantDisplayName, direction, categoryLedgerId, isEnabled, createdAt, updatedAt) " +
                        "VALUES ('LEGACY-RULE', 'merchant', 'Merchant', 'DEBIT', 'EXP001', 1, 1000, 1000)"
                )
            }
            if (startVersion >= 13) {
                legacyDb.execSQL(
                    "INSERT INTO financial_schedules (scheduleId, scheduleType, title, amountPaise, direction, frequency, nextDueDate, isActive, createdAt, updatedAt) " +
                        "VALUES ('LEGACY-CARD', 'CREDIT_CARD', 'Legacy card bill', 100000, 'PAYMENT', 'MONTHLY', 2000, 1, 1000, 1000)"
                )
            }
            legacyDb.execSQL("PRAGMA user_version = $startVersion")
            legacyHelper.close()

            val upgradedHelper = helper(
                context,
                name,
                object : SupportSQLiteOpenHelper.Callback(27) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createVersionOneSchema(db)
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int
                    ) {
                        var version = oldVersion
                        while (version < newVersion) {
                            val migration = migrations[version]
                                ?: error("Missing migration from database version $version")
                            migration.migrate(db)
                            version = migration.endVersion
                        }
                    }
                }
            )

            try {
                val upgraded = upgradedHelper.writableDatabase
                assertEquals(27, upgraded.version)
                assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM ledgers WHERE ledgerId='L1'"))
                assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM vouchers WHERE voucherId='V1'"))
                assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM journal_entries WHERE entryId='E1'"))
                assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM journal_lines WHERE lineId='J1'"))
                assertTrue(columns(upgraded, "journal_entries").contains("sourceType"))
                assertTrue(columns(upgraded, "draft_transactions").contains("loanRegisterEffectChecked"))
                assertTrue(columns(upgraded, "draft_transactions").contains("loanRegisterEffectLoanId"))
                assertTrue(columns(upgraded, "expense_allocations").contains("isActive"))
                assertTrue(columns(upgraded, "expense_allocations").contains("removedAt"))
                assertTrue(columns(upgraded, "ledgers").contains("cashFlowCategory"))
                upgraded.query("SELECT sourceType FROM journal_entries WHERE entryId='EYC'").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("YEAR_END_CLOSE", cursor.getString(0))
                }
                assertTrue(indexExists(upgraded, "index_journal_entries_postingDate"))
                assertTrue(indexExists(upgraded, "index_journal_entries_voucherId"))
                assertTrue(indexExists(upgraded, "index_journal_lines_ledgerId_entryId"))
                assertTrue(indexExists(upgraded, "index_vouchers_voucherNumber"))
                upgraded.query("SELECT sourceType FROM journal_entries WHERE entryId='E1'").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("VOUCHER", cursor.getString(0))
                }
                upgraded.query("SELECT sourceType FROM journal_entries WHERE entryId='EOB'").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("OPENING_BALANCE", cursor.getString(0))
                }

                listOf(
                    "draft_transactions",
                    "bank_statement_transactions",
                    "bank_accounts",
                    "assets",
                    "budgets",
                    "family_members",
                    "expense_allocations",
                    "merchant_category_rules",
                    "personal_loan_accounts",
                    "financial_years",
                    "financial_schedules",
                    "credit_card_statements",
                    "credit_card_payment_allocations"
                ).forEach { table ->
                    assertTrue(
                        "Version $startVersion did not create $table",
                        tableExists(upgraded, table)
                    )
                }

                assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM journal_entries WHERE entryId='E1'"))
                assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM journal_lines WHERE lineId='J1'"))
                assertTrue(columns(upgraded, "financial_years").containsAll(setOf("financialYearId", "label", "startDate", "endDate", "status", "previousFinancialYearId", "closingEntryId", "openingEntryId", "createdAt", "closedAt")))
                assertTrue(columns(upgraded, "financial_schedules").contains("minimumDuePaise"))
                assertTrue(columns(upgraded, "credit_card_statements").containsAll(setOf("statementId", "cardLedgerId", "statementDate", "dueDate", "totalDuePaise", "minimumDuePaise")))
                assertTrue(columns(upgraded, "credit_card_payment_allocations").containsAll(setOf("allocationId", "statementId", "voucherId", "allocatedAmountPaise", "isActive", "removedAt")))
                if (startVersion >= 13) {
                    assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM financial_schedules WHERE scheduleId='LEGACY-CARD'"))
                    upgraded.query("SELECT minimumDuePaise FROM financial_schedules WHERE scheduleId='LEGACY-CARD'").use { cursor ->
                        assertTrue(cursor.moveToFirst())
                        assertTrue("Legacy schedules must default minimum due to NULL.", cursor.isNull(0))
                    }
                }
                assertTrue(columns(upgraded, "journal_entries").containsAll(setOf("financialYearId", "postingSequence", "reversalOfVoucherId", "correctsVoucherId")))
                upgraded.query("SELECT financialYearId, postingSequence FROM journal_entries WHERE entryId='E1'").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("FY-1969", cursor.getString(0))
                    assertTrue("Legacy posting order must remain unassigned rather than guessed.", cursor.isNull(1))
                }
                assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM financial_years WHERE financialYearId='FY-1969'"))
                upgraded.query("SELECT label, status FROM financial_years WHERE financialYearId='FY-1969'").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("FY 1969-70", cursor.getString(0))
                    assertEquals("OPEN", cursor.getString(1))
                }
                assertEquals(5000L, scalarLong(upgraded, "SELECT debitAmountPaise FROM journal_lines WHERE lineId='J1'"))
                assertTrue(columns(upgraded, "journal_lines").containsAll(setOf("billReferenceType", "billReference", "costCentre")))
                assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='index_journal_lines_entryId'"))
                assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='index_journal_lines_ledgerId'"))
                assertTrue(columns(upgraded, "vouchers").containsAll(setOf(
                    "externalReference", "referenceDate", "referenceNumber", "voucherMode", "bookName", "preparedBy", "approvedBy"
                )))
                upgraded.query("SELECT voucherMode, bookName, referenceNumber FROM vouchers WHERE voucherId='V1'").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("ACCOUNTING", cursor.getString(0))
                    assertTrue("Legacy voucher book name should remain null.", cursor.isNull(1))
                    assertTrue("Legacy document reference should remain null.", cursor.isNull(2))
                }
                assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='index_vouchers_externalReference'"))
                upgraded.query("PRAGMA index_list('vouchers')").use { cursor ->
                    var uniqueReferenceIndexFound = false
                    while (cursor.moveToNext()) {
                        if (cursor.getString(1) == "index_vouchers_externalReference") {
                            uniqueReferenceIndexFound = true
                            assertEquals(1, cursor.getInt(2))
                        }
                    }
                    assertTrue(uniqueReferenceIndexFound)
                }
                upgraded.query("SELECT externalReference FROM vouchers WHERE voucherId='V1'").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertTrue("Legacy vouchers must retain a NULL external reference.", cursor.isNull(0))
                }

                val merchantRuleColumns = columns(upgraded, "merchant_category_rules")
                assertTrue(merchantRuleColumns.contains("purpose"))
                assertEquals(
                    1,
                    scalar(
                        upgraded,
                        "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='index_merchant_category_rules_merchantKey_direction_purpose'"
                    )
                )
                assertEquals(
                    0,
                    scalar(
                        upgraded,
                        "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='index_merchant_category_rules_merchantKey_direction'"
                    )
                )
                assertEquals(
                    if (startVersion >= 8) 1 else 0,
                    scalar(
                        upgraded,
                        "SELECT COUNT(*) FROM merchant_category_rules WHERE purpose = ''"
                    )
                )
                if (startVersion >= 8) {
                    assertEquals(
                        1,
                        scalar(
                            upgraded,
                            "SELECT COUNT(*) FROM merchant_category_rules WHERE ruleId='LEGACY-RULE' AND categoryLedgerId='EXP001'"
                        )
                    )
                }

                val draftColumns = columns(upgraded, "draft_transactions")
                assertTrue(draftColumns.containsAll(setOf(
                    "sourceFingerprint",
                    "eventKind",
                    "suggestedPurpose",
                    "counterpartyType",
                    "requiresPurposeConfirmation",
                    "confirmedPurpose",
                    "classificationReason"
                )))
            } finally {
                upgradedHelper.close()
                context.deleteDatabase(name)
            }
        }
    }

    private fun helper(
        context: Context,
        name: String,
        callback: SupportSQLiteOpenHelper.Callback
    ): SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
        SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(callback)
            .build()
    )

    private fun createVersionOneSchema(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS ledgers (
                ledgerId TEXT NOT NULL, ledgerCode TEXT NOT NULL, ledgerName TEXT NOT NULL,
                accountType TEXT NOT NULL, parentLedgerId TEXT, isActive INTEGER NOT NULL,
                PRIMARY KEY(ledgerId))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS vouchers (
                voucherId TEXT NOT NULL, voucherNumber TEXT NOT NULL, voucherType TEXT NOT NULL,
                voucherDate INTEGER NOT NULL, narration TEXT NOT NULL, PRIMARY KEY(voucherId))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS journal_entries (
                entryId TEXT NOT NULL, voucherId TEXT NOT NULL, postingDate INTEGER NOT NULL,
                PRIMARY KEY(entryId))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS journal_lines (
                lineId TEXT NOT NULL, entryId TEXT NOT NULL, ledgerId TEXT NOT NULL,
                debitAmountPaise INTEGER NOT NULL, creditAmountPaise INTEGER NOT NULL,
                PRIMARY KEY(lineId))"""
        )
    }

    private fun scalar(db: SupportSQLiteDatabase, sql: String): Int =
        db.query(sql).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) }

    private fun scalarLong(db: SupportSQLiteDatabase, sql: String): Long =
        db.query(sql).use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }

    private fun columns(db: SupportSQLiteDatabase, table: String): Set<String> =
        db.query("PRAGMA table_info('$table')").use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(1))
            }
        }

    private fun indexExists(db: SupportSQLiteDatabase, indexName: String): Boolean =
        db.query(
            "SELECT 1 FROM sqlite_master WHERE type='index' AND name=?",
            arrayOf(indexName)
        ).use { it.moveToFirst() }

    private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean =
        db.query(
            "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",
            arrayOf(table)
        ).use { it.moveToFirst() }

    @Test
    fun migrationEightToTen_preservesDraftsAndAddsPurposeAndLoanRegisterSchema() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE draft_transactions (
                                draftId TEXT NOT NULL PRIMARY KEY,
                                sourceFingerprint TEXT
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO draft_transactions (draftId, sourceFingerprint) VALUES ('draft-1', 'fingerprint-1')"
                        )
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int
                    ) {
                        error("The test database must be created at version 8.")
                    }
                })
                .build()
        )

        try {
            val db = helper.writableDatabase
            AppDatabase.MIGRATION_8_9.migrate(db)
            AppDatabase.MIGRATION_9_10.migrate(db)

            val columns = mutableSetOf<String>()
            db.query("PRAGMA table_info('draft_transactions')").use { cursor ->
                while (cursor.moveToNext()) columns += cursor.getString(1)
            }
            assertTrue(columns.contains("eventKind"))
            assertTrue(columns.contains("suggestedPurpose"))
            assertTrue(columns.contains("counterpartyType"))
            assertTrue(columns.contains("requiresPurposeConfirmation"))
            assertTrue(columns.contains("confirmedPurpose"))
            assertTrue(columns.contains("classificationReason"))

            db.query(
                """
                SELECT sourceFingerprint, eventKind, suggestedPurpose, counterpartyType,
                       requiresPurposeConfirmation
                FROM draft_transactions WHERE draftId = 'draft-1'
                """.trimIndent()
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("fingerprint-1", cursor.getString(0))
                assertEquals("UNKNOWN", cursor.getString(1))
                assertEquals("UNKNOWN", cursor.getString(2))
                assertEquals("UNKNOWN", cursor.getString(3))
                assertEquals(0, cursor.getInt(4))
            }

            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'personal_loan_accounts'"
            ).use { cursor ->
                assertTrue("Personal loan register table must exist after migration 9 to 10.", cursor.moveToFirst())
            }

            val loanColumns = mutableSetOf<String>()
            db.query("PRAGMA table_info('personal_loan_accounts')").use { cursor ->
                while (cursor.moveToNext()) loanColumns += cursor.getString(1)
            }
            assertTrue(loanColumns.containsAll(setOf(
                "loanId", "partyName", "loanDirection", "principalPaise",
                "outstandingPaise", "linkedLedgerId", "status", "createdAt", "updatedAt"
            )))
        } finally {
            helper.close()
        }
    }
}
