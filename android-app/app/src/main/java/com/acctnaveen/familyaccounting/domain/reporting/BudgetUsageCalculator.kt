package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.BudgetEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine

data class BudgetUsageResult(
    val budget: BudgetEntity,
    val categoryName: String,
    val spentPaise: Long
)

/** Calculates budget actuals from a validated posted-GL snapshot only. */
class BudgetUsageCalculator {
    fun calculate(
        budgets: List<BudgetEntity>,
        ledgers: List<LedgerEntity>,
        validatedLines: List<PostedGlLine>
    ): List<BudgetUsageResult> {
        val ledgerById = ledgers.associateBy { it.ledgerId }
        return budgets.map { budget ->
            require(budget.periodStart <= budget.periodEnd) {
                "Budget period start cannot be after its end."
            }
            require(budget.limitPaise > 0L) { "Budget limit must be positive." }
            val spent = validatedLines.asSequence()
                .filter { line ->
                    line.ledgerId == budget.categoryLedgerId &&
                        line.postingDate?.let { it in budget.periodStart..budget.periodEnd } == true
                }
                .fold(0L) { total, line ->
                    Math.addExact(
                        total,
                        Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                    )
                }
                .coerceAtLeast(0L)
            BudgetUsageResult(
                budget = budget,
                categoryName = ledgerById[budget.categoryLedgerId]?.ledgerName ?: "Unknown category",
                spentPaise = spent
            )
        }
    }
}
