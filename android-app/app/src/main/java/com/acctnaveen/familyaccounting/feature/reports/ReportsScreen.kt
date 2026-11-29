
package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ReportsScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Reports",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "View financial performance and account balances.",
            style = MaterialTheme.typography.bodyMedium
        )

        Text("Dashboard Summary")
        Text("Income and Expense Report")
        Text("Ledger Report")
        Text("Trial Balance")
        Text("Balance Sheet")
        Text("Cash Flow Statement")
    }
}
