package com.acctnaveen.familyaccounting.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class JournalEntryDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var entryDao: JournalEntryDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        entryDao = database.journalEntryDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun getByBankLedgerAndDateRange_excludesEntriesAlreadyMatchedToStatementRows() = runBlocking {
        val date = 1_735_689_600_000L
        database.voucherDao().insert(
            VoucherEntity("V-1", "PV-001", "PAYMENT", date, "Payment")
        )
        database.voucherDao().insert(
            VoucherEntity("V-2", "PV-002", "PAYMENT", date, "Payment")
        )
        entryDao.insert(JournalEntryEntity("ENTRY-MATCHED", "V-1", date))
        entryDao.insert(JournalEntryEntity("ENTRY-AVAILABLE", "V-2", date))
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("L-1", "ENTRY-MATCHED", "BANK", 0L, 50000L),
                JournalLineEntity("L-2", "ENTRY-AVAILABLE", "BANK", 0L, 50000L)
            )
        )
        database.bankStatementTransactionDao().insert(
            BankStatementTransactionEntity(
                statementRowId = "ROW-MATCHED",
                importBatchId = "BATCH-1",
                sourceFileName = "statement.csv",
                bankLedgerId = "BANK",
                transactionDate = date,
                narration = "Already reconciled",
                direction = "DEBIT",
                amountPaise = 50000L,
                sourceRowNumber = 2,
                sourceFingerprint = "FP-1",
                status = "MATCHED",
                matchedJournalEntryId = "ENTRY-MATCHED"
            )
        )

        val result = entryDao.getByBankLedgerAndDateRange(
            bankLedgerId = "BANK",
            startDate = date - 86_400_000L,
            endDate = date + 86_400_000L
        )

        assertEquals(listOf("ENTRY-AVAILABLE"), result.map { it.entryId })
    }
}
