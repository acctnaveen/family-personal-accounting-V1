package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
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
class SmsDraftImportServiceTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var service: SmsDraftImportService

    private val receivedAt = 1_776_250_000_000L
    private val message =
        "Rs. 1,250.50 debited from A/c XX1234 on 15-04-2026 to AMAZON. UPI Ref No 123456789012."

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        service = SmsDraftImportService { database }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun smsImportedAfterStatementGetsVisibleCrossSourceReviewHint() = runBlocking {
        val parsed = requireNotNull(
            SmsTransactionParser.parse(message, "HDFCBK", receivedAt)
        )
        database.bankStatementTransactionDao().insert(
            BankStatementTransactionEntity(
                statementRowId = "statement-row",
                importBatchId = "statement-batch",
                sourceFileName = "bank-statement.csv",
                bankLedgerId = "bank-ledger",
                transactionDate = parsed.transactionDate,
                narration = "AMAZON",
                direction = "DEBIT",
                amountPaise = parsed.amountPaise,
                transactionReference = parsed.transactionReference,
                sourceRowNumber = 2,
                sourceFingerprint = "statement-fingerprint"
            )
        )

        val result = service.importSms(context, message, "HDFCBK", receivedAt)
        val draft = database.draftTransactionDao().getById(requireNotNull(result.draftId))

        assertTrue(result.imported)
        assertTrue(draft?.classificationReason.orEmpty().contains("bank statement row"))
        assertTrue(draft?.classificationReason.orEmpty().contains("do not post a second voucher"))
        assertTrue(draft?.status == "PENDING_REVIEW")
    }

    @Test
    fun smsDoesNotShowStatementMatchWhenAmountDiffers() = runBlocking {
        val parsed = requireNotNull(
            SmsTransactionParser.parse(message, "HDFCBK", receivedAt)
        )
        database.bankStatementTransactionDao().insert(
            BankStatementTransactionEntity(
                statementRowId = "statement-row",
                importBatchId = "statement-batch",
                sourceFileName = "bank-statement.csv",
                bankLedgerId = "bank-ledger",
                transactionDate = parsed.transactionDate,
                narration = "AMAZON",
                direction = "DEBIT",
                amountPaise = parsed.amountPaise + 1L,
                transactionReference = parsed.transactionReference,
                sourceRowNumber = 2,
                sourceFingerprint = "statement-fingerprint"
            )
        )

        val result = service.importSms(context, message, "HDFCBK", receivedAt)
        val draft = database.draftTransactionDao().getById(requireNotNull(result.draftId))

        assertTrue(result.imported)
        assertFalse(draft?.classificationReason.orEmpty().contains("bank statement row"))
    }

    @Test
    fun refetchOfSameInboxMessageNeverCreatesDraftWhenOriginalWasPostedAndEdited() = runBlocking {
        val posted = com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity(
            draftId = "already-posted-sms",
            sourceType = "SMS",
            sourceFingerprint = "legacy-fingerprint-before-edit",
            sourceInboxMessageId = 481L,
            sourceInboxReceivedAtMillis = receivedAt,
            originalMessage = message,
            senderAddress = "HDFCBK",
            transactionDate = receivedAt - 86_400_000L,
            amountPaise = 125_050L,
            direction = "DEBIT",
            merchantOrParty = "AMAZON",
            narration = "User-edited posted transaction",
            status = "POSTED",
            postedVoucherId = "PAY-2026-00008"
        )
        database.draftTransactionDao().insert(posted)

        val result = service.importSms(
            context = context,
            message = message,
            senderAddress = "HDFCBK",
            receivedAtMillis = receivedAt,
            sourceInboxMessageId = 481L
        )

        assertFalse(result.imported)
        assertTrue(result.duplicate)
        assertEquals("already-posted-sms", result.draftId)
        assertEquals(
            "PAY-2026-00008",
            database.draftTransactionDao().getById("already-posted-sms")?.postedVoucherId
        )
    }

    @Test
    fun refundDraftShowsUniqueOriginalSuggestionButRemainsReviewOnly() = runBlocking {
        val refundMessage =
            "INR 500.00 refund credited from AMAZON on 17-04-2026. A/c XX1234. UPI Ref No 987654321012."
        val parsed = requireNotNull(
            SmsTransactionParser.parse(refundMessage, "HDFCBK", receivedAt)
        )
        assertTrue(parsed.merchantOrParty != null)
        database.draftTransactionDao().insert(
            com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity(
                draftId = "posted-original-purchase",
                sourceType = "SMS",
                transactionReference = "ORIGINAL-123456",
                transactionDate = parsed.transactionDate - 86_400_000L,
                amountPaise = parsed.amountPaise + 5_000L,
                direction = "DEBIT",
                merchantOrParty = parsed.merchantOrParty,
                narration = "Original merchant purchase",
                status = "POSTED",
                bankName = parsed.bankName,
                accountLast4 = parsed.accountLast4,
                postedVoucherId = "PURCHASE-001",
                eventKind = "ACTUAL_DEBIT"
            )
        )

        val result = service.importSms(context, refundMessage, "HDFCBK", receivedAt)
        val draft = database.draftTransactionDao().getById(requireNotNull(result.draftId))
        val reason = draft?.classificationReason.orEmpty()

        assertTrue(result.imported)
        assertTrue(reason.contains("Possible original transaction"))
        assertTrue(reason.contains("PURCHASE-001"))
        assertTrue(draft?.status == "PENDING_REVIEW")
    }

}
