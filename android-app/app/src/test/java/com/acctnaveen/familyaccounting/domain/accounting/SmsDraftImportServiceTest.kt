package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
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
        assertTrue(database.bankAccountDao().getAllForLookup().isEmpty())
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
    fun importsSbiCurrencylessUpiSmsAsReviewDraft() = runBlocking {
        val sms = "Dear UPI user A/C X4014 debited by 1.00 on date 11Dec26 trf to Bisander Singh Refno 222634377855 If not u? call-1800111109 for other services-18001234-SBI"

        val result = service.importSms(
            context = context,
            message = sms,
            senderAddress = "SBIBNK",
            receivedAtMillis = receivedAt
        )

        assertTrue(result.imported)
        assertTrue(result.draftId != null)
        assertTrue(database.draftTransactionDao().getPendingForReview().first()
            .any { it.draftId == result.draftId && it.amountPaise == 100L && it.direction == "DEBIT" })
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


    @Test
    fun balanceOnlySmsUpdatesExistingSavedBankAccountWithoutCreatingVoucher() = runBlocking {
        database.bankAccountDao().insertIfNotExists(
            BankAccountEntity(
                accountId = "verified-hdfc-1234",
                bankName = "HDFC Bank",
                accountLast4 = "1234"
            )
        )
        val result = service.importSms(
            context,
            "HDFC Bank A/c XX1234 available balance is INR 45,000.00",
            "HDFCBK",
            receivedAt
        )
        val account = database.bankAccountDao().getById("verified-hdfc-1234")

        assertFalse(result.imported)
        assertTrue(result.balanceUpdated)
        assertTrue(result.message.contains("balance SMS saved"))
        assertTrue(account?.lastSmsBalancePaise == 4_500_000L)
        assertTrue(account?.lastSmsBalanceDate == receivedAt)
    }

    @Test
    fun transactionSmsWithPnbBalUpdatesSnapshotAndStillCreatesOneReviewDraft() = runBlocking {
        database.bankAccountDao().insertIfNotExists(
            BankAccountEntity(
                accountId = "pnb-2708",
                bankName = "PNB",
                accountLast4 = "2708"
            )
        )
        val sms = "A/c X2708 debited INR 14.00 Dt 29-11-26 16:14:41 to Lalita Sharma thru UPI:320262592957. Bal INR 64.94"
        val result = service.importSms(context, sms, "PNB", receivedAt)
        val account = database.bankAccountDao().getAllForLookup().single()

        assertTrue(result.imported)
        assertTrue(result.balanceUpdated)
        assertTrue(account.lastSmsBalancePaise == 6_494L)
        assertTrue(database.draftTransactionDao().getPendingForReview().first().isNotEmpty())
    }

    @Test
    fun olderBalanceSmsCannotOverwriteNewerSnapshot() = runBlocking {
        val account = BankAccountEntity(
            accountId = "verified-hdfc-1234",
            bankName = "HDFC",
            accountLast4 = "1234"
        )
        database.bankAccountDao().insertIfNotExists(account)
        val newer = service.importSms(
            context,
            "HDFC Bank A/c XX1234 available balance is INR 45,000.00",
            "HDFCBK",
            receivedAt + 10_000L
        )
        val older = service.importSms(
            context,
            "HDFC Bank A/c XX1234 available balance is INR 42,000.00",
            "VM-HDFCBK",
            receivedAt
        )
        val saved = database.bankAccountDao().getById(account.accountId)

        assertTrue(newer.balanceUpdated)
        assertFalse(older.balanceUpdated)
        assertTrue(saved?.lastSmsBalancePaise == 4_500_000L)
        assertTrue(saved?.lastSmsBalanceDate == receivedAt + 10_000L)
    }

}
