package com.acctnaveen.familyaccounting.feature.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.core.ui.components.FinanceSectionHeader
import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.feature.family.FamilyMembersScreen
import com.acctnaveen.familyaccounting.feature.loans.LoansScreen

@Composable
fun AccountsScreen(externalRefreshKey: Int = 0, professionalMode: Boolean = false) {
    val accountSections = if (professionalMode) listOf("Overview", "Opening Balances", "Ledgers", "Banking", "Assets", "Family", "Loans & Cards") else listOf("Overview", "Opening Balances", "Chart of Accounts", "Banking", "Assets", "Family", "Loans & Cards")
    var selectedSection by rememberSaveable(professionalMode) { mutableIntStateOf(0) }
    var openingBalanceFocusLedgerId by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FinanceScreenHero(
                eyebrow = "Your financial setup",
                title = "Accounts & Balances",
                description = "Manage opening balances, ledgers, bank accounts, assets, family records and personal loans."
            )
        }
        ScrollableTabRow(selectedTabIndex = selectedSection, edgePadding = 12.dp) {
            accountSections.forEachIndexed { index, title ->
                Tab(selected = selectedSection == index, onClick = { selectedSection = index }, text = { Text(title) })
            }
        }
        when (selectedSection) {
            0 -> AccountsOverview(onSelect = { selectedSection = it })
            1 -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text("Opening Balances", style = MaterialTheme.typography.headlineSmall)
                    Text("Enter the balances that existed on your starting date. Select a ledger, enter its amount and debit/credit nature, then review the list before posting.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                item { OpeningBalanceScreen(initialLedgerId = openingBalanceFocusLedgerId) }
                item { androidx.compose.material3.HorizontalDivider() }
                item {
                    Text("Correct a Posted Opening Balance", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "If a starting balance was posted incorrectly, select its original batch below and review an audit-safe correction. The original voucher is retained; the app records a reversal and replacement.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                item { PostedOpeningBalanceCorrectionScreen(initialLedgerId = openingBalanceFocusLedgerId) }
            }
            2 -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { SectionIntro("Chart of Accounts", "Create and manage personal ledgers under Assets, Liabilities, Equity, Income and Expenses. Group headings cannot receive postings.") }
                item { CreateLedgerScreen() }
                item { androidx.compose.material3.HorizontalDivider() }
                item { Text("Account Statements", style = MaterialTheme.typography.titleLarge) }
                item {
                    LedgerStatementScreen(onOpenOpeningBalance = { ledgerId ->
                        openingBalanceFocusLedgerId = ledgerId
                        selectedSection = 1
                    })
                }
            }
            3 -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { SectionIntro("Banking", "Link bank accounts, import statements and reconcile bank balances with your books.") }
                item { BankAccountsScreen() }
                item { androidx.compose.material3.HorizontalDivider() }
                item { Text("Bank Reconciliation", style = MaterialTheme.typography.titleLarge) }
                item { BankReconciliationScreen() }
                item { androidx.compose.material3.HorizontalDivider() }
                item { Text("Match Statement Transactions", style = MaterialTheme.typography.titleLarge) }
                item { BankTransactionMatchingHub() }
                item { androidx.compose.material3.HorizontalDivider() }
                item { Text("Import Bank Statement", style = MaterialTheme.typography.titleLarge) }
                item { BankStatementImportScreen() }
            }
            4 -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { SectionIntro("Assets", "Maintain personal assets and their current values.") }
                item { AssetRegisterScreen() }
            }
            5 -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { SectionIntro("Family", "Manage family members and household allocation records available in this version.") }
                item { FamilyMembersScreen() }
            }
            else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { SectionIntro("Loans & Cards", "Review personal loans and related account information. Keep principal and interest separate in accounting entries.") }
                item { LoansScreen(externalRefreshKey = externalRefreshKey) }
            }
        }
    }
}

@Composable
private fun AccountsOverview(onSelect: (Int) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Start here", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Set your starting balances first, then add or link accounts and record transactions.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Button(onClick = { onSelect(1) }, modifier = Modifier.fillMaxWidth()) { Text("Enter Opening Balances") }
                }
            }
        }
        item { ManagementCard("Opening Balances", "Enter starting bank, cash, asset, loan and other ledger balances, or correct a previously posted opening batch without overwriting its history.", "Open Opening Balances & Corrections", onClick = { onSelect(1) }) }
        item { ManagementCard("Chart of Accounts", "Create, view and organise personal ledgers.", "Manage Ledgers", onClick = { onSelect(2) }) }
        item { ManagementCard("Banking & Reconciliation", "Link accounts, import statements and compare balances.", "Open Banking", onClick = { onSelect(3) }) }
        item { ManagementCard("Assets", "Maintain your personal asset register.", "Manage Assets", onClick = { onSelect(4) }) }
        item { ManagementCard("Family", "Manage family members and household allocations.", "Manage Family", onClick = { onSelect(5) }) }
        item { ManagementCard("Loans & Cards", "View personal loan information and related accounts.", "Manage Loans & Cards", onClick = { onSelect(6) }) }
    }
}

@Composable
private fun ManagementCard(title: String, description: String, action: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun SectionIntro(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BankTransactionMatchingHub() {
    val context = LocalContext.current
    val database = remember(context) { DatabaseProvider.getDatabase(context.applicationContext) }
    val accounts by remember(database) { database.bankAccountDao().getActiveAccounts() }.collectAsState(initial = emptyList())
    val importedStatementCount by remember(database) { database.bankStatementTransactionDao().observeImportedCount() }.collectAsState(initial = 0)
    val linkedAccounts = accounts.filter { !it.ledgerId.isNullOrBlank() }
    if (linkedAccounts.isEmpty()) {
        Text("No linked bank account yet. Open Banking and link a bank account to its ledger first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        linkedAccounts.forEach { account ->
            Text(account.bankName + " •••• " + account.accountLast4, style = MaterialTheme.typography.titleSmall)
            BankTransactionMatchingScreen(bankLedgerId = account.ledgerId.orEmpty(), refreshKey = importedStatementCount + account.updatedAt.toInt())
            androidx.compose.material3.HorizontalDivider()
        }
    }
}
