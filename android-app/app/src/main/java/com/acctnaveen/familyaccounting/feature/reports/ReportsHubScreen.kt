package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.feature.loans.LoansScreen

private data class ReportDestination(
    val title: String,
    val description: String,
    val tab: Int,
    val group: String
)

@Composable
fun ReportsHubScreen(refreshKey: Int = 0, initialTab: Int = 0) {
    var selectedTab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 5)) }

    val destinations = listOf(
        ReportDestination("Financial statements", "Profit & Loss, Balance Sheet, Cash Flow and Day Book", 1, "ACCOUNTING"),
        ReportDestination("Trial Balance", "Debit, credit and ledger closing balances", 2, "ACCOUNTING"),
        ReportDestination("Expense analysis", "Category-wise expenses and merchant-wise payments", 3, "SPENDING"),
        ReportDestination("Budgets", "Compare planned budgets with actual spending", 4, "PLANNING"),
        ReportDestination("Loans & dues", "EMIs, credit-card dues and payment schedules", 5, "PLANNING")
    )

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = selectedTab) {
            listOf("Overview", "Financial", "Trial Balance", "Expenses", "Budgets", "Loans").forEachIndexed { index, label ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(label) }
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (selectedTab) {
                0 -> ReportsOverview(
                    destinations = destinations,
                    onOpen = { selectedTab = it }
                )
                1 -> ReportsScreen(externalRefreshKey = refreshKey)
                2 -> DetailedTrialBalanceScreen(externalRefreshKey = refreshKey)
                3 -> ExpenseAnalysisScreen(refreshKey = refreshKey)
                4 -> BudgetScreen(externalRefreshKey = refreshKey)
                else -> LoansScreen(externalRefreshKey = refreshKey)
            }
        }
    }
}

@Composable
private fun ReportsOverview(
    destinations: List<ReportDestination>,
    onOpen: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Reports centre", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Choose a report to explore your family's financial activity.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("ACCOUNTING OVERVIEW", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text("Financial statements", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Review income, expenses, profit or loss, assets, liabilities and cash movement together.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Open financial reports  →",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { onOpen(1) }
                        .padding(top = 6.dp)
                )
            }
        }

        ReportGroup(title = "ACCOUNTING", subtitle = "Check balances and accounting accuracy")
        destinations.filter { it.group == "ACCOUNTING" && it.tab != 1 }.forEach {
            ReportDestinationCard(it, onOpen)
        }

        ReportGroup(title = "SPENDING", subtitle = "Understand where your money goes")
        destinations.filter { it.group == "SPENDING" }.forEach {
            ReportDestinationCard(it, onOpen)
        }

        ReportGroup(title = "PLANNING", subtitle = "Track budgets, loans and upcoming dues")
        destinations.filter { it.group == "PLANNING" }.forEach {
            ReportDestinationCard(it, onOpen)
        }

        Text(
            "Reports are based on posted accounting entries. Always review voucher details when investigating a balance.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ReportGroup(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReportDestinationCard(
    destination: ReportDestination,
    onOpen: (Int) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen(destination.tab) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(destination.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    destination.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}
