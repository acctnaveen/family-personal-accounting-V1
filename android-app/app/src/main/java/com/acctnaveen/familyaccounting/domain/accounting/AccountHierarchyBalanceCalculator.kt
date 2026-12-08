package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import java.math.BigInteger

/**
 * Calculates normal-side balances for account hierarchy drill-downs.
 * Leaf balances are calculated from posted GL lines and rolled up once
 * to each ancestor; parent totals are never added to their child totals.
 */
object AccountHierarchyBalanceCalculator {
    fun calculate(
        ledgers: List<LedgerEntity>,
        lines: List<JournalLineEntity>
    ): Map<String, Long?> {
        val children = ledgers.filter { it.parentLedgerId != null }
            .groupBy { it.parentLedgerId.orEmpty() }
        val parentIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
        val leafBalances = ledgers
            .filter { it.ledgerId !in parentIds }
            .associate { ledger ->
                val raw = lines.asSequence()
                    .filter { it.ledgerId == ledger.ledgerId }
                    .fold(BigInteger.ZERO) { total, line ->
                        total.add(BigInteger.valueOf(line.debitAmountPaise))
                            .subtract(BigInteger.valueOf(line.creditAmountPaise))
                    }
                val normal = when (AccountingRules.normalBalanceOf(ledger)) {
                    NormalBalance.DEBIT -> raw
                    NormalBalance.CREDIT -> raw.negate()
                    NormalBalance.UNKNOWN -> null
                }
                val balance = try {
                    normal?.longValueExact()
                } catch (_: ArithmeticException) {
                    null
                }
                ledger.ledgerId to balance
            }

        return ledgers.associate { ledger ->
            val descendants = descendantLeafIds(ledger.ledgerId, children, parentIds)
            val values = descendants.map { leafBalances[it] }
            val total = if (values.isEmpty() || values.any { it == null }) {
                null
            } else {
                try {
                    values.fold(BigInteger.ZERO) { sum, value ->
                        sum.add(BigInteger.valueOf(value!!))
                    }.longValueExact()
                } catch (_: ArithmeticException) {
                    null
                }
            }
            ledger.ledgerId to total
        }
    }

    private fun descendantLeafIds(
        rootId: String,
        children: Map<String, List<LedgerEntity>>,
        parentIds: Set<String>
    ): Set<String> {
        val result = linkedSetOf<String>()
        val visited = hashSetOf<String>()
        val stack = ArrayDeque<String>()
        stack.addLast(rootId)
        while (stack.isNotEmpty()) {
            val id = stack.removeLast()
            if (!visited.add(id)) continue
            if (id !in parentIds) result.add(id)
            children[id].orEmpty().forEach { stack.addLast(it.ledgerId) }
        }
        return result
    }
}
