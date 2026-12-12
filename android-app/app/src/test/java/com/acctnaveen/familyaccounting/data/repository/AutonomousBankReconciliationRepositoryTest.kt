package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AutonomousBankReconciliationRepositoryTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()

        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "bank",
                ledgerCode = "BANK-1",
                ledgerName = "Test Bank",
                accountType = "ASSET",
                accountSubType = "BANK",
                normalBalance = "DEBIT"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "expense",
                ledgerCode = "EXP-1",
                ledgerName = "Test Expense",
                accountType = "EXPENSE"
            )
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun exactReferenceAmountDirectionAndBalancedGl_areMatchedTransactionally() = runBlocking {
        insertPostedPayment("entry-1", "voucher-1", "UTR 123456", 5_000L)
        insertStatement("row-1", "UTR123456", 5_000L)

        val outcome = repository().matchExactReferences("bank")

        assertEquals(1, outcome.matchedCount)
        assertEquals(0, outcome.manualReviewCount)
        val row = database.bankStatementTransactionDao().getById("row-1")!!
        assertEquals("MATCHED", row.status)
        assertEquals("entry-1", row.matchedJournalEntryId)
        // Auto-reconciliation links evidence only; it never creates another voucher.
        assertEquals(1, database.voucherDao().getAll().size)
        assertEquals(1, database.journalEntryDao().getAll().size)
    }

    @Test
    fun twoPostedEntriesForSameExactReference_remainAmbiguous() = runBlocking {
        insertPostedPayment("entry-1", "voucher-1", "UTR 123456", 5_000L)
        insertPostedPayment("entry-2", "voucher-2", "utr123456", 5_000L)
        insertStatement("row-1", "UTR123456", 5_000L)

        val outcome = repository().matchExactReferences("bank")

        assertEquals(0, outcome.matchedCount)
        assertEquals(1, outcome.ambiguousCount)
        assertEquals("IMPORTED", database.bankStatementTransactionDao().getById("row-1")!!.status)
    }

    @Test
    fun amountMismatch_isNotAutomaticallyMatched() = runBlocking {
        insertPostedPayment("entry-1", "voucher-1", "UTR123456", 5_100L)
        insertStatement("row-1", "UTR123456", 5_000L)

        val outcome = repository().matchExactReferences("bank")

        assertEquals(0, outcome.matchedCount)
        assertEquals(1, outcome.manualReviewCount)
        assertEquals("IMPORTED", database.bankStatementTransactionDao().getById("row-1")!!.status)
    }

    @Test
    fun openingBalanceEntryIsNeverMatchedToAnExternalStatementMovement() = runBlocking {
        insertPostedPayment(
            "entry-opening",
            "voucher-opening",
            "UTR123456",
            5_000L,
            sourceType = "OPENING_BALANCE"
        )
        insertStatement("row-1", "UTR123456", 5_000L)

        val outcome = repository().matchExactReferences("bank")

        assertEquals(0, outcome.matchedCount)
        assertEquals("IMPORTED", database.bankStatementTransactionDao().getById("row-1")!!.status)
    }

    @Test
    fun twoStatementRowsCannotConsumeTheSamePostedBankMovement() = runBlocking {
        insertPostedPayment("entry-1", "voucher-1", "UTR123456", 5_000L)
        insertStatement("row-1", "UTR123456", 5_000L)
        insertStatement("row-2", "UTR123456", 5_000L)

        val outcome = repository().matchExactReferences("bank")

        assertEquals(0, outcome.matchedCount)
        assertEquals(1, outcome.conflictingEntryCount)
        assertTrue(
            database.bankStatementTransactionDao().getByBankLedgerSnapshot("bank")
                .all { it.status == "IMPORTED" && it.matchedJournalEntryId == null }
        )
    }

    private fun repository() = AutonomousBankReconciliationRepository(context, database)

    private suspend fun insertPostedPayment(
        entryId: String,
        voucherId: String,
        reference: String,
        bankCreditPaise: Long,
        sourceType: String = "VOUCHER"
    ) {
        database.voucherDao().insert(
            VoucherEntity(
                voucherId = voucherId,
                voucherNumber = "PV-$voucherId",
                voucherType = "PAYMENT",
                voucherDate = POSTING_DATE,
                narration = "Test bank payment",
                externalReference = reference
            )
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = entryId,
                voucherId = voucherId,
                postingDate = POSTING_DATE,
                financialYearId = "FY-2026",
                sourceType = sourceType
            )
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity(
                    lineId = "$entryId-expense",
                    entryId = entryId,
                    ledgerId = "expense",
                    debitAmountPaise = bankCreditPaise,
                    creditAmountPaise = 0L
                ),
                JournalLineEntity(
                    lineId = "$entryId-bank",
                    entryId = entryId,
                    ledgerId = "bank",
                    debitAmountPaise = 0L,
                    creditAmountPaise = bankCreditPaise
                )
            )
        )
    }

    private suspend fun insertStatement(
        rowId: String,
        reference: String,
        amountPaise: Long
    ) {
        database.bankStatementTransactionDao().insert(
            BankStatementTransactionEntity(
                statementRowId = rowId,
                importBatchId = "batch-$rowId",
                sourceFileName = "statement.csv",
                bankLedgerId = "bank",
                transactionDate = POSTING_DATE,
                narration = "Test UPI payment",
                direction = "DEBIT",
                amountPaise = amountPaise,
                transactionReference = reference,
                sourceRowNumber = 2,
                sourceFingerprint = "fingerprint-$rowId"
            )
        )
    }

    private companion object {
        const val POSTING_DATE = 1_800_000_000_000L
    }
}
