package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.FinancialYearEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class FinancialYearCloseServiceTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private lateinit var database: AppDatabase
    private lateinit var service: FinancialYearCloseService

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        service = FinancialYearCloseService(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun closesProfitAndLossAndCarriesOnlyBalanceSheetBalances() = runBlocking {
        val year = createYear(2026)
        createLedgers()
        createEntry(
            voucherType = "OPENING_BALANCE",
            date = year.startDate,
            financialYearId = year.financialYearId,
            narration = "Initial opening",
            lines = listOf(
                line("cash", debit = 100_000L),
                line("capital", credit = 100_000L)
            )
        )
        createEntry(
            voucherType = "JOURNAL",
            date = millis(2026, 5, 1),
            financialYearId = year.financialYearId,
            narration = "Income",
            lines = listOf(
                line("cash", debit = 50_000L),
                line("income", credit = 50_000L)
            )
        )
        createEntry(
            voucherType = "JOURNAL",
            date = millis(2026, 5, 2),
            financialYearId = year.financialYearId,
            narration = "Expense",
            lines = listOf(
                line("expense", debit = 10_000L),
                line("cash", credit = 10_000L)
            )
        )

        val result = service.closeFinancialYear(year.financialYearId, "retained")

        assertTrue(result.message, result.success)
        assertNotNull(result.closingEntryId)
        assertNotNull(result.openingEntryId)
        val closedYear = database.financialYearDao().getById("FY-2026")!!
        val nextYear = database.financialYearDao().getById("FY-2027")!!
        assertEquals("CLOSED", closedYear.status)
        assertEquals(result.closingEntryId, closedYear.closingEntryId)
        assertEquals("FY-2026", nextYear.previousFinancialYearId)
        assertEquals(result.openingEntryId, nextYear.openingEntryId)
        assertEquals("OPEN", nextYear.status)

        val closingEntry = database.journalEntryDao().getAll()
            .single { it.entryId == result.closingEntryId }
        val openingEntry = database.journalEntryDao().getAll()
            .single { it.entryId == result.openingEntryId }
        assertEquals("YEAR_END_CLOSE", database.voucherDao().getById(closingEntry.voucherId)?.voucherType)
        assertEquals("YEAR_END_CLOSE", closingEntry.sourceType)
        assertEquals("OPENING_BALANCE", openingEntry.sourceType)
        assertEquals("FY-2026", closingEntry.financialYearId)
        assertEquals("FY-2027", openingEntry.financialYearId)
        assertTrue((closingEntry.postingSequence ?: 0L) > 0L)
        assertTrue((openingEntry.postingSequence ?: 0L) > closingEntry.postingSequence!!)
        val glIntegrity = GeneralLedgerIntegrityValidator().validate(
            database.generalLedgerDao().getPostedLines(),
            database.generalLedgerDao().getEntriesWithoutLines()
        )
        assertTrue("Year-end vouchers must remain valid GL rows: ${glIntegrity.issues}", glIntegrity.isComplete)

        val openingLines = database.journalLineDao().getByEntryIds(listOf(result.openingEntryId!!))
        val openingBalances = openingLines.associate { line ->
            line.ledgerId to (line.debitAmountPaise - line.creditAmountPaise)
        }
        assertEquals(140_000L, openingBalances["cash"])
        assertEquals(-100_000L, openingBalances["capital"])
        assertEquals(-40_000L, openingBalances["retained"])
        assertTrue(openingLines.sumOf { it.debitAmountPaise } ==
            openingLines.sumOf { it.creditAmountPaise })
    }

    @Test
    fun secondYearUsesLinkedOpeningSnapshotWithoutDoubleCountingOldActivity() = runBlocking {
        val firstYear = createYear(2026)
        createLedgers()
        createEntry(
            "OPENING_BALANCE",
            firstYear.startDate,
            firstYear.financialYearId,
            "Initial opening",
            listOf(line("cash", debit = 100_000L), line("capital", credit = 100_000L))
        )
        createEntry(
            "JOURNAL",
            millis(2026, 5, 1),
            firstYear.financialYearId,
            "Income",
            listOf(line("cash", debit = 50_000L), line("income", credit = 50_000L))
        )
        createEntry(
            "JOURNAL",
            millis(2026, 5, 2),
            firstYear.financialYearId,
            "Expense",
            listOf(line("expense", debit = 10_000L), line("cash", credit = 10_000L))
        )
        val firstClose = service.closeFinancialYear(firstYear.financialYearId, "retained")
        assertTrue(firstClose.message, firstClose.success)

        val secondYear = database.financialYearDao().getById("FY-2027")!!
        createEntry(
            "JOURNAL",
            millis(2027, 5, 1),
            secondYear.financialYearId,
            "Next year expense",
            listOf(line("expense", debit = 20_000L), line("cash", credit = 20_000L))
        )

        val secondClose = service.closeFinancialYear(secondYear.financialYearId, "retained")

        assertTrue(secondClose.message, secondClose.success)
        val thirdYear = database.financialYearDao().getById("FY-2028")!!
        assertEquals("FY-2027", thirdYear.previousFinancialYearId)
        val nextLines = database.journalLineDao().getByEntryIds(listOf(secondClose.openingEntryId!!))
        val nextBalances = nextLines.associate { line ->
            line.ledgerId to (line.debitAmountPaise - line.creditAmountPaise)
        }
        // The balance is 1,400 opening cash less only the second year's 200 expense.
        assertEquals(120_000L, nextBalances["cash"])
        assertEquals(-100_000L, nextBalances["capital"])
        assertEquals(-20_000L, nextBalances["retained"])
    }

    @Test
    fun manualNextYearOpeningVoucherBlocksAutomaticCarryForward() = runBlocking {
        val year = createYear(2026)
        createLedgers()
        createEntry(
            "OPENING_BALANCE",
            year.startDate,
            year.financialYearId,
            "Initial opening",
            listOf(line("cash", debit = 100_000L), line("capital", credit = 100_000L))
        )
        // Simulate a manually posted next-year opening voucher while the FY
        // registry row is still absent.
        createEntry(
            "OPENING_BALANCE",
            millis(2027, 4, 1),
            year.financialYearId,
            "Manually entered next-year opening",
            listOf(line("cash", debit = 25_000L), line("capital", credit = 25_000L))
        )

        val result = service.closeFinancialYear(year.financialYearId, "retained")

        assertTrue(!result.success)
        assertTrue(result.message.contains("opening-balance voucher", ignoreCase = true))
        assertEquals("OPEN", database.financialYearDao().getById(year.financialYearId)!!.status)
        assertEquals(null, database.financialYearDao().getById("FY-2027"))
        assertEquals(2, database.journalEntryDao().getAll().size)
    }

    @Test
    fun postedActivityInNextYearBlocksCarryForwardUntilReconciled() = runBlocking {
        val year = createYear(2026)
        createLedgers()
        createEntry(
            "OPENING_BALANCE",
            year.startDate,
            year.financialYearId,
            "Initial opening",
            listOf(line("cash", debit = 100_000L), line("capital", credit = 100_000L))
        )
        val nextYear = FinancialYearResolver.entityFor(
            FinancialYearCalculator.forStartYear(2027),
            ist
        )
        database.financialYearDao().insert(nextYear)
        createEntry(
            "JOURNAL",
            millis(2027, 5, 1),
            nextYear.financialYearId,
            "Already posted next-year transaction",
            listOf(line("expense", debit = 5_000L), line("cash", credit = 5_000L))
        )

        val result = service.closeFinancialYear(year.financialYearId, "retained")

        assertTrue(!result.success)
        assertTrue(result.message.contains("next financial year", ignoreCase = true))
        assertEquals("OPEN", database.financialYearDao().getById(year.financialYearId)!!.status)
        assertEquals("OPEN", database.financialYearDao().getById("FY-2027")!!.status)
        assertEquals(2, database.journalEntryDao().getAll().size)
    }

    @Test
    fun invalidHistoryBlocksCloseWithoutCreatingNextYear() = runBlocking {
        val year = createYear(2026)
        createLedgers()
        createEntry(
            "JOURNAL",
            millis(2026, 5, 1),
            year.financialYearId,
            "Unbalanced",
            listOf(line("cash", debit = 100L), line("income", credit = 50L))
        )

        val result = service.closeFinancialYear(year.financialYearId, "retained")

        assertTrue(!result.success)
        assertEquals("OPEN", database.financialYearDao().getById(year.financialYearId)!!.status)
        assertEquals(null, database.financialYearDao().getById("FY-2027"))
    }

    @Test
    fun repeatingCloseDoesNotCreateDuplicateOpeningEntries() = runBlocking {
        val year = createYear(2026)
        createLedgers()
        createEntry(
            "OPENING_BALANCE",
            year.startDate,
            year.financialYearId,
            "Initial opening",
            listOf(line("cash", debit = 100_000L), line("capital", credit = 100_000L))
        )

        val first = service.closeFinancialYear(year.financialYearId, "retained")
        val second = service.closeFinancialYear(year.financialYearId, "retained")

        assertTrue(first.success)
        assertTrue(second.success)
        assertEquals(first.openingEntryId, second.openingEntryId)
        assertEquals(1, database.journalEntryDao().getAll().count {
            it.entryId == first.openingEntryId
        })
    }

    private suspend fun createYear(startYear: Int): FinancialYearEntity {
        val year = FinancialYearResolver.entityFor(
            FinancialYearCalculator.forStartYear(startYear),
            ist
        )
        database.financialYearDao().insert(year)
        return year
    }

    private suspend fun createLedgers() {
        listOf(
            LedgerEntity("cash", "1001", "Cash", "ASSET"),
            LedgerEntity("capital", "3001", "Capital", "EQUITY"),
            LedgerEntity("retained", "3002", "Retained Earnings", "EQUITY"),
            LedgerEntity("income", "4001", "Income", "INCOME"),
            LedgerEntity("expense", "5001", "Expense", "EXPENSE")
        ).forEach { database.ledgerDao().insert(it) }
    }

    private suspend fun createEntry(
        voucherType: String,
        date: Long,
        financialYearId: String,
        narration: String,
        lines: List<JournalLineEntity>
    ) {
        val voucherId = UUID.randomUUID().toString()
        val entryId = UUID.randomUUID().toString()
        val number = "${voucherType.take(3)}-${UUID.randomUUID()}"
        database.voucherDao().insert(
            VoucherEntity(voucherId, number, voucherType, date, narration)
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = entryId,
                voucherId = voucherId,
                postingDate = date,
                financialYearId = financialYearId,
                sourceType = when (voucherType.uppercase()) {
                    "OPENING_BALANCE" -> "OPENING_BALANCE"
                    "YEAR_END_CLOSE" -> "YEAR_END_CLOSE"
                    "REVERSAL" -> "REVERSAL"
                    else -> "VOUCHER"
                }
            )
        )
        database.journalLineDao().insertAll(
            lines.mapIndexed { index, line ->
                line.copy(lineId = "${entryId}-$index", entryId = entryId)
            }
        )
    }

    private fun line(
        ledgerId: String,
        debit: Long = 0L,
        credit: Long = 0L
    ) = JournalLineEntity(
        lineId = UUID.randomUUID().toString(),
        entryId = "pending",
        ledgerId = ledgerId,
        debitAmountPaise = debit,
        creditAmountPaise = credit
    )

    private fun millis(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atStartOfDay(ist).toInstant().toEpochMilli()
}
