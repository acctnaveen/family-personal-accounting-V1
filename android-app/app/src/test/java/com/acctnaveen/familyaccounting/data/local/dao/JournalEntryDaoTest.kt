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
    fun getOpeningBalanceVoucherIdsForLedgerReturnsOnlyBatchesContainingThatLedger() = runBlocking {
        val date = 1_735_689_600_000L
        database.voucherDao().insert(
            VoucherEntity("V-OPEN-1", "OB-001", "OPENING_BALANCE", date, "Opening bank")
        )
        database.voucherDao().insert(
            VoucherEntity("V-OPEN-2", "OB-002", "OPENING_BALANCE", date + 100L, "Opening cash")
        )
        database.voucherDao().insert(
            VoucherEntity("V-JOURNAL", "JV-001", "JOURNAL", date + 200L, "Normal journal")
        )
        entryDao.insert(JournalEntryEntity("E-OPEN-1", "V-OPEN-1", date, sourceType = "OPENING_BALANCE"))
        entryDao.insert(JournalEntryEntity("E-OPEN-2", "V-OPEN-2", date + 100L, sourceType = "OPENING_BALANCE"))
        entryDao.insert(JournalEntryEntity("E-JOURNAL", "V-JOURNAL", date + 200L))
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("L-OPEN-BANK", "E-OPEN-1", "BANK", 10_000L, 0L),
                JournalLineEntity("L-OPEN-CAPITAL-1", "E-OPEN-1", "CAPITAL", 0L, 10_000L),
                JournalLineEntity("L-OPEN-CASH", "E-OPEN-2", "CASH", 20_000L, 0L),
                JournalLineEntity("L-OPEN-CAPITAL-2", "E-OPEN-2", "CAPITAL", 0L, 20_000L),
                JournalLineEntity("L-JOURNAL-BANK", "E-JOURNAL", "BANK", 5_000L, 0L),
                JournalLineEntity("L-JOURNAL-INCOME", "E-JOURNAL", "INCOME", 0L, 5_000L)
            )
        )

        assertEquals(
            listOf("V-OPEN-1"),
            entryDao.getOpeningBalanceVoucherIdsForLedger("BANK")
        )
        assertEquals(
            listOf("V-OPEN-2"),
            entryDao.getOpeningBalanceVoucherIdsForLedger("CASH")
        )
        assertEquals(
            emptyList<String>(),
            entryDao.getOpeningBalanceVoucherIdsForLedger("INCOME")
        )
    }

    @Test
    fun getByPostingDateRange_excludesEntriesOutsideRequestedCutoffAndOrdersDeterministically() = runBlocking {
        val start = 1_735_689_600_000L
        val before = start - 1L
        val after = start + 100L
        listOf(
            VoucherEntity("V-LATE", "JV-003", "JOURNAL", start, "Same date later sequence"),
            VoucherEntity("V-EARLY", "JV-002", "JOURNAL", start, "Same date earlier sequence"),
            VoucherEntity("V-BEFORE", "JV-001", "JOURNAL", before, "Before range"),
            VoucherEntity("V-AFTER", "JV-004", "JOURNAL", after, "After cutoff")
        ).forEach { database.voucherDao().insert(it) }
        entryDao.insert(JournalEntryEntity("ENTRY-LATE", "V-LATE", start, postingSequence = 20L))
        entryDao.insert(JournalEntryEntity("ENTRY-EARLY", "V-EARLY", start, postingSequence = 10L))
        entryDao.insert(JournalEntryEntity("ENTRY-BEFORE", "V-BEFORE", before))
        entryDao.insert(JournalEntryEntity("ENTRY-AFTER", "V-AFTER", after))

        val result = entryDao.getByPostingDateRange(
            fromDateInclusive = start,
            toDateInclusive = start
        )

        assertEquals(listOf("ENTRY-EARLY", "ENTRY-LATE"), result.map { it.entryId })
        assertEquals(
            listOf("ENTRY-BEFORE", "ENTRY-EARLY", "ENTRY-LATE"),
            entryDao.getByPostingDateRange(toDateInclusive = start).map { it.entryId }
        )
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
    @Test
    fun getForBankReconciliation_includesOpeningBalancesAndExcludesFutureAndOtherLedgers() = runBlocking {
        val date = 1_735_689_600_000L
        val futureDate = date + 10L * 86_400_000L
        database.voucherDao().insert(
            VoucherEntity("V-OPEN", "OB-001", "OPENING_BALANCE", date - 100L, "Opening")
        )
        database.voucherDao().insert(
            VoucherEntity("V-NORMAL", "PV-001", "PAYMENT", date, "Normal")
        )
        database.voucherDao().insert(
            VoucherEntity("V-FUTURE", "PV-002", "PAYMENT", futureDate, "Future")
        )
        entryDao.insert(JournalEntryEntity("ENTRY-OPEN", "V-OPEN", date - 100L, sourceType = "OPENING_BALANCE"))
        entryDao.insert(JournalEntryEntity("ENTRY-NORMAL", "V-NORMAL", date))
        entryDao.insert(JournalEntryEntity("ENTRY-FUTURE", "V-FUTURE", futureDate))
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("L-OPEN-BANK", "ENTRY-OPEN", "BANK", 100000L, 0L),
                JournalLineEntity("L-OPEN-OTHER", "ENTRY-OPEN", "CAPITAL", 0L, 100000L),
                JournalLineEntity("L-NORMAL-BANK", "ENTRY-NORMAL", "BANK", 0L, 25000L),
                JournalLineEntity("L-NORMAL-OTHER", "ENTRY-NORMAL", "EXPENSE", 25000L, 0L),
                JournalLineEntity("L-FUTURE-BANK", "ENTRY-FUTURE", "BANK", 0L, 5000L),
                JournalLineEntity("L-FUTURE-OTHER", "ENTRY-FUTURE", "EXPENSE", 5000L, 0L),
                JournalLineEntity("L-OTHER-BANK", "ENTRY-NORMAL", "CASH", 0L, 1L)
            )
        )

        val result = entryDao.getForBankReconciliation(
            bankLedgerId = "BANK",
            statementDate = date
        )

        assertEquals(
            setOf("ENTRY-OPEN", "ENTRY-NORMAL"),
            result.map { it.entryId }.toSet()
        )
    }

    @Test
    fun confirmMatchIfAvailable_rejectsEntryFromDifferentBankLedger() = runBlocking {
        val date = 1_735_689_600_000L
        database.voucherDao().insert(
            VoucherEntity("V-MATCH", "PV-MATCH", "PAYMENT", date, "Test payment")
        )
        entryDao.insert(JournalEntryEntity("ENTRY-MATCH", "V-MATCH", date))
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("MATCH-BANK-2", "ENTRY-MATCH", "BANK-2", 0L, 5_000L),
                JournalLineEntity("MATCH-EXPENSE", "ENTRY-MATCH", "EXPENSE", 5_000L, 0L)
            )
        )
        database.bankStatementTransactionDao().insert(
            BankStatementTransactionEntity(
                statementRowId = "ROW-BANK-1",
                importBatchId = "BATCH-1",
                sourceFileName = "statement.csv",
                bankLedgerId = "BANK-1",
                transactionDate = date,
                narration = "Test",
                direction = "DEBIT",
                amountPaise = 5_000L,
                sourceRowNumber = 2,
                sourceFingerprint = "FP-1"
            )
        )

        val changed = database.bankStatementTransactionDao().confirmMatchIfAvailable(
            rowId = "ROW-BANK-1",
            bankLedgerId = "BANK-1",
            journalEntryId = "ENTRY-MATCH"
        )

        assertEquals(0, changed)
        assertEquals("IMPORTED", database.bankStatementTransactionDao()
            .getById("ROW-BANK-1")?.status)
    }

    @Test
    fun confirmMatchIfAvailable_acceptsOnlyEntryForSameBankLedger() = runBlocking {
        val date = 1_735_689_600_000L
        database.voucherDao().insert(
            VoucherEntity("V-MATCH-SAME", "PV-MATCH-SAME", "PAYMENT", date, "Test payment")
        )
        entryDao.insert(JournalEntryEntity("ENTRY-MATCH-SAME", "V-MATCH-SAME", date))
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("MATCH-BANK-1", "ENTRY-MATCH-SAME", "BANK-1", 0L, 5_000L),
                JournalLineEntity("MATCH-EXPENSE-1", "ENTRY-MATCH-SAME", "EXPENSE", 5_000L, 0L)
            )
        )
        database.bankStatementTransactionDao().insert(
            BankStatementTransactionEntity(
                statementRowId = "ROW-BANK-1-SAME",
                importBatchId = "BATCH-1",
                sourceFileName = "statement.csv",
                bankLedgerId = "BANK-1",
                transactionDate = date,
                narration = "Test",
                direction = "DEBIT",
                amountPaise = 5_000L,
                sourceRowNumber = 2,
                sourceFingerprint = "FP-1-SAME"
            )
        )

        val changed = database.bankStatementTransactionDao().confirmMatchIfAvailable(
            rowId = "ROW-BANK-1-SAME",
            bankLedgerId = "BANK-1",
            journalEntryId = "ENTRY-MATCH-SAME"
        )

        assertEquals(1, changed)
        assertEquals("MATCHED", database.bankStatementTransactionDao()
            .getById("ROW-BANK-1-SAME")?.status)
    }

    @Test
    fun contraJournalEntryCanMatchOnceForEachBankLedgerButNotTwiceForSameBank() = runBlocking {
        val date = 1_735_689_600_000L
        database.voucherDao().insert(
            VoucherEntity("V-CONTRA", "CV-2026-00001", "CONTRA", date, "Own account transfer")
        )
        entryDao.insert(JournalEntryEntity("ENTRY-CONTRA", "V-CONTRA", date))
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("CONTRA-BANK-1", "ENTRY-CONTRA", "BANK-1", 0L, 5_000L),
                JournalLineEntity("CONTRA-BANK-2", "ENTRY-CONTRA", "BANK-2", 5_000L, 0L)
            )
        )
        database.bankStatementTransactionDao().insertAll(
            listOf(
                BankStatementTransactionEntity(
                    statementRowId = "ROW-BANK-1",
                    importBatchId = "BATCH-1",
                    sourceFileName = "bank-1.csv",
                    bankLedgerId = "BANK-1",
                    transactionDate = date,
                    narration = "Transfer out",
                    direction = "DEBIT",
                    amountPaise = 5_000L,
                    sourceRowNumber = 2,
                    sourceFingerprint = "FP-BANK-1"
                ),
                BankStatementTransactionEntity(
                    statementRowId = "ROW-BANK-2",
                    importBatchId = "BATCH-2",
                    sourceFileName = "bank-2.csv",
                    bankLedgerId = "BANK-2",
                    transactionDate = date,
                    narration = "Transfer in",
                    direction = "CREDIT",
                    amountPaise = 5_000L,
                    sourceRowNumber = 2,
                    sourceFingerprint = "FP-BANK-2"
                ),
                BankStatementTransactionEntity(
                    statementRowId = "ROW-BANK-1-SECOND",
                    importBatchId = "BATCH-3",
                    sourceFileName = "bank-1.csv",
                    bankLedgerId = "BANK-1",
                    transactionDate = date,
                    narration = "Duplicate bank one row",
                    direction = "DEBIT",
                    amountPaise = 5_000L,
                    sourceRowNumber = 3,
                    sourceFingerprint = "FP-BANK-1-SECOND"
                )
            )
        )

        val bankOneMatch = database.bankStatementTransactionDao().confirmMatchIfAvailable(
            rowId = "ROW-BANK-1",
            bankLedgerId = "BANK-1",
            journalEntryId = "ENTRY-CONTRA"
        )
        assertEquals(1, bankOneMatch)
        assertEquals(
            emptyList<String>(),
            entryDao.getByBankLedgerAndDateRange("BANK-1", date, date).map { it.entryId }
        )
        assertEquals(
            listOf("ENTRY-CONTRA"),
            entryDao.getByBankLedgerAndDateRange("BANK-2", date, date).map { it.entryId }
        )

        val bankTwoMatch = database.bankStatementTransactionDao().confirmMatchIfAvailable(
            rowId = "ROW-BANK-2",
            bankLedgerId = "BANK-2",
            journalEntryId = "ENTRY-CONTRA"
        )
        assertEquals(1, bankTwoMatch)

        val duplicateBankOneMatch = database.bankStatementTransactionDao().confirmMatchIfAvailable(
            rowId = "ROW-BANK-1-SECOND",
            bankLedgerId = "BANK-1",
            journalEntryId = "ENTRY-CONTRA"
        )
        assertEquals(0, duplicateBankOneMatch)
    }

    @Test
    fun getLedgerIdsWithPostedOpeningBalance_checksOnlyRequestedLedgersAndIgnoresNormalVouchers() = runBlocking {
        val date = 1_735_689_600_000L
        database.voucherDao().insert(
            VoucherEntity("V-OPENING", "OB-2026-00001", "OPENING_BALANCE", date, "Opening balances")
        )
        database.voucherDao().insert(
            VoucherEntity("V-PAYMENT", "PV-2026-00001", "PAYMENT", date, "Normal payment")
        )
        entryDao.insert(JournalEntryEntity("ENTRY-OPENING", "V-OPENING", date, sourceType = "OPENING_BALANCE"))
        entryDao.insert(JournalEntryEntity("ENTRY-PAYMENT", "V-PAYMENT", date))
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("OPEN-BANK", "ENTRY-OPENING", "BANK", 100_000L, 0L),
                JournalLineEntity("OPEN-CAPITAL", "ENTRY-OPENING", "CAPITAL", 0L, 100_000L),
                JournalLineEntity("PAY-CASH", "ENTRY-PAYMENT", "CASH", 0L, 10_000L),
                JournalLineEntity("PAY-EXPENSE", "ENTRY-PAYMENT", "EXPENSE", 10_000L, 0L)
            )
        )

        val result = database.journalLineDao()
            .getLedgerIdsWithPostedOpeningBalance(listOf("BANK", "CASH", "CAPITAL", "NEW"))

        assertEquals(setOf("BANK", "CAPITAL"), result.toSet())

        val allOpeningLedgerIds = database.journalLineDao()
            .getAllLedgerIdsWithPostedOpeningBalance()
        assertEquals(setOf("BANK", "CAPITAL"), allOpeningLedgerIds.toSet())
    }


    @Test
    fun getAfterPostingSequenceReturnsOnlyNewEntriesInPostingOrder() = runBlocking {
        val date = 1_796_428_800_000L
        listOf(
            VoucherEntity("V-OLD", "PV-001", "PAYMENT", date, "Old voucher"),
            VoucherEntity("V-NEW-2", "PV-002", "PAYMENT", date + 1L, "New voucher 2"),
            VoucherEntity("V-NEW-1", "PV-003", "PAYMENT", date + 2L, "New voucher 1")
        ).forEach { database.voucherDao().insert(it) }
        entryDao.insert(JournalEntryEntity("E-OLD", "V-OLD", date, postingSequence = 10L))
        entryDao.insert(JournalEntryEntity("E-NEW-2", "V-NEW-2", date + 1L, postingSequence = 12L))
        entryDao.insert(JournalEntryEntity("E-NEW-1", "V-NEW-1", date + 2L, postingSequence = 11L))

        val result = entryDao.getAfterPostingSequence(lastSeenSequence = 10L)

        assertEquals(
            listOf("E-NEW-1", "E-NEW-2"),
            result.map { it.entryId }
        )
    }

}
