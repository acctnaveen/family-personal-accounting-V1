package com.acctnaveen.familyaccounting.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeneralLedgerDaoTest {
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun observablePostedLinesAndEmptyEntriesTrackNewPostingRows() = runBlocking {
        database.ledgerDao().insert(LedgerEntity("cash", "1001", "Cash", "ASSET"))
        database.ledgerDao().insert(LedgerEntity("capital", "3001", "Capital", "EQUITY"))
        assertTrue(database.generalLedgerDao().observePostedLines().first().isEmpty())

        database.voucherDao().insert(
            VoucherEntity("v-live", "JV-LIVE", "JOURNAL", 1_800_000_000_000L, "Live posting")
        )
        database.journalEntryDao().insert(
            JournalEntryEntity("e-live", "v-live", 1_800_000_000_000L, financialYearId = "FY-2026")
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("live-dr", "e-live", "cash", 500L, 0L),
                JournalLineEntity("live-cr", "e-live", "capital", 0L, 500L)
            )
        )
        val liveRows = database.generalLedgerDao().observePostedLines().first()
        assertEquals(2, liveRows.size)
        assertEquals(setOf("live-dr", "live-cr"), liveRows.map { it.lineId }.toSet())
        assertTrue(database.generalLedgerDao().observeEntriesWithoutLines().first().isEmpty())

        database.voucherDao().insert(
            VoucherEntity("v-empty-live", "JV-EMPTY-LIVE", "JOURNAL", 1_800_000_000_001L, "Missing lines")
        )
        database.journalEntryDao().insert(
            JournalEntryEntity("e-empty-live", "v-empty-live", 1_800_000_000_001L, financialYearId = "FY-2026")
        )
        assertEquals(
            listOf("e-empty-live"),
            database.generalLedgerDao().observeEntriesWithoutLines().first()
        )
    }

    @Test
    fun postedLineProjectionJoinsVoucherLedgerAndFinancialYear() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity("cash", "1001", "Cash in Hand", "ASSET")
        )
        database.ledgerDao().insert(
            LedgerEntity("capital", "3001", "Family Capital", "EQUITY")
        )
        database.voucherDao().insert(
            VoucherEntity("v1", "JV-2026-00001", "JOURNAL", 1_800_000_000_000L, "Opening cash")
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = "e1",
                voucherId = "v1",
                postingDate = 1_800_000_000_000L,
                financialYearId = "FY-2026",
                postingSequence = 7L,
                reversalOfVoucherId = "original-voucher",
                correctsVoucherId = "corrected-from-voucher"
            )
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("l1", "e1", "cash", 25_000L, 0L),
                JournalLineEntity("l2", "e1", "capital", 0L, 25_000L)
            )
        )

        val rows = database.generalLedgerDao().getPostedLines(
            fromDateInclusive = 1_799_000_000_000L,
            toDateInclusive = 1_801_000_000_000L,
            financialYearId = "FY-2026"
        )

        assertEquals(2, rows.size)
        assertEquals(listOf("l1", "l2"), rows.map { it.lineId })
        assertEquals("JV-2026-00001", rows.first().voucherNumber)
        assertEquals("Cash in Hand", rows.first().ledgerName)
        assertEquals("ASSET", rows.first().accountType)
        assertEquals("FY-2026", rows.first().financialYearId)
        assertEquals(7L, rows.first().postingSequence)
        assertEquals("original-voucher", rows.first().reversalOfVoucherId)
        assertEquals("corrected-from-voucher", rows.first().correctsVoucherId)
        assertEquals(25_000L, rows.first().debitAmountPaise)
        assertEquals(25_000L, rows.last().creditAmountPaise)
        assertTrue(database.generalLedgerDao().getEntriesWithoutLines().isEmpty())
    }

    @Test
    fun legacyUnassignedFinancialYearRowsRemainAvailableByExactDateRange() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity("cash", "1001", "Cash in Hand", "ASSET")
        )
        database.voucherDao().insert(
            VoucherEntity("v1", "JV-LEGACY", "JOURNAL", 1_800_000_000_000L, "Legacy row")
        )
        database.journalEntryDao().insert(
            JournalEntryEntity("e1", "v1", 1_800_000_000_000L, financialYearId = null)
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("l1", "e1", "cash", 100L, 0L),
                JournalLineEntity("l2", "e1", "cash", 0L, 100L)
            )
        )

        val rows = database.generalLedgerDao().getPostedLines(
            fromDateInclusive = 1_799_000_000_000L,
            toDateInclusive = 1_801_000_000_000L,
            financialYearId = "FY-2026"
        )

        assertEquals(2, rows.size)
        assertTrue(rows.all { it.financialYearId == null })
    }

    @Test
    fun orphanJournalLinesRemainVisibleToPeriodIntegrityScan() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity("cash", "1001", "Cash in Hand", "ASSET")
        )
        database.journalLineDao().insertAll(
            listOf(JournalLineEntity("orphan-line", "missing-entry", "cash", 100L, 0L))
        )

        val rows = database.generalLedgerDao().getPostedLines(
            fromDateInclusive = 1_799_000_000_000L,
            toDateInclusive = 1_801_000_000_000L,
            financialYearId = "FY-2026"
        )

        assertEquals(1, rows.size)
        assertEquals("missing-entry", rows.single().entryId)
        assertEquals(null, rows.single().postingDate)
    }

    @Test
    fun entriesWithoutJournalLinesAreReportedForIntegrityReview() = runBlocking {
        database.voucherDao().insert(
            VoucherEntity("v1", "JV-EMPTY", "JOURNAL", 1_800_000_000_000L, "No lines")
        )
        database.journalEntryDao().insert(
            JournalEntryEntity("e-empty", "v1", 1_800_000_000_000L)
        )

        assertEquals(
            listOf("e-empty"),
            database.generalLedgerDao().getEntriesWithoutLines()
        )
    }
}
