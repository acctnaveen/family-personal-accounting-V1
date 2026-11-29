
package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import java.util.UUID

data class SmsDraftImportResult(
    val imported: Boolean,
    val duplicate: Boolean,
    val message: String,
    val draftId: String? = null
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

                // Prevent importing the same SMS more than once.
                val existing = draftDao.findByFingerprint(
                    parsed.sourceFingerprint
                ).firstOrNull()

                if (existing != null) {
                    return@withTransaction SmsDraftImportResult(
                        imported = false,
                        duplicate = true,
                        message = "This SMS has already been imported.",
                        draftId = existing.draftId
                    )
                }

                val now = System.currentTimeMillis()

                /*
                 * Create a bank account only when both:
                 * 1. Bank name is available.
                 * 2. Exactly four account digits are available.
                 *
                 * Never create an account using an assumed account number.
                 */
                val bankName = parsed.bankName
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }

                val accountLast4 = parsed.accountLast4
                    ?.filter { it.isDigit() }
                    ?.takeIf { it.length == 4 }

                if (bankName != null && accountLast4 != null) {

                    val bankAccount = BankAccountEntity(
                        accountId = UUID.randomUUID().toString(),
                        bankName = bankName,
                        accountLast4 = accountLast4,
                        createdAt = now,
                        updatedAt = now
                    )

                    // IGNORE prevents duplicate bank/account combinations.
                    bankAccountDao.insertIfNotExists(bankAccount)
                }

                // Save the SMS as a draft for user review.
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
                    message = "SMS saved for review. Bank account checked. No accounting entry was posted.",
                    draftId = draftId
                )
            }

        } catch (exception: Exception) {
            SmsDraftImportResult(
                imported = false,
                duplicate = false,
                message = exception.message
                    ?: "Unable to save SMS draft."
            )
        }
    }
}
