package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardPaymentAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.CreditCardStatementEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.FamilyMemberEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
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
            LedgerEntity(ledgerId = "bank", ledgerCode = "1010", ledgerName = "Savings Bank", accountType = "ASSET", accountSubType = "BANK", normalBalance = "DEBIT")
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
    fun postedSmsVoucherLedgerCorrectionIsCapturedForFutureLearning() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "travel",
                ledgerCode = "5020",
                ledgerName = "Travel Expense",
                accountType = "EXPENSE"
            )
        )
        insertOriginalVoucher()
        database.draftTransactionDao().insert(
            DraftTransactionEntity(
                draftId = "sms-learning",
                sourceType = "SMS",
                sourceFingerprint = "sms-learning-fingerprint",
                transactionDate = 1_700_000_000_000L,
                amountPaise = 15_000L,
                direction = "DEBIT",
                merchantOrParty = "Coffee Corner",
                narration = "Original SMS evidence",
                status = "POSTED",
                postedVoucherId = "original",
                confirmedPurpose = "PERSONAL_EXPENSE"
            )
        )

        val result = service.correctVoucher(
            context = context,
            originalVoucherId = "original",
            correctedNarration = "Corrected travel category",
            correctedLines = listOf(
                JournalLineEntity("new-bank", "preview", "bank", 0L, 15_000L),
                JournalLineEntity("new-travel", "preview", "travel", 15_000L, 0L)
            ),
            correctionDate = 1_800_000_000_000L
        )

        assertTrue(result.message, result.success)
        val feedback = database.transactionLearningFeedbackDao()
            .getForMerchantDirection("coffee corner", "DEBIT")
        assertEquals(1, feedback.size)
        assertEquals("CORRECTED", feedback.single().outcome)
        assertEquals("expense", feedback.single().originalSuggestedLedgerId)
        assertEquals("travel", feedback.single().selectedLedgerId)
        assertEquals("POSTED_VOUCHER_CORRECTION", feedback.single().sourceType)
        assertEquals("sms-learning", feedback.single().draftId)
    }

    @Test
    fun correctionReleasesOldStatementMatchAndDoesNotKeepItOnDifferentAmount() = runBlocking {
        insertOriginalVoucher()
        database.bankStatementTransactionDao().insert(
            BankStatementTransactionEntity(
                statementRowId = "statement-row",
                importBatchId = "batch-1",
                sourceFileName = "statement.csv",
                bankLedgerId = "bank",
                transactionDate = 1_699_000_000_000L,
                narration = "Original bank payment",
                direction = "DEBIT",
                amountPaise = 15_000L,
                transactionReference = "UTR-123456",
                sourceRowNumber = 2,
                sourceFingerprint = "statement-fingerprint",
                status = "MATCHED",
                matchedJournalEntryId = "original-entry"
            )
        )

        val result = service.correctVoucher(
            context = context,
            originalVoucherId = "original",
            correctedNarration = "Corrected amount",
            correctedLines = listOf(
                JournalLineEntity("new-bank", "preview", "bank", 0L, 17_000L),
                JournalLineEntity("new-expense", "preview", "expense", 17_000L, 0L)
            ),
            correctionDate = 1_800_000_000_000L,
            correctedVoucherDate = 1_699_000_000_000L
        )

        assertTrue(result.message, result.success)
        val row = database.bankStatementTransactionDao().getById("statement-row")!!
        assertEquals("IMPORTED", row.status)
        assertEquals(null, row.matchedJournalEntryId)
    }

    @Test
    fun correctionAdjustsLinkedLoanRegisterByReplacementGlAmount() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "loan",
                ledgerCode = "2201",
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
                outstandingPaise = 85_000L,
                startDate = 1_690_000_000_000L,
                linkedLedgerId = "loan",
                status = "OVERDUE"
            )
        )
        database.voucherDao().insert(
            VoucherEntity(
                voucherId = "original",
                voucherNumber = "PV-2026-00001",
                voucherType = "PAYMENT",
                voucherDate = 1_700_000_000_000L,
                narration = "Loan repayment"
            )
        )
        database.journalEntryDao().insert(
            JournalEntryEntity(
                "original-entry", "original", 1_699_000_000_000L,
                sourceType = "VOUCHER"
            )
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("bank-line", "original-entry", "bank", 0L, 15_000L),
                JournalLineEntity("loan-line", "original-entry", "loan", 15_000L, 0L)
            )
        )
        database.draftTransactionDao().insert(
            DraftTransactionEntity(
                draftId = "loan-sms",
                sourceType = "SMS",
                transactionDate = 1_700_000_000_000L,
                amountPaise = 15_000L,
                direction = "DEBIT",
                merchantOrParty = "ABC Finance",
                narration = "Loan repayment",
                status = "POSTED",
                postedVoucherId = "original",
                confirmedPurpose = "LOAN_REPAYMENT",
                loanRegisterEffectChecked = true,
                loanRegisterEffectApplied = true,
                loanRegisterEffectLoanId = "loan-register",
                loanRegisterEffectAmountPaise = 15_000L,
                loanRegisterPreviousStatus = "OVERDUE"
            )
        )

        val result = service.correctVoucher(
            context = context,
            originalVoucherId = "original",
            correctedNarration = "Corrected loan repayment",
            correctedLines = listOf(
                JournalLineEntity("new-bank", "preview", "bank", 0L, 17_000L),
                JournalLineEntity("new-loan", "preview", "loan", 17_000L, 0L)
            ),
            correctionDate = 1_800_000_000_000L
        )

        assertTrue(result.message, result.success)
        val loan = database.personalLoanAccountDao().getById("loan-register")!!
        assertEquals(83_000L, loan.outstandingPaise)
        assertEquals("OVERDUE", loan.status)
        val replacement = database.voucherDao().getAll().single {
            it.voucherId != "original" && it.voucherType == "PAYMENT"
        }
        val draft = database.draftTransactionDao().getById("loan-sms")!!
        assertEquals(replacement.voucherId, draft.postedVoucherId)
        assertEquals(17_000L, draft.amountPaise)
    }

    @Test
    fun correctionRelinksCardPaymentAllocationsOnlyToValidReplacement() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "card",
                ledgerCode = "CC01",
                ledgerName = "Family Credit Card",
                accountType = "LIABILITY",
                accountSubType = "CREDIT_CARD",
                normalBalance = "CREDIT"
            )
        )
        database.voucherDao().insert(
            VoucherEntity("original", "PV-CARD-1", "PAYMENT", 1_700_000_000_000L, "Card bill payment")
        )
        database.journalEntryDao().insert(
            JournalEntryEntity("original-entry", "original", 1_700_000_000_000L)
        )
        database.journalLineDao().insertAll(
            listOf(
                JournalLineEntity("card-line", "original-entry", "card", 15_000L, 0L),
                JournalLineEntity("bank-line", "original-entry", "bank", 0L, 15_000L)
            )
        )
        database.creditCardStatementDao().insertStatement(
            CreditCardStatementEntity(
                statementId = "card-statement",
                cardLedgerId = "card",
                statementDate = 1_700_000_000_000L,
                dueDate = 1_702_000_000_000L,
                totalDuePaise = 20_000L
            )
        )
        database.creditCardStatementDao().insertAllocation(
            CreditCardPaymentAllocationEntity(
                allocationId = "card-allocation",
                statementId = "card-statement",
                voucherId = "original",
                allocatedAmountPaise = 10_000L
            )
        )

        val result = service.correctVoucher(
            context = context,
            originalVoucherId = "original",
            correctedNarration = "Corrected card bill payment",
            correctedLines = listOf(
                JournalLineEntity("new-card", "preview", "card", 17_000L, 0L),
                JournalLineEntity("new-bank", "preview", "bank", 0L, 17_000L)
            ),
            correctionDate = 1_800_000_000_000L
        )

        assertTrue(result.message, result.success)
        val replacement = database.voucherDao().getAll().single {
            it.voucherId != "original" && it.voucherType == "PAYMENT"
        }
        val allocations = database.creditCardStatementDao().getAllAllocations()
        assertEquals(2, allocations.size)
        val originalAllocation = allocations.single { it.allocationId == "card-allocation" }
        assertFalse(originalAllocation.isActive)
        assertEquals("original", originalAllocation.voucherId)
        val replacementAllocation = allocations.single { it.isActive }
        assertEquals(replacement.voucherId, replacementAllocation.voucherId)
    }

    @Test
    fun correctionRelinksFamilyExpenseAllocationsToReplacementVoucher() = runBlocking {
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

        val result = service.correctVoucher(
            context = context,
            originalVoucherId = "original",
            correctedNarration = "Corrected grocery purchase",
            correctedLines = listOf(
                JournalLineEntity("new-bank", "preview", "bank", 0L, 15_000L),
                JournalLineEntity("new-expense", "preview", "expense", 15_000L, 0L)
            ),
            correctionDate = 1_800_000_000_000L
        )

        assertTrue(result.message, result.success)
        val replacement = database.voucherDao().getAll().single {
            it.voucherId != "original" && it.voucherType == "PAYMENT"
        }
        val allocations = database.expenseAllocationDao().getAll()
        assertEquals(2, allocations.size)
        val originalAllocation = allocations.single { it.allocationId == "family-allocation" }
        assertFalse(originalAllocation.isActive)
        assertEquals("original", originalAllocation.voucherId)
        val replacementAllocation = allocations.single { it.isActive }
        assertEquals(replacement.voucherId, replacementAllocation.voucherId)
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
                postingDate = 1_699_000_000_000L,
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
                JournalLineEntity("bank-line", "original-entry", "bank", 0L, 15_000L),
                JournalLineEntity("expense-line", "original-entry", "expense", 15_000L, 0L)
            )
        )
    }
}
