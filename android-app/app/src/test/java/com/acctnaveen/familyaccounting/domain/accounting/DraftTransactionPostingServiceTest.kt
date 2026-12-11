package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DraftTransactionPostingServiceTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var service: DraftTransactionPostingService

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        service = DraftTransactionPostingService { database }

        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = BANK_LEDGER,
                ledgerCode = "BANK001",
                ledgerName = "Test Bank",
                accountType = "ASSET",
                accountSubType = "BANK"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = EXPENSE_LEDGER,
                ledgerCode = "EXP001",
                ledgerName = "Test Expense",
                accountType = "EXPENSE"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = INCOME_LEDGER,
                ledgerCode = "INC001",
                ledgerName = "Test Income",
                accountType = "INCOME"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = CARD_LIABILITY_LEDGER,
                ledgerCode = "CARD001",
                ledgerName = "Credit Card Payable",
                accountType = "LIABILITY"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = LOAN_LIABILITY_LEDGER,
                ledgerCode = "LOANPAY001",
                ledgerName = "Home Loan Payable",
                accountType = "LIABILITY"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = CHARGES_LEDGER,
                ledgerCode = "CHG001",
                ledgerName = "Bank Charges",
                accountType = "EXPENSE"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = LOAN_RECEIVABLE_LEDGER,
                ledgerCode = "LOANREC001",
                ledgerName = "Loans Given",
                accountType = "ASSET"
            )
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun personToPersonTransferCannotPostBeforePurposeConfirmation() = runBlocking {
        database.draftTransactionDao().insert(
            draft("p2p", "DEBIT").copy(
                counterpartyType = "PERSON",
                requiresPurposeConfirmation = true,
                eventKind = "ACTUAL_DEBIT"
            )
        )

        val result = service.postDraft(context, "p2p", BANK_LEDGER, EXPENSE_LEDGER)

        assertFalse(result.success)
        assertTrue(result.message.contains("confirm"))
        assertTrue(database.voucherDao().getAll().isEmpty())
    }

    @Test
    fun unknownPurposeCannotPostUntilUserConfirmsClassification() = runBlocking {
        database.draftTransactionDao().insert(
            draft("unknown-purpose", "DEBIT").copy(
                suggestedPurpose = "UNKNOWN",
                confirmedPurpose = null,
                requiresPurposeConfirmation = false
            )
        )

        val result = service.postDraft(
            context,
            "unknown-purpose",
            BANK_LEDGER,
            EXPENSE_LEDGER
        )

        assertFalse(result.success)
        assertTrue(result.message.contains("purpose", ignoreCase = true))
        assertTrue(database.voucherDao().getAll().isEmpty())
    }

    @Test
    fun debitDraft_postsPaymentWithBalancedJournalLines() = runBlocking {
        database.draftTransactionDao().insert(draft("debit", "DEBIT"))

        val result = service.postDraft(
            context,
            "debit",
            BANK_LEDGER,
            EXPENSE_LEDGER
        )

        assertTrue(result.message, result.success)
        assertNotNull(result.voucherId)
        val vouchers = database.voucherDao().getAll()
        val entries = database.journalEntryDao().getAll()
        val lines = database.journalLineDao().getAll()

        assertEquals(1, vouchers.size)
        assertEquals("PAYMENT", vouchers.single().voucherType)
        assertEquals(1, entries.size)
        assertEquals(2, lines.size)
        assertEquals(25_000L, lines.sumOf { it.debitAmountPaise })
        assertEquals(25_000L, lines.sumOf { it.creditAmountPaise })
        assertEquals("POSTED", database.draftTransactionDao().getById("debit")?.status)
        assertEquals(result.voucherId, database.draftTransactionDao().getById("debit")?.postedVoucherId)
        assertAllPostedEntriesHaveFinancialYearMetadata()
    }

    @Test
    fun creditDraft_postsReceiptWithBalancedJournalLines() = runBlocking {
        database.draftTransactionDao().insert(draft("credit", "CREDIT"))

        val result = service.postDraft(
            context,
            "credit",
            BANK_LEDGER,
            INCOME_LEDGER
        )

        assertTrue(result.message, result.success)
        val voucher = database.voucherDao().getAll().single()
        val lines = database.journalLineDao().getAll()

        assertEquals("RECEIPT", voucher.voucherType)
        assertEquals(25_000L, lines.sumOf { it.debitAmountPaise })
        assertEquals(25_000L, lines.sumOf { it.creditAmountPaise })
        assertEquals(2, lines.size)
        assertAllPostedEntriesHaveFinancialYearMetadata()
    }

    @Test
    fun confirmedOwnAccountTransferPostsExactlyOneContraAndLinksBothSmsDrafts() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = SECOND_BANK_LEDGER,
                ledgerCode = "BANK002",
                ledgerName = "Second Bank",
                accountType = "ASSET"
            )
        )
        database.bankAccountDao().insertIfNotExists(
            BankAccountEntity(
                accountId = "bank-account-one",
                bankName = "Test Bank",
                accountLast4 = "1111",
                ledgerId = BANK_LEDGER
            )
        )
        database.bankAccountDao().insertIfNotExists(
            BankAccountEntity(
                accountId = "bank-account-two",
                bankName = "Second Bank",
                accountLast4 = "2222",
                ledgerId = SECOND_BANK_LEDGER
            )
        )
        database.draftTransactionDao().insert(
            draft("outgoing-transfer", "DEBIT").copy(
                bankName = "Test Bank",
                accountLast4 = "1111",
                transactionReference = "UTR-12345",
                eventKind = "ACTUAL_DEBIT"
            )
        )
        database.draftTransactionDao().insert(
            draft("incoming-transfer", "CREDIT").copy(
                transactionDate = 1_700_086_400_000L,
                bankName = "Second Bank",
                accountLast4 = "2222",
                transactionReference = "UTR-12345",
                eventKind = "ACTUAL_CREDIT"
            )
        )

        val result = service.postConfirmedContraPair(
            context = context,
            outgoingDraftId = "outgoing-transfer",
            incomingDraftId = "incoming-transfer",
            outgoingBankLedgerId = BANK_LEDGER,
            incomingBankLedgerId = SECOND_BANK_LEDGER,
            userConfirmed = true,
            editedAmountPaise = 30_000L,
            editedVoucherDate = 1_700_172_800_000L,
            editedNarration = "Corrected own-account transfer"
        )

        assertTrue(result.message, result.success)
        val vouchers = database.voucherDao().getAll()
        val lines = database.journalLineDao().getAll()
        val outgoing = database.draftTransactionDao().getById("outgoing-transfer")
        val incoming = database.draftTransactionDao().getById("incoming-transfer")
        assertEquals(1, vouchers.size)
        assertEquals("CONTRA", vouchers.single().voucherType)
        val postedEntry = database.journalEntryDao().getAll().single()
        assertEquals(1_700_172_800_000L, vouchers.single().voucherDate)
        assertEquals("Corrected own-account transfer", vouchers.single().narration)
        assertEquals(vouchers.single().voucherDate, postedEntry.postingDate)
        assertEquals(2, lines.size)
        assertEquals(30_000L, lines.sumOf { it.debitAmountPaise })
        assertEquals(30_000L, lines.sumOf { it.creditAmountPaise })
        assertEquals(30_000L, outgoing?.amountPaise)
        assertEquals(30_000L, incoming?.amountPaise)
        assertEquals(result.voucherId, outgoing?.postedVoucherId)
        assertEquals(result.voucherId, incoming?.postedVoucherId)
        assertEquals("POSTED", outgoing?.status)
        assertEquals("POSTED", incoming?.status)
        assertEquals(1, database.journalEntryDao().getAll().size)
        assertAllPostedEntriesHaveFinancialYearMetadata()
    }

    @Test
    fun contraPostingRejectsLinkedAssetWithExplicitFixedAssetSubtype() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "fixed-bank-property",
                ledgerCode = "BANKFIXED",
                ledgerName = "Bank Property",
                accountType = "ASSET",
                accountSubType = "FIXED_ASSET"
            )
        )
        database.bankAccountDao().insertIfNotExists(
            BankAccountEntity("fixed-bank-account", "Test Bank", "1111", ledgerId = "fixed-bank-property")
        )
        database.bankAccountDao().insertIfNotExists(
            BankAccountEntity("valid-bank-account", "Second Bank", "2222", ledgerId = BANK_LEDGER)
        )
        database.draftTransactionDao().insert(
            draft("fixed-bank-outgoing", "DEBIT").copy(
                bankName = "Test Bank", accountLast4 = "1111",
                transactionReference = "UTR-FIXED-001", eventKind = "ACTUAL_DEBIT"
            )
        )
        database.draftTransactionDao().insert(
            draft("fixed-bank-incoming", "CREDIT").copy(
                bankName = "Second Bank", accountLast4 = "2222",
                transactionDate = 1_700_086_400_000L,
                transactionReference = "UTR-FIXED-001", eventKind = "ACTUAL_CREDIT"
            )
        )

        val result = service.postConfirmedContraPair(
            context, "fixed-bank-outgoing", "fixed-bank-incoming",
            "fixed-bank-property", BANK_LEDGER, userConfirmed = true
        )

        assertFalse(result.success)
        assertTrue(result.message.contains("correctly classified Bank", ignoreCase = true))
        assertTrue(database.voucherDao().getAll().isEmpty())
        assertEquals("READY", database.draftTransactionDao().getById("fixed-bank-outgoing")?.status)
        assertEquals("READY", database.draftTransactionDao().getById("fixed-bank-incoming")?.status)
    }

    @Test
    fun loanRecoveryReducesLinkedPersonalLoanOutstandingAtomically() = runBlocking {
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "loan-given-1",
                partyName = "Rahul",
                loanDirection = "GIVEN",
                principalPaise = 50_000L,
                outstandingPaise = 30_000L,
                startDate = 1_700_000_000_000L,
                linkedLedgerId = LOAN_RECEIVABLE_LEDGER
            )
        )
        database.draftTransactionDao().insert(
            draft("loan-recovery", "CREDIT").copy(
                confirmedPurpose = "LOAN_RECOVERY",
                eventKind = "ACTUAL_CREDIT",
                merchantOrParty = "Rahul"
            )
        )

        val result = service.postDraft(
            context,
            "loan-recovery",
            BANK_LEDGER,
            LOAN_RECEIVABLE_LEDGER,
            editedJournalLines = listOf(
                com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity(
                    lineId = "common-form-dr",
                    entryId = "common-form-entry",
                    ledgerId = BANK_LEDGER,
                    debitAmountPaise = 25_000L,
                    creditAmountPaise = 0L
                ),
                com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity(
                    lineId = "common-form-cr",
                    entryId = "common-form-entry",
                    ledgerId = LOAN_RECEIVABLE_LEDGER,
                    debitAmountPaise = 0L,
                    creditAmountPaise = 25_000L
                )
            )
        )

        assertTrue(result.message, result.success)
        assertEquals(
            5_000L,
            database.personalLoanAccountDao().getById("loan-given-1")?.outstandingPaise
        )
        val lines = database.journalLineDao().getAll()
        assertEquals(25_000L, lines.sumOf { it.debitAmountPaise })
        assertEquals(25_000L, lines.sumOf { it.creditAmountPaise })
        assertAllPostedEntriesHaveFinancialYearMetadata()
    }


    @Test
    fun loanRepaymentAndRecoveryRequireAResolvedLoanRegister() = runBlocking {
        database.draftTransactionDao().insert(
            draft("missing-loan-repayment", "DEBIT").copy(
                confirmedPurpose = "LOAN_REPAYMENT",
                eventKind = "ACTUAL_DEBIT",
                merchantOrParty = "Unknown lender"
            )
        )
        database.draftTransactionDao().insert(
            draft("missing-loan-recovery", "CREDIT").copy(
                confirmedPurpose = "LOAN_RECOVERY",
                eventKind = "ACTUAL_CREDIT",
                merchantOrParty = "Unknown borrower"
            )
        )

        val repayment = service.postDraft(
            context, "missing-loan-repayment", BANK_LEDGER, LOAN_LIABILITY_LEDGER
        )
        val recovery = service.postDraft(
            context, "missing-loan-recovery", BANK_LEDGER, LOAN_RECEIVABLE_LEDGER
        )

        assertFalse(repayment.success)
        assertTrue(repayment.message.contains("loan register", ignoreCase = true))
        assertFalse(recovery.success)
        assertTrue(recovery.message.contains("loan register", ignoreCase = true))
        assertTrue(database.voucherDao().getAll().isEmpty())
        assertTrue(database.journalEntryDao().getAll().isEmpty())
        assertEquals("READY", database.draftTransactionDao().getById("missing-loan-repayment")?.status)
        assertEquals("READY", database.draftTransactionDao().getById("missing-loan-recovery")?.status)
    }

    @Test
    fun loanDisbursementCreatesAndUpdatesTheLinkedLoanRegister() = runBlocking {
        database.draftTransactionDao().insert(
            draft("loan-given-sms", "DEBIT").copy(
                confirmedPurpose = "LOAN_GIVEN",
                eventKind = "ACTUAL_DEBIT",
                merchantOrParty = "Rahul"
            )
        )

        val first = service.postDraft(
            context, "loan-given-sms", BANK_LEDGER, LOAN_RECEIVABLE_LEDGER
        )

        assertTrue(first.message, first.success)
        val register = database.personalLoanAccountDao()
            .findActiveByLedgerIdAndPartyName(LOAN_RECEIVABLE_LEDGER, "Rahul")
        assertNotNull(register)
        assertEquals("GIVEN", register!!.loanDirection)
        assertEquals(25_000L, register.principalPaise)
        assertEquals(25_000L, register.outstandingPaise)

        database.draftTransactionDao().insert(
            draft("loan-given-second-sms", "DEBIT").copy(
                confirmedPurpose = "LOAN_GIVEN",
                eventKind = "ACTUAL_DEBIT",
                merchantOrParty = "Rahul"
            )
        )
        val second = service.postDraft(
            context, "loan-given-second-sms", BANK_LEDGER, LOAN_RECEIVABLE_LEDGER
        )
        assertTrue(second.message, second.success)
        val updatedRegister = database.personalLoanAccountDao()
            .findActiveByLedgerIdAndPartyName(LOAN_RECEIVABLE_LEDGER, "Rahul")
        assertEquals(50_000L, updatedRegister?.principalPaise)
        assertEquals(50_000L, updatedRegister?.outstandingPaise)

        database.draftTransactionDao().insert(
            draft("loan-received-sms", "CREDIT").copy(
                confirmedPurpose = "LOAN_RECEIVED",
                eventKind = "ACTUAL_CREDIT",
                merchantOrParty = "ABC Finance"
            )
        )
        val received = service.postDraft(
            context, "loan-received-sms", BANK_LEDGER, LOAN_LIABILITY_LEDGER
        )
        assertTrue(received.message, received.success)
        val borrowedRegister = database.personalLoanAccountDao()
            .findActiveByLedgerIdAndPartyName(LOAN_LIABILITY_LEDGER, "ABC Finance")
        assertNotNull(borrowedRegister)
        assertEquals("TAKEN", borrowedRegister!!.loanDirection)
        assertEquals(25_000L, borrowedRegister.principalPaise)
        assertEquals(25_000L, borrowedRegister.outstandingPaise)
    }

    @Test
    fun loanRepaymentWithInterestUsesSplitWorkflowAndReducesPrincipalOnly() = runBlocking {
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "interest-split-loan",
                partyName = "HDFC Home Loan",
                loanDirection = "TAKEN",
                principalPaise = 100_000L,
                outstandingPaise = 80_000L,
                startDate = 1_700_000_000_000L,
                linkedLedgerId = LOAN_LIABILITY_LEDGER
            )
        )
        database.draftTransactionDao().insert(
            draft("loan-with-interest", "DEBIT").copy(
                eventKind = "ACTUAL_DEBIT",
                suggestedPurpose = "LOAN_REPAYMENT_WITH_INTEREST",
                confirmedPurpose = "LOAN_REPAYMENT_WITH_INTEREST",
                requiresPurposeConfirmation = true,
                merchantOrParty = "HDFC Home Loan"
            )
        )

        val result = service.postEmiDraft(
            context = context,
            draftId = "loan-with-interest",
            bankLedgerId = BANK_LEDGER,
            loanLiabilityLedgerId = LOAN_LIABILITY_LEDGER,
            interestExpenseLedgerId = EXPENSE_LEDGER,
            chargesExpenseLedgerId = CHARGES_LEDGER,
            principalPaise = 18_000L,
            interestPaise = 6_000L,
            chargesPaise = 1_000L
        )

        assertTrue(result.message, result.success)
        assertEquals(4, database.journalLineDao().getAll().size)
        assertEquals(25_000L, database.journalLineDao().getAll().sumOf { it.debitAmountPaise })
        assertEquals(25_000L, database.journalLineDao().getAll().sumOf { it.creditAmountPaise })
        assertEquals(
            62_000L,
            database.personalLoanAccountDao().getById("interest-split-loan")?.outstandingPaise
        )
        assertEquals("POSTED", database.draftTransactionDao().getById("loan-with-interest")?.status)
    }

    @Test
    fun closedFinancialYearRejectsSmsPostingAndRollsBackLoanRegisterUpdate() = runBlocking {
        val transactionDate = 1_700_000_000_000L
        database.financialYearDao().insert(
            FinancialYearResolver.entityFor(
                FinancialYearResolver.periodForEpochMillis(transactionDate)
            ).copy(status = "CLOSED")
        )
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "closed-year-loan",
                partyName = "HDFC",
                loanDirection = "TAKEN",
                principalPaise = 50_000L,
                outstandingPaise = 30_000L,
                startDate = transactionDate,
                linkedLedgerId = LOAN_LIABILITY_LEDGER
            )
        )
        database.draftTransactionDao().insert(
            draft("closed-year-repayment", "DEBIT").copy(
                transactionDate = transactionDate,
                confirmedPurpose = "LOAN_REPAYMENT",
                eventKind = "ACTUAL_DEBIT",
                merchantOrParty = "HDFC"
            )
        )

        val result = service.postDraft(
            context,
            "closed-year-repayment",
            BANK_LEDGER,
            LOAN_LIABILITY_LEDGER
        )

        assertFalse(result.success)
        assertTrue(result.message.contains("closed", ignoreCase = true))
        assertTrue(database.voucherDao().getAll().isEmpty())
        assertTrue(database.journalEntryDao().getAll().isEmpty())
        assertTrue(database.journalLineDao().getAll().isEmpty())
        assertEquals(
            30_000L,
            database.personalLoanAccountDao().getById("closed-year-loan")?.outstandingPaise
        )
        assertEquals(
            "READY",
            database.draftTransactionDao().getById("closed-year-repayment")?.status
        )
    }

    @Test
    fun postingSameDraftTwice_doesNotCreateSecondVoucher() = runBlocking {
        database.draftTransactionDao().insert(draft("once", "DEBIT"))

        val first = service.postDraft(context, "once", BANK_LEDGER, EXPENSE_LEDGER)
        val second = service.postDraft(context, "once", BANK_LEDGER, EXPENSE_LEDGER)

        assertTrue(first.success)
        assertFalse(second.success)
        assertEquals(first.voucherId, second.voucherId)
        assertEquals(1, database.voucherDao().getAll().size)
        assertEquals(1, database.journalEntryDao().getAll().size)
        assertEquals(2, database.journalLineDao().getAll().size)
    }

    @Test
    fun concurrentDifferentDraftsReceiveUniqueVoucherNumbersAndBothPost() = runBlocking {
        database.draftTransactionDao().insert(draft("parallel-one", "DEBIT"))
        database.draftTransactionDao().insert(draft("parallel-two", "DEBIT"))

        val results = coroutineScope {
            listOf(
                async(Dispatchers.IO) {
                    service.postDraft(context, "parallel-one", BANK_LEDGER, EXPENSE_LEDGER)
                },
                async(Dispatchers.IO) {
                    service.postDraft(context, "parallel-two", BANK_LEDGER, EXPENSE_LEDGER)
                }
            ).awaitAll()
        }

        assertTrue(results.all { it.success })
        val vouchers = database.voucherDao().getAll()
        assertEquals(2, vouchers.size)
        assertEquals(2, vouchers.map { it.voucherNumber }.distinct().size)
        assertEquals(
            setOf("PV-2023-00001", "PV-2023-00002"),
            vouchers.map { it.voucherNumber }.toSet()
        )
        assertEquals(2, database.journalEntryDao().getAll().size)
        assertEquals(4, database.journalLineDao().getAll().size)
        assertEquals("POSTED", database.draftTransactionDao().getById("parallel-one")?.status)
        assertEquals("POSTED", database.draftTransactionDao().getById("parallel-two")?.status)
        assertAllPostedEntriesHaveFinancialYearMetadata()
    }

    @Test
    fun concurrentAttemptsToPostSameDraftCreateOnlyOneVoucher() = runBlocking {
        database.draftTransactionDao().insert(draft("parallel-same", "DEBIT"))

        val results = coroutineScope {
            listOf(
                async(Dispatchers.IO) {
                    service.postDraft(context, "parallel-same", BANK_LEDGER, EXPENSE_LEDGER)
                },
                async(Dispatchers.IO) {
                    service.postDraft(context, "parallel-same", BANK_LEDGER, EXPENSE_LEDGER)
                }
            ).awaitAll()
        }

        assertEquals(1, results.count { it.success })
        assertEquals(1, database.voucherDao().getAll().size)
        assertEquals(1, database.journalEntryDao().getAll().size)
        assertEquals(2, database.journalLineDao().getAll().size)
        assertEquals("POSTED", database.draftTransactionDao().getById("parallel-same")?.status)
    }

    @Test
    fun journalInsertFailure_rollsBackVoucherEntryAndDraftStatus() = runBlocking {
        database.draftTransactionDao().insert(draft("rollback", "DEBIT"))
        database.openHelper.writableDatabase.execSQL(
            """
            CREATE TRIGGER fail_journal_line_insert
            BEFORE INSERT ON journal_lines
            BEGIN
                SELECT RAISE(ABORT, 'forced journal line failure');
            END
            """.trimIndent()
        )

        val result = service.postDraft(
            context,
            "rollback",
            BANK_LEDGER,
            EXPENSE_LEDGER
        )

        assertFalse(result.success)
        assertTrue(database.voucherDao().getAll().isEmpty())
        assertTrue(database.journalEntryDao().getAll().isEmpty())
        assertTrue(database.journalLineDao().getAll().isEmpty())
        assertEquals("READY", database.draftTransactionDao().getById("rollback")?.status)
        assertNull(database.draftTransactionDao().getById("rollback")?.postedVoucherId)
    }

    @Test
    fun duplicateFingerprint_blocksPostingWithoutCreatingVoucher() = runBlocking {
        database.draftTransactionDao().insert(
            draft("original", "DEBIT", fingerprint = "same-fingerprint")
        )
        database.draftTransactionDao().insert(
            draft("second", "DEBIT", fingerprint = "same-fingerprint")
        )

        val result = service.postDraft(
            context,
            "second",
            BANK_LEDGER,
            EXPENSE_LEDGER
        )

        assertFalse(result.success)
        assertTrue(result.message.contains("matching SMS draft"))
        assertTrue(database.voucherDao().getAll().isEmpty())
        assertEquals("READY", database.draftTransactionDao().getById("second")?.status)
    }



    @Test
    fun creditCardPurchaseDebitsExpenseAndCreditsCardLiabilityWithoutBankMovement() = runBlocking {
        database.draftTransactionDao().insert(
            draft("card-purchase", "DEBIT").copy(
                amountPaise = 12_500L,
                eventKind = "ACTUAL_DEBIT",
                suggestedPurpose = "CARD_PURCHASE",
                merchantOrParty = "Amazon"
            )
        )

        val result = service.postCardPurchaseDraft(
            context, "card-purchase", CARD_LIABILITY_LEDGER, EXPENSE_LEDGER
        )

        assertTrue(result.message, result.success)
        val voucher = database.voucherDao().getAll().single()
        val lines = database.journalLineDao().getAll()
        assertEquals("JOURNAL", voucher.voucherType)
        assertEquals(12_500L, lines.sumOf { it.debitAmountPaise })
        assertEquals(12_500L, lines.sumOf { it.creditAmountPaise })
        assertEquals(12_500L, lines.single { it.ledgerId == EXPENSE_LEDGER }.debitAmountPaise)
        assertEquals(12_500L, lines.single { it.ledgerId == CARD_LIABILITY_LEDGER }.creditAmountPaise)
        assertFalse(lines.any { it.ledgerId == BANK_LEDGER })
        assertEquals("POSTED", database.draftTransactionDao().getById("card-purchase")?.status)
        assertAllPostedEntriesHaveFinancialYearMetadata()
    }

    @Test
    fun cardPurchasePostsEditedAmountPartyAndNarration() = runBlocking {
        database.draftTransactionDao().insert(
            draft("card-purchase-edited", "DEBIT").copy(
                amountPaise = 12_500L,
                eventKind = "ACTUAL_DEBIT",
                suggestedPurpose = "CARD_PURCHASE",
                merchantOrParty = "Original merchant",
                narration = "Original card SMS"
            )
        )

        val result = service.postCardPurchaseDraft(
            context = context,
            draftId = "card-purchase-edited",
            cardLiabilityLedgerId = CARD_LIABILITY_LEDGER,
            expenseLedgerId = EXPENSE_LEDGER,
            editedAmountPaise = 15_750L,
            editedParty = "Corrected merchant",
            editedNarration = "Corrected purchase details"
        )

        assertTrue(result.message, result.success)
        val postedDraft = database.draftTransactionDao().getById("card-purchase-edited")!!
        assertEquals(15_750L, postedDraft.amountPaise)
        assertEquals("Corrected merchant", postedDraft.merchantOrParty)
        assertEquals("Corrected purchase details", postedDraft.narration)
        val voucher = database.voucherDao().getAll().single()
        assertTrue(voucher.narration.contains("Corrected merchant"))
        assertTrue(voucher.narration.contains("Corrected purchase details"))
        assertEquals(15_750L, database.journalLineDao().getAll().sumOf { it.debitAmountPaise })
        assertEquals(15_750L, database.journalLineDao().getAll().sumOf { it.creditAmountPaise })
        assertAllPostedEntriesHaveFinancialYearMetadata()
    }

    @Test
    fun emiPostingSplitsPrincipalInterestAndChargesAndReducesLoanRegister() = runBlocking {
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "home-loan",
                partyName = "HDFC Home Loan",
                loanDirection = "TAKEN",
                principalPaise = 100_000L,
                outstandingPaise = 80_000L,
                startDate = 1_700_000_000_000L,
                linkedLedgerId = LOAN_LIABILITY_LEDGER
            )
        )
        database.draftTransactionDao().insert(
            draft("emi", "DEBIT").copy(
                amountPaise = 25_000L,
                eventKind = "ACTUAL_DEBIT",
                suggestedPurpose = "EMI_PAYMENT",
                confirmedPurpose = "EMI_PAYMENT",
                requiresPurposeConfirmation = true,
                merchantOrParty = "HDFC Home Loan"
            )
        )

        val result = service.postEmiDraft(
            context = context,
            draftId = "emi",
            bankLedgerId = BANK_LEDGER,
            loanLiabilityLedgerId = LOAN_LIABILITY_LEDGER,
            interestExpenseLedgerId = EXPENSE_LEDGER,
            chargesExpenseLedgerId = CHARGES_LEDGER,
            principalPaise = 18_000L,
            interestPaise = 6_000L,
            chargesPaise = 1_000L
        )

        assertTrue(result.message, result.success)
        val lines = database.journalLineDao().getAll()
        assertEquals(4, lines.size)
        assertEquals(25_000L, lines.sumOf { it.debitAmountPaise })
        assertEquals(25_000L, lines.sumOf { it.creditAmountPaise })
        assertEquals(18_000L, lines.single { it.ledgerId == LOAN_LIABILITY_LEDGER }.debitAmountPaise)
        assertEquals(6_000L, lines.single { it.ledgerId == EXPENSE_LEDGER }.debitAmountPaise)
        assertEquals(1_000L, lines.single { it.ledgerId == CHARGES_LEDGER }.debitAmountPaise)
        assertEquals(62_000L, database.personalLoanAccountDao().getById("home-loan")?.outstandingPaise)
        val postedDraft = database.draftTransactionDao().getById("emi")!!
        assertEquals("POSTED", postedDraft.status)
        assertTrue(postedDraft.loanRegisterEffectChecked)
        assertTrue(postedDraft.loanRegisterEffectApplied)
        assertEquals("home-loan", postedDraft.loanRegisterEffectLoanId)
        assertEquals(18_000L, postedDraft.loanRegisterEffectAmountPaise)
        assertAllPostedEntriesHaveFinancialYearMetadata()
    }


    @Test
    fun emiPostingRejectsFixedAssetEvenWhenItsNameLooksLikeABank() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "fixed-bank-property",
                ledgerCode = "BANKFIXED",
                ledgerName = "Bank Property",
                accountType = "ASSET",
                accountSubType = "FIXED_ASSET"
            )
        )
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "fixed-bank-loan",
                partyName = "HDFC Home Loan",
                loanDirection = "TAKEN",
                principalPaise = 100_000L,
                outstandingPaise = 80_000L,
                startDate = 1_700_000_000_000L,
                linkedLedgerId = LOAN_LIABILITY_LEDGER
            )
        )
        database.draftTransactionDao().insert(
            draft("emi-fixed-bank", "DEBIT").copy(
                eventKind = "ACTUAL_DEBIT",
                suggestedPurpose = "EMI_PAYMENT",
                confirmedPurpose = "EMI_PAYMENT",
                requiresPurposeConfirmation = true,
                merchantOrParty = "HDFC Home Loan"
            )
        )

        val result = service.postEmiDraft(
            context, "emi-fixed-bank", "fixed-bank-property", LOAN_LIABILITY_LEDGER,
            EXPENSE_LEDGER, CHARGES_LEDGER,
            principalPaise = 18_000L, interestPaise = 6_000L, chargesPaise = 1_000L
        )

        assertFalse(result.success)
        assertTrue(result.message.contains("Bank ledger", ignoreCase = true))
        assertTrue(database.voucherDao().getAll().isEmpty())
        assertEquals(80_000L, database.personalLoanAccountDao().getById("fixed-bank-loan")?.outstandingPaise)
    }

    @Test
    fun emiPostingUsesCorrectedSmsAmountPartyAndNarration() = runBlocking {
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "home-loan-edited",
                partyName = "HDFC Home Loan",
                loanDirection = "TAKEN",
                principalPaise = 100_000L,
                outstandingPaise = 80_000L,
                startDate = 1_700_000_000_000L,
                linkedLedgerId = LOAN_LIABILITY_LEDGER
            )
        )
        database.draftTransactionDao().insert(
            draft("emi-edited", "DEBIT").copy(
                amountPaise = 25_000L,
                eventKind = "ACTUAL_DEBIT",
                suggestedPurpose = "EMI_PAYMENT",
                confirmedPurpose = "EMI_PAYMENT",
                requiresPurposeConfirmation = true,
                merchantOrParty = "Original lender",
                narration = "Original EMI SMS"
            )
        )

        val result = service.postEmiDraft(
            context = context,
            draftId = "emi-edited",
            bankLedgerId = BANK_LEDGER,
            loanLiabilityLedgerId = LOAN_LIABILITY_LEDGER,
            interestExpenseLedgerId = EXPENSE_LEDGER,
            chargesExpenseLedgerId = CHARGES_LEDGER,
            principalPaise = 18_000L,
            interestPaise = 7_000L,
            chargesPaise = 1_000L,
            editedAmountPaise = 26_000L,
            editedParty = "HDFC Home Loan",
            editedNarration = "Corrected EMI details"
        )

        assertTrue(result.message, result.success)
        val postedDraft = database.draftTransactionDao().getById("emi-edited")!!
        assertEquals(26_000L, postedDraft.amountPaise)
        assertEquals("HDFC Home Loan", postedDraft.merchantOrParty)
        assertEquals("Corrected EMI details", postedDraft.narration)
        val voucher = database.voucherDao().getAll().single()
        assertTrue(voucher.narration.contains("HDFC Home Loan"))
        assertTrue(voucher.narration.contains("Corrected EMI details"))
        assertEquals(62_000L, database.personalLoanAccountDao().getById("home-loan-edited")?.outstandingPaise)
        assertAllPostedEntriesHaveFinancialYearMetadata()
    }

    @Test
    fun emiPostingRequiresPartyWhenMultipleLoansShareOneLiabilityLedger() = runBlocking {
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "loan-one", partyName = "HDFC",
                loanDirection = "TAKEN", principalPaise = 100_000L,
                outstandingPaise = 80_000L, startDate = 1_700_000_000_000L,
                linkedLedgerId = LOAN_LIABILITY_LEDGER
            )
        )
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "loan-two", partyName = "SBI",
                loanDirection = "TAKEN", principalPaise = 200_000L,
                outstandingPaise = 180_000L, startDate = 1_700_000_000_000L,
                linkedLedgerId = LOAN_LIABILITY_LEDGER
            )
        )
        database.draftTransactionDao().insert(
            draft("emi-ambiguous-loan", "DEBIT").copy(
                amountPaise = 25_000L,
                eventKind = "ACTUAL_DEBIT",
                suggestedPurpose = "EMI_PAYMENT",
                confirmedPurpose = "EMI_PAYMENT",
                requiresPurposeConfirmation = true,
                merchantOrParty = null
            )
        )

        val result = service.postEmiDraft(
            context, "emi-ambiguous-loan", BANK_LEDGER, LOAN_LIABILITY_LEDGER,
            EXPENSE_LEDGER, CHARGES_LEDGER,
            principalPaise = 18_000L, interestPaise = 6_000L, chargesPaise = 1_000L
        )

        assertFalse(result.success)
        assertTrue(result.message.contains("More than one loan"))
        assertTrue(database.voucherDao().getAll().isEmpty())
        assertEquals(80_000L, database.personalLoanAccountDao().getById("loan-one")?.outstandingPaise)
        assertEquals(180_000L, database.personalLoanAccountDao().getById("loan-two")?.outstandingPaise)
    }

    @Test
    fun emiPostingRejectsSplitThatDoesNotEqualBankSmsAmount() = runBlocking {
        database.personalLoanAccountDao().insert(
            PersonalLoanAccountEntity(
                loanId = "home-loan",
                partyName = "HDFC Home Loan",
                loanDirection = "TAKEN",
                principalPaise = 100_000L,
                outstandingPaise = 80_000L,
                startDate = 1_700_000_000_000L,
                linkedLedgerId = LOAN_LIABILITY_LEDGER
            )
        )
        database.draftTransactionDao().insert(
            draft("emi-mismatch", "DEBIT").copy(
                amountPaise = 25_000L,
                eventKind = "ACTUAL_DEBIT",
                suggestedPurpose = "EMI_PAYMENT",
                confirmedPurpose = "EMI_PAYMENT",
                requiresPurposeConfirmation = true
            )
        )

        val result = service.postEmiDraft(
            context, "emi-mismatch", BANK_LEDGER, LOAN_LIABILITY_LEDGER,
            EXPENSE_LEDGER, CHARGES_LEDGER,
            principalPaise = 18_000L, interestPaise = 6_000L, chargesPaise = 500L
        )

        assertFalse(result.success)
        assertTrue(result.message.contains("equal", ignoreCase = true))
        assertTrue(database.voucherDao().getAll().isEmpty())
        assertEquals(80_000L, database.personalLoanAccountDao().getById("home-loan")?.outstandingPaise)
    }


    private suspend fun assertAllPostedEntriesHaveFinancialYearMetadata() {
        val entries = database.journalEntryDao().getAll()
        assertTrue("At least one posted journal entry is expected.", entries.isNotEmpty())
        assertTrue(
            "Every SMS/card/EMI/Contra journal entry must carry its Indian FY ID.",
            entries.all { it.financialYearId == "FY-2023" }
        )
        assertTrue(
            "Every new journal entry must have a deterministic posting sequence.",
            entries.all { (it.postingSequence ?: 0L) > 0L }
        )
        val integrity = GeneralLedgerIntegrityValidator().validate(
            lines = database.generalLedgerDao().getPostedLines(),
            entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines()
        )
        assertTrue(
            "Newly posted draft entries must be visible to validated GL reports: ${integrity.issues}",
            integrity.isComplete
        )
    }

    @Test
    fun smsPostingCannotDuplicateManualVoucherWithSameExternalReference() = runBlocking {
        database.voucherDao().insert(
            VoucherEntity(
                voucherId = "manual-voucher",
                voucherNumber = "MANUAL-001",
                voucherType = "PAYMENT",
                voucherDate = 1_700_000_000_000L,
                narration = "Manually entered UPI payment",
                externalReference = "UTR-1234567890"
            )
        )
        database.draftTransactionDao().insert(
            draft("sms-same-reference", "DEBIT").copy(
                transactionReference = "UTR-1234567890"
            )
        )

        val result = service.postDraft(
            context,
            "sms-same-reference",
            BANK_LEDGER,
            EXPENSE_LEDGER
        )

        assertFalse(result.success)
        assertTrue(result.message.contains("already linked", ignoreCase = true))
        assertEquals(1, database.voucherDao().getAll().size)
        assertTrue(database.journalEntryDao().getAll().isEmpty())
    }

    @Test
    fun postingSmsAfterStatementImportAutomaticallyLinksTheStatementRow() = runBlocking {
        val sourceDraft = draft("sms-with-statement", "DEBIT").copy(
            transactionReference = "UTR-1234567890"
        )
        database.draftTransactionDao().insert(sourceDraft)
        database.bankStatementTransactionDao().insert(
            BankStatementTransactionEntity(
                statementRowId = "statement-before-sms",
                importBatchId = "statement-batch",
                sourceFileName = "statement.csv",
                bankLedgerId = BANK_LEDGER,
                transactionDate = sourceDraft.transactionDate,
                narration = sourceDraft.narration,
                direction = "DEBIT",
                amountPaise = sourceDraft.amountPaise,
                transactionReference = sourceDraft.transactionReference,
                sourceRowNumber = 2,
                sourceFingerprint = "statement-fingerprint"
            )
        )

        val result = service.postDraft(
            context,
            sourceDraft.draftId,
            BANK_LEDGER,
            EXPENSE_LEDGER
        )
        val statementRow = database.bankStatementTransactionDao()
            .getById("statement-before-sms")
        val entry = database.journalEntryDao()
            .getByVoucherId(requireNotNull(result.voucherId)).single()

        assertTrue(result.message, result.success)
        assertEquals("MATCHED", statementRow?.status)
        assertEquals(entry.entryId, statementRow?.matchedJournalEntryId)
    }

    @Test
    fun manualMappingCanPostCompletedRefundOrReversalToAnyActiveLeafLedgers() = runBlocking {
        listOf("REFUND", "REVERSAL").forEach { eventKind ->
            val draftId = "manual-$eventKind"
            database.draftTransactionDao().insert(
                draft(draftId, "CREDIT").copy(
                    eventKind = eventKind,
                    suggestedPurpose = "REFUND"
                )
            )

            // Deliberately use unrelated ledger groups and ignore the SMS direction:
            // the user-selected first ledger is Dr and the second is Cr.
            val result = service.postDraft(
                context,
                draftId,
                LOAN_LIABILITY_LEDGER,
                EXPENSE_LEDGER,
                allowManualLedgerMapping = true
            )

            assertTrue(result.message, result.success)
            val postedDraft = database.draftTransactionDao().getById(draftId)!!
            val voucher = database.voucherDao().getAll().single { it.voucherId == postedDraft.postedVoucherId }
            assertEquals("JOURNAL", voucher.voucherType)
            assertTrue(voucher.narration.contains("Manual GL Mapping"))
            val entry = database.journalEntryDao().getByVoucherId(voucher.voucherId).single()
            val lines = database.journalLineDao().getByEntryIds(listOf(entry.entryId)).associateBy { it.ledgerId }
            assertEquals(25_000L, lines.getValue(LOAN_LIABILITY_LEDGER).debitAmountPaise)
            assertEquals(0L, lines.getValue(LOAN_LIABILITY_LEDGER).creditAmountPaise)
            assertEquals(0L, lines.getValue(EXPENSE_LEDGER).debitAmountPaise)
            assertEquals(25_000L, lines.getValue(EXPENSE_LEDGER).creditAmountPaise)
        }
    }

    @Test
    fun manualMappingPostsEditedAmountPartyAndNarrationWithoutSeparateDraftSave() = runBlocking {
        database.draftTransactionDao().insert(
            draft("manual-edited-values", "UNKNOWN").copy(
                amountPaise = 25_000L,
                eventKind = "UNKNOWN",
                narration = "Original extracted narration",
                merchantOrParty = "Original party"
            )
        )

        val result = service.postDraft(
            context = context,
            draftId = "manual-edited-values",
            bankLedgerId = LOAN_LIABILITY_LEDGER,
            categoryLedgerId = EXPENSE_LEDGER,
            allowManualLedgerMapping = true,
            editedAmountPaise = 31_275L,
            editedParty = "Corrected party",
            editedNarration = "User corrected SMS details"
        )

        assertTrue(result.message, result.success)
        val postedDraft = database.draftTransactionDao().getById("manual-edited-values")!!
        assertEquals(31_275L, postedDraft.amountPaise)
        assertEquals("Corrected party", postedDraft.merchantOrParty)
        assertEquals("User corrected SMS details", postedDraft.narration)
        val voucher = database.voucherDao().getAll().single()
        assertTrue(voucher.narration.contains("Corrected party"))
        assertTrue(voucher.narration.contains("User corrected SMS details"))
        val entry = database.journalEntryDao().getByVoucherId(voucher.voucherId).single()
        val lines = database.journalLineDao().getByEntryIds(listOf(entry.entryId)).associateBy { it.ledgerId }
        assertEquals(31_275L, lines.getValue(LOAN_LIABILITY_LEDGER).debitAmountPaise)
        assertEquals(31_275L, lines.getValue(EXPENSE_LEDGER).creditAmountPaise)
        assertEquals(31_275L, lines.values.sumOf { it.debitAmountPaise })
        assertEquals(31_275L, lines.values.sumOf { it.creditAmountPaise })
    }

    @Test
    fun manualMappingStillRejectsRemindersAndFailedOrInformationalMessages() = runBlocking {
        listOf("UPCOMING_REMINDER", "FAILED_TRANSACTION", "BALANCE_INFORMATION", "MANDATE_INFORMATION", "NON_FINANCIAL")
            .forEachIndexed { index, eventKind ->
                val draftId = "manual-blocked-$index"
                database.draftTransactionDao().insert(
                    draft(draftId, "DEBIT").copy(eventKind = eventKind)
                )

                val result = service.postDraft(
                    context,
                    draftId,
                    LOAN_LIABILITY_LEDGER,
                    EXPENSE_LEDGER,
                    allowManualLedgerMapping = true
                )

                assertFalse("$eventKind must remain non-postable", result.success)
            }
        assertTrue(database.voucherDao().getAll().isEmpty())
    }

    @Test
    fun refundAndReversalDraftsCannotBePostedAsIncomeWithoutOriginalMatching() = runBlocking {
        listOf("REFUND", "REVERSAL").forEach { eventKind ->
            val draftId = "unmatched-$eventKind"
            database.draftTransactionDao().insert(
                draft(draftId, "CREDIT").copy(
                    eventKind = eventKind,
                    suggestedPurpose = "REFUND"
                )
            )

            val result = service.postDraft(context, draftId, BANK_LEDGER, INCOME_LEDGER)

            assertFalse("$eventKind must not post before original-transaction matching", result.success)
            assertTrue(result.message.contains("matched", ignoreCase = true))
            assertTrue(database.voucherDao().getAll().isEmpty())
        }
    }

    private fun draft(
        id: String,
        direction: String,
        fingerprint: String? = null
    ) = DraftTransactionEntity(
        draftId = id,
        sourceType = "SMS",
        sourceFingerprint = fingerprint,
        transactionDate = 1_700_000_000_000L,
        amountPaise = 25_000L,
        currencyCode = "INR",
        direction = direction,
        narration = "Test transaction",
        status = "READY",
        suggestedPurpose = if (direction.equals("DEBIT", true)) "PERSONAL_EXPENSE" else "SALARY_OR_INCOME"
    )

    companion object {
        private const val BANK_LEDGER = "bank-ledger"
        private const val EXPENSE_LEDGER = "expense-ledger"
        private const val INCOME_LEDGER = "income-ledger"
        private const val LOAN_RECEIVABLE_LEDGER = "loan-receivable-ledger"
        private const val LOAN_LIABILITY_LEDGER = "loan-liability-ledger"
        private const val CARD_LIABILITY_LEDGER = "card-liability-ledger"
        private const val CHARGES_LEDGER = "charges-ledger"
        private const val SECOND_BANK_LEDGER = "second-bank-ledger"
    }
}
