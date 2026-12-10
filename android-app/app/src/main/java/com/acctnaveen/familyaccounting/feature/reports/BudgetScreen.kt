package com.acctnaveen.familyaccounting.feature.reports

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.repository.BudgetRepository
import com.acctnaveen.familyaccounting.data.local.entity.BudgetEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private data class BudgetUsage(
    val budget: BudgetEntity,
    val categoryName: String,
    val spentPaise: Long,
    val isValidCategory: Boolean
)

@Composable
fun BudgetScreen(externalRefreshKey: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) {
        BudgetRepository(context.applicationContext)
    }

    var budgets by remember { mutableStateOf<List<BudgetUsage>>(emptyList()) }
    var expenseLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var budgetName by remember { mutableStateOf("") }
    var categoryLedgerId by remember { mutableStateOf("") }
    var periodStart by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1).toString()) }
    var periodEnd by remember { mutableStateOf(LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth()).toString()) }
    var limit by remember { mutableStateOf("") }
    var alertPercent by remember { mutableStateOf("80") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }
    var integrityWarningCount by remember { mutableStateOf(0) }

    LaunchedEffect(externalRefreshKey) {
        refreshKey++
    }

    LaunchedEffect(refreshKey) {
        try {
            val result = repository.loadOverview()
            expenseLedgers = result.expenseLedgers
            budgets = result.budgets.map { usage ->
                BudgetUsage(
                    budget = usage.budget,
                    categoryName = usage.categoryName,
                    spentPaise = usage.spentPaise,
                    isValidCategory = usage.isValidCategory
                )
            }
            integrityWarningCount = result.quarantinedEntryCount
            if (categoryLedgerId.isBlank()) {
                categoryLedgerId = expenseLedgers.firstOrNull()?.ledgerId.orEmpty()
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            message = exception.message ?: "Unable to load budgets."
            isError = true
        }
    }

    fun resetForm() {
        budgetName = ""
        categoryLedgerId = expenseLedgers.firstOrNull()?.ledgerId.orEmpty()
        periodStart = LocalDate.now().withDayOfMonth(1).toString()
        periodEnd = LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth()).toString()
        limit = ""
        alertPercent = "80"
        editingId = null
    }

    val selectedCategory = expenseLedgers.firstOrNull { it.ledgerId == categoryLedgerId }

    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FinanceScreenHero(
            eyebrow = "PERSONAL FINANCIAL PLANNING",
            title = "Budgets & Spending Limits",
            description = "Set limits by expense ledger and compare budgets with actual posted spending."
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (editingId == null) "Create a budget" else "Edit budget", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = budgetName,
                    onValueChange = { budgetName = it; message = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Budget name") },
                    placeholder = { Text("e.g. Monthly groceries") },
                    singleLine = true
                )
                OutlinedButton(
                    onClick = { categoryExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(selectedCategory?.ledgerName ?: "Select expense category")
                }
                DropdownMenu(
                    expanded = categoryExpanded,
                    onDismissRequest = { categoryExpanded = false }
                ) {
                    expenseLedgers.forEach { ledger ->
                        DropdownMenuItem(
                            text = { Text(ledger.ledgerName) },
                            onClick = {
                                categoryLedgerId = ledger.ledgerId
                                categoryExpanded = false
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = limit,
                    onValueChange = { limit = it; message = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Budget limit (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = periodStart,
                        onValueChange = { periodStart = it; message = "" },
                        modifier = Modifier.weight(1f),
                        label = { Text("Start date") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = periodEnd,
                        onValueChange = { periodEnd = it; message = "" },
                        modifier = Modifier.weight(1f),
                        label = { Text("End date") },
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = alertPercent,
                    onValueChange = { alertPercent = it; message = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Alert at percentage (1–100)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Button(
                    onClick = {
                        if (isSaving) return@Button
                        isSaving = true
                        message = ""
                        scope.launch {
                            try {
                                require(budgetName.isNotBlank()) { "Enter a budget name." }
                                require(selectedCategory != null) { "Select an expense category." }
                                val start = LocalDate.parse(periodStart)
                                val end = LocalDate.parse(periodEnd)
                                require(!end.isBefore(start)) { "End date cannot be before start date." }
                                val limitPaise = BigDecimal(limit.trim())
                                    .setScale(2, RoundingMode.UNNECESSARY)
                                    .movePointRight(2)
                                    .longValueExact()
                                require(limitPaise > 0L) { "Budget limit must be greater than zero." }
                                val alert = alertPercent.toInt()
                                require(alert in 1..100) { "Alert percentage must be between 1 and 100." }
                                val existing = editingId?.let { repository.getById(it) }
                                val now = System.currentTimeMillis()
                                val budget = BudgetEntity(
                                    budgetId = editingId ?: UUID.randomUUID().toString(),
                                    budgetName = budgetName.trim(),
                                    categoryLedgerId = selectedCategory.ledgerId,
                                    periodStart = start.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                                    periodEnd = end.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L,
                                    limitPaise = limitPaise,
                                    alertPercent = alert,
                                    isActive = existing?.isActive ?: true,
                                    createdAt = existing?.createdAt ?: now,
                                    updatedAt = now
                                )
                                repository.save(budget)
                                message = if (existing == null) "Budget created." else "Budget updated."
                                isError = false
                                resetForm()
                                refreshKey++
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                message = exception.message ?: "Unable to save budget."
                                isError = true
                            } finally {
                                isSaving = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isSaving && expenseLedgers.isNotEmpty()
                ) {
                    Text(if (isSaving) "Saving..." else if (editingId == null) "Save Budget" else "Update Budget")
                }
                if (editingId != null) {
                    TextButton(onClick = { resetForm(); message = "" }) { Text("Cancel edit") }
                }
            }
        }

        if (message.isNotBlank()) {
            Text(message, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }

        if (integrityWarningCount > 0) {
            Text(
                "Budget actuals exclude $integrityWarningCount journal entries that need accounting integrity review. Open Settings → Data Integrity.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Text("Your budgets (${budgets.size})", style = MaterialTheme.typography.titleLarge)
        ReportTableExcelExportActions(
            reportTitle = "Budgets",
            headers = listOf("Budget", "Category", "Start Date", "End Date", "Limit", "Spent", "Remaining", "Status"),
            rows = budgets.map { row ->
                val budget = row.budget
                listOf(
                    budget.budgetName,
                    if (row.isValidCategory) row.categoryName else "INVALID CATEGORY: ${row.categoryName}",
                    formatBudgetDate(budget.periodStart),
                    formatBudgetDate(budget.periodEnd),
                    BigDecimal.valueOf(budget.limitPaise, 2).toPlainString(),
                    BigDecimal.valueOf(row.spentPaise, 2).toPlainString(),
                    BigDecimal.valueOf(Math.subtractExact(budget.limitPaise, row.spentPaise), 2).toPlainString(),
                    when {
                        !budget.isActive -> "Archived"
                        !row.isValidCategory -> "Invalid category"
                        row.spentPaise > budget.limitPaise -> "Over budget"
                        else -> "Within budget"
                    }
                )
            },
            currencyColumns = setOf(4, 5, 6)
        )
        if (budgets.isEmpty()) {
            Text("No budgets yet. Create one above to start monitoring your spending.")
        } else {
            budgets.forEach { row ->
                val budget = row.budget
                val progress = (row.spentPaise.toDouble() / budget.limitPaise.toDouble())
                    .coerceIn(0.0, 1.0).toFloat()
                val percent = (row.spentPaise.toDouble() * 100.0 / budget.limitPaise).toInt()
                val exceeded = row.spentPaise > budget.limitPaise
                val alertReached = percent >= budget.alertPercent
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (exceeded) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(budget.budgetName, style = MaterialTheme.typography.titleMedium)
                        Text(row.categoryName, style = MaterialTheme.typography.bodySmall)
                        if (!row.isValidCategory) Text("This budget is linked to an inactive, non-expense or group ledger. Actual spending is excluded until you edit the budget and select an active expense ledger.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "₹${formatBudgetAmount(row.spentPaise)} spent of ₹${formatBudgetAmount(budget.limitPaise)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth())
                        Text(
                            when {
                                !budget.isActive -> "Archived"
                                !row.isValidCategory -> "Invalid category — edit this budget to resume actuals"
                                exceeded -> "Over budget by ₹${formatBudgetAmount(row.spentPaise - budget.limitPaise)}"
                                alertReached -> "Alert: ${percent}% of budget used"
                                else -> "${percent}% used • ${formatBudgetDate(budget.periodStart)} – ${formatBudgetDate(budget.periodEnd)}"
                            },
                            color = if (exceeded || alertReached) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                budgetName = budget.budgetName
                                categoryLedgerId = budget.categoryLedgerId
                                periodStart = Instant.ofEpochMilli(budget.periodStart).atZone(ZoneId.systemDefault()).toLocalDate().toString()
                                periodEnd = Instant.ofEpochMilli(budget.periodEnd).atZone(ZoneId.systemDefault()).toLocalDate().toString()
                                limit = BigDecimal.valueOf(budget.limitPaise, 2).toPlainString()
                                alertPercent = budget.alertPercent.toString()
                                editingId = budget.budgetId
                                message = ""
                            }) { Text("Edit") }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    try {
                                        repository.setActive(budget.budgetId, !budget.isActive)
                                        message = if (budget.isActive) "Budget archived." else "Budget restored."
                                        isError = false
                                        refreshKey++
                                    } catch (exception: CancellationException) {
                                        throw exception
                                    } catch (exception: Exception) {
                                        message = exception.message ?: "Unable to update budget."
                                        isError = true
                                    }
                                }
                            }) { Text(if (budget.isActive) "Archive" else "Restore") }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBudgetAmount(paise: Long): String =
    BigDecimal.valueOf(paise, 2).setScale(2).toPlainString()

private fun formatBudgetDate(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
        .toLocalDate().format(DateTimeFormatter.ofPattern("dd MMM yyyy"))
