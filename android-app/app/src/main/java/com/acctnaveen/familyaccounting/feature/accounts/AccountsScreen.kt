package com.acctnaveen.familyaccounting.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.feature.family.FamilyMembersScreen

private val accountSections = listOf("Chart", "Banking", "Assets", "Family")

@Composable
fun AccountsScreen() {
    var selectedSection by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text("Your money, organised", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("Manage accounts, assets, bank activity and family expenses in one place.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("INR  •  Offline-first  •  Double-entry accounting", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }

        ScrollableTabRow(
            selectedTabIndex = selectedSection,
            edgePadding = 16.dp
        ) {
            accountSections.forEachIndexed { index, title ->
                Tab(
                    selected = selectedSection == index,
                    onClick = { selectedSection = index },
                    text = { Text(title) }
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedSection) {
                0 -> {
                    Text("Chart of Accounts", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Five account groups: Assets, Liabilities, Equity, Income and Expenses. Create personal ledgers under the correct group; group headings cannot receive postings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CreateLedgerScreen()
                    SectionDivider()
                    Text("Opening balances", style = MaterialTheme.typography.titleLarge)
                    OpeningBalanceScreen()
                    SectionDivider()
                    Text("Account statements", style = MaterialTheme.typography.titleLarge)
                    LedgerStatementScreen()
                }
                1 -> {
                    Text("Banking", style = MaterialTheme.typography.titleLarge)
                    BankAccountsScreen()
                    SectionDivider()
                    Text("Reconciliation", style = MaterialTheme.typography.titleLarge)
                    BankReconciliationScreen()
                    SectionDivider()
                    Text("Match statement transactions", style = MaterialTheme.typography.titleLarge)
                    BankTransactionMatchingScreen()
                    SectionDivider()
                    Text("Import bank statement", style = MaterialTheme.typography.titleLarge)
                    BankStatementImportScreen()
                }
                2 -> {
                    Text("Assets and investments", style = MaterialTheme.typography.titleLarge)
                    AssetRegisterScreen()
                }
                else -> {
                    FamilyMembersScreen()
                }
            }
        }
    }
}

@Composable
private fun SectionDivider() {
    androidx.compose.material3.HorizontalDivider()
}
