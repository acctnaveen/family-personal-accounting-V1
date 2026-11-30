package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlin.math.abs

data class BankTransactionMatchCandidate(
    val journalEntryId: String,
    val voucherNumber: String,
    val narration: String,
    val postingDate: Long,
    val amountPaise: Long,
    val confidenceScore: Int,
    val dateDifferenceDays: Long
)

data class BankTransactionMatchSuggestion(
    val statementRow: BankStatementTransactionEntity,
    val candidates: List<BankTransactionMatchCandidate>
) {
    val isAmbiguous: Boolean
        get() = candidates.size > 1 &&
            candidates[0].confidenceScore == candidates[1].confidenceScore
}

class BankTransactionMatcher {

    companion object {
        private const val DAY_MILLIS = 86_400_000L
    }

    /**
     * Suggests matches only. It never changes a statement row or posts an entry.
     * Bank statement DEBIT must match a bank-ledger credit movement; statement
     * CREDIT must match a bank-ledger debit movement.
     */
    fun suggestMatches(
        statementRows: List<BankStatementTransactionEntity>,
        vouchers: List<VoucherEntity>,
        entries: List<JournalEntryEntity>,
        lines: List<JournalLineEntity>,
        dateToleranceDays: Long = 3L
    ): List<BankTransactionMatchSuggestion> {
        require(dateToleranceDays >= 0L) {
            "Date tolerance cannot be negative."
        }

        val voucherById = vouchers.associateBy { it.voucherId }
        val matchedEntryIds = statementRows
            .filter { it.status == "MATCHED" }
            .mapNotNull { it.matchedJournalEntryId }
            .toSet()
        val linesByEntry = lines.groupBy { it.entryId }

        return statementRows
            .filter {
                it.status == "IMPORTED" &&
                    !it.bankLedgerId.isNullOrBlank() &&
                    it.amountPaise > 0L &&
                    (it.direction == "DEBIT" || it.direction == "CREDIT")
            }
            .map { row ->
                val bankLedgerId = row.bankLedgerId!!
                val candidates = entries.asSequence()
                    .filter { it.entryId !in matchedEntryIds }
                    .mapNotNull { entry ->
                        val dayDifference = abs(entry.postingDate - row.transactionDate) / DAY_MILLIS
                        if (dayDifference > dateToleranceDays) return@mapNotNull null

                        val entryLines = linesByEntry[entry.entryId].orEmpty()
                        if (!isBalancedEntry(entryLines)) return@mapNotNull null
                        val voucher = voucherById[entry.voucherId]
                        if (voucher?.voucherType.equals("OPENING_BALANCE", ignoreCase = true)) {
                            return@mapNotNull null
                        }

                        val bankMovement = entryLines.asSequence()
                            .filter { it.ledgerId == bankLedgerId }
                            .fold(0L) { total, line ->
                                Math.addExact(
                                    total,
                                    Math.subtractExact(
                                        line.debitAmountPaise,
                                        line.creditAmountPaise
                                    )
                                )
                            }

                        val directionMatches = when (row.direction) {
                            "DEBIT" -> bankMovement < 0L
                            "CREDIT" -> bankMovement > 0L
                            else -> false
                        }
                        if (!directionMatches || abs(bankMovement) != row.amountPaise) {
                            return@mapNotNull null
                        }

                        // Amount and direction are hard gates above. The score
                        // now distinguishes same-day matches from date-tolerant
                        // candidates instead of saturating almost every result at 100%.
                        val dateScore = (35L - dayDifference * 10L).toInt().coerceAtLeast(5)
                        val textScore = narrationSimilarity(
                            row.narration,
                            voucher?.narration.orEmpty()
                        )
                        BankTransactionMatchCandidate(
                            journalEntryId = entry.entryId,
                            voucherNumber = voucher?.voucherNumber ?: entry.entryId,
                            narration = voucher?.narration.orEmpty(),
                            postingDate = entry.postingDate,
                            amountPaise = abs(bankMovement),
                            confidenceScore = (50 + dateScore + textScore).coerceIn(0, 100),
                            dateDifferenceDays = dayDifference
                        )
                    }
                    .sortedWith(
                        compareByDescending<BankTransactionMatchCandidate> { it.confidenceScore }
                            .thenBy { it.dateDifferenceDays }
                    )
                    .toList()

                BankTransactionMatchSuggestion(
                    statementRow = row,
                    candidates = candidates
                )
            }
    }

    private fun isBalancedEntry(lines: List<JournalLineEntity>): Boolean {
        if (lines.size < 2) return false
        var debit = 0L
        var credit = 0L
        for (line in lines) {
            if (line.debitAmountPaise < 0L || line.creditAmountPaise < 0L) return false
            if ((line.debitAmountPaise > 0L) == (line.creditAmountPaise > 0L)) return false
            debit = Math.addExact(debit, line.debitAmountPaise)
            credit = Math.addExact(credit, line.creditAmountPaise)
        }
        return debit == credit
    }

    private fun narrationSimilarity(statement: String, voucher: String): Int {
        val statementWords = statement.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 }
            .toSet()
        val voucherWords = voucher.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 }
            .toSet()
        if (statementWords.isEmpty() || voucherWords.isEmpty()) return 0
        val intersection = statementWords.intersect(voucherWords).size
        val union = statementWords.union(voucherWords).size
        return (intersection.toDouble() / union.toDouble() * 15.0).toInt()
    }
}
