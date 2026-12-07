
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import java.util.UUID
import java.util.Locale
import java.time.Instant
import java.time.ZoneId

data class SmsDraftImportResult(
    val imported: Boolean,
    val duplicate: Boolean,
    val message: String,
    val draftId: String? = null,
    val failed: Boolean = false,
    val balanceUpdated: Boolean = false
)

class SmsDraftImportService(
    private val databaseProvider: (Context) -> AppDatabase = {
        DatabaseProvider.getDatabase(it.applicationContext)
    }
) {

    suspend fun importSms(
        context: Context,
        message: String,
        senderAddress: String? = null,
        receivedAtMillis: Long = System.currentTimeMillis(),
        sourceInboxMessageId: Long? = null
    ): SmsDraftImportResult {

        val parsed = SmsTransactionParser.parse(
            message = message,
            senderAddress = senderAddress,
            receivedAtMillis = receivedAtMillis
        )

        if (parsed == null) {
            val balanceAlert = SmsTransactionParser.parseBalanceAlert(
                message = message,
                senderAddress = senderAddress
            ) ?: return SmsDraftImportResult(
                imported = false,
                duplicate = false,
                message = "Non-transaction notification ignored."
            )

            val database = databaseProvider(context.applicationContext)
            return try {
                val account = database.bankAccountDao().findByBankAndLast4(
                    bankName = balanceAlert.bankName,
                    accountLast4 = balanceAlert.accountLast4
                )
                if (account == null) {
                    SmsDraftImportResult(
                        imported = false,
                        duplicate = false,
                        message = "Recognised bank balance alert, but no saved account matches these last four digits."
                    )
                } else {
                    val updated = database.bankAccountDao().updateSmsBalance(
                        accountId = account.accountId,
                        balancePaise = balanceAlert.balancePaise,
                        balanceDate = receivedAtMillis
                    )
                    SmsDraftImportResult(
                        imported = false,
                        duplicate = false,
                        message = if (updated > 0) {
                            "Bank balance updated from a balance-only SMS. No voucher draft created."
                        } else {
                            "Older bank balance alert ignored; a newer balance is already saved."
                        },
                        balanceUpdated = updated > 0
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                SmsDraftImportResult(
                    imported = false,
                    duplicate = false,
                    message = exception.message ?: "Unable to update bank balance from SMS.",
                    failed = true
                )
            }
        }

        val classification = SmsFinancialEventClassifier.classify(parsed.originalMessage)

        val database = databaseProvider(context.applicationContext)

        return try {
            database.withTransaction {

                val draftDao = database.draftTransactionDao()
                val bankAccountDao = database.bankAccountDao()

                val now = System.currentTimeMillis()

                val bankName = parsed.bankName
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }

                val accountLast4 = parsed.accountLast4
                    ?.filter { it.isDigit() }
                    ?.takeIf { it.length == 4 }

                /*
                 * Find or create the bank account only when
                 * bank name and exactly four account digits exist.
                 */
                var bankAccountId: String? = null

                // Credit-card suffixes are not bank-account suffixes. Do not
                // create or update a deposit-account mapping from card SMS.
                val isCreditCardPurchase =
                    classification.suggestedPurpose == SmsFinancialPurpose.CARD_PURCHASE
                if (bankName != null && accountLast4 != null && !isCreditCardPurchase) {

                    val newAccount = BankAccountEntity(
                        accountId = UUID.randomUUID().toString(),
                        bankName = bankName,
                        accountLast4 = accountLast4,
                        createdAt = now,
                        updatedAt = now
                    )

                    bankAccountDao.insertIfNotExists(newAccount)

                    val savedAccount =
                        bankAccountDao.findByBankAndLast4(
                            bankName = bankName,
                            accountLast4 = accountLast4
                        )

                    bankAccountId = savedAccount?.accountId

                    /*
                     * Extract and save the explicitly labelled
                     * balance from the original bank SMS.
                     *
                     * DAO date condition prevents an older SMS
                     * from overwriting a newer balance.
                     */
                    val reportedBalance =
                        BankSmsBalanceParser.extractBalancePaise(message)

                    if (
                        bankAccountId != null &&
                        reportedBalance != null
                    ) {
                        bankAccountDao.updateSmsBalance(
                            accountId = bankAccountId,
                            balancePaise = reportedBalance,
                            balanceDate = receivedAtMillis,
                            updatedAt = now
                        )
                    }
                }

                /*
                 * Check duplicate only after processing the
                 * bank balance. This allows a newer received
                 * copy to update the balance without creating
                 * another transaction.
                 */
                // Check the immutable Android inbox row before content fingerprints.
                // The draft's transaction date/amount may be edited by the user; that
                // must never make the same posted inbox SMS look new during a refetch.
                val existingByInboxIdentity = sourceInboxMessageId?.let { inboxId ->
                    draftDao.findByInboxIdentity(
                        sourceInboxMessageId = inboxId,
                        sourceInboxReceivedAtMillis = receivedAtMillis,
                        senderAddress = senderAddress,
                        originalMessage = parsed.originalMessage
                    )
                }
                val normalizedTransactionReference = parsed.transactionReference
                    ?.trim()
                    ?.replace(Regex("\\s+"), "")
                    ?.uppercase(Locale.ROOT)
                    ?.takeIf { it.length >= 6 }
                val existingByPostedReference = normalizedTransactionReference?.let {
                    draftDao.findPostedByNormalizedTransactionReference(it)
                }
                val existingByOriginalSms = draftDao.findPostedByOriginalSms(
                    originalMessage = parsed.originalMessage,
                    senderAddress = senderAddress
                )
                val existing = existingByInboxIdentity
                    ?: existingByPostedReference
                    ?: existingByOriginalSms
                    ?: draftDao.findByFingerprint(parsed.sourceFingerprint).firstOrNull()

                if (existing != null) {
                    return@withTransaction SmsDraftImportResult(
                        imported = false,
                        duplicate = true,
                        message = "Duplicate SMS. Bank balance checked; no new transaction created.",
                        draftId = existing.draftId
                    )
                }

                // If a statement was imported before this SMS, preserve a visible
                // cross-source review hint. This is evidence only: no voucher is
                // created here, and the user still posts/reconciles one movement.
                val normalizedReference = parsed.transactionReference
                    ?.trim()
                    ?.replace(" ", "")
                    ?.uppercase(Locale.ROOT)
                    ?.takeIf { it.length >= 6 }
                val statementMatch = if (
                    normalizedReference != null &&
                    parsed.direction.uppercase(Locale.ROOT) in setOf("DEBIT", "CREDIT")
                ) {
                    val tolerance = 48L * 60L * 60L * 1000L
                    database.bankStatementTransactionDao().findPotentialSmsMatches(
                        normalizedReference = normalizedReference,
                        amountPaise = parsed.amountPaise,
                        direction = parsed.direction,
                        transactionDate = parsed.transactionDate,
                        fromDateInclusive = (parsed.transactionDate - tolerance).coerceAtLeast(0L),
                        toDateInclusive = parsed.transactionDate + tolerance
                    ).firstOrNull()
                } else {
                    null
                }
                val refundReviewNote = if (
                    classification.eventKind == SmsEventKind.REFUND ||
                    classification.eventKind == SmsEventKind.REVERSAL
                ) {
                    when (val match = RefundOriginalTransactionMatcher.suggest(
                        refund = parsed,
                        eventKind = classification.eventKind,
                        postedDrafts = database.draftTransactionDao().getPostedForCategoryLearning()
                    )) {
                        is RefundOriginalMatch.Unique -> {
                            val original = match.original
                            val originalDate = Instant.ofEpochMilli(original.transactionDate)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDate()
                            val originalRupees = original.amountPaise / 100L
                            val originalPaise = (original.amountPaise % 100L).toString().padStart(2, '0')
                            "Possible original transaction: ${original.merchantOrParty} on $originalDate for ₹$originalRupees.$originalPaise (voucher ${original.postedVoucherId}). Confirm the original movement; refund/reversal posting remains blocked until matched."
                        }
                        is RefundOriginalMatch.Ambiguous ->
                            "Multiple possible original transactions (${match.candidateCount}) found. Keep this event in review and select the original manually; it cannot be posted as income."
                        RefundOriginalMatch.None ->
                            "No high-confidence original transaction found. Keep this refund/reversal in review; it cannot be posted as income."
                    }
                } else {
                    null
                }
                val statementReviewNote = statementMatch?.let { row ->
                    "Possible matching bank statement row ${row.sourceRowNumber} from ${row.sourceFileName} exists. Reconcile it against this transaction; do not post a second voucher."
                }

                // Save transaction as a draft for user review.
                val draftId = UUID.randomUUID().toString()

                val draft = DraftTransactionEntity(
                    draftId = draftId,
                    sourceType = "SMS",
                    sourceFingerprint = parsed.sourceFingerprint,
                    sourceInboxMessageId = sourceInboxMessageId,
                    sourceInboxReceivedAtMillis = sourceInboxMessageId?.let { receivedAtMillis },
                    originalMessage = parsed.originalMessage,
                    senderAddress = parsed.senderAddress,
                    bankName = parsed.bankName,
                    accountLast4 = parsed.accountLast4,
                    transactionReference = parsed.transactionReference,
                    transactionDate = parsed.transactionDate,
                    amountPaise = parsed.amountPaise,
                    currencyCode = "INR",
                    direction = parsed.direction,
                    merchantOrParty = parsed.merchantOrParty,
                    narration = parsed.narration,
                    status = "PENDING_REVIEW",
                    confidenceScore = parsed.confidenceScore,
                    eventKind = classification.eventKind.name,
                    suggestedPurpose = classification.suggestedPurpose.name,
                    counterpartyType = classification.counterpartyType.name,
                    requiresPurposeConfirmation = classification.requiresPurposeConfirmation,
                    classificationReason = listOfNotNull(classification.reason, refundReviewNote, statementReviewNote).joinToString(" "),
                    createdAt = now,
                    updatedAt = now
                )

                draftDao.insert(draft)

                SmsDraftImportResult(
                    imported = true,
                    duplicate = false,
                    message = if (bankAccountId != null) {
                        "SMS saved for review. Bank account and reported balance checked. No accounting entry was posted."
                    } else {
                        "SMS saved for review. Bank account could not be identified. No accounting entry was posted."
                    },
                    draftId = draftId
                )
            }

        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            SmsDraftImportResult(
                imported = false,
                duplicate = false,
                message = exception.message
                    ?: "Unable to save SMS draft.",
                failed = true
            )
        }
    }
}
