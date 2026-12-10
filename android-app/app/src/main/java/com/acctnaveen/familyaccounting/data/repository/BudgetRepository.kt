package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.BudgetEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.ChartOfAccountsSeeder
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import com.acctnaveen.familyaccounting.domain.reporting.BudgetUsageCalculator
import com.acctnaveen.familyaccounting.domain.reporting.BudgetUsageResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class BudgetOverviewSnapshot(
    val expenseLedgers: List<LedgerEntity>,
    val budgets: List<BudgetUsageResult>,
    val quarantinedEntryCount: Int
)

/** Repository boundary for budget setup and integrity-validated actuals. */
class BudgetRepository(context: Context) {
    private val database = DatabaseProvider.getDatabase(context.applicationContext)
    private val usageCalculator = BudgetUsageCalculator()
    private val integrityValidator = GeneralLedgerIntegrityValidator()

    suspend fun loadOverview(): BudgetOverviewSnapshot = withContext(Dispatchers.IO) {
        database.withTransaction {
            ChartOfAccountsSeeder.ensureSeeded(database.ledgerDao())
            val allLedgers = database.ledgerDao().getAll()
            val activeLedgers = allLedgers.filter { it.isActive }
            val parentIds = activeLedgers.mapNotNull { it.parentLedgerId }.toSet()
            val expenseLedgers = activeLedgers.filter {
                it.accountType.trim().uppercase() in setOf("EXPENSE", "EXPENSES", "COST") &&
                    it.ledgerId !in parentIds
            }.sortedBy { it.ledgerName.lowercase() }

            val postedLines = database.generalLedgerDao().getPostedLines()
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines()
            val integrity = integrityValidator.validate(postedLines, entriesWithoutLines)
            val budgets = database.budgetDao().getAll()
            BudgetOverviewSnapshot(
                expenseLedgers = expenseLedgers,
                budgets = usageCalculator.calculate(budgets, allLedgers, integrity.validLines),
                quarantinedEntryCount = integrity.quarantinedEntryIds.size
            )
        }
    }

    suspend fun getById(budgetId: String): BudgetEntity? = withContext(Dispatchers.IO) {
        database.budgetDao().getById(budgetId)
    }

    suspend fun save(budget: BudgetEntity) = withContext(Dispatchers.IO) {
        database.withTransaction {
            val existing = database.budgetDao().getById(budget.budgetId)
            if (existing == null) database.budgetDao().insert(budget)
            else database.budgetDao().update(budget.copy(createdAt = existing.createdAt))
        }
    }

    suspend fun setActive(budgetId: String, isActive: Boolean) = withContext(Dispatchers.IO) {
        database.withTransaction {
            val existing = database.budgetDao().getById(budgetId)
                ?: throw IllegalArgumentException("Budget no longer exists.")
            database.budgetDao().update(
                existing.copy(isActive = isActive, updatedAt = System.currentTimeMillis())
            )
        }
    }
}
