package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import java.util.Locale

enum class BankGapAnalysisStatus {
    NO_BANK_BALANCE,
    NO_GAP,
    EXACT_PENDING_MATCH,
    MULTIPLE_POSSIBLE_MATCHES,
    NO_PENDING_MATCH,
    TOO_MANY_CANDIDATES
}

data class BankGapAnalysis(
    val status: BankGapAnalysisStatus,
    /** Bank-reported balance minus accounting book balance, in paise. */
    val differencePaise: Long?,
    val matchedDrafts: List<DraftTransactionEntity> = emptyList(),
    val possibleMatchCount: Int = 0,
    val message: String
)

/**
 * Explains a bank-vs-books difference using only unposted SMS drafts from
 * the exact same bank account and on/before the bank balance timestamp.
 *
 * This is an investigation aid only. It never posts or changes accounting data.
 */
object BankBalanceGapAnalyzer {
    private const val MAX_CANDIDATES = 24
    private const val MAX_STATES = 20_000

    fun analyze(
        account: BankAccountEntity,
        bookBalancePaise: Long?,
        drafts: List<DraftTransactionEntity>
    ): BankGapAnalysis {
        val bankBalance = account.lastSmsBalancePaise
            ?: return result(BankGapAnalysisStatus.NO_BANK_BALANCE, null, "No explicitly labelled bank balance SMS is available.")
        val balanceDate = account.lastSmsBalanceDate
            ?: return result(BankGapAnalysisStatus.NO_BANK_BALANCE, null, "The bank balance SMS has no reliable timestamp.")
        val bookBalance = bookBalancePaise
            ?: return result(BankGapAnalysisStatus.NO_BANK_BALANCE, null, "The accounting balance could not be calculated safely.")

        val difference = try {
            Math.subtractExact(bankBalance, bookBalance)
        } catch (_: ArithmeticException) {
            return result(BankGapAnalysisStatus.NO_BANK_BALANCE, null, "The balance difference exceeds the supported amount range.")
        }

        if (difference == 0L) {
            return result(BankGapAnalysisStatus.NO_GAP, 0L, "Bank balance and accounting balance match at the bank SMS date.")
        }

        val candidates = drafts.filter { draft ->
            draft.sourceType == "SMS" &&
                draft.status in setOf("PENDING_REVIEW", "READY") &&
                draft.postedVoucherId.isNullOrBlank() &&
                draft.currencyCode.equals("INR", ignoreCase = true) &&
                draft.amountPaise > 0L &&
                draft.transactionDate <= balanceDate &&
                normalize(draft.bankName) == normalize(account.bankName) &&
                draft.accountLast4 == account.accountLast4 &&
                signedMovementPaise(draft) != null
        }

        if (candidates.isEmpty()) {
            return result(BankGapAnalysisStatus.NO_PENDING_MATCH, difference, "No eligible unposted SMS drafts were found for this exact bank account up to the balance date.")
        }
        if (candidates.size > MAX_CANDIDATES) {
            return result(BankGapAnalysisStatus.TOO_MANY_CANDIDATES, difference, "There are too many pending SMS candidates for a safe automatic gap match. Review the account transactions manually.")
        }

        // Bank balance minus book balance is the net movement still missing
        // from the books: CREDIT adds to bank balance; DEBIT reduces it.
        val target = difference
        val states = linkedMapOf<Long, MutableList<List<Int>>>()
        states[0L] = mutableListOf(emptyList())

        candidates.forEachIndexed { index, draft ->
            val signedAmount = signedMovementPaise(draft) ?: return@forEachIndexed
            val snapshot = states.entries.map { it.key to it.value.toList() }
            for ((sum, paths) in snapshot) {
                val next = try { Math.addExact(sum, signedAmount) } catch (_: ArithmeticException) { continue }
                val bucket = states.getOrPut(next) { mutableListOf() }
                paths.forEach { path ->
                    if (bucket.size < 2) bucket.add(path + index)
                }
            }
            if (states.size > MAX_STATES) {
                return result(BankGapAnalysisStatus.TOO_MANY_CANDIDATES, difference, "The possible transaction combinations are too complex to match safely.")
            }
        }

        val matches = states[target].orEmpty()
        return when (matches.size) {
            0 -> result(BankGapAnalysisStatus.NO_PENDING_MATCH, difference, "The difference does not exactly match the eligible pending SMS transactions. Other causes may exist.")
            1 -> BankGapAnalysis(
                status = BankGapAnalysisStatus.EXACT_PENDING_MATCH,
                differencePaise = difference,
                matchedDrafts = matches.single().map(candidates::get),
                possibleMatchCount = 1,
                message = "One exact combination of pending SMS transactions matches the balance difference. Verify each original SMS before posting."
            )
            else -> result(BankGapAnalysisStatus.MULTIPLE_POSSIBLE_MATCHES, difference, "More than one pending SMS combination matches this difference. The assistant will not choose between them.")
        }
    }

    private fun signedMovementPaise(draft: DraftTransactionEntity): Long? {
        val amount = draft.amountPaise
        if (amount <= 0L) return null
        return when (draft.direction.uppercase(Locale.ROOT)) {
            "CREDIT", "REFUND" -> amount
            "DEBIT" -> -amount
            "REVERSAL" -> {
                val originalMessage = draft.originalMessage.orEmpty()
                when {
                    Regex("""(?i)\\bdebit(?:ed)?\\b""").containsMatchIn(originalMessage) -> amount
                    Regex("""(?i)\\bcredit(?:ed)?\\b""").containsMatchIn(originalMessage) -> -amount
                    else -> null
                }
            }
            else -> null
        }
    }

    private fun normalize(value: String?): String =
        BankIdentityNormalizer.canonicalize(value.orEmpty()).lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ").trim()

    private fun result(
        status: BankGapAnalysisStatus,
        difference: Long?,
        message: String
    ) = BankGapAnalysis(status, difference, message = message)
}
