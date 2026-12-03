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
