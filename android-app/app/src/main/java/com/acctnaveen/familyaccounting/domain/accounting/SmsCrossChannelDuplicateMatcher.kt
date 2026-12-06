package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import java.util.Locale

data class SmsCrossChannelDuplicateCandidate(
    val bankDraftId: String,
    val upiDraftId: String,
    val amountPaise: Long,
    val dateDifferenceMillis: Long,
    val confidenceScore: Int,
    val reason: String
)

/**
 * Suggests when a bank debit/credit SMS and a UPI-app SMS appear to describe
 * the same movement. Suggestions never mutate data; the user must confirm
 * which SMS is retained as the single postable transaction.
 */
class SmsCrossChannelDuplicateMatcher {

    fun suggest(
        drafts: List<DraftTransactionEntity>,
        toleranceMillis: Long = DEFAULT_TOLERANCE_MILLIS
    ): List<SmsCrossChannelDuplicateCandidate> {
        require(toleranceMillis >= 0L)

        val bankDrafts = drafts.filter { isEligibleBankDraft(it) }
        val upiDrafts = drafts.filter { isEligibleUpiDraft(it) }
        val candidates = mutableListOf<SmsCrossChannelDuplicateCandidate>()
        val dayRadius = toleranceMillis / MILLIS_PER_DAY + 1L
        val upiIndex = upiDrafts.groupBy { draft ->
            MatchKey(
                amountPaise = draft.amountPaise,
                direction = draft.direction.uppercase(Locale.ROOT),
                dateBucket = Math.floorDiv(draft.transactionDate, MILLIS_PER_DAY)
            )
        }

        // Index by amount, direction and calendar-day bucket so a large SMS
        // history does not require comparing every bank draft to every UPI draft.
        for (bank in bankDrafts) {
            val bankDayBucket = Math.floorDiv(bank.transactionDate, MILLIS_PER_DAY)
            val nearbyUpiDrafts = buildList {
                for (offset in -dayRadius..dayRadius) {
                    addAll(
                        upiIndex[MatchKey(
                            amountPaise = bank.amountPaise,
                            direction = bank.direction.uppercase(Locale.ROOT),
                            dateBucket = bankDayBucket + offset
                        )].orEmpty()
                    )
                }
            }
            for (upi in nearbyUpiDrafts) {
                if (bank.draftId == upi.draftId) continue
                if (!bank.direction.equals(upi.direction, ignoreCase = true)) continue
                if (bank.amountPaise != upi.amountPaise) continue

                val dateDifference = absoluteDifference(bank.transactionDate, upi.transactionDate)
                if (dateDifference > toleranceMillis) continue

                val bankReference = normalizeReference(bank.transactionReference)
                val upiReference = normalizeReference(upi.transactionReference)
                if (bankReference != null && upiReference != null && bankReference != upiReference) continue
                val exactReference = bankReference != null && bankReference == upiReference

                val sameAccount = sameAccount(bank, upi)
                if (!sameAccount && !exactReference) continue

                val merchantOverlap = merchantTokens(bank).intersect(merchantTokens(upi))
                if (!exactReference && merchantOverlap.none { it.length >= MIN_MERCHANT_TOKEN_LENGTH }) continue

                val confidence = when {
                    exactReference && sameAccount -> 100
                    exactReference -> 98
                    merchantOverlap.any { it.length >= 6 } -> 95
                    else -> 90
                }

                candidates += SmsCrossChannelDuplicateCandidate(
                    bankDraftId = bank.draftId,
                    upiDraftId = upi.draftId,
                    amountPaise = bank.amountPaise,
                    dateDifferenceMillis = dateDifference,
                    confidenceScore = confidence,
                    reason = if (exactReference) {
                        "Same amount, direction and transaction reference across bank and UPI SMS."
                    } else {
                        "Same amount, direction, bank account, nearby date and matching merchant across bank and UPI SMS. Confirm both original messages."
                    }
                )
            }
        }

        // A duplicate suggestion must be one-to-one. First reject ambiguous
        // bank-side choices for each UPI draft, then do the same in reverse:
        // one bank SMS must not be suggested as a duplicate of two UPI drafts.
        val bestForEachUpi = candidates
            .groupBy { it.upiDraftId }
            .values
            .mapNotNull(::uniqueBestCandidate)

        return bestForEachUpi
            .groupBy { it.bankDraftId }
            .values
            .mapNotNull(::uniqueBestCandidate)
            .sortedWith(
                compareByDescending<SmsCrossChannelDuplicateCandidate> { it.confidenceScore }
                    .thenBy { it.dateDifferenceMillis }
                    .thenBy { it.bankDraftId }
                    .thenBy { it.upiDraftId }
            )
    }

