package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import java.math.BigInteger

/**
 * Calculates normal-side balances for account hierarchy drill-downs.
 * Leaf debit-minus-credit balances are rolled up once to each ancestor;
 * each displayed node then applies its own configured normal balance.
 */
object AccountHierarchyBalanceCalculator {
    fun calculate(
        ledgers: List<LedgerEntity>,
        lines: List<JournalLineEntity>
    ): Map<String, Long?> {
        val children = ledgers.filter { it.parentLedgerId != null }
            .groupBy { it.parentLedgerId.orEmpty() }
        val parentIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
        val leafRawBalances = ledgers
            .filter { it.ledgerId !in parentIds }
            .associate { ledger ->
                val raw = lines.asSequence()
                    .filter { it.ledgerId == ledger.ledgerId }
                    .fold(BigInteger.ZERO) { total, line ->
                        total.add(BigInteger.valueOf(line.debitAmountPaise))
                            .subtract(BigInteger.valueOf(line.creditAmountPaise))
                    }
                ledger.ledgerId to raw
            }

        return ledgers.associate { ledger ->
            val descendants = descendantLeafIds(ledger.ledgerId, children, parentIds)
            val rawTotal = descendants.fold(BigInteger.ZERO) { sum, leafId ->
                sum.add(leafRawBalances[leafId] ?: BigInteger.ZERO)
            }
            val normal = when (AccountingRules.normalBalanceOf(ledger)) {
                NormalBalance.DEBIT -> rawTotal
                NormalBalance.CREDIT -> rawTotal.negate()
                NormalBalance.UNKNOWN -> null
            }
            val balance = try {
                normal?.longValueExact()
            } catch (_: ArithmeticException) {
                null
            }
            ledger.ledgerId to balance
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
