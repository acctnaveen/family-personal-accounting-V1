package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import java.util.UUID

/**
 * Pure builder for a balanced opening-balance journal. The selected opening
 * equity ledger absorbs the difference between entered debit and credit balances.
 */
object OpeningBalanceJournalBuilder {
    fun build(
        entryId: String,
        balances: List<OpeningBalanceInput>,
        openingBalanceEquityLedgerId: String,
        newLineId: () -> String = { UUID.randomUUID().toString() }
    ): List<JournalLineEntity> {
        require(entryId.isNotBlank()) { "Journal entry ID is required." }
        require(balances.isNotEmpty()) { "Enter at least one opening balance." }
        require(openingBalanceEquityLedgerId.isNotBlank()) { "Opening Balance Equity ledger is required." }
        require(balances.none { it.ledgerId.isBlank() }) { "Every balance must have a ledger selected." }
        require(balances.all { it.amountPaise > 0L }) { "Opening balance amounts must be greater than zero." }
        require(balances.none { it.ledgerId == openingBalanceEquityLedgerId }) {
            "Opening Balance Equity cannot also be entered as a normal balance."
        }
        require(balances.map { it.ledgerId }.distinct().size == balances.size) {
            "A ledger can appear only once."
        }

        var totalDebit = 0L
        var totalCredit = 0L
        balances.forEach { balance ->
            if (balance.isDebitBalance) {
                totalDebit = Math.addExact(totalDebit, balance.amountPaise)
            } else {
                totalCredit = Math.addExact(totalCredit, balance.amountPaise)
            }
        }

        val lines = balances.map { balance ->
            JournalLineEntity(
                lineId = newLineId(),
                entryId = entryId,
                ledgerId = balance.ledgerId,
                debitAmountPaise = if (balance.isDebitBalance) balance.amountPaise else 0L,
                creditAmountPaise = if (balance.isDebitBalance) 0L else balance.amountPaise,
                billReferenceType = balance.billReferenceType,
                billReference = balance.billReference,
                costCentre = balance.costCentre
            )
        }.toMutableList()

        when {
            totalDebit > totalCredit -> lines += JournalLineEntity(
                lineId = newLineId(),
                entryId = entryId,
                ledgerId = openingBalanceEquityLedgerId,
                debitAmountPaise = 0L,
                creditAmountPaise = Math.subtractExact(totalDebit, totalCredit)
            )
            totalCredit > totalDebit -> lines += JournalLineEntity(
                lineId = newLineId(),
                entryId = entryId,
                ledgerId = openingBalanceEquityLedgerId,
                debitAmountPaise = Math.subtractExact(totalCredit, totalDebit),
                creditAmountPaise = 0L
            )
        }

        require(lines.all { it.lineId.isNotBlank() }) {
            "Journal line identifiers are required."
        }
        require(lines.map { it.lineId }.distinct().size == lines.size) {
            "Journal line identifiers must be unique."
        }
        return lines
    }
}
