
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import java.util.UUID

data class SmsDraftImportResult(
    val imported: Boolean,
    val duplicate: Boolean,
    val message: String,
    val draftId: String? = null,
    val failed: Boolean = false
)

class SmsDraftImportService {

    suspend fun importSms(
        context: Context,
        message: String,
        senderAddress: String? = null,
        receivedAtMillis: Long = System.currentTimeMillis()
    ): SmsDraftImportResult {

        val parsed = SmsTransactionParser.parse(
            message = message,
            senderAddress = senderAddress,
            receivedAtMillis = receivedAtMillis
        ) ?: return SmsDraftImportResult(
            imported = false,
            duplicate = false,
            message = "This SMS is not a valid transaction message."
        )

        val database = DatabaseProvider.getDatabase(
            context.applicationContext
        )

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

                if (bankName != null && accountLast4 != null) {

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
                val existing = draftDao.findByFingerprint(
                    parsed.sourceFingerprint
                ).firstOrNull()

                if (existing != null) {
                    return@withTransaction SmsDraftImportResult(
                        imported = false,
                        duplicate = true,
                        message = "Duplicate SMS. Bank balance checked; no new transaction created.",
                        draftId = existing.draftId
                    )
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
