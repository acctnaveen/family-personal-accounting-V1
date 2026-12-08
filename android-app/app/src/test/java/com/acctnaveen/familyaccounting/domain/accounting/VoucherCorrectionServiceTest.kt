package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.repository.*

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardPaymentAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardStatementEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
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
class VoucherCorrectionServiceTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var service: VoucherCorrectionService

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        service = VoucherCorrectionService { database }

        database.ledgerDao().insert(
            LedgerEntity(ledgerId = "bank", ledgerCode = "1010", ledgerName = "Savings Bank", accountType = "ASSET")
        )
        database.ledgerDao().insert(
            LedgerEntity(ledgerId = "expense", ledgerCode = "5010", ledgerName = "Groceries", accountType = "EXPENSE")
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun correctionAtomicallyReversesOriginalAndPostsReplacement() = runBlocking {
        insertOriginalVoucher()
        database.draftTransactionDao().insert(
            DraftTransactionEntity(
                draftId = "sms-source",
                sourceType = "SMS",
                sourceFingerprint = "sms-fingerprint",
                transactionDate = 1_700_000_000_000L,
                amountPaise = 15_000L,
                direction = "DEBIT",
                narration = "Original SMS evidence",
                status = "POSTED",
                postedVoucherId = "original"
            )
        )
        database.expenseAllocationDao().insert(
            ExpenseAllocationEntity("family-allocation", "original", "member", 15_000L)
        )
        database.creditCardStatementDao().insertStatement(
            CreditCardStatementEntity("card-statement", "card-ledger", 1_700_000_000_000L, 1_710_000_000_000L, 15_000L)
        )
        database.creditCardStatementDao().insertAllocation(
            CreditCardPaymentAllocationEntity("card-allocation", "card-statement", "original", 15_000L)
        )
        database.bankStatementTransactionDao().insert(
            BankStatementTransactionEntity(
                statementRowId = "statement-source",
                importBatchId = "statement-batch",
                sourceFileName = "bank.csv",
                bankLedgerId = "bank",
                transactionDate = 1_700_000_000_000L,
                narration = "Original bank debit",
                direction = "DEBIT",
                amountPaise = 15_000L,
                transactionReference = "UTR-123456",
                sourceRowNumber = 2,
                sourceFingerprint = "bank-fingerprint",
                status = "MATCHED",
                matchedJournalEntryId = "original-entry"
            )
        )

        val correctedLines = listOf(
            JournalLineEntity("new-bank", "preview", "bank", 0L, 17_000L),
            JournalLineEntity("new-expense", "preview", "expense", 17_000L, 0L)
        )
        val result = service.correctVoucher(
            context = context,
            originalVoucherId = "original",
            correctedNarration = "Corrected grocery purchase",
            correctedLines = correctedLines,
            correctionDate = 1_800_000_000_000L,
            correctedVoucherDate = 1_690_000_000_000L
        )

        assertTrue(result.message, result.success)
        assertEquals(3, database.voucherDao().getAll().size)
        assertEquals("PAYMENT", database.voucherDao().getById("original")?.voucherType)
        val replacement = database.voucherDao().getAll().single {
            it.voucherId != "original" && it.voucherType == "PAYMENT"
        }
        assertTrue(replacement.narration.contains("Corrected grocery purchase"))
        assertEquals(replacement.voucherId, database.draftTransactionDao().getById("sms-source")?.postedVoucherId)
        assertEquals("POSTED", database.draftTransactionDao().getById("sms-source")?.status)
        assertEquals(replacement.voucherId, database.expenseAllocationDao().getAll().single().voucherId)
        assertTrue(database.expenseAllocationDao().getAll().single().isActive)
        val cardAllocation = database.creditCardStatementDao().getAllAllocations().single()
        assertEquals(replacement.voucherId, cardAllocation.voucherId)
        assertTrue(cardAllocation.isActive)
        val bankStatementRow = database.bankStatementTransactionDao().getById("statement-source")!!
        assertEquals("IMPORTED", bankStatementRow.status)
        assertNull(bankStatementRow.matchedJournalEntryId)
        assertEquals(1_690_000_000_000L, replacement.voucherDate)
        assertEquals(1_700_000_000_000L, database.voucherDao().getById("original")?.voucherDate)
        val replacementEntry = database.journalEntryDao().getByVoucherId(replacement.voucherId).single()
        val reversal = database.voucherDao().getAll().single { it.voucherType == "REVERSAL" }
        val reversalEntry = database.journalEntryDao().getByVoucherId(reversal.voucherId).single()
        assertEquals(1_699_000_000_000L, reversal.voucherDate)
        assertEquals(1_699_000_000_000L, reversalEntry.postingDate)
        assertEquals(1_690_000_000_000L, replacementEntry.postingDate)
        assertEquals("FY-2023", reversalEntry.financialYearId)
        assertEquals("FY-2023", replacementEntry.financialYearId)
        assertEquals(1L, reversalEntry.postingSequence)
        assertEquals(2L, replacementEntry.postingSequence)
        assertEquals("UTR-123456", replacement.externalReference)
        assertEquals("INV-ORIGINAL", replacement.referenceNumber)
        assertEquals(null, database.voucherDao().getById("original")?.externalReference)
        assertEquals("ACCOUNTING_SINGLE", replacement.voucherMode)
        assertEquals("Family Ledger", replacement.bookName)
        assertEquals("Naveen", replacement.preparedBy)
        val replacementLines = database.journalLineDao().getByEntryIds(listOf(replacementEntry.entryId))
        assertEquals(17_000L, replacementLines.sumOf { it.debitAmountPaise })
        assertEquals(17_000L, replacementLines.sumOf { it.creditAmountPaise })

        val reversalLines = database.journalLineDao().getByEntryIds(listOf(reversalEntry.entryId))
        assertEquals(15_000L, reversalLines.sumOf { it.debitAmountPaise })
        assertEquals(15_000L, reversalLines.sumOf { it.creditAmountPaise })
        assertEquals(3, database.journalEntryDao().getAll().size)
    }

    @Test
    fun unbalancedReplacementIsRejectedWithoutReversingOriginal() = runBlocking {
        insertOriginalVoucher()
        val result = service.correctVoucher(
            context = context,
            originalVoucherId = "original",
            correctedNarration = "Invalid replacement",
            correctedLines = listOf(
                JournalLineEntity("new-bank", "preview", "bank", 0L, 17_000L),
                JournalLineEntity("new-expense", "preview", "expense", 16_000L, 0L)
            ),
            correctionDate = 1_800_000_000_000L
        )

        assertFalse(result.success)
        assertEquals(1, database.voucherDao().getAll().size)
        assertEquals(1, database.journalEntryDao().getAll().size)
        assertEquals(2, database.journalLineDao().getAll().size)
    }

    @Test
    fun systemYearEndCloseCannotUseGeneralVoucherCorrection() = runBlocking {
        insertOriginalVoucher(type = "YEAR_END_CLOSE")
        val result = service.correctVoucher(
            context = context,
            originalVoucherId = "original",
            correctedNarration = "Manual year-end close correction",
            correctedLines = listOf(
                JournalLineEntity("new-bank", "preview", "bank", 0L, 15_000L),
                JournalLineEntity("new-expense", "preview", "expense", 15_000L, 0L)
            ),
            correctionDate = 1_800_000_000_000L
        )

        assertFalse(result.success)
        assertTrue(result.message.contains("system-generated"))
        assertEquals(1, database.voucherDao().getAll().size)
    }

    @Test
    fun openingBalanceCannotUseGeneralVoucherCorrection() = runBlocking {
        insertOriginalVoucher(type = "OPENING_BALANCE")
        val result = service.correctVoucher(
            context = context,
            originalVoucherId = "original",
            correctedNarration = "Opening correction",
            correctedLines = listOf(
                JournalLineEntity("new-bank", "preview", "bank", 0L, 15_000L),
                JournalLineEntity("new-expense", "preview", "expense", 15_000L, 0L)
            ),
            correctionDate = 1_800_000_000_000L
        )

        assertFalse(result.success)
        assertTrue(result.message.contains("opening-balance"))
        assertEquals(1, database.voucherDao().getAll().size)
    }

    private suspend fun insertOriginalVoucher(type: String = "PAYMENT") {
        database.voucherDao().insert(
            VoucherEntity(
                voucherId = "original",
                voucherNumber = "PV-2026-00001",
                voucherType = type,
                voucherDate = 1_700_000_000_000L,
                narration = "Original grocery purchase",
                externalReference = "UTR-123456",
                referenceNumber = "INV-ORIGINAL",
                voucherMode = "ACCOUNTING_SINGLE",
                bookName = "Family Ledger",
                preparedBy = "Naveen"
            )
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = "original-entry",
                voucherId = "original",
                // GL posting date is authoritative for historical balances.
                postingDate = 1_699_000_000_000L
            )
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("bank-line", "original-entry", "bank", 0L, 15_000L),
                JournalLineEntity("expense-line", "original-entry", "expense", 15_000L, 0L)
            )
        )
    }
}
