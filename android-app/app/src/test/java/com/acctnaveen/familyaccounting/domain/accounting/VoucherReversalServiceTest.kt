package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardPaymentAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardStatementEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.FamilyMemberEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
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
            LedgerEntity(ledgerId = "bank", ledgerCode = "BANK1", ledgerName = "Bank", accountType = "ASSET", accountSubType = "BANK", normalBalance = "DEBIT")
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
    fun reversalReleasesBankStatementMatchAndDeactivatesCardAllocations() = runBlocking {
        insertOriginalVoucher()
        database.familyMemberDao().insert(
            FamilyMemberEntity(
                memberId = "member-1",
                displayName = "Naveen",
                relationship = "Self"
            )
        )
        database.expenseAllocationDao().insert(
            ExpenseAllocationEntity(
                allocationId = "family-allocation",
                voucherId = "original",
                memberId = "member-1",
                allocatedAmountPaise = 15_000L
            )
        )
        database.bankStatementTransactionDao().insert(
            BankStatementTransactionEntity(
                statementRowId = "statement-row",
                importBatchId = "batch-1",
                sourceFileName = "statement.csv",
                bankLedgerId = "bank",
                transactionDate = 1_700_000_000_000L,
                narration = "Original payment",
                direction = "DEBIT",
                amountPaise = 15_000L,
                sourceRowNumber = 2,
                sourceFingerprint = "fingerprint-1",
                status = "MATCHED",
                matchedJournalEntryId = "original-entry"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "card",
                ledgerCode = "CC01",
                ledgerName = "Family Card",
                accountType = "LIABILITY",
                accountSubType = "CREDIT_CARD",
                normalBalance = "CREDIT"
            )
        )
        database.creditCardStatementDao().insertStatement(
            CreditCardStatementEntity(
                statementId = "card-statement",
                cardLedgerId = "card",
                statementDate = 1_700_000_000_000L,
                dueDate = 1_702_000_000_000L,
                totalDuePaise = 15_000L
            )
        )
        database.creditCardStatementDao().insertAllocation(
            CreditCardPaymentAllocationEntity(
                allocationId = "card-allocation",
                statementId = "card-statement",
                voucherId = "original",
                allocatedAmountPaise = 15_000L
            )
        )

        val result = service.reverseVoucher(context, "original", 1_800_000_000_000L)

        assertTrue(result.message, result.success)
        val statementRow = database.bankStatementTransactionDao().getById("statement-row")!!
        assertEquals("IMPORTED", statementRow.status)
        assertEquals(null, statementRow.matchedJournalEntryId)
        val allocation = database.creditCardStatementDao().getAllAllocations().single()
        assertFalse(allocation.isActive)
        assertNotNull(allocation.removedAt)
        val familyAllocation = database.expenseAllocationDao().getAll().single()
        assertFalse(familyAllocation.isActive)
        assertNotNull(familyAllocation.removedAt)
    }

    @Test
    fun reversalRestoresLinkedPersonalLoanOutstanding() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "loan",
                ledgerCode = "LOAN01",
                ledgerName = "ABC Finance Loan",
                accountType = "LIABILITY",
                accountSubType = "LOAN",
                normalBalance = "CREDIT"
            )
        )
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "loan-register",
                partyName = "ABC Finance",
                loanDirection = "TAKEN",
                principalPaise = 100_000L,
                outstandingPaise = 0L,
                startDate = 1_690_000_000_000L,
                linkedLedgerId = "loan",
                status = "SETTLED"
            )
        )
        database.voucherDao().insert(
            VoucherEntity("original", "PV-LOAN-1", "PAYMENT", 1_700_000_000_000L, "Loan repayment")
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                "original-entry", "original", 1_700_000_000_000L,
                sourceType = "VOUCHER"
            )
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("bank-line", "original-entry", "bank", 0L, 100_000L),
                JournalLineEntity("loan-line", "original-entry", "loan", 100_000L, 0L)
            )
        )
        database.draftTransactionDao().insert(
            DraftTransactionEntity(
                draftId = "loan-sms",
                sourceType = "SMS",
                transactionDate = 1_700_000_000_000L,
                amountPaise = 100_000L,
                direction = "DEBIT",
                merchantOrParty = "ABC Finance",
                narration = "Loan repayment",
                status = "POSTED",
                postedVoucherId = "original",
                confirmedPurpose = "LOAN_REPAYMENT",
                loanRegisterEffectChecked = true,
                loanRegisterEffectApplied = true,
                loanRegisterEffectLoanId = "loan-register",
                loanRegisterEffectAmountPaise = 100_000L,
                loanRegisterPreviousStatus = "OVERDUE"
            )
        )

        val result = service.reverseVoucher(context, "original", 1_800_000_000_000L)

        assertTrue(result.message, result.success)
        val loan = database.personalLoanAccountDao().getById("loan-register")!!
        assertEquals(100_000L, loan.outstandingPaise)
        assertEquals("OVERDUE", loan.status)
    }

    @Test
    fun reversalRestoresPrincipalForLoanRepaymentWithInterest() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "loan",
                ledgerCode = "LOAN01",
                ledgerName = "ABC Finance Loan",
                accountType = "LIABILITY",
                accountSubType = "LOAN",
                normalBalance = "CREDIT"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "interest",
                ledgerCode = "EXP02",
                ledgerName = "Loan Interest",
                accountType = "EXPENSE"
            )
        )
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "loan-register",
                partyName = "ABC Finance",
                loanDirection = "TAKEN",
                principalPaise = 100_000L,
                outstandingPaise = 82_000L,
                startDate = 1_690_000_000_000L,
                linkedLedgerId = "loan"
            )
        )
        database.voucherDao().insert(
            VoucherEntity("original", "PV-LOAN-INT-1", "PAYMENT", 1_700_000_000_000L, "Loan repayment with interest")
        )
        database.journalEntryDao().insert(
            JournalEntryEntity("original-entry", "original", 1_700_000_000_000L)
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("bank-line", "original-entry", "bank", 0L, 25_000L),
                JournalLineEntity("loan-line", "original-entry", "loan", 18_000L, 0L),
                JournalLineEntity("interest-line", "original-entry", "interest", 7_000L, 0L)
            )
        )
        database.draftTransactionDao().insert(
            DraftTransactionEntity(
                draftId = "loan-interest-sms",
                sourceType = "SMS",
                transactionDate = 1_700_000_000_000L,
                amountPaise = 25_000L,
                direction = "DEBIT",
                narration = "Loan repayment with interest",
                status = "POSTED",
                postedVoucherId = "original",
                confirmedPurpose = "LOAN_REPAYMENT_WITH_INTEREST",
                loanRegisterEffectChecked = true,
                loanRegisterEffectApplied = true,
                loanRegisterEffectLoanId = "loan-register",
                loanRegisterEffectAmountPaise = 18_000L
            )
        )

        val result = service.reverseVoucher(context, "original", 1_800_000_000_000L)

        assertTrue(result.message, result.success)
        assertEquals(100_000L, database.personalLoanAccountDao().getById("loan-register")?.outstandingPaise)
    }

    @Test
    fun reversalRestoresOnlyPrincipalForLinkedEmiVoucher() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "loan",
                ledgerCode = "LOAN01",
                ledgerName = "ABC Finance Loan",
                accountType = "LIABILITY",
                accountSubType = "LOAN",
                normalBalance = "CREDIT"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "interest",
                ledgerCode = "EXP02",
                ledgerName = "Loan Interest",
                accountType = "EXPENSE"
            )
        )
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "loan-register",
                partyName = "ABC Finance",
                loanDirection = "TAKEN",
                principalPaise = 100_000L,
                outstandingPaise = 82_000L,
                startDate = 1_690_000_000_000L,
                linkedLedgerId = "loan"
            )
        )
        database.voucherDao().insert(
            VoucherEntity("original", "PV-EMI-1", "PAYMENT", 1_700_000_000_000L, "EMI repayment")
        )
        database.journalEntryDao().insert(
            JournalEntryEntity("original-entry", "original", 1_700_000_000_000L)
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("bank-line", "original-entry", "bank", 0L, 25_000L),
                JournalLineEntity("loan-line", "original-entry", "loan", 18_000L, 0L),
                JournalLineEntity("interest-line", "original-entry", "interest", 7_000L, 0L)
            )
        )
        database.draftTransactionDao().insert(
            DraftTransactionEntity(
                draftId = "emi-sms",
                sourceType = "SMS",
                transactionDate = 1_700_000_000_000L,
                amountPaise = 25_000L,
                direction = "DEBIT",
                narration = "EMI repayment",
                status = "POSTED",
                postedVoucherId = "original",
                confirmedPurpose = "EMI_PAYMENT",
                loanRegisterEffectChecked = true,
                loanRegisterEffectApplied = true,
                loanRegisterEffectLoanId = "loan-register",
                loanRegisterEffectAmountPaise = 18_000L
            )
        )

        val result = service.reverseVoucher(context, "original", 1_800_000_000_000L)

        assertTrue(result.message, result.success)
        assertEquals(100_000L, database.personalLoanAccountDao().getById("loan-register")?.outstandingPaise)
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
                postingDate = 1_700_000_000_000L,
                sourceType = when (type.uppercase()) {
                    "OPENING_BALANCE" -> "OPENING_BALANCE"
                    "YEAR_END_CLOSE" -> "YEAR_END_CLOSE"
                    "REVERSAL" -> "REVERSAL"
                    else -> "VOUCHER"
                }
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
