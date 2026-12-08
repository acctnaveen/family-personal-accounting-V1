package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.repository.*

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VoucherPostingServiceTest {
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun rejectsDifferentVoucherAndJournalPostingDatesBeforeWritingAnything() = runBlocking {
        val voucherDate = 1_796_428_800_000L
        val entryId = "ENTRY-DATE-MISMATCH"
        val voucher = VoucherEntity(
            voucherId = "VOUCHER-DATE-MISMATCH",
            voucherNumber = "",
            voucherType = VoucherType.JOURNAL.name,
            voucherDate = voucherDate,
            narration = "Date invariant regression"
        )
        val entry = JournalEntryEntity(
            entryId = entryId,
            voucherId = voucher.voucherId,
            postingDate = voucherDate + 86_400_000L
        )
        val lines = listOf(
            JournalLineEntity("LINE-DATE-DR", entryId, "EXPENSE", 10_000L, 0L),
            JournalLineEntity("LINE-DATE-CR", entryId, "BANK", 0L, 10_000L)
        )

        var failure: IllegalArgumentException? = null
        try {
            database.withTransaction {
                VoucherPostingService().postVoucherInTransaction(
                    database = database,
                    voucher = voucher,
                    entry = entry,
                    lines = lines
                )
            }
        } catch (exception: IllegalArgumentException) {
            failure = exception
        }

        assertNotNull(failure)
        assertEquals(
            "Voucher date and journal posting date must be the same.",
            failure?.message
        )
        assertEquals(0, database.voucherDao().getAll().size)
        assertEquals(0, database.journalEntryDao().getAll().size)
        assertEquals(0, database.journalLineDao().getAll().size)
    }
    @Test
    fun voucherExternalReferenceHasDatabaseUniqueConstraint() = runBlocking {
        database.voucherDao().insert(
            VoucherEntity(
                voucherId = "VOUCHER-REF-1",
                voucherNumber = "PAY-REF-001",
                voucherType = VoucherType.PAYMENT.name,
                voucherDate = 1_796_428_800_000L,
                narration = "First transaction",
                externalReference = "UTR-1234567890"
            )
        )

        val failure = runCatching {
            database.voucherDao().insert(
                VoucherEntity(
                    voucherId = "VOUCHER-REF-2",
                    voucherNumber = "PAY-REF-002",
                    voucherType = VoucherType.PAYMENT.name,
                    voucherDate = 1_796_428_800_000L,
                    narration = "Duplicate transaction",
                    externalReference = "UTR-1234567890"
                )
            )
        }.exceptionOrNull()

        assertNotNull(failure)
        assertEquals(1, database.voucherDao().getAll().size)
    }


}
