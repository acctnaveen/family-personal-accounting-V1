package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity

/**
 * Pure, deterministic ledger-book calculation. Amounts are signed from the
 * ledger's debit perspective: debit increases the balance and credit reduces it.
 * The presentation layer applies the ledger's normal balance to label Dr/Cr.
 */
object LedgerBookCalculator {
    data class Row(
        val entryId: String,
        val voucherNumber: String,
        val voucherType: String,
        val narration: String,
        val postingDate: Long,
        val debitPaise: Long,
        val creditPaise: Long,
        val runningBalancePaise: Long
    )

    data class Result(
        val openingBalancePaise: Long,
        val periodDebitPaise: Long,
        val periodCreditPaise: Long,
        val closingBalancePaise: Long,
        val rows: List<Row>
    )

    fun calculate(
        ledgerId: String,
        fromInclusiveMillis: Long,
        toInclusiveMillis: Long,
        entries: List<JournalEntryEntity>,
        lines: List<JournalLineEntity>,
        vouchers: List<VoucherEntity>
    ): Result {
        require(ledgerId.isNotBlank()) { "Ledger must be selected." }
        require(fromInclusiveMillis <= toInclusiveMillis) { "Start date cannot be after end date." }

        val linesByEntry = lines.asSequence()
            .filter { it.ledgerId == ledgerId }
            .groupBy { it.entryId }
        val orderedEntries = entries.sortedWith(
            compareBy<JournalEntryEntity> { it.postingDate }
                .thenBy { it.postingSequence ?: Long.MAX_VALUE }
                .thenBy { it.entryId }
        )
        val voucherById = vouchers.associateBy { it.voucherId }

        var opening = 0L
        orderedEntries.asSequence()
            .filter { it.postingDate < fromInclusiveMillis }
            .forEach { entry ->
                linesByEntry[entry.entryId].orEmpty().forEach { line ->
                    validateLine(line)
                    opening = Math.addExact(
                        opening,
                        Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                    )
                }
            }

        var running = opening
        var debitTotal = 0L
        var creditTotal = 0L
        val rows = orderedEntries.asSequence()
            .filter { it.postingDate in fromInclusiveMillis..toInclusiveMillis }
            .mapNotNull { entry ->
                val entryLines = linesByEntry[entry.entryId].orEmpty()
                if (entryLines.isEmpty()) return@mapNotNull null
                var debit = 0L
                var credit = 0L
                entryLines.forEach { line ->
                    validateLine(line)
                    debit = Math.addExact(debit, line.debitAmountPaise)
                    credit = Math.addExact(credit, line.creditAmountPaise)
                }
                debitTotal = Math.addExact(debitTotal, debit)
                creditTotal = Math.addExact(creditTotal, credit)
                running = Math.addExact(running, Math.subtractExact(debit, credit))
                val voucher = voucherById[entry.voucherId]
                Row(
                    entryId = entry.entryId,
                    voucherNumber = voucher?.voucherNumber ?: entry.voucherId,
                    voucherType = voucher?.voucherType ?: "UNKNOWN",
                    narration = voucher?.narration.orEmpty(),
                    postingDate = entry.postingDate,
                    debitPaise = debit,
                    creditPaise = credit,
                    runningBalancePaise = running
                )
            }.toList()

        return Result(opening, debitTotal, creditTotal, running, rows)
    }

    private fun validateLine(line: JournalLineEntity) {
        require(line.debitAmountPaise >= 0L && line.creditAmountPaise >= 0L) {
            "Negative journal amount found for ledger line ${line.lineId}."
        }
        require((line.debitAmountPaise > 0L) xor (line.creditAmountPaise > 0L)) {
            "A journal line must contain exactly one positive debit or credit amount: ${line.lineId}."
        }
    }
}
