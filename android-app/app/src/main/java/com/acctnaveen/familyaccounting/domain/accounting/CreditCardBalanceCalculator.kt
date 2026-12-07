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
        val ledgersById = ledgers.associateBy { it.ledgerId }
        // The seeded Chart of Accounts places individual cards below the
        // "Credit Card Outstanding" group (code 2010). A user's child ledger
        // may simply be named "HDFC" and receive an ordinary generated code;
        // name/code-only detection silently omitted such balances.
        val creditCardGroupIds = ledgers.filter { ledger ->
            ledger.ledgerCode.equals("2010", ignoreCase = true) ||
                ledger.ledgerName.contains("credit card outstanding", ignoreCase = true) ||
                ledger.accountSubType.equals("CREDIT_CARD", ignoreCase = true)
        }.map { it.ledgerId }.toSet()

        fun belongsToCreditCardGroup(ledger: LedgerEntity): Boolean {
            val visited = mutableSetOf<String>()
            var parentId = ledger.parentLedgerId
            while (!parentId.isNullOrBlank() && visited.add(parentId)) {
                if (parentId in creditCardGroupIds) return true
                parentId = ledgersById[parentId]?.parentLedgerId
            }
            return false
        }

        val cardLedgers = ledgers.filter { ledger ->
            ledger.accountType.equals("LIABILITY", ignoreCase = true) &&
                ledger.ledgerId !in parentLedgerIds &&
                (
                    belongsToCreditCardGroup(ledger) ||
                        ledger.accountSubType.equals("CREDIT_CARD", ignoreCase = true) ||
                        ledger.ledgerName.contains("credit card", ignoreCase = true) ||
                        ledger.ledgerCode.startsWith("CC", ignoreCase = true)
                )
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
