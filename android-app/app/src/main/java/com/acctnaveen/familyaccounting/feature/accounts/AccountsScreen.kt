package com.acctnaveen.familyaccounting.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.feature.family.FamilyMembersScreen
import com.acctnaveen.familyaccounting.feature.loans.LoansScreen

@Composable
fun AccountsScreen(
    externalRefreshKey: Int = 0,
    professionalMode: Boolean = false
) {
    val accountSections = if (professionalMode) {
        listOf("Chart", "Banking", "Assets", "Family", "Loans")
    } else {
        listOf("Banking", "Savings & Assets", "Family", "Loans & Cards", "Account setup")
    }
    var selectedSection by rememberSaveable(professionalMode) { mutableIntStateOf(0) }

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

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (accountSections[selectedSection]) {
                "Chart" -> {
                    item {
                        Text("Chart of Accounts", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Professional ledger structure: Assets, Liabilities, Equity, Income and Expenses. Only posting ledgers accept transactions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    item { CreateLedgerScreen() }
                    item { SectionDivider() }
                    item { Text("Opening balances", style = MaterialTheme.typography.titleLarge) }
                    item { OpeningBalanceScreen() }
                    item { SectionDivider() }
                    item { Text("Account statements", style = MaterialTheme.typography.titleLarge) }
                    item { LedgerStatementScreen() }
                }
                "Banking" -> {
                    item { Text("Banking and cash accounts", style = MaterialTheme.typography.titleLarge) }
                    item { BankAccountsScreen() }
                    item { SectionDivider() }
                    item { Text("Reconciliation", style = MaterialTheme.typography.titleLarge) }
                    item { BankReconciliationScreen() }
                    item { SectionDivider() }
                    item { Text("Match statement transactions", style = MaterialTheme.typography.titleLarge) }
                    item { BankTransactionMatchingHub() }
                    item { SectionDivider() }
                    item { Text("Import bank statement", style = MaterialTheme.typography.titleLarge) }
                    item { BankStatementImportScreen() }
                }
                "Assets", "Savings & Assets" -> {
                    item { Text("Assets and investments", style = MaterialTheme.typography.titleLarge) }
                    item { AssetRegisterScreen() }
                }
                "Family" -> item { FamilyMembersScreen() }
                "Loans", "Loans & Cards" -> item { LoansScreen(externalRefreshKey = externalRefreshKey) }
                "Account setup" -> {
                    item {
                        Text("Starting balances and account statements", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Enter the balance each account had on your chosen starting date. The app creates the balancing accounting entry automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    item { OpeningBalanceScreen() }
                    item { SectionDivider() }
                    item { LedgerStatementScreen() }
                }
            }
        }
    }
}

@Composable
private fun SectionDivider() {
    androidx.compose.material3.HorizontalDivider()
}

@Composable
private fun BankTransactionMatchingHub() {
    val context = LocalContext.current
    val database = remember(context) {
        DatabaseProvider.getDatabase(context.applicationContext)
    }
    val accounts by remember(database) {
        database.bankAccountDao().getActiveAccounts()
    }.collectAsState(initial = emptyList())
    val importedStatementCount by remember(database) {
        database.bankStatementTransactionDao().observeImportedCount()
    }.collectAsState(initial = 0)

    val linkedAccounts = accounts.filter { !it.ledgerId.isNullOrBlank() }
    if (linkedAccounts.isEmpty()) {
        Text(
            "Link a bank account to its ledger in Banking before transaction matching can be shown.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        linkedAccounts.forEach { account ->
            Text(
                account.bankName + " •••• " + account.accountLast4,
                style = MaterialTheme.typography.titleSmall
            )
            BankTransactionMatchingScreen(
                bankLedgerId = account.ledgerId.orEmpty(),
                refreshKey = importedStatementCount + account.updatedAt.toInt()
            )
            SectionDivider()
        }
    }
}
