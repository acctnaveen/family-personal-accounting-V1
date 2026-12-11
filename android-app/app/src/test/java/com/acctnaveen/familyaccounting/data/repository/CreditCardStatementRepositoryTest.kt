package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardPaymentAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class CreditCardStatementRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: CreditCardStatementRepository
    private val statementDate = IndianDateTime.startOfDay(LocalDate.of(2026, 12, 5))
    private val dueDate = IndianDateTime.startOfDay(LocalDate.of(2026, 12, 25))

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CreditCardStatementRepository(database)
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "CARD-HDFC",
                ledgerCode = "CC001",
                ledgerName = "HDFC Credit Card",
                accountType = "LIABILITY",
                parentLedgerId = null,
                isActive = true,
                accountSubType = "CREDIT_CARD",
                normalBalance = "CREDIT"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "BANK-HDFC",
                ledgerCode = "BANK001",
                ledgerName = "HDFC Bank",
                accountType = "ASSET",
                parentLedgerId = null,
                isActive = true,
                accountSubType = "BANK",
                normalBalance = "DEBIT"
            )
        )
        insertPaymentVoucher(
            voucherId = "V-PAY-1",
            voucherNumber = "PV-2026-00001",
            entryId = "E-PAY-1",
            sequence = 1L,
            cardDebitPaise = 10_000L
        )
        insertPaymentVoucher(
            voucherId = "V-PAY-2",
            voucherNumber = "PV-2026-00002",
            entryId = "E-PAY-2",
            sequence = 2L,
            cardDebitPaise = 5_000L
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun partialPaymentsCannotExceedStatementOrPostedVoucherAndCanBeRemoved() = runBlocking {
        val statement = repository.createStatement(
            cardLedgerId = "CARD-HDFC",
            statementDate = statementDate,
            dueDate = dueDate,
            totalDuePaise = 15_000L,
            minimumDuePaise = 2_000L,
            notes = "December statement"
        )

        val availableBefore = repository.getAvailablePayments("CARD-HDFC")
        assertEquals(2, availableBefore.size)
        assertEquals(10_000L, availableBefore.first { it.voucherId == "V-PAY-1" }.availablePaise)

        val firstAllocation = repository.allocatePayment(statement.statementId, "V-PAY-1", 8_000L)
        repository.allocatePayment(statement.statementId, "V-PAY-2", 5_000L)
        assertFalse(runCatching {
            repository.allocatePayment(statement.statementId, "V-PAY-1", 1_000L)
        }.isSuccess)

        val summary = repository.getStatements("CARD-HDFC").single()
        assertEquals(13_000L, summary.allocatedPaise)
        assertEquals(2_000L, summary.remainingPaise)
        assertEquals("PARTIALLY_PAID", summary.status)

        val nextStatement = repository.createStatement(
            cardLedgerId = "CARD-HDFC",
            statementDate = statementDate + 31L * 86_400_000L,
            dueDate = dueDate + 31L * 86_400_000L,
            totalDuePaise = 5_000L,
            minimumDuePaise = null,
            notes = null
        )
        assertFalse(runCatching {
            repository.allocatePayment(nextStatement.statementId, "V-PAY-1", 3_000L)
        }.isSuccess)

        assertTrue(repository.removeAllocation(firstAllocation.allocationId))
        assertEquals(1, database.creditCardStatementDao().getAllAllocations().count { !it.isActive })
        val afterRemoval = repository.getStatements("CARD-HDFC")
            .first { it.statement.statementId == statement.statementId }
        assertEquals(5_000L, afterRemoval.allocatedPaise)
        assertEquals(10_000L, afterRemoval.remainingPaise)
        assertEquals(10_000L, repository.getAvailablePayments("CARD-HDFC")
            .first { it.voucherId == "V-PAY-1" }.availablePaise)

        repository.allocatePayment(statement.statementId, "V-PAY-1", 10_000L)
        val paid = repository.getStatements("CARD-HDFC")
            .first { it.statement.statementId == statement.statementId }
        assertEquals(0L, paid.remainingPaise)
        assertEquals("PAID", paid.status)
    }

    @Test
    fun reversedCardPaymentIsNotAvailableForStatementAllocation() = runBlocking {
        val statement = repository.createStatement(
            cardLedgerId = "CARD-HDFC",
            statementDate = statementDate,
            dueDate = dueDate,
            totalDuePaise = 10_000L,
            minimumDuePaise = null,
            notes = null
        )
        // Link the valid posted payment first. The reversal is introduced after
        // allocation to model a real correction made later in the accounting history.
        repository.allocatePayment(statement.statementId, "V-PAY-1", 10_000L)

        database.voucherDao().insert(
            VoucherEntity(
                voucherId = "V-REV-1",
                voucherNumber = "RV-2026-00001",
                voucherType = "REVERSAL",
                voucherDate = statementDate,
                narration = "Reverse card bill payment"
            )
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = "E-REV-1",
                voucherId = "V-REV-1",
                postingDate = statementDate,
                financialYearId = "FY-2026",
                postingSequence = 3L,
                reversalOfVoucherId = "V-PAY-1"
            )
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("E-REV-1-CARD", "E-REV-1", "CARD-HDFC", 0L, 10_000L),
                JournalLineEntity("E-REV-1-BANK", "E-REV-1", "BANK-HDFC", 10_000L, 0L)
            )
        )

        val available = repository.getAvailablePayments("CARD-HDFC")
        val summary = repository.getStatements("CARD-HDFC").single()

        assertEquals(listOf("V-PAY-2"), available.map { it.voucherId })
        assertEquals(0L, summary.allocatedPaise)
        assertEquals(10_000L, summary.remainingPaise)
        assertEquals("UNPAID", summary.status)
        assertEquals(1, summary.allocations.size)
        assertFalse(summary.allocations.single().isValid)

        // A reversed payment must release its old allocation so a replacement
        // valid payment can be linked to the still-outstanding statement.
        repository.allocatePayment(statement.statementId, "V-PAY-2", 5_000L)
        val afterReplacement = repository.getStatements("CARD-HDFC").single()
        assertEquals(5_000L, afterReplacement.allocatedPaise)
        assertEquals(5_000L, afterReplacement.remainingPaise)
        assertEquals("PARTIALLY_PAID", afterReplacement.status)
        assertEquals(2, afterReplacement.allocations.size)
        assertTrue(afterReplacement.allocations.any { it.isValid })
        assertFalse(afterReplacement.allocations.single { it.voucherNumber == "PV-2026-00001" }.isValid)
    }

    @Test
    fun inactiveCreditCardLedgerRemainsAvailableForHistoricalStatements() = runBlocking {
        val statement = repository.createStatement(
            cardLedgerId = "CARD-HDFC",
            statementDate = statementDate,
            dueDate = dueDate,
            totalDuePaise = 4_500L,
            minimumDuePaise = null,
            notes = "Final statement before card closure"
        )
        val card = database.ledgerDao().getById("CARD-HDFC")!!
        database.ledgerDao().update(card.copy(isActive = false))

        assertTrue(repository.getCardLedgers().any { it.ledgerId == "CARD-HDFC" })
        assertEquals("CARD-HDFC", repository.getStatements("CARD-HDFC").single().statement.cardLedgerId)
        assertEquals(statement.statementId, repository.getStatements("CARD-HDFC").single().statement.statementId)
    }

    @Test
    fun explicitCreditCardSubtypeIsAcceptedWithoutNameOrCodeHeuristic() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "CARD-REGALIA",
                ledgerCode = "2201",
                ledgerName = "HDFC Regalia",
                accountType = "LIABILITY",
                parentLedgerId = null,
                isActive = true,
                accountSubType = "CREDIT_CARD",
                normalBalance = "CREDIT"
            )
        )

        assertTrue(repository.getCardLedgers().any { it.ledgerId == "CARD-REGALIA" })
        val statement = repository.createStatement(
            cardLedgerId = "CARD-REGALIA",
            statementDate = statementDate,
            dueDate = dueDate,
            totalDuePaise = 6_000L,
            minimumDuePaise = null,
            notes = null
        )
        assertEquals("CARD-REGALIA", statement.cardLedgerId)
    }

    @Test
    fun crossCardAllocationCannotConsumeAnotherCardsPayment() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "CARD-ICICI",
                ledgerCode = "2202",
                ledgerName = "ICICI Coral",
                accountType = "LIABILITY",
                parentLedgerId = null,
                isActive = true,
                accountSubType = "CREDIT_CARD",
                normalBalance = "CREDIT"
            )
        )
        val iciciStatement = repository.createStatement(
            cardLedgerId = "CARD-ICICI",
            statementDate = statementDate,
            dueDate = dueDate,
            totalDuePaise = 10_000L,
            minimumDuePaise = null,
            notes = null
        )
        val invalidLink = CreditCardPaymentAllocationEntity(
            allocationId = "CROSS-CARD-LINK",
            statementId = iciciStatement.statementId,
            voucherId = "V-PAY-1",
            allocatedAmountPaise = 10_000L
        )
        database.creditCardStatementDao().insertAllocation(invalidLink)

        assertFalse(repository.getAvailablePayments("CARD-HDFC").any { it.voucherId == "V-PAY-1" })
        val summary = repository.getStatements("CARD-ICICI").single()
        assertEquals(0L, summary.allocatedPaise)
        assertEquals(10_000L, summary.remainingPaise)
        assertFalse(summary.allocations.single().isValid)

        assertTrue(repository.removeAllocation(invalidLink.allocationId))
        assertEquals(
            10_000L,
            repository.getAvailablePayments("CARD-HDFC").first { it.voucherId == "V-PAY-1" }.availablePaise
        )
    }

    @Test
    fun allocationToMissingVoucherNeverCountsAsPaid() = runBlocking {
        val statement = repository.createStatement(
            cardLedgerId = "CARD-HDFC",
            statementDate = statementDate,
            dueDate = dueDate,
            totalDuePaise = 8_000L,
            minimumDuePaise = null,
            notes = null
        )
        database.creditCardStatementDao().insertAllocation(
            CreditCardPaymentAllocationEntity(
                allocationId = "ORPHAN-ALLOCATION",
                statementId = statement.statementId,
                voucherId = "MISSING-VOUCHER",
                allocatedAmountPaise = 8_000L
            )
        )

        val summary = repository.getStatements("CARD-HDFC").single()

        assertEquals(0L, summary.allocatedPaise)
        assertEquals(8_000L, summary.remainingPaise)
        assertEquals("UNPAID", summary.status)
        assertFalse(summary.allocations.single().isValid)
        assertEquals("Unavailable payment", summary.allocations.single().voucherNumber)
    }

    @Test
    fun statementCycleIsUniqueAndOnlyCardLiabilityLedgersAreAccepted() = runBlocking {
        repository.createStatement(
            cardLedgerId = "CARD-HDFC",
            statementDate = statementDate,
            dueDate = dueDate,
            totalDuePaise = 10_000L,
            minimumDuePaise = null,
            notes = null
        )
        assertFalse(runCatching {
            repository.createStatement(
                cardLedgerId = "CARD-HDFC",
                statementDate = statementDate,
                dueDate = dueDate,
                totalDuePaise = 10_000L,
                minimumDuePaise = null,
                notes = null
            )
        }.isSuccess)
        assertFalse(runCatching {
            repository.createStatement(
                cardLedgerId = "BANK-HDFC",
                statementDate = statementDate,
                dueDate = dueDate,
                totalDuePaise = 10_000L,
                minimumDuePaise = null,
                notes = null
            )
        }.isSuccess)
    }

    @Test
    fun paymentVoucherWithExpenseCounterpartIsNotAcceptedAsCardBillPayment() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "EXP-FOOD",
                ledgerCode = "EXP001",
                ledgerName = "Food Expense",
                accountType = "EXPENSE",
                parentLedgerId = null,
                isActive = true,
                accountSubType = "EXPENSE",
                normalBalance = "DEBIT"
            )
        )
        insertPaymentVoucher(
            voucherId = "V-PAY-EXP",
            voucherNumber = "PV-2026-00003",
            entryId = "E-PAY-EXP",
            sequence = 4L,
            cardDebitPaise = 7_000L,
            counterpartLedgerId = "EXP-FOOD"
        )

        assertFalse(repository.getAvailablePayments("CARD-HDFC").any { it.voucherId == "V-PAY-EXP" })
    }

    @Test
    fun allocationCannotUsePaymentVoucherForAnotherCardLedger() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "CARD-ICICI",
                ledgerCode = "CC002",
                ledgerName = "ICICI Credit Card",
                accountType = "LIABILITY",
                parentLedgerId = null,
                isActive = true,
                accountSubType = "CREDIT_CARD",
                normalBalance = "CREDIT"
            )
        )
        val statement = repository.createStatement(
            cardLedgerId = "CARD-ICICI",
            statementDate = statementDate,
            dueDate = dueDate,
            totalDuePaise = 10_000L,
            minimumDuePaise = null,
            notes = null
        )

        assertFalse(runCatching {
            repository.allocatePayment(statement.statementId, "V-PAY-1", 1_000L)
        }.isSuccess)
        assertTrue(repository.getAvailablePayments("CARD-ICICI").isEmpty())
    }

    @Test
    fun explicitPayableIsNotAcceptedAsCreditCardByNameOrLedgerCode() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "PAYABLE-CARD-CLEARING",
                ledgerCode = "CC999",
                ledgerName = "Credit Card Clearing",
                accountType = "LIABILITY",
                parentLedgerId = null,
                isActive = true,
                accountSubType = "PAYABLE",
                normalBalance = "CREDIT"
            )
        )
        assertFalse(repository.getCardLedgers().any { it.ledgerId == "PAYABLE-CARD-CLEARING" })
        assertFalse(runCatching {
            repository.createStatement(
                cardLedgerId = "PAYABLE-CARD-CLEARING",
                statementDate = statementDate,
                dueDate = dueDate,
                totalDuePaise = 3_000L,
                minimumDuePaise = null,
                notes = null
            )
        }.isSuccess)
    }

    @Test
    fun statementVarianceUsesCreditNormalLedgerBalanceAtInclusiveIndiaStatementDate() = runBlocking {
        insertCardPurchase("V-CARD-PURCHASE", "E-CARD-PURCHASE", statementDate, 20_000L)
        // A purchase after the statement cut-off must not affect this statement.
        insertCardPurchase(
            "V-CARD-PURCHASE-AFTER",
            "E-CARD-PURCHASE-AFTER",
            statementDate + 86_400_000L,
            9_000L,
            postingSequence = 21L
        )
        val statement = repository.createStatement(
            cardLedgerId = "CARD-HDFC",
            statementDate = statementDate,
            dueDate = dueDate,
            totalDuePaise = 5_000L,
            minimumDuePaise = null,
            notes = null
        )

        val summary = repository.getStatements("CARD-HDFC").single()

        // 20,000 credit purchase less 15,000 debit payments = 5,000 credit liability.
        assertEquals(statement.statementId, summary.statement.statementId)
        assertEquals(5_000L, summary.ledgerBalancePaise)
        assertEquals(0L, summary.variancePaise)
    }

    @Test
    fun statementVarianceShowsBooksAndStatementDifferenceWithoutChangingAllocations() = runBlocking {
        insertCardPurchase("V-CARD-PURCHASE", "E-CARD-PURCHASE", statementDate, 20_000L)
        repository.createStatement(
            cardLedgerId = "CARD-HDFC",
            statementDate = statementDate,
            dueDate = dueDate,
            totalDuePaise = 6_000L,
            minimumDuePaise = null,
            notes = null
        )

        val summary = repository.getStatements("CARD-HDFC").single()

        assertEquals(5_000L, summary.ledgerBalancePaise)
        assertEquals(-1_000L, summary.variancePaise)
        assertEquals(0L, summary.allocatedPaise)
        assertEquals(6_000L, summary.remainingPaise)
    }

    private suspend fun insertCardPurchase(
        voucherId: String,
        entryId: String,
        postingDate: Long,
        amountPaise: Long,
        postingSequence: Long = 20L
    ) {
        if (database.ledgerDao().getAll().none { it.ledgerId == "EXP-CARD-PURCHASE" }) {
            database.ledgerDao().insert(
                LedgerEntity(
                    ledgerId = "EXP-CARD-PURCHASE",
                    ledgerCode = "EXP-CARD",
                    ledgerName = "Card Purchases",
                    accountType = "EXPENSE",
                    parentLedgerId = null,
                    isActive = true,
                    accountSubType = "EXPENSE",
                    normalBalance = "DEBIT"
                )
            )
        }
        database.voucherDao().insert(
            VoucherEntity(
                voucherId = voucherId,
                voucherNumber = "JV-$voucherId",
                voucherType = "JOURNAL",
                voucherDate = postingDate,
                narration = "Credit-card purchase"
            )
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = entryId,
                voucherId = voucherId,
                postingDate = postingDate,
                financialYearId = "FY-2026",
                postingSequence = postingSequence
            )
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("$entryId-EXP", entryId, "EXP-CARD-PURCHASE", amountPaise, 0L),
                JournalLineEntity("$entryId-CARD", entryId, "CARD-HDFC", 0L, amountPaise)
            )
        )
    }

    private suspend fun insertPaymentVoucher(
        voucherId: String,
        voucherNumber: String,
        entryId: String,
        sequence: Long,
        cardDebitPaise: Long,
        counterpartLedgerId: String = "BANK-HDFC"
    ) {
        database.voucherDao().insert(
            VoucherEntity(
                voucherId = voucherId,
                voucherNumber = voucherNumber,
                voucherType = "PAYMENT",
                voucherDate = statementDate,
                narration = "Credit card bill payment"
            )
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                entryId = entryId,
                voucherId = voucherId,
                postingDate = statementDate,
                financialYearId = "FY-2026",
                postingSequence = sequence
            )
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity(
                    lineId = "$entryId-CARD",
                    entryId = entryId,
                    ledgerId = "CARD-HDFC",
                    debitAmountPaise = cardDebitPaise,
                    creditAmountPaise = 0L
                ),
                JournalLineEntity(
                    lineId = "$entryId-BANK",
                    entryId = entryId,
                    ledgerId = counterpartLedgerId,
                    debitAmountPaise = 0L,
                    creditAmountPaise = cardDebitPaise
                )
            )
        )
    }
}
