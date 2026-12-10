package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.BudgetEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BudgetUsageCalculatorTest {

    private fun budget(
        start: Long = 100L,
        end: Long = 200L
    ) = BudgetEntity(
        budgetId = "budget",
        budgetName = "Groceries",
        categoryLedgerId = "groceries",
        periodStart = start,
        periodEnd = end,
        limitPaise = 100_000L
    )

    private fun line(
        id: String,
        ledgerId: String = "groceries",
        date: Long,
        debit: Long = 0L,
        credit: Long = 0L
    ) = PostedGlLine(
        lineId = id,
        entryId = "entry-$id",
        ledgerId = ledgerId,
        debitAmountPaise = debit,
        creditAmountPaise = credit,
        postingDate = date,
        postingSequence = id.hashCode().toLong(),
        voucherId = "voucher-$id",
        financialYearId = "FY-2026",
        voucherNumber = "PV-$id",
        voucherType = "PAYMENT",
        voucherNarration = "Budget test",
        ledgerName = "Groceries",
        accountType = "EXPENSE",
        ledgerIsActive = true
    )

    @Test
    fun includesInclusivePeriodBoundariesAndRefundCredits() {
        val result = BudgetUsageCalculator().calculate(
            budgets = listOf(budget()),
            ledgers = listOf(LedgerEntity("groceries", "5001", "Groceries", "EXPENSE")),
            validatedLines = listOf(
                line("start", date = 100L, debit = 10_000L),
                line("middle", date = 150L, debit = 5_000L),
                line("refund", date = 175L, credit = 2_000L),
                line("end", date = 200L, debit = 1_000L),
                line("before", date = 99L, debit = 50_000L),
                line("after", date = 201L, debit = 50_000L),
                line("other-ledger", ledgerId = "fuel", date = 150L, debit = 40_000L)
            )
        ).single()

        assertEquals("Groceries", result.categoryName)
        assertEquals(14_000L, result.spentPaise)
    }

    @Test
    fun refundsCannotCreateNegativeBudgetUsage() {
        val result = BudgetUsageCalculator().calculate(
            budgets = listOf(budget()),
            ledgers = listOf(LedgerEntity("groceries", "5001", "Groceries", "EXPENSE")),
            validatedLines = listOf(
                line("purchase", date = 120L, debit = 1_000L),
                line("refund", date = 130L, credit = 2_000L)
            )
        ).single()

        assertEquals(0L, result.spentPaise)
    }

    @Test
    fun nonExpenseInactiveAndGroupLedgersAreExcludedFromActuals() {
        val expense = LedgerEntity("groceries", "5001", "Groceries", "EXPENSE")
        val asset = LedgerEntity("asset", "1100", "Savings", "ASSET")
        val inactiveExpense = LedgerEntity("inactive", "5002", "Old Expense", "EXPENSE", isActive = false)
        val expenseGroup = LedgerEntity("expense-group", "5000", "Expenses", "EXPENSE")
        val child = LedgerEntity("child", "5003", "Child Expense", "EXPENSE", parentLedgerId = "expense-group")
        val budgets = listOf(
            budget().copy(budgetId = "valid", categoryLedgerId = "groceries"),
            budget().copy(budgetId = "asset-budget", categoryLedgerId = "asset"),
            budget().copy(budgetId = "inactive-budget", categoryLedgerId = "inactive"),
            budget().copy(budgetId = "group-budget", categoryLedgerId = "expense-group")
        )
        val results = BudgetUsageCalculator().calculate(
            budgets = budgets,
            ledgers = listOf(expense, asset, inactiveExpense, expenseGroup, child),
            validatedLines = listOf(
                line("expense", ledgerId = "groceries", date = 150L, debit = 1_000L),
                line("asset", ledgerId = "asset", date = 150L, debit = 9_000L),
                line("inactive", ledgerId = "inactive", date = 150L, debit = 8_000L),
                line("group", ledgerId = "expense-group", date = 150L, debit = 7_000L)
            )
        )
        assertEquals(1_000L, results.first { it.budget.budgetId == "valid" }.spentPaise)
        assertEquals(true, results.first { it.budget.budgetId == "valid" }.isValidCategory)
        listOf("asset-budget", "inactive-budget", "group-budget").forEach { id ->
            val invalid = results.first { it.budget.budgetId == id }
            assertEquals(0L, invalid.spentPaise)
            assertEquals(false, invalid.isValidCategory)
        }
    }

    @Test
    fun costAccountTypeIsAcceptedAsExpenseBudgetCategory() {
        val cost = LedgerEntity("cost-ledger", "5901", "Direct Cost", "COST")
        val result = BudgetUsageCalculator().calculate(
            budgets = listOf(budget().copy(categoryLedgerId = "cost-ledger")),
            ledgers = listOf(cost),
            validatedLines = listOf(line("cost", ledgerId = "cost-ledger", date = 150L, debit = 2_500L))
        ).single()
        assertEquals(true, result.isValidCategory)
        assertEquals(2_500L, result.spentPaise)
    }

    @Test
    fun rejectsInvalidBudgetPeriodAndNonPositiveLimit() {
        val calculator = BudgetUsageCalculator()
        val ledgers = listOf(LedgerEntity("groceries", "5001", "Groceries", "EXPENSE"))

        assertThrows(IllegalArgumentException::class.java) {
            calculator.calculate(listOf(budget(start = 201L, end = 200L)), ledgers, emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            calculator.calculate(listOf(budget().copy(limitPaise = 0L)), ledgers, emptyList())
        }
    }
}
