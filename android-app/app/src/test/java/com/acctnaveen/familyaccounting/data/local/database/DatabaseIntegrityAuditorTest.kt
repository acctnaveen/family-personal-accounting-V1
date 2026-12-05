package com.acctnaveen.familyaccounting.data.local.database

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatabaseIntegrityAuditorTest {

    private lateinit var helper: SupportSQLiteOpenHelper
    private lateinit var database: SupportSQLiteDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE ledgers (ledgerId TEXT NOT NULL PRIMARY KEY)")
                        db.execSQL("CREATE TABLE vouchers (voucherId TEXT NOT NULL PRIMARY KEY, voucherNumber TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE journal_entries (entryId TEXT NOT NULL PRIMARY KEY, voucherId TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE journal_lines (lineId TEXT NOT NULL PRIMARY KEY, entryId TEXT NOT NULL, ledgerId TEXT NOT NULL, debitAmountPaise INTEGER NOT NULL, creditAmountPaise INTEGER NOT NULL)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        database = helper.writableDatabase
    }

    @After
    fun tearDown() {
        helper.close()
    }

    @Test
    fun inspect_cleanBalancedLedger_returnsNoFindings() {
        database.execSQL("INSERT INTO ledgers VALUES ('cash')")
        database.execSQL("INSERT INTO ledgers VALUES ('income')")
        database.execSQL("INSERT INTO vouchers VALUES ('v1', 'PV-001')")
        database.execSQL("INSERT INTO journal_entries VALUES ('e1', 'v1')")
        database.execSQL("INSERT INTO journal_lines VALUES ('l1', 'e1', 'cash', 10000, 0)")
        database.execSQL("INSERT INTO journal_lines VALUES ('l2', 'e1', 'income', 0, 10000)")

        val report = DatabaseIntegrityAuditor.inspect(database)

        assertTrue(report.isClean)
        assertEquals(0L, report.totalFindings)
    }

    @Test
    fun inspect_reportsOrphansDuplicatesInvalidAndUnbalancedRows_withoutMutatingData() {
        database.execSQL("INSERT INTO ledgers VALUES ('cash')")
        database.execSQL("INSERT INTO vouchers VALUES ('v1', 'PV-001')")
        database.execSQL("INSERT INTO vouchers VALUES ('v2', 'PV-001')")
        database.execSQL("INSERT INTO journal_entries VALUES ('e1', 'missing-voucher')")
        database.execSQL("INSERT INTO journal_entries VALUES ('e2', 'v1')")
        database.execSQL("INSERT INTO journal_lines VALUES ('l1', 'missing-entry', 'cash', 100, 0)")
        database.execSQL("INSERT INTO journal_lines VALUES ('l2', 'e2', 'missing-ledger', -1, 0)")
        database.execSQL("INSERT INTO journal_lines VALUES ('l3', 'e2', 'cash', 500, 0)")

        val report = DatabaseIntegrityAuditor.inspect(database)

        assertFalse(report.isClean)
        assertEquals(1L, report.orphanJournalEntries)
        assertEquals(1L, report.orphanJournalLines)
        assertEquals(1L, report.journalLinesWithUnknownLedgers)
        assertEquals(1L, report.duplicateVoucherNumberGroups)
        assertEquals(1L, report.invalidJournalLines)
        assertEquals(2L, report.unbalancedJournalEntries)
        assertEquals(2L, scalar("SELECT COUNT(*) FROM vouchers"))
        assertEquals(3L, scalar("SELECT COUNT(*) FROM journal_lines"))
    }

    private fun scalar(sql: String): Long =
        database.query(sql).use { cursor ->
            check(cursor.moveToFirst())
            cursor.getLong(0)
        }
}