    private fun uniqueBestCandidate(
        matches: List<SmsCrossChannelDuplicateCandidate>
    ): SmsCrossChannelDuplicateCandidate? {
        val ranked = matches.sortedWith(
            compareByDescending<SmsCrossChannelDuplicateCandidate> { it.confidenceScore }
                .thenBy { it.dateDifferenceMillis }
                .thenBy { it.bankDraftId }
                .thenBy { it.upiDraftId }
        )
        val best = ranked.firstOrNull() ?: return null
        val second = ranked.getOrNull(1)
        return if (second != null &&
            second.confidenceScore == best.confidenceScore &&
            second.dateDifferenceMillis == best.dateDifferenceMillis
        ) null else best
    }

    private data class MatchKey(
        val amountPaise: Long,
        val direction: String,
        val dateBucket: Long
    )

    private fun isEligibleBankDraft(draft: DraftTransactionEntity): Boolean =
        draft.sourceType.equals("SMS", ignoreCase = true) &&
            draft.bankName?.isNotBlank() == true &&
            draft.accountLast4?.matches(Regex("\\d{4}")) == true &&
            draft.direction.uppercase(Locale.ROOT) in setOf("DEBIT", "CREDIT") &&
            draft.amountPaise > 0L &&
            draft.status in setOf("PENDING_REVIEW", "READY", "POSTED") &&
            draft.eventKind in POSTABLE_EVENT_KINDS &&
            !isKnownUpiAppSender(draft.senderAddress)

    private fun isEligibleUpiDraft(draft: DraftTransactionEntity): Boolean =
        draft.sourceType.equals("SMS", ignoreCase = true) &&
            isUpiAppMessage(draft) &&
            draft.direction.uppercase(Locale.ROOT) in setOf("DEBIT", "CREDIT") &&
            draft.amountPaise > 0L &&
            draft.status in setOf("PENDING_REVIEW", "READY") &&
            draft.postedVoucherId.isNullOrBlank() &&
            draft.eventKind in POSTABLE_EVENT_KINDS

    private fun isUpiAppMessage(draft: DraftTransactionEntity): Boolean {
        if (isKnownUpiAppSender(draft.senderAddress)) return true
        val message = draft.originalMessage.orEmpty()
        val hasVpa = Regex("""[A-Z0-9._-]+@[A-Z0-9.-]+""", RegexOption.IGNORE_CASE)
            .containsMatchIn(message)
        return draft.bankName.isNullOrBlank() &&
            (hasVpa || Regex("""\bupi\b""", RegexOption.IGNORE_CASE).containsMatchIn(message))
    }

    private fun isKnownUpiAppSender(senderAddress: String?): Boolean {
        val sender = senderAddress.orEmpty().uppercase(Locale.ROOT)
            .replace(Regex("[^A-Z0-9]"), "")
        return UPI_APP_SENDER_TOKENS.any { sender.contains(it) }
    }

    private fun sameAccount(bank: DraftTransactionEntity, upi: DraftTransactionEntity): Boolean {
        val bankName = normalize(bank.bankName)
        val upiBankName = normalize(upi.bankName)
        return bankName.isNotBlank() &&
            bankName == upiBankName &&
            bank.accountLast4?.matches(Regex("\\d{4}")) == true &&
            bank.accountLast4 == upi.accountLast4
    }

    private fun merchantTokens(draft: DraftTransactionEntity): Set<String> {
        val merchant = draft.merchantOrParty.orEmpty()
        val localPart = merchant.substringBefore('@', merchant)
        return localPart.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= MIN_MERCHANT_TOKEN_LENGTH && it !in GENERIC_MERCHANT_TOKENS }
            .toSet()
    }

    private fun normalize(value: String?): String =
        value.orEmpty().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    private fun normalizeReference(value: String?): String? =
        value?.lowercase(Locale.ROOT)?.filter(Char::isLetterOrDigit)?.takeIf { it.isNotBlank() }

    private fun absoluteDifference(first: Long, second: Long): Long =
        if (first >= second) first - second else second - first

    companion object {
        const val DEFAULT_TOLERANCE_MILLIS = 24L * 60L * 60L * 1000L
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
        private const val MIN_MERCHANT_TOKEN_LENGTH = 4
        private val POSTABLE_EVENT_KINDS = setOf("ACTUAL_DEBIT", "ACTUAL_CREDIT")
        private val GENERIC_MERCHANT_TOKENS = setOf(
            "payment", "transaction", "merchant", "online", "purchase", "transfer", "upi"
        )
        private val UPI_APP_SENDER_TOKENS = listOf(
            "PAYTM", "PHONEPE", "GPAY", "GOOGLEPAY", "BHIM", "AMAZONPAY", "CRED"
        )
    }
}
