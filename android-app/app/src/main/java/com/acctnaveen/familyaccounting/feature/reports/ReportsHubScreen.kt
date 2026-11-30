package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.acctnaveen.familyaccounting.feature.loans.LoansScreen
import androidx.compose.ui.Modifier

@Composable
fun ReportsHubScreen(refreshKey: Int = 0, initialTab: Int = 0) {
    var selectedTab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab) }

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Reports") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Budgets") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Trial Balance") }
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Loans & dues") }
            )
            Tab(
                selected = selectedTab == 4,
                onClick = { selectedTab = 4 },
                text = { Text("Expenses") }
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (selectedTab) {
                0 -> ReportsScreen(externalRefreshKey = refreshKey)
                1 -> BudgetScreen(externalRefreshKey = refreshKey)
                2 -> DetailedTrialBalanceScreen(externalRefreshKey = refreshKey)
                3 -> LoansScreen(externalRefreshKey = refreshKey)
                else -> ExpenseAnalysisScreen(refreshKey = refreshKey)
            }
        }
    }
}
