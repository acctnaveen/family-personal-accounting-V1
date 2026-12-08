package com.acctnaveen.familyaccounting.data.repository

import com.acctnaveen.familyaccounting.domain.accounting.*

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import kotlinx.coroutines.CancellationException

data class SmsDuplicateResolutionResult(
    val success: Boolean,
    val message: String
)

/**
 * User-confirmed suppression of a second SMS channel for an already recorded
 * bank movement. The original UPI SMS is retained and linked to the bank draft.
 */
class SmsDuplicateResolutionService {

    private val matcher = SmsCrossChannelDuplicateMatcher()

    suspend fun confirmBankAndUpiDuplicate(
        context: Context,
        bankDraftId: String,
        upiDraftId: String
    ): SmsDuplicateResolutionResult {
        val database = DatabaseProvider.getDatabase(context.applicationContext)
        return try {
            database.withTransaction {
                val dao = database.draftTransactionDao()
                val bankDraft = dao.getById(bankDraftId)
                    ?: return@withTransaction SmsDuplicateResolutionResult(
                        false,
                        "The bank SMS draft no longer exists. Refresh and review again."
                    )
                val upiDraft = dao.getById(upiDraftId)
                    ?: return@withTransaction SmsDuplicateResolutionResult(
                        false,
                        "The UPI SMS draft no longer exists. Refresh and review again."
                    )

                if (bankDraft.status !in setOf("PENDING_REVIEW", "READY", "POSTED") ||
                    upiDraft.status !in setOf("PENDING_REVIEW", "READY") ||
                    !upiDraft.postedVoucherId.isNullOrBlank() ||
                    !upiDraft.duplicateOfDraftId.isNullOrBlank()
                ) {
                    return@withTransaction SmsDuplicateResolutionResult(
                        false,
                        "One of these drafts has already changed or been posted. No duplicate link was made."
                    )
                }

                // Re-evaluate against the full draft set inside the transaction.
                // A two-item check would miss a competing bank draft and could
                // turn an ambiguous suggestion into an unsafe duplicate link.
                val tolerance = SmsCrossChannelDuplicateMatcher.DEFAULT_TOLERANCE_MILLIS
                val fromDate = if (upiDraft.transactionDate >= tolerance) {
                    upiDraft.transactionDate - tolerance
                } else {
                    0L
                }
                val toDate = if (upiDraft.transactionDate > Long.MAX_VALUE - tolerance) {
                    Long.MAX_VALUE
                } else {
                    upiDraft.transactionDate + tolerance
                }
                val possibleMatches = dao.getPotentialCrossChannelDuplicates(
                    amountPaise = upiDraft.amountPaise,
                    direction = upiDraft.direction,
                    fromDateInclusive = fromDate,
                    toDateInclusive = toDate
                )
                val match = matcher.suggest(possibleMatches).singleOrNull {
                    it.bankDraftId == bankDraftId && it.upiDraftId == upiDraftId
                }
                if (match == null) {
                    return@withTransaction SmsDuplicateResolutionResult(
                        false,
                        "The two messages no longer meet the duplicate-matching rules. Keep both for manual review."
                    )
                }

                dao.update(
                    upiDraft.copy(
                        status = "DUPLICATE",
                        duplicateOfDraftId = bankDraftId,
                        classificationReason = "User-confirmed bank/UPI duplicate. Keep the bank SMS as the single postable transaction; original UPI message is retained as supporting evidence.",
                        updatedAt = System.currentTimeMillis()
                    )
                )

                SmsDuplicateResolutionResult(
                    success = true,
                    message = if (bankDraft.status == "POSTED") {
                        "Bank SMS is already posted. UPI message linked as duplicate evidence; no second voucher was created."
                    } else {
                        "UPI message linked as a duplicate. Only the bank SMS remains postable."
                    }
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            SmsDuplicateResolutionResult(
                success = false,
                message = exception.message ?: "Unable to link these SMS messages."
            )
        }
    }
    suspend fun undoDuplicateResolution(
        context: Context,
        duplicateDraftId: String
    ): SmsDuplicateResolutionResult {
        val database = DatabaseProvider.getDatabase(context.applicationContext)
        return try {
            database.withTransaction {
                val dao = database.draftTransactionDao()
                val draft = dao.getById(duplicateDraftId)
                    ?: return@withTransaction SmsDuplicateResolutionResult(
                        false,
                        "The duplicate SMS draft no longer exists."
                    )
                if (draft.status != "DUPLICATE" || draft.duplicateOfDraftId.isNullOrBlank()) {
                    return@withTransaction SmsDuplicateResolutionResult(
                        false,
                        "This SMS is not currently linked as a duplicate."
                    )
                }
                if (!draft.postedVoucherId.isNullOrBlank()) {
                    return@withTransaction SmsDuplicateResolutionResult(
                        false,
                        "A posted voucher cannot be restored by removing a duplicate link."
                    )
                }
                dao.update(
                    draft.copy(
                        status = "PENDING_REVIEW",
                        duplicateOfDraftId = null,
                        classificationReason = "User removed the duplicate link. Review this original SMS manually before posting.",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                SmsDuplicateResolutionResult(
                    success = true,
                    message = "SMS restored to Pending Review. Check it before posting."
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            SmsDuplicateResolutionResult(
                success = false,
                message = exception.message ?: "Unable to restore duplicate SMS."
            )
        }
    }

}
