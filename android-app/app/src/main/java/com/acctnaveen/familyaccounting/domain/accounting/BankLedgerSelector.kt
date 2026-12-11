package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity

/**
 * Restricts bank reconciliation to active, postable bank ledgers. It follows
 * the Savings Bank and Current Bank COA groups, and also accepts ledgers
 * explicitly linked to a BankAccountEntity (including custom bank groups).
 */
object BankLedgerSelector {

    private val bankGroupCodes = setOf("1020", "1030")

    fun select(
        ledgers: List<LedgerEntity>,
        linkedBankLedgerIds: Set<String> = emptySet()
    ): List<LedgerEntity> {
        val activeLedgers = ledgers.filter { it.isActive }
        val parentIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()

        // Explicit non-bank subtypes always win over a bank-looking name or
        // an accidental placement below a bank group. GENERAL is retained
        // for legacy ledgers created before subtype selection was available.
        fun subtypeAllowsBank(ledger: LedgerEntity): Boolean =
            ledger.accountSubType.trim().uppercase() in setOf("", "GENERAL", "BANK")

        // A ledger cannot become a bank account merely because its name or
        // subtype says BANK when it is nested below a Liability/Income group.
        val ledgersById = activeLedgers.associateBy { it.ledgerId }
        fun hasOnlyAssetAncestors(ledger: LedgerEntity): Boolean {
            var parentId = ledger.parentLedgerId
            val seen = mutableSetOf(ledger.ledgerId)
            while (!parentId.isNullOrBlank()) {
                if (!seen.add(parentId)) return false
                val parent = ledgersById[parentId] ?: return false
                if (!parent.accountType.equals("ASSET", ignoreCase = true)) return false
                parentId = parent.parentLedgerId
            }
            return true
        }

        val childrenByParent = activeLedgers
            .filter { !it.parentLedgerId.isNullOrBlank() }
            .groupBy { it.parentLedgerId!! }

        val bankGroupIds = activeLedgers
            .filter {
                it.accountType.equals("ASSET", ignoreCase = true) &&
                    it.ledgerCode.trim() in bankGroupCodes
            }
            .map { it.ledgerId }

        val bankLeafIds = linkedSetOf<String>()
        val visited = mutableSetOf<String>()

        fun visit(parentId: String) {
            childrenByParent[parentId].orEmpty().forEach { child ->
                if (!visited.add(child.ledgerId)) return@forEach
                if (childrenByParent[child.ledgerId].isNullOrEmpty()) {
                    bankLeafIds += child.ledgerId
                } else {
                    visit(child.ledgerId)
                }
            }
        }

        bankGroupIds.forEach(::visit)
        bankLeafIds += linkedBankLedgerIds
        // Explicit BANK subtype supports custom COA groups without relying
        // on ledger names or hard-coded account codes.
        activeLedgers.filter {
            it.accountType.equals("ASSET", ignoreCase = true) &&
                AccountingRules.subTypeOf(it) == AccountSubType.BANK
        }.forEach { bankLeafIds += it.ledgerId }

        return activeLedgers
            .filter { ledger ->
                ledger.ledgerId in bankLeafIds &&
                    ledger.ledgerId !in parentIds &&
                    ledger.accountType.equals("ASSET", ignoreCase = true) &&
                    subtypeAllowsBank(ledger) &&
                    hasOnlyAssetAncestors(ledger)
            }
            .sortedBy { it.ledgerName.lowercase() }
    }
}
