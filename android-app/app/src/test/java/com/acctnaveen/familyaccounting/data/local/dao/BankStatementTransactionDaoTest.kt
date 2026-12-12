package com.acctnaveen.familyaccounting.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BankStatementTransactionDaoTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: BankStatementTransactionDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.bankStatementTransactionDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun unmatchedTotalsIncludeOnlyImportedRowsForSelectedBankThroughStatementDate() = runBlocking {
        dao.insertAll(
            listOf(
                row("credit-1", "BANK-1", 100L, "CREDIT", 12_500L),
                row("credit-2", "BANK-1", 200L, "CREDIT", 7_500L),
                row("debit-1", "BANK-1", 150L, "DEBIT", 3_000L),
                row("future", "BANK-1", 301L, "CREDIT", 99_000L),
                row("matched", "BANK-1", 120L, "DEBIT", 80_000L, status = "MATCHED"),
                row("possible-duplicate", "BANK-1", 130L, "CREDIT", 60_000L, status = "POSSIBLE_DUPLICATE"),
                row("ignored", "BANK-1", 140L, "DEBIT", 40_000L, status = "IGNORED"),
                row("other-bank", "BANK-2", 110L, "CREDIT", 55_000L)
            )
        )

        val totals = dao.getUnmatchedTotalsThroughDate(
            ledgerId = "BANK-1",
            statementDate = 300L
        )

        assertEquals(20_000L, totals.unmatchedDepositPaise)
        assertEquals(3_000L, totals.unmatchedWithdrawalPaise)
        assertEquals(2, totals.unmatchedDepositCount)
        assertEquals(1, totals.unmatchedWithdrawalCount)
    }

    @Test
    fun conditionalAutoMatchPreventsReusingStatementRowsOrJournalEntries() = runBlocking {
        dao.insertAll(
            listOf(
                row("row-1", "BANK-1", 100L, "DEBIT", 5_000L),
                row("row-2", "BANK-1", 110L, "CREDIT", 5_000L)
            )
        )

        assertEquals(1, dao.markMatchedIfUnmatched("row-1", "BANK-1", "ENTRY-1"))
        assertEquals(0, dao.markMatchedIfUnmatched("row-2", "BANK-1", "ENTRY-1"))
        assertEquals(1, dao.markMatchedIfUnmatched("row-2", "BANK-1", "ENTRY-2"))
        assertEquals(0, dao.markMatchedIfUnmatched("row-1", "BANK-1", "ENTRY-3"))

        val rows = dao.getByBankLedgerSnapshot("BANK-1").associateBy { it.statementRowId }
        assertEquals("ENTRY-1", rows.getValue("row-1").matchedJournalEntryId)
        assertEquals("ENTRY-2", rows.getValue("row-2").matchedJournalEntryId)
        assertEquals("MATCHED", rows.getValue("row-1").status)
        assertEquals("MATCHED", rows.getValue("row-2").status)
    }

    @Test
    fun unmatchedTotalsAreZeroWhenNoImportedRowsExist() = runBlocking {
        dao.insert(
            row("already-matched", "BANK-1", 100L, "CREDIT", 10_000L, status = "MATCHED")
        )

        val totals = dao.getUnmatchedTotalsThroughDate(
            ledgerId = "BANK-1",
            statementDate = 200L
        )

        assertEquals(0L, totals.unmatchedDepositPaise)
        assertEquals(0L, totals.unmatchedWithdrawalPaise)
        assertEquals(0, totals.unmatchedDepositCount)
        assertEquals(0, totals.unmatchedWithdrawalCount)
    }

    private fun row(
        id: String,
        bankLedgerId: String,
        date: Long,
        direction: String,
        amountPaise: Long,
        status: String = "IMPORTED"
    ) = BankStatementTransactionEntity(
        statementRowId = id,
        importBatchId = "BATCH-$id",
        sourceFileName = "statement.csv",
        bankLedgerId = bankLedgerId,
        transactionDate = date,
        narration = "Test $id",
        direction = direction,
        amountPaise = amountPaise,
        sourceRowNumber = 2,
        sourceFingerprint = "FP-$id",
        status = status,
        matchedJournalEntryId = if (status == "MATCHED") "ENTRY-$id" else null
    )
}
