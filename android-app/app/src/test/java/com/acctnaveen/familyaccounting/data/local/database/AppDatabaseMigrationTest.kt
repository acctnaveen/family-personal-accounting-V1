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
        AppDatabase.MIGRATION_9_10
    ).associateBy { it.startVersion }

    @Test fun everySupportedStartingVersionOneThroughNineUpgradesToTenWithoutLosingCoreRows() {
        for (startVersion in 1..9) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "migration-${startVersion}-to-10.db"
            context.deleteDatabase(name)

            val legacyHelper = helper(context, name, 1, object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    createVersionOneSchema(db)
                    db.execSQL("INSERT INTO ledgers VALUES ('L1','1010','Cash in Hand','ASSET',NULL,1)")
                    db.execSQL("INSERT INTO vouchers VALUES ('V1','PAY-001','PAYMENT',1000,'Opening cash')")
                    db.execSQL("INSERT INTO journal_entries VALUES ('E1','V1',1000)")
                    db.execSQL("INSERT INTO journal_lines VALUES ('J1','E1','L1',5000,0)")
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            val legacyDb = legacyHelper.writableDatabase
            migrations.values.sortedBy { it.startVersion }
                .filter { it.endVersion <= startVersion }
                .forEach { it.migrate(legacyDb) }
            legacyDb.execSQL("PRAGMA user_version = $startVersion")
            legacyHelper.close()

            val upgradedHelper = helper(context, name, 10, object : SupportSQLiteOpenHelper.Callback(10) {
                override fun onCreate(db: SupportSQLiteDatabase) = createVersionOneSchema(db)
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                    var version = oldVersion
                    while (version < newVersion) {
                        val migration = migrations[version]
                            ?: error("Missing migration from database version $version")
                        migration.migrate(db)
                        version = migration.endVersion
                    }
                }
            })
            val upgraded = upgradedHelper.writableDatabase

            assertEquals(10, upgraded.version)
            assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM ledgers WHERE ledgerId='L1'"))
            assertEquals("DEBIT", stringValue(upgraded, "SELECT normalBalance FROM ledgers WHERE ledgerId='L1'"))
            assertEquals("CASH", stringValue(upgraded, "SELECT accountSubType FROM ledgers WHERE ledgerId='L1'"))
            assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM vouchers WHERE voucherId='V1'"))
            assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM journal_entries WHERE entryId='E1'"))
            assertEquals(1, scalar(upgraded, "SELECT COUNT(*) FROM journal_lines WHERE lineId='J1'"))
            listOf(
                "draft_transactions",
                "bank_statement_transactions",
                "bank_accounts",
                "assets",
                "budgets",
                "family_members",
                "expense_allocations",
                "merchant_category_rules",
                "financial_schedules"
            ).forEach { table ->
                assertTrue("Version $startVersion did not create $table", tableExists(upgraded, table))
            }

            upgradedHelper.close()
            context.deleteDatabase(name)
        }
    }

    private fun helper(
        context: Context,
        name: String,
        targetVersion: Int,
        callback: SupportSQLiteOpenHelper.Callback
    ): SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
        SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(callback)
            .build()
    )

    private fun createVersionOneSchema(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS ledgers (
            ledgerId TEXT NOT NULL, ledgerCode TEXT NOT NULL, ledgerName TEXT NOT NULL,
            accountType TEXT NOT NULL, parentLedgerId TEXT, isActive INTEGER NOT NULL,
            PRIMARY KEY(ledgerId))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS vouchers (
            voucherId TEXT NOT NULL, voucherNumber TEXT NOT NULL, voucherType TEXT NOT NULL,
            voucherDate INTEGER NOT NULL, narration TEXT NOT NULL, PRIMARY KEY(voucherId))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS journal_entries (
            entryId TEXT NOT NULL, voucherId TEXT NOT NULL, postingDate INTEGER NOT NULL,
            PRIMARY KEY(entryId))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS journal_lines (
            lineId TEXT NOT NULL, entryId TEXT NOT NULL, ledgerId TEXT NOT NULL,
            debitAmountPaise INTEGER NOT NULL, creditAmountPaise INTEGER NOT NULL,
            PRIMARY KEY(lineId))""")
    }

    private fun scalar(db: SupportSQLiteDatabase, sql: String): Int =
        db.query(sql).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) }

    private fun stringValue(db: SupportSQLiteDatabase, sql: String): String =
        db.query(sql).use { cursor -> cursor.moveToFirst(); cursor.getString(0) }

    private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean =
        db.query("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table))
            .use { it.moveToFirst() }
}
