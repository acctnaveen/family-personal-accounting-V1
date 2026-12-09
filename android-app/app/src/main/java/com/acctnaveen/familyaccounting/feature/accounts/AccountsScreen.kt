package com.acctnaveen.familyaccounting.feature.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.feature.family.FamilyMembersScreen
import com.acctnaveen.familyaccounting.feature.loans.LoansScreen

/**
 * Accounts area (bottom-bar "Accounts" tab).
 *
 * The app top bar already shows the page name "Accounts", so the home view
 * starts directly with the card list. Each card opens its own page with a
 * single back action. Related tools inside a page are switched with chips,
 * so only one tool is visible at a time.
 *
 * The underlying feature screens are unchanged. Accounting logic is not touched.
 */
private enum class AccountsRoute(val title: String) {
    HOME("Accounts"),
    START("Starting balances"),
    BANKING("Bank accounts"),
    ASSETS("Assets"),
    LOANS("Loans & cards"),
    CHART("Categories & accounts"),
    FAMILY("Family")
}

@Composable
fun AccountsScreen(externalRefreshKey: Int = 0) {
    var routeName by rememberSaveable { mutableStateOf(AccountsRoute.HOME.name) }
    // A stale/unknown saved route must never crash the Accounts tab after an app update.
    val route = runCatching { AccountsRoute.valueOf(routeName) }.getOrDefault(AccountsRoute.HOME)
    val goTo: (AccountsRoute) -> Unit = { routeName = it.name }

    // Keep Android system Back and the back gesture inside the Accounts section.
    // Nested dialogs/screens can still consume Back through their own inner handlers.
    BackHandler(enabled = route != AccountsRoute.HOME) {
        goTo(AccountsRoute.HOME)
    }

    var openingBalanceFocusLedgerId by rememberSaveable { mutableStateOf<String?>(null) }
    var bankingTab by rememberSaveable { mutableIntStateOf(0) }
    var chartTab by rememberSaveable { mutableIntStateOf(0) }

    if (route == AccountsRoute.HOME) {
        AccountsHome(onOpen = goTo)
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { goTo(AccountsRoute.HOME) }) { Text("‹ Accounts") }
            Text(
                route.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 12.dp)
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

        when (route) {
            AccountsRoute.HOME -> Unit

            AccountsRoute.START -> LazyColumn(pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { OpeningBalanceScreen(initialLedgerId = openingBalanceFocusLedgerId) }
            }

            AccountsRoute.BANKING -> LazyColumn(pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    SubTabs(
                        labels = listOf("Accounts", "Balance check", "Match entries", "Import statement"),
                        selected = bankingTab,
                        onSelect = { bankingTab = it }
                    )
                }
                when (bankingTab) {
                    0 -> item { BankAccountsScreen() }
                    1 -> item { BankReconciliationScreen() }
                    2 -> item { BankTransactionMatchingHub(onLinkAccount = { bankingTab = 0 }) }
                    else -> item { BankStatementImportScreen() }
                }
            }

            AccountsRoute.ASSETS -> LazyColumn(pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { AssetRegisterScreen() }
            }

            AccountsRoute.LOANS -> LazyColumn(pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { LoansScreen(externalRefreshKey = externalRefreshKey) }
            }

            AccountsRoute.CHART -> LazyColumn(pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    SubTabs(
                        labels = listOf("Add new", "Statements"),
                        selected = chartTab,
                        onSelect = { chartTab = it }
                    )
                }
                when (chartTab) {
                    0 -> item { CreateLedgerScreen() }
                    else -> item {
                        LedgerStatementScreen(onOpenOpeningBalance = { ledgerId ->
                            openingBalanceFocusLedgerId = ledgerId
                            goTo(AccountsRoute.START)
                        })
                    }
                }
            }

            AccountsRoute.FAMILY -> LazyColumn(pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { FamilyMembersScreen() }
            }
        }
    }
}

@Composable
private fun AccountsHome(onOpen: (AccountsRoute) -> Unit) {
    LazyColumn(pagePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(
                "Your starting balances, bank accounts, assets, loans and categories.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item { SectionLabel("Start here") }
        item {
            NavCard(
                title = "Starting balances",
                description = "Enter what you had on the start date in each bank, cash, asset and loan.",
                route = AccountsRoute.START,
                onOpen = onOpen,
                highlighted = true
            )
        }
        item { SectionLabel("Money") }
        item {
            NavCard(
                title = "Bank accounts",
                description = "Balances, statement imports and bank checks.",
                route = AccountsRoute.BANKING,
                onOpen = onOpen
            )
        }
        item {
            NavCard(
                title = "Assets",
                description = "Property, vehicles, gold and their current values.",
                route = AccountsRoute.ASSETS,
                onOpen = onOpen
            )
        }
        item {
            NavCard(
                title = "Loans & cards",
                description = "Loans you owe or have given, and credit cards.",
                route = AccountsRoute.LOANS,
                onOpen = onOpen
            )
        }
        item { SectionLabel("Setup") }
        item {
            NavCard(
                title = "Categories & accounts",
                description = "Create and organise the categories you spend on or earn from.",
                route = AccountsRoute.CHART,
                onOpen = onOpen
            )
        }
        item {
            NavCard(
                title = "Family",
                description = "Family members and how shared expenses are split.",
                route = AccountsRoute.FAMILY,
                onOpen = onOpen
            )
        }
    }
}

@Composable
private fun NavCard(
    title: String,
    description: String,
    route: AccountsRoute,
    onOpen: (AccountsRoute) -> Unit,
    highlighted: Boolean = false
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(route) },
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (highlighted) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Text(
                "›",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun SubTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        labels.forEachIndexed { index, label ->
            FilterChip(
                selected = selected == index,
                onClick = { onSelect(index) },
                label = { Text(label) }
            )
        }
    }
}

@Composable
private fun BankTransactionMatchingHub(onLinkAccount: () -> Unit) {
    val context = LocalContext.current
    val database = remember(context) { DatabaseProvider.getDatabase(context.applicationContext) }
    val accounts by remember(database) { database.bankAccountDao().getActiveAccounts() }
        .collectAsState(initial = emptyList())
    val importedStatementCount by remember(database) { database.bankStatementTransactionDao().observeImportedCount() }
        .collectAsState(initial = 0)
    val linkedAccounts = accounts.filter { !it.ledgerId.isNullOrBlank() }

    if (linkedAccounts.isEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "No bank account is linked yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = onLinkAccount) { Text("Link a bank account") }
        }
    } else {
        linkedAccounts.forEach { account ->
            Text(
                account.bankName + " •••• " + account.accountLast4,
                style = MaterialTheme.typography.titleSmall
            )
            BankTransactionMatchingScreen(
                bankLedgerId = account.ledgerId.orEmpty(),
                // Combine the two change signals into one Int without the Long-to-Int truncation.
                refreshKey = (importedStatementCount * 31 + account.updatedAt).hashCode()
            )
            HorizontalDivider()
        }
    }
}

private fun pagePadding() = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)
