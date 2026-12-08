package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.repository.*

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BankStatementImportServiceTest {

    private lateinit var database: AppDatabase
    private val service = BankStatementImportService()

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

    private fun preview() = BankStatementPreview(
        listOf(
            BankStatementPreviewRow(
                sourceRowNumber = 2,
                transactionDate = 1_735_689_600_000L,
                narration = "UPI Grocery Store",
                direction = BankTransactionDirection.DEBIT,
                amountPaise = 12500L,
                reference = "UTR123",
                balancePaise = 500000L,
                error = null
            ),
            BankStatementPreviewRow(
                sourceRowNumber = 3,
                transactionDate = 1_735_776_000_000L,
                narration = "Salary Credit",
                direction = BankTransactionDirection.CREDIT,
                amountPaise = 2500000L,
                reference = "UTR456",
                balancePaise = 3000000L,
                error = null
            )
        )
    )

    @Test
    fun importPreview_persistsRowsWithSelectedLedgerAndBatch() = runBlocking {
        val result = service.importPreview(
            database = database,
            fileName = "statement.csv",
            bankLedgerId = "BANK-1",
            preview = preview()
        )

        val rows = database.bankStatementTransactionDao()
            .getByBatch(result.batchId)

        assertEquals(2, result.importedCount)
        assertEquals(0, result.possibleDuplicateCount)
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.bankLedgerId == "BANK-1" })
        assertTrue(rows.all { it.status == "IMPORTED" })
    }

    @Test
    fun bankLedgerSnapshotIncludesMatchedRowsForDuplicateMatchExclusion() = runBlocking {
        val imported = service.importPreview(database, "statement.csv", "BANK-1", preview())
        val firstRow = database.bankStatementTransactionDao()
            .getByBatch(imported.batchId).first()

        database.bankStatementTransactionDao().markMatched(
            firstRow.statementRowId,
            "ENTRY-ALREADY-MATCHED"
        )

        val snapshot = database.bankStatementTransactionDao()
            .getByBankLedgerSnapshot("BANK-1")

        assertEquals(2, snapshot.size)
        assertTrue(snapshot.any {
            it.statementRowId == firstRow.statementRowId &&
                it.status == "MATCHED" &&
                it.matchedJournalEntryId == "ENTRY-ALREADY-MATCHED"
        })
        assertTrue(snapshot.any { it.status == "IMPORTED" })
    }

    @Test
    fun unmatchIfMatchedRestoresStatementRowWithoutChangingVoucher() = runBlocking {
        val imported = service.importPreview(database, "statement.csv", "BANK-1", preview())
        val row = database.bankStatementTransactionDao().getByBatch(imported.batchId).first()
        val dao = database.bankStatementTransactionDao()
        dao.markMatched(row.statementRowId, "ENTRY-1")

        val changed = dao.unmatchIfMatched(row.statementRowId)
        val restored = dao.getById(row.statementRowId)

        assertEquals(1, changed)
        assertEquals("IMPORTED", restored?.status)
        assertEquals(null, restored?.matchedJournalEntryId)
        assertEquals(0, dao.getMatchedEntryUsageCount("ENTRY-1"))
        assertEquals(0, dao.unmatchIfMatched(row.statementRowId))
    }

    @Test
    fun importingSameStatementAgain_marksRowsAsPossibleDuplicates() = runBlocking {
        service.importPreview(database, "statement.csv", "BANK-1", preview())

        val second = service.importPreview(
            database,
            "statement.csv",
            "BANK-1",
            preview()
        )

        val rows = database.bankStatementTransactionDao().getByBatch(second.batchId)

        assertEquals(2, second.importedCount)
        assertEquals(2, second.possibleDuplicateCount)
        assertTrue(rows.all { it.status == "POSSIBLE_DUPLICATE" })
    }

    @Test
    fun importPreview_flagsExactReferenceSmsMovementAsCrossSourceDuplicate() = runBlocking {
        database.draftTransactionDao().insert(
            DraftTransactionEntity(
                draftId = "sms-posted",
                sourceType = "SMS",
                transactionReference = "UTR123",
                transactionDate = 1_735_689_600_000L,
                amountPaise = 12_500L,
                direction = "DEBIT",
                narration = "UPI Grocery Store",
                status = "POSTED",
                postedVoucherId = "VOUCHER-1",
                eventKind = "ACTUAL_DEBIT"
            )
        )

        val result = service.importPreview(database, "statement.csv", "BANK-1", preview())
        val rows = database.bankStatementTransactionDao().getByBatch(result.batchId)

        assertEquals(1, result.possibleDuplicateCount)
        assertEquals("POSSIBLE_DUPLICATE", rows.single { it.sourceRowNumber == 2 }.status)
        assertEquals("IMPORTED", rows.single { it.sourceRowNumber == 3 }.status)
    }

    @Test
    fun importPreview_doesNotCrossMatchReferenceWhenAmountDiffers() = runBlocking {
        database.draftTransactionDao().insert(
            DraftTransactionEntity(
                draftId = "sms-different-amount",
                sourceType = "SMS",
                transactionReference = "UTR123",
                transactionDate = 1_735_689_600_000L,
                amountPaise = 12_501L,
                direction = "DEBIT",
                narration = "UPI Grocery Store",
                status = "POSTED",
                postedVoucherId = "VOUCHER-1",
                eventKind = "ACTUAL_DEBIT"
            )
        )

        val result = service.importPreview(database, "statement.csv", "BANK-1", preview())

        assertEquals(0, result.possibleDuplicateCount)
    }

    @Test
    fun importPreview_flagsStatementMatchingExistingManualVoucherReference() = runBlocking {
        database.voucherDao().insert(
            VoucherEntity(
                voucherId = "manual-voucher",
                voucherNumber = "MANUAL-001",
                voucherType = "PAYMENT",
                voucherDate = 1_735_689_600_000L,
                narration = "Manual bank payment",
                externalReference = "UTR123"
            )
        )

        val result = service.importPreview(database, "statement.csv", "BANK-1", preview())
        val rows = database.bankStatementTransactionDao().getByBatch(result.batchId)

        assertEquals(1, result.possibleDuplicateCount)
        assertEquals("POSSIBLE_DUPLICATE", rows.single { it.sourceRowNumber == 2 }.status)
        assertEquals("IMPORTED", rows.single { it.sourceRowNumber == 3 }.status)
    }

    @Test
    fun importPreview_autoMatchesStatementRowToExistingVoucherWhenAllMovementFieldsAgree() = runBlocking {
        database.voucherDao().insert(
            VoucherEntity(
                voucherId = "posted-voucher",
                voucherNumber = "PAY-POSTED-001",
                voucherType = "PAYMENT",
                voucherDate = 1_735_689_600_000L,
                narration = "Existing UPI payment",
                externalReference = "UTR123"
            )
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = "posted-entry",
                voucherId = "posted-voucher",
                postingDate = 1_735_689_600_000L
            )
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("expense-line", "posted-entry", "EXPENSE-1", 12_500L, 0L),
                JournalLineEntity("bank-line", "posted-entry", "BANK-1", 0L, 12_500L)
            )
        )

        val result = service.importPreview(database, "statement.csv", "BANK-1", preview())
        val rows = database.bankStatementTransactionDao().getByBatch(result.batchId)
        val linked = rows.single { it.sourceRowNumber == 2 }

        assertEquals(0, result.possibleDuplicateCount)
        assertEquals("MATCHED", linked.status)
        assertEquals("posted-entry", linked.matchedJournalEntryId)
        assertEquals("IMPORTED", rows.single { it.sourceRowNumber == 3 }.status)
    }

    @Test
    fun importPreview_rejectsPreviewWithInvalidRows() = runBlocking {
        val invalidPreview = BankStatementPreview(
            listOf(
                BankStatementPreviewRow(
                    sourceRowNumber = 2,
                    transactionDate = null,
                    narration = "Invalid",
                    direction = null,
                    amountPaise = null,
                    reference = null,
                    balancePaise = null,
                    error = "Invalid date"
                )
            )
        )

        val failure = runCatching {
            service.importPreview(database, "statement.csv", "BANK-1", invalidPreview)
        }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
        assertEquals(0, database.bankStatementTransactionDao().getAllSnapshot().size)
    }
}
