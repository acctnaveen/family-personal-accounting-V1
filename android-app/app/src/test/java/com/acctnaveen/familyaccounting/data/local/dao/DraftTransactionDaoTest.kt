package com.acctnaveen.familyaccounting.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DraftTransactionDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: DraftTransactionDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = database.draftTransactionDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun getPotentialCrossChannelDuplicatesReturnsOnlySameAmountDirectionAndDateSms() = runBlocking {
        val date = 1_700_000_000_000L
        dao.insert(draft("match", "PENDING_REVIEW", "fp-match"))
        dao.insert(draft("wrong-amount", "PENDING_REVIEW", "fp-amount").copy(amountPaise = 99L))
        dao.insert(draft("wrong-direction", "PENDING_REVIEW", "fp-direction").copy(direction = "CREDIT"))
        dao.insert(draft("wrong-date", "PENDING_REVIEW", "fp-date").copy(transactionDate = date + 10_000L))
        dao.insert(draft("ignored", "IGNORED", "fp-ignored"))
        dao.insert(draft("manual", "PENDING_REVIEW", "fp-manual").copy(sourceType = "MANUAL"))

        val result = dao.getPotentialCrossChannelDuplicates(
            amountPaise = 12_500L,
            direction = "DEBIT",
            fromDateInclusive = date - 1_000L,
            toDateInclusive = date + 1_000L
        )

        assertTrue(result.map { it.draftId }.contains("match"))
        assertFalse(result.any { it.draftId in setOf("wrong-amount", "wrong-direction", "wrong-date", "ignored", "manual") })
    }

    @Test
    fun getPostedForCategoryLearningForPostingDateRangeIncludesOriginalVouchersOfReversalsAndCorrections() = runBlocking {
        val date = 1_700_000_000_000L
        database.journalEntryDao().insert(
            JournalEntryEntity("current-entry", "voucher-current", date)
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                "reversal-entry",
                "voucher-reversal",
                date + 1L,
                reversalOfVoucherId = "voucher-original"
            )
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                "correction-entry",
                "voucher-correction",
                date + 2L,
                correctsVoucherId = "voucher-corrected"
            )
        )
        database.journalEntryDao().insert(
            JournalEntryEntity("outside-entry", "voucher-outside", date + 50_000L)
        )
        dao.insert(draft("current", "POSTED", "fp-current", "voucher-current").copy(merchantOrParty = "Cafe"))
        dao.insert(draft("original", "POSTED", "fp-original", "voucher-original").copy(merchantOrParty = "Cafe"))
        dao.insert(draft("corrected", "POSTED", "fp-corrected", "voucher-corrected").copy(merchantOrParty = "Cafe"))
        dao.insert(draft("outside", "POSTED", "fp-outside", "voucher-outside").copy(merchantOrParty = "Cafe"))

        val result = dao.getPostedForCategoryLearningForPostingDateRange(
            fromDateInclusive = date,
            toDateInclusive = date + 10L
        )

        assertEquals(setOf("current", "original", "corrected"), result.map { it.draftId }.toSet())
    }


    @Test
    fun getPostedForReportDateRangeIncludesOnlyPostedDraftsLinkedToVouchersInRange() = runBlocking {
        val date = 1_700_000_000_000L
        database.journalEntryDao().insert(
            JournalEntryEntity("in-range", "voucher-in", date)
        )
        database.journalEntryDao().insert(
            JournalEntryEntity("out-of-range", "voucher-out", date + 50_000L)
        )
        dao.insert(draft("posted-in", "POSTED", "fp-in", "voucher-in"))
        dao.insert(draft("posted-out", "POSTED", "fp-out", "voucher-out"))
        dao.insert(draft("pending-in", "PENDING_REVIEW", "fp-pending", "voucher-in"))

        val result = dao.getPostedForReportDateRange(date - 1L, date + 10L)

        assertEquals(setOf("posted-in"), result.map { it.draftId }.toSet())
    }

    @Test
    fun deleteUnpostedSmsDraftsRemovesOnlySmsRowsWithoutPostedVoucherHistory() = runBlocking {
        dao.insert(draft("pending", "PENDING_REVIEW", "pending-fp"))
        dao.insert(draft("duplicate", "DUPLICATE", "duplicate-fp"))
        dao.insert(draft("ignored", "IGNORED", "ignored-fp"))
        dao.insert(draft("posted", "POSTED", "posted-fp", "voucher-posted"))
        dao.insert(draft("linked", "READY", "linked-fp", "voucher-linked"))
        dao.insert(draft("manual", "PENDING_REVIEW", "manual-fp").copy(sourceType = "MANUAL"))

        val deleted = dao.deleteUnpostedSmsDrafts()
        val remaining = dao.getAll().first()

        assertEquals(3, deleted)
        assertEquals(setOf("posted", "linked", "manual"), remaining.map { it.draftId }.toSet())
    }

    @Test
    fun hasOtherPostedFingerprint_detectsPostedDraft() = runBlocking {
        dao.insert(draft("posted", status = "POSTED", fingerprint = "same-fingerprint"))

        assertTrue(
            dao.hasOtherPostedFingerprint("same-fingerprint", "current")
        )
    }

    @Test
    fun hasOtherPostedFingerprint_detectsVoucherLinkedDraftEvenIfStatusIsNotPosted() = runBlocking {
        dao.insert(
            draft(
                "voucher-linked",
                status = "READY",
                fingerprint = "same-fingerprint",
                postedVoucherId = "voucher-123"
            )
        )

        assertTrue(
            dao.hasOtherPostedFingerprint("same-fingerprint", "current")
        )
    }

    @Test
    fun hasOtherPostedFingerprint_ignoresCurrentDraftAndOtherFingerprints() = runBlocking {
        dao.insert(draft("current", status = "POSTED", fingerprint = "same-fingerprint"))
        dao.insert(draft("different", status = "POSTED", fingerprint = "different-fingerprint"))

        assertFalse(
            dao.hasOtherPostedFingerprint("same-fingerprint", "current")
        )
    }

    @Test
    fun hasOtherNonIgnoredFingerprint_detectsPendingAndDuplicateDrafts() = runBlocking {
        dao.insert(draft("pending", status = "PENDING_REVIEW", fingerprint = "pending-fp"))
        dao.insert(draft("duplicate", status = "DUPLICATE", fingerprint = "duplicate-fp"))

        assertTrue(dao.hasOtherNonIgnoredFingerprint("pending-fp", "current"))
        assertTrue(dao.hasOtherNonIgnoredFingerprint("duplicate-fp", "current"))
    }

    @Test
    fun hasOtherNonIgnoredFingerprint_ignoresIgnoredDraftsAndCurrentDraft() = runBlocking {
        dao.insert(draft("ignored", status = "IGNORED", fingerprint = "same-fingerprint"))
        dao.insert(draft("current", status = "READY", fingerprint = "same-fingerprint"))

        assertFalse(
            dao.hasOtherNonIgnoredFingerprint("same-fingerprint", "current")
        )
    }

    private fun draft(
        id: String,
        status: String,
        fingerprint: String,
        postedVoucherId: String? = null
    ) = DraftTransactionEntity(
        draftId = id,
        sourceType = "SMS",
        sourceFingerprint = fingerprint,
        transactionDate = 1_700_000_000_000L,
        amountPaise = 12_500L,
        direction = "DEBIT",
        narration = "Test transaction",
        status = status,
        postedVoucherId = postedVoucherId
    )
}
