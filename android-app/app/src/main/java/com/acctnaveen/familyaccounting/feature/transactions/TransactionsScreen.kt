
package com.acctnaveen.familyaccounting.feature.transactions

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
fun TransactionsScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Transactions",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "Record and manage income, expenses, transfers and journal entries.",
            style = MaterialTheme.typography.bodyMedium
        )

        Text(
            text = "Transaction entry feature will be connected next.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
