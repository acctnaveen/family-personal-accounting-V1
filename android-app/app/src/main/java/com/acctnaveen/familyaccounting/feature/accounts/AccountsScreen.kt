
package com.acctnaveen.familyaccounting.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun AccountsScreen() {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        Text(
            text = "Accounts",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "Manage your family and personal ledgers, " +
                "enter starting balances, view account statements, " +
                "reconcile bank balances and preview imported bank statements.",
            style = MaterialTheme.typography.bodyMedium
        )

        CreateLedgerScreen()

        HorizontalDivider()

        OpeningBalanceScreen()

        HorizontalDivider()

        LedgerStatementScreen()

        HorizontalDivider()

        BankReconciliationScreen()

        HorizontalDivider()

        BankStatementImportScreen()
    }
}
