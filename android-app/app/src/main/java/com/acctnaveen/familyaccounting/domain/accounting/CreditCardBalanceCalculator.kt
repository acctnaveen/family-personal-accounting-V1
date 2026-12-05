package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine

data class CreditCardLedgerBalance(
    val ledgerId: String,
    val ledgerName: String,
    val balancePaise: Long
)

/**
 * Calculates credit-card liabilities from validated posted journal lines only.
 * A credit balance is the amount owed; a debit balance represents an overpayment.
 */
class CreditCardBalanceCalculator {
    fun calculate(
        ledgers: List<LedgerEntity>,
        validatedLines: List<PostedGlLine>
    ): List<CreditCardLedgerBalance> {
        val parentLedgerIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
        val cardLedgers = ledgers.filter { ledger ->
            ledger.isActive &&
                ledger.accountType.equals("LIABILITY", ignoreCase = true) &&
                ledger.ledgerId !in parentLedgerIds &&
                (ledger.ledgerName.contains("credit card", ignoreCase = true) ||
                    ledger.ledgerCode.startsWith("CC", ignoreCase = true))
        }

        return cardLedgers.map { ledger ->
            val balance = validatedLines.asSequence()
                .filter { it.ledgerId == ledger.ledgerId }
                .fold(0L) { total, line ->
                    Math.addExact(
                        total,
                        Math.subtractExact(line.creditAmountPaise, line.debitAmountPaise)
                    )
                }
            CreditCardLedgerBalance(
                ledgerId = ledger.ledgerId,
                ledgerName = ledger.ledgerName,
                balancePaise = balance
            )
        }.sortedBy { it.ledgerName.lowercase() }
    }
}
