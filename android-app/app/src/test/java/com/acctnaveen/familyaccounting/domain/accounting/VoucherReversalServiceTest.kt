package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.repository.*

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VoucherReversalServiceTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var service: VoucherReversalService

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        service = VoucherReversalService { database }

        database.ledgerDao().insert(
            LedgerEntity(ledgerId = "bank", ledgerCode = "BANK1", ledgerName = "Bank", accountType = "ASSET")
        )
        database.ledgerDao().insert(
            LedgerEntity(ledgerId = "expense", ledgerCode = "EXP1", ledgerName = "Expense", accountType = "EXPENSE")
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun reverseVoucher_postsOppositeBalancedLinesAndRetainsOriginal() = runBlocking {
        insertOriginalVoucher()

        val result = service.reverseVoucher(context, "original", 1_800_000_000_000L)

        assertTrue(result.message, result.success)
        assertNotNull(result.reversalVoucherId)
        assertEquals(2, database.voucherDao().getAll().size)
        assertEquals(2, database.journalEntryDao().getAll().size)
        val reversalEntry = database.journalEntryDao()
            .getByVoucherId(result.reversalVoucherId!!)
            .single()
        assertEquals("FY-2026", reversalEntry.financialYearId)
        assertEquals(1L, reversalEntry.postingSequence)
        val reversalLines = database.journalLineDao().getByEntryIds(listOf(reversalEntry.entryId))
        assertEquals(15_000L, reversalLines.sumOf { it.debitAmountPaise })
        assertEquals(15_000L, reversalLines.sumOf { it.creditAmountPaise })
        assertEquals(15_000L, reversalLines.single { it.ledgerId == "bank" }.debitAmountPaise)
        assertEquals(15_000L, reversalLines.single { it.ledgerId == "expense" }.creditAmountPaise)
        assertEquals("PAYMENT", database.voucherDao().getById("original")?.voucherType)
    }

    @Test
    fun reversalDeactivatesAllocationsUnmatchesBankRowsAndMarksSmsEvidenceReversed() = runBlocking {
        insertOriginalVoucher()
        database.expenseAllocationDao().insert(
            ExpenseAllocationEntity("allocation", "original", "member", 15_000L)
        )
        database.draftTransactionDao().insert(
            DraftTransactionEntity(
                draftId = "sms-original",
                sourceType = "SMS",
                transactionDate = 1_700_000_000_000L,
                amountPaise = 15_000L,
                direction = "DEBIT",
                narration = "Original SMS evidence",
                status = "POSTED",
                postedVoucherId = "original"
            )
        )
        database.bankStatementTransactionDao().insert(
            BankStatementTransactionEntity(
                statementRowId = "statement-row",
                importBatchId = "batch",
                sourceFileName = "statement.csv",
                bankLedgerId = "bank",
                transactionDate = 1_700_000_000_000L,
                narration = "Bank debit",
                direction = "DEBIT",
                amountPaise = 15_000L,
                sourceRowNumber = 2,
                sourceFingerprint = "fingerprint",
                status = "MATCHED",
                matchedJournalEntryId = "original-entry"
            )
        )

        val result = service.reverseVoucher(context, "original", 1_800_000_000_000L)

        assertTrue(result.message, result.success)
        val allocation = database.expenseAllocationDao().getAllIncludingInactive().single()
        assertFalse(allocation.isActive)
        assertNotNull(allocation.removedAt)
        val draft = database.draftTransactionDao().getById("sms-original")!!
        assertEquals("REVERSED", draft.status)
        assertEquals("original", draft.postedVoucherId)
        val statementRow = database.bankStatementTransactionDao().getById("statement-row")!!
        assertEquals("IMPORTED", statementRow.status)
        assertEquals(null, statementRow.matchedJournalEntryId)
    }

    @Test
    fun reversalRecalculatesLinkedLoanOutstandingFromPostedLedgerBalance() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity("loan-receivable", "1121", "Friend Loan", "ASSET")
        )
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "loan-account",
                partyName = "Friend",
                loanDirection = "GIVEN",
                principalPaise = 15_000L,
                outstandingPaise = 15_000L,
                startDate = 1_700_000_000_000L,
                linkedLedgerId = "loan-receivable"
            )
        )
        database.voucherDao().insert(
            VoucherEntity("loan-voucher", "PV-LOAN-1", "PAYMENT", 1_700_000_000_000L, "Loan given")
        )
        database.journalEntryDao().insert(
            JournalEntryEntity("loan-entry", "loan-voucher", 1_700_000_000_000L)
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("loan-dr", "loan-entry", "loan-receivable", 15_000L, 0L),
                JournalLineEntity("loan-cr", "loan-entry", "bank", 0L, 15_000L)
            )
        )

        val result = service.reverseVoucher(context, "loan-voucher", 1_800_000_000_000L)

        assertTrue(result.message, result.success)
        val loan = database.personalLoanAccountDao().getById("loan-account")!!
        assertEquals(0L, loan.outstandingPaise)
        assertEquals("SETTLED", loan.status)
    }

    @Test
    fun reversingSameVoucherTwice_isRejectedWithoutExtraEntries() = runBlocking {
        insertOriginalVoucher()

        val first = service.reverseVoucher(context, "original", 1_800_000_000_000L)
        val second = service.reverseVoucher(context, "original", 1_800_000_000_100L)

        assertTrue(first.success)
        assertFalse(second.success)
        assertTrue(second.message.contains("already been reversed"))
        assertEquals(2, database.voucherDao().getAll().size)
        assertEquals(2, database.journalEntryDao().getAll().size)
    }

    @Test
    fun openingBalanceVoucherCannotBeReversed() = runBlocking {
        insertOriginalVoucher(type = "OPENING_BALANCE")

        val result = service.reverseVoucher(context, "original", 1_800_000_000_000L)

        assertFalse(result.success)
        assertTrue(result.message.contains("Opening balances cannot be reversed"))
        assertEquals(1, database.voucherDao().getAll().size)
        assertEquals(1, database.journalEntryDao().getAll().size)
    }

    @Test
    fun systemYearEndCloseCannotBeReversedManually() = runBlocking {
        insertOriginalVoucher(type = "YEAR_END_CLOSE")

        val result = service.reverseVoucher(context, "original", 1_800_000_000_000L)

        assertFalse(result.success)
        assertTrue(result.message.contains("system-generated"))
        assertEquals(1, database.voucherDao().getAll().size)
        assertEquals(1, database.journalEntryDao().getAll().size)
    }

    @Test
    fun reversalIntoClosedFinancialYearIsRejectedWithoutPosting() = runBlocking {
        insertOriginalVoucher()
        val closedYear = FinancialYearResolver.entityFor(
            FinancialYearCalculator.forStartYear(2026)
        ).copy(status = "CLOSED")
        database.financialYearDao().insert(closedYear)

        val result = service.reverseVoucher(context, "original", 1_800_000_000_000L)

        assertFalse(result.success)
        assertTrue(result.message.contains("financial year is closed"))
        assertEquals(1, database.voucherDao().getAll().size)
        assertEquals(1, database.journalEntryDao().getAll().size)
    }

    private suspend fun insertOriginalVoucher(type: String = "PAYMENT") {
        database.voucherDao().insert(
            VoucherEntity(
                voucherId = "original",
                voucherNumber = "PV-2026-00001",
                voucherType = type,
                voucherDate = 1_700_000_000_000L,
                narration = "Test payment"
            )
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = "original-entry",
                voucherId = "original",
                postingDate = 1_700_000_000_000L
            )
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity(
                    lineId = "bank-line",
                    entryId = "original-entry",
                    ledgerId = "bank",
                    debitAmountPaise = 0L,
                    creditAmountPaise = 15_000L
                ),
                JournalLineEntity(
                    lineId = "expense-line",
                    entryId = "original-entry",
                    ledgerId = "expense",
                    debitAmountPaise = 15_000L,
                    creditAmountPaise = 0L
                )
            )
        )
    }
}
