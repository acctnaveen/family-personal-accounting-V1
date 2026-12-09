
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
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
        receivedAtMillis: Long = System.currentTimeMillis()
    ): SmsDraftImportResult {

        val parsedBalance = SmsTransactionParser.parseBalanceAlert(message, senderAddress)
        val parsed = SmsTransactionParser.parse(
            message = message,
            senderAddress = senderAddress,
            receivedAtMillis = receivedAtMillis
        )
        val database = databaseProvider(context.applicationContext)
        var balanceUpdated = false

        return try {
            // A labelled balance is an independent bank snapshot, even when the
            // same SMS also contains a debit/credit transaction.
            if (parsedBalance != null) {
                balanceUpdated = database.withTransaction {
                    val matchingAccounts = database.bankAccountDao().getAllForLookup()
                        .filter { account ->
                            account.isActive &&
                                account.accountLast4 == parsedBalance.accountLast4 &&
                                BankIdentityNormalizer.canonicalize(account.bankName) ==
                                    BankIdentityNormalizer.canonicalize(parsedBalance.bankName)
                        }
                    if (matchingAccounts.size != 1) {
                        false
                    } else {
                        val account = matchingAccounts.single()
                        database.bankAccountDao().updateSmsBalance(
                            accountId = account.accountId,
                            balancePaise = parsedBalance.balancePaise,
                            balanceDate = receivedAtMillis
                        ) > 0
                    }
                }
            }

            if (parsed == null) {
                return SmsDraftImportResult(
                    imported = false,
                    duplicate = false,
                    message = if (balanceUpdated) {
                        "Verified bank balance SMS saved. No voucher was posted."
                    } else {
                        "SMS did not contain a recognised transaction or a balance for one uniquely linked bank account."
                    },
                    balanceUpdated = balanceUpdated
                )
            }

            val classification = SmsFinancialEventClassifier.classify(parsed.originalMessage)

            database.withTransaction {

                val draftDao = database.draftTransactionDao()
                val now = System.currentTimeMillis()

                // Transaction SMS creates review evidence only. A labelled
                // bank balance is stored separately above; no voucher is posted.
                // Bank identity and last-four digits remain draft metadata.
                /* Check duplicate transaction evidence before creating a draft. */
                val existing = draftDao.findByFingerprint(
                    parsed.sourceFingerprint
                ).firstOrNull()

                if (existing != null) {
                    return@withTransaction SmsDraftImportResult(
                        imported = false,
                        duplicate = true,
                        message = "Duplicate transaction SMS. No new draft created.",
                        draftId = existing.draftId,
                        balanceUpdated = balanceUpdated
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
                    message = if (balanceUpdated) {
                        "Transaction SMS saved for review and the bank-reported balance snapshot was updated. No accounting entry was posted."
                    } else {
                        "Transaction SMS saved for review. No accounting entry was posted."
                    },
                    draftId = draftId,
                    balanceUpdated = balanceUpdated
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
                failed = true,
                balanceUpdated = balanceUpdated
            )
        }
    }
}
