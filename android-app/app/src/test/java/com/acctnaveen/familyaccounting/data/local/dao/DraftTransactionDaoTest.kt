package com.acctnaveen.familyaccounting.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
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
