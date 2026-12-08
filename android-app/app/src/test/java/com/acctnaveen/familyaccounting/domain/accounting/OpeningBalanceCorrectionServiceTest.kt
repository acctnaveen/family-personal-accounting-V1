package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.repository.*

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpeningBalanceCorrectionServiceTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var service: OpeningBalanceCorrectionService

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        service = OpeningBalanceCorrectionService { database }

        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "bank",
                ledgerCode = "1010",
                ledgerName = "Savings Bank",
                accountType = "ASSET"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "opening-equity",
                ledgerCode = "3001",
                ledgerName = "Opening Balance Equity",
                accountType = "EQUITY"
            )
        )
        insertOriginalOpeningBalance()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun previewShowsOriginalAndCorrectedBalancedTotals() = runBlocking {
        val preview = service.preview(
            context = context,
            originalVoucherId = "opening-original",
            correctedLines = correctedLines(15_000L)
        )

        assertTrue(preview.message, preview.success)
        assertEquals("OB-2026-00001", preview.originalVoucherNumber)
        assertEquals(10_000L, preview.oldDebitPaise)
        assertEquals(10_000L, preview.oldCreditPaise)
        assertEquals(15_000L, preview.newDebitPaise)
        assertEquals(15_000L, preview.newCreditPaise)
        assertEquals(5_000L, preview.debitChangePaise)
        assertEquals(5_000L, preview.creditChangePaise)
        assertEquals(1, database.voucherDao().getAll().size)
    }

    @Test
    fun correctionRetainsOriginalAndAtomicallyPostsReversalAndReplacement() = runBlocking {
        val originalLinesBefore = database.journalLineDao()
            .getByEntryIds(listOf("opening-original-entry"))

        val result = service.correct(
            context = context,
            originalVoucherId = "opening-original",
            correctedNarration = "Corrected bank opening balance",
            correctedLines = correctedLines(15_000L),
            correctionDate = 1_800_000_000_000L
        )

        assertTrue(result.message, result.success)
        val vouchers = database.voucherDao().getAll()
        assertEquals(3, vouchers.size)
        val original = vouchers.single { it.voucherId == "opening-original" }
        val reversal = vouchers.single { it.voucherType == "REVERSAL" }
        val replacement = vouchers.single {
            it.voucherType == "OPENING_BALANCE" && it.voucherId != "opening-original"
        }

        assertEquals("OB-2026-00001", original.voucherNumber)
        assertEquals("Original opening balance", original.narration)
        assertTrue(replacement.narration.contains("Corrected bank opening balance"))

        val reversalEntry = database.journalEntryDao()
            .getByVoucherId(reversal.voucherId).single()
        val replacementEntry = database.journalEntryDao()
            .getByVoucherId(replacement.voucherId).single()
        assertEquals("opening-original", reversalEntry.reversalOfVoucherId)
        assertEquals("opening-original", replacementEntry.correctsVoucherId)

        // Original posted history is preserved byte-for-byte at journal-line level.
        assertEquals(
            originalLinesBefore,
            database.journalLineDao().getByEntryIds(listOf("opening-original-entry"))
        )

        // Original + reversal + replacement leaves only the corrected opening balance.
        val allEntries = database.journalEntryDao().getAll()
        val allLines = database.journalLineDao().getByEntryIds(allEntries.map { it.entryId })
        val bankNet = allLines.filter { it.ledgerId == "bank" }
            .sumOf { it.debitAmountPaise - it.creditAmountPaise }
        val equityNet = allLines.filter { it.ledgerId == "opening-equity" }
            .sumOf { it.creditAmountPaise - it.debitAmountPaise }
        assertEquals(15_000L, bankNet)
        assertEquals(15_000L, equityNet)
        assertEquals(3, allEntries.size)
    }

    @Test
    fun repeatedCorrectionOfSameOriginalIsRejectedWithoutAddingMoreVouchers() = runBlocking {
        val first = service.correct(
            context, "opening-original", "First correction",
            correctedLines(15_000L), 1_800_000_000_000L
        )
        assertTrue(first.message, first.success)

        val second = service.correct(
            context, "opening-original", "Duplicate correction",
            correctedLines(20_000L), 1_800_000_100_000L
        )

        assertFalse(second.success)
        assertTrue(second.message.contains("already been corrected"))
        assertEquals(3, database.voucherDao().getAll().size)
        assertEquals(3, database.journalEntryDao().getAll().size)
    }

    @Test
    fun concurrentCorrectionsOfSameOpeningBalanceCommitOnlyOneCorrectionPair() = runBlocking {
        val results = coroutineScope {
            listOf(
                async(Dispatchers.IO) {
                    service.correct(
                        context, "opening-original", "Concurrent correction A",
                        correctedLines(15_000L), 1_800_000_000_000L
                    )
                },
                async(Dispatchers.IO) {
                    service.correct(
                        context, "opening-original", "Concurrent correction B",
                        correctedLines(20_000L), 1_800_000_100_000L
                    )
                }
            ).awaitAll()
        }

        assertEquals(1, results.count { it.success })
        assertEquals(1, results.count { !it.success })
        assertEquals(3, database.voucherDao().getAll().size)
        assertEquals(3, database.journalEntryDao().getAll().size)
        val replacement = database.journalEntryDao().getAll()
            .single { it.correctsVoucherId == "opening-original" }
        val lines = database.journalLineDao().getByEntryIds(listOf(replacement.entryId))
        val debitTotal = lines.sumOf { it.debitAmountPaise }
        val creditTotal = lines.sumOf { it.creditAmountPaise }
        assertTrue(debitTotal == 15_000L || debitTotal == 20_000L)
        assertEquals(debitTotal, creditTotal)
    }

    @Test
    fun previewRejectsExpenseLedgerForOpeningBalance() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "expense",
                ledgerCode = "5010",
                ledgerName = "Groceries",
                accountType = "EXPENSE"
            )
        )
        val invalid = listOf(
            JournalLineEntity("bad-expense", "preview", "expense", 15_000L, 0L),
            JournalLineEntity("bad-equity", "preview", "opening-equity", 0L, 15_000L)
        )

        val preview = service.preview(context, "opening-original", invalid)

        assertFalse(preview.success)
        assertTrue(preview.message.contains("Asset, Liability or Equity"))
        assertEquals(1, database.voucherDao().getAll().size)
        assertEquals(1, database.journalEntryDao().getAll().size)
    }

    private suspend fun insertOriginalOpeningBalance() {
        database.voucherDao().insert(
            VoucherEntity(
                voucherId = "opening-original",
                voucherNumber = "OB-2026-00001",
                voucherType = "OPENING_BALANCE",
                voucherDate = 1_700_000_000_000L,
                narration = "Original opening balance"
            )
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = "opening-original-entry",
                voucherId = "opening-original",
                postingDate = 1_700_000_000_000L
            )
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity(
                    "opening-bank-line", "opening-original-entry",
                    "bank", 10_000L, 0L
                ),
                JournalLineEntity(
                    "opening-equity-line", "opening-original-entry",
                    "opening-equity", 0L, 10_000L
                )
            )
        )
    }

    private fun correctedLines(amountPaise: Long) = listOf(
        JournalLineEntity(
            "preview-bank", "preview-entry", "bank", amountPaise, 0L
        ),
        JournalLineEntity(
            "preview-equity", "preview-entry", "opening-equity", 0L, amountPaise
        )
    )
}
