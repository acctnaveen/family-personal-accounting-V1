package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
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
                accountType = "ASSET"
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
                ledgerId = LOAN_LEDGER,
                ledgerCode = "LOAN001",
                ledgerName = "Home Loan",
                accountType = "LIABILITY"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = CARD_LEDGER,
                ledgerCode = "CC001",
                ledgerName = "Credit Card",
                accountType = "LIABILITY"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = PAYABLE_LEDGER,
                ledgerCode = "PAY001",
                ledgerName = "Other Payable",
                accountType = "LIABILITY"
            )
        )
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = OTHER_ASSET_LEDGER,
                ledgerCode = "AST001",
                ledgerName = "Office Equipment",
                accountType = "ASSET"
            )
        )
    }

    @After
    fun tearDown() {
        database.close()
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
    fun loanRepayment_debitsLoanLiabilityAndCreditsBank() = runBlocking {
        database.draftTransactionDao().insert(draft("loan-repayment", "DEBIT"))
        val result = service.postDraft(
            context, "loan-repayment", BANK_LEDGER, LOAN_LEDGER, "LOAN_REPAYMENT"
        )
        assertTrue(result.message, result.success)
        val lines = database.journalLineDao().getAll().associateBy { it.ledgerId }
        assertEquals(25_000L, lines[LOAN_LEDGER]?.debitAmountPaise)
        assertEquals(25_000L, lines[BANK_LEDGER]?.creditAmountPaise)
    }

    @Test
    fun creditCardPayment_debitsCreditCardLiabilityAndCreditsBank() = runBlocking {
        database.draftTransactionDao().insert(draft("card-payment", "DEBIT"))
        val result = service.postDraft(
            context, "card-payment", BANK_LEDGER, CARD_LEDGER, "CREDIT_CARD_PAYMENT"
        )
        assertTrue(result.message, result.success)
        val lines = database.journalLineDao().getAll().associateBy { it.ledgerId }
        assertEquals(25_000L, lines[CARD_LEDGER]?.debitAmountPaise)
        assertEquals(25_000L, lines[BANK_LEDGER]?.creditAmountPaise)
    }

    @Test
    fun otherPayablePayment_debitsPayableLiabilityAndCreditsBank() = runBlocking {
        database.draftTransactionDao().insert(draft("payable-payment", "DEBIT"))
        val result = service.postDraft(
            context, "payable-payment", BANK_LEDGER, PAYABLE_LEDGER, "OTHER_PAYABLE"
        )
        assertTrue(result.message, result.success)
        val lines = database.journalLineDao().getAll().associateBy { it.ledgerId }
        assertEquals(25_000L, lines[PAYABLE_LEDGER]?.debitAmountPaise)
        assertEquals(25_000L, lines[BANK_LEDGER]?.creditAmountPaise)
    }

    @Test
    fun loanReceived_creditsLoanLiabilityAndDebitsBank() = runBlocking {
        database.draftTransactionDao().insert(draft("loan-received", "CREDIT"))
        val result = service.postDraft(
            context, "loan-received", BANK_LEDGER, LOAN_LEDGER, "LOAN_RECEIVED"
        )
        assertTrue(result.message, result.success)
        val lines = database.journalLineDao().getAll().associateBy { it.ledgerId }
        assertEquals(25_000L, lines[BANK_LEDGER]?.debitAmountPaise)
        assertEquals(25_000L, lines[LOAN_LEDGER]?.creditAmountPaise)
    }

    @Test
    fun otherGlPayment_debitsSelectedAssetLedgerAndCreditsBank() = runBlocking {
        database.draftTransactionDao().insert(draft("other-gl", "DEBIT"))
        val result = service.postDraft(
            context, "other-gl", BANK_LEDGER, OTHER_ASSET_LEDGER, "OTHER_GL"
        )
        assertTrue(result.message, result.success)
        val lines = database.journalLineDao().getAll().associateBy { it.ledgerId }
        assertEquals(25_000L, lines[OTHER_ASSET_LEDGER]?.debitAmountPaise)
        assertEquals(25_000L, lines[BANK_LEDGER]?.creditAmountPaise)
    }

    @Test
    fun purposeMustMatchSmsDirection() = runBlocking {
        database.draftTransactionDao().insert(draft("wrong-purpose", "DEBIT"))
        val result = service.postDraft(
            context, "wrong-purpose", BANK_LEDGER, INCOME_LEDGER, "INCOME"
        )
        assertFalse(result.success)
        assertTrue(result.message.contains("does not match"))
        assertTrue(database.voucherDao().getAll().isEmpty())
    }

    @Test
    fun confirmedContraPair_postsOneBalancedVoucherAndConsumesBothSmsDrafts() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = SECOND_BANK_LEDGER,
                ledgerCode = "BANK002",
                ledgerName = "Second Test Bank",
                accountType = "ASSET"
            )
        )
        database.bankAccountDao().insertIfNotExists(
            BankAccountEntity(
                accountId = "hdfc-1234",
                bankName = "HDFC Bank",
                accountLast4 = "1234",
                ledgerId = BANK_LEDGER
            )
        )
        database.bankAccountDao().insertIfNotExists(
            BankAccountEntity(
                accountId = "pnb-9876",
                bankName = "PNB",
                accountLast4 = "9876",
                ledgerId = SECOND_BANK_LEDGER
            )
        )

        database.draftTransactionDao().insert(
            draft("outgoing", "DEBIT").copy(
                bankName = "HDFC Bank",
                accountLast4 = "1234",
                transactionReference = "UTR-123456"
            )
        )
        database.draftTransactionDao().insert(
            draft("incoming", "CREDIT").copy(
                bankName = "PNB",
                accountLast4 = "9876",
                transactionReference = "UTR-123456"
            )
        )

        val result = service.postConfirmedContraPair(
            context = context,
            outgoingDraftId = "outgoing",
            incomingDraftId = "incoming",
            outgoingBankLedgerId = BANK_LEDGER,
            incomingBankLedgerId = SECOND_BANK_LEDGER,
            userConfirmed = true
        )

        assertTrue(result.message, result.success)
        assertEquals(1, database.voucherDao().getAll().size)
        assertEquals("CONTRA", database.voucherDao().getAll().single().voucherType)
        assertEquals(1, database.journalEntryDao().getAll().size)
        val lines = database.journalLineDao().getAll().associateBy { it.ledgerId }
        assertEquals(25_000L, lines[SECOND_BANK_LEDGER]?.debitAmountPaise)
        assertEquals(25_000L, lines[BANK_LEDGER]?.creditAmountPaise)
        assertEquals(25_000L, database.journalLineDao().getAll().sumOf { it.debitAmountPaise })
        assertEquals(25_000L, database.journalLineDao().getAll().sumOf { it.creditAmountPaise })

        val outgoing = database.draftTransactionDao().getById("outgoing")
        val incoming = database.draftTransactionDao().getById("incoming")
        assertEquals("POSTED", outgoing?.status)
        assertEquals("POSTED", incoming?.status)
        assertEquals(result.voucherId, outgoing?.postedVoucherId)
        assertEquals(result.voucherId, incoming?.postedVoucherId)

        val repeated = service.postConfirmedContraPair(
            context = context,
            outgoingDraftId = "outgoing",
            incomingDraftId = "incoming",
            outgoingBankLedgerId = BANK_LEDGER,
            incomingBankLedgerId = SECOND_BANK_LEDGER,
            userConfirmed = true
        )
        assertFalse(repeated.success)
        assertEquals(1, database.voucherDao().getAll().size)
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
        status = "READY"
    )

    companion object {
        private const val BANK_LEDGER = "bank-ledger"
        private const val SECOND_BANK_LEDGER = "second-bank-ledger"
        private const val EXPENSE_LEDGER = "expense-ledger"
        private const val INCOME_LEDGER = "income-ledger"
        private const val LOAN_LEDGER = "loan-ledger"
        private const val CARD_LEDGER = "card-ledger"
        private const val PAYABLE_LEDGER = "payable-ledger"
        private const val OTHER_ASSET_LEDGER = "other-asset-ledger"
    }
}
