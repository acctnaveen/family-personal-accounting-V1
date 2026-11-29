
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
                "bank accounts, starting balances, account statements " +
                "and bank reconciliation.",
            style = MaterialTheme.typography.bodyMedium
        )

        // Bank accounts detected from imported SMS.
        BankAccountsScreen()

        HorizontalDivider()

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
