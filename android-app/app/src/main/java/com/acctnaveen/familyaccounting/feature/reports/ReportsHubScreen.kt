package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private data class ReportArea(
    val title: String,
    val description: String
)

private val reportAreas = listOf(
    ReportArea("Overview", "Your financial position, statements and cash movement"),
    ReportArea("Ledgers", "Account-wise balances and debit-credit verification"),
    ReportArea("Spending", "Income, expenses and category-wise analysis"),
    ReportArea("Planning", "Budgets and personal financial planning")
)

@Composable
fun ReportsHubScreen(refreshKey: Int = 0) {
    var selectedArea by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Reports & Insights",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Understand your money, accounts and financial progress.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            reportAreas.forEachIndexed { index, area ->
                FilterChip(
                    selected = selectedArea == index,
                    onClick = { selectedArea = index },
                    label = { Text(area.title) }
                )
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = reportAreas[selectedArea].title,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = reportAreas[selectedArea].description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (selectedArea) {
                0 -> ReportsScreen(externalRefreshKey = refreshKey)
                1 -> DetailedTrialBalanceScreen(externalRefreshKey = refreshKey)
                2 -> ProfitLossDrilldownScreen(refreshKey = refreshKey)
                else -> BudgetScreen(externalRefreshKey = refreshKey)
            }
        }
    }
}
