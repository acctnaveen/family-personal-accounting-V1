package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine

/**
 * Calculates a ledger statement from integrity-validated general-ledger rows.
 * Balances use the debit-positive convention; credit balances are negative.
 */
object LedgerStatementCalculator {
    data class Row(
        val lineId: String,
        val entryId: String,
        val voucherNumber: String,
        val voucherType: String,
        val postingDate: Long,
        val narration: String,
        val particulars: String,
        val debitPaise: Long,
        val creditPaise: Long,
        val runningBalancePaise: Long
    )

    data class Result(
        val openingBalancePaise: Long,
        val closingBalancePaise: Long,
        val rows: List<Row>
    )

    fun calculate(
        ledgerId: String,
        fromInclusiveMillis: Long?,
        toInclusiveMillis: Long?,
        validatedLines: List<PostedGlLine>
    ): Result {
        require(ledgerId.isNotBlank()) { "Ledger must be selected." }
        require(
            fromInclusiveMillis == null || toInclusiveMillis == null ||
                fromInclusiveMillis <= toInclusiveMillis
        ) { "From date cannot be after To date." }

        val ledgerLines = validatedLines.filter { it.ledgerId == ledgerId }
        val linesByEntry = validatedLines.groupBy { it.entryId }
        val ordered = ledgerLines.sortedWith(
            compareBy<PostedGlLine> { it.postingDate ?: Long.MIN_VALUE }
                .thenBy { it.postingSequence ?: Long.MAX_VALUE }
                .thenBy { it.entryId }
                .thenBy { it.lineId }
        )

        fun signedAmount(line: PostedGlLine): Long {
            require(line.debitAmountPaise >= 0L && line.creditAmountPaise >= 0L) {
                "Negative journal amount found for line ${line.lineId}."
            }
            require((line.debitAmountPaise > 0L) xor (line.creditAmountPaise > 0L)) {
                "A journal line must contain exactly one positive debit or credit amount: ${line.lineId}."
            }
            return Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
        }

        var opening = 0L
        ordered.asSequence()
            .filter { fromInclusiveMillis != null && (it.postingDate ?: Long.MIN_VALUE) < fromInclusiveMillis }
            .forEach { line ->
                opening = Math.addExact(opening, signedAmount(line))
            }

        var running = opening
        val rows = ordered.asSequence()
            .filter { line ->
                val date = line.postingDate ?: Long.MIN_VALUE
                (fromInclusiveMillis == null || date >= fromInclusiveMillis) &&
                    (toInclusiveMillis == null || date <= toInclusiveMillis)
            }
            .map { line ->
                val date = requireNotNull(line.postingDate) { "Posted journal line has no posting date." }
                running = Math.addExact(running, signedAmount(line))
                val particulars = linesByEntry[line.entryId].orEmpty()
                    .asSequence()
                    .filter { it.ledgerId != ledgerId }
                    .mapNotNull { it.ledgerName }
                    .distinct()
                    .joinToString(", ")
                    .ifBlank { line.voucherNarration.orEmpty().ifBlank { line.voucherType ?: "Journal entry" } }
                Row(
                    lineId = line.lineId,
                    entryId = line.entryId,
                    voucherNumber = line.voucherNumber ?: line.voucherId.orEmpty(),
                    voucherType = line.voucherType ?: "UNKNOWN",
                    postingDate = date,
                    narration = line.voucherNarration.orEmpty(),
                    particulars = particulars,
                    debitPaise = line.debitAmountPaise,
                    creditPaise = line.creditAmountPaise,
                    runningBalancePaise = running
                )
            }.toList()

        return Result(opening, running, rows)
    }
}
