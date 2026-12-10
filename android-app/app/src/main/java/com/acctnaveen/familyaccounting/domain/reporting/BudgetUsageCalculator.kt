package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.BudgetEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine

data class BudgetUsageResult(
    val budget: BudgetEntity,
    val categoryName: String,
    val spentPaise: Long,
    val isValidCategory: Boolean
)

/** Calculates budget actuals from a validated posted-GL snapshot only. */
class BudgetUsageCalculator {
    fun calculate(
        budgets: List<BudgetEntity>,
        ledgers: List<LedgerEntity>,
        validatedLines: List<PostedGlLine>
    ): List<BudgetUsageResult> {
        val ledgerById = ledgers.associateBy { it.ledgerId }
        val parentIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
        return budgets.map { budget ->
            require(budget.periodStart <= budget.periodEnd) {
                "Budget period start cannot be after its end."
            }
            require(budget.limitPaise > 0L) { "Budget limit must be positive." }
            val categoryLedger = ledgerById[budget.categoryLedgerId]
            val isValidCategory = categoryLedger != null &&
                categoryLedger.isActive &&
                categoryLedger.accountType.trim().uppercase() in setOf("EXPENSE", "EXPENSES", "COST") &&
                categoryLedger.ledgerId !in parentIds
            // Invalid legacy mappings must not turn asset/liability/group
            // movements into apparent budget spending.
            val spent = if (!isValidCategory) 0L else validatedLines.asSequence()
                .filter { line ->
                    line.ledgerId == budget.categoryLedgerId &&
                        line.postingDate?.let { it in budget.periodStart..budget.periodEnd } == true
                }
                .fold(0L) { total, line ->
                    Math.addExact(total, Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise))
                }
                .coerceAtLeast(0L)
            BudgetUsageResult(
                budget = budget,
                categoryName = categoryLedger?.ledgerName ?: "Unknown category",
                spentPaise = spent,
                isValidCategory = isValidCategory
            )
        }
    }
}
