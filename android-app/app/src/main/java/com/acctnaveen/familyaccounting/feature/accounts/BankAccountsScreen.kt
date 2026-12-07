package com.acctnaveen.familyaccounting.feature.accounts

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.domain.accounting.BankAccountBalanceCalculator
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerBalanceCalculator
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun BankAccountsScreen() {

    val context = LocalContext.current

    val database = remember(context) {
        DatabaseProvider.getDatabase(context.applicationContext)
    }
    val scope = rememberCoroutineScope()
    var assetLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var ledgerLoadError by remember { mutableStateOf("") }
    var newBankName by remember { mutableStateOf("") }
    var newAccountLast4 by remember { mutableStateOf("") }
    var isCreatingAccount by remember { mutableStateOf(false) }
    var createAccountMessage by remember { mutableStateOf("") }

    LaunchedEffect(database) {
        try {
            val allLedgers = database.ledgerDao().getAll().filter { it.isActive }
            val groupIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
            assetLedgers = allLedgers.filter {
                it.accountType.equals("ASSET", ignoreCase = true) &&
                    it.ledgerId !in groupIds
            }.sortedBy { it.ledgerName.lowercase() }
            ledgerLoadError = ""
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            ledgerLoadError = exception.message ?: "Unable to load bank ledgers."
        }
    }

    val allAccounts by database.bankAccountDao()
        .getAll()
        .collectAsState(initial = emptyList())
    val accounts = allAccounts.filter { it.isActive }
    val archivedAccounts = allAccounts.filterNot { it.isActive }

    // This screen is embedded inside AccountsScreen's parent LazyColumn.
    // Keep this content non-lazy so it cannot be measured with unbounded
    // vertical constraints by a second, nested LazyColumn.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FinanceScreenHero(
                eyebrow = "PERSONAL FINANCE • BANKING",
                title = "Bank Accounts",
                description = "Link each personal bank account to its ledger. Only the last four account digits are stored."
            )
            if (ledgerLoadError.isNotBlank()) {
                Text(
                    text = ledgerLoadError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Add Bank Account Manually", style = MaterialTheme.typography.titleMedium)
                Text(
                    "You can add HDFC, PNB or another bank even when SMS access is unavailable. Enter only the last four digits.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = newBankName,
                    onValueChange = { newBankName = it; createAccountMessage = "" },
                    label = { Text("Bank Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = newAccountLast4,
                    onValueChange = { value -> newAccountLast4 = value.filter(Char::isDigit).take(4); createAccountMessage = "" },
                    label = { Text("Account Last 4 Digits") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(
                    onClick = {
                        val bankName = newBankName.trim().replace(Regex("\\s+"), " ")
                        when {
                            bankName.isBlank() -> createAccountMessage = "Enter the bank name."
                            !newAccountLast4.matches(Regex("[0-9]{4}")) -> createAccountMessage = "Enter exactly four account digits."
                            isCreatingAccount -> Unit
                            else -> {
                                isCreatingAccount = true
                                scope.launch {
                                    try {
                                        val existing = database.bankAccountDao().getAllForLookup()
                                            .firstOrNull { it.bankName.equals(bankName, ignoreCase = true) && it.accountLast4 == newAccountLast4 }
                                        if (existing != null) {
                                            createAccountMessage = "This bank account is already added."
                                        } else {
                                            val inserted = database.bankAccountDao().insertIfNotExists(
                                                BankAccountEntity(
                                                    accountId = UUID.randomUUID().toString(),
                                                    bankName = bankName,
                                                    accountLast4 = newAccountLast4
                                                )
                                            )
                                            createAccountMessage = if (inserted >= 0L) {
                                                newBankName = ""
                                                newAccountLast4 = ""
                                                "Bank account added. Link its accounting ledger below."
                                            } else {
                                                "This bank account already exists."
                                            }
                                        }
                                    } catch (exception: Exception) {
                                        createAccountMessage = exception.message ?: "Unable to add bank account."
                                    } finally {
                                        isCreatingAccount = false
                                    }
                                }
                            }
                        }
                    },
                    enabled = !isCreatingAccount,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isCreatingAccount) "Adding..." else "Add Bank Account") }
                if (createAccountMessage.isNotBlank()) {
                    Text(createAccountMessage, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (accounts.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No bank accounts found",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Import existing bank SMS from Settings. " +
                            "An account will appear here when the SMS " +
                            "contains both a recognised bank name and " +
                            "the last four account digits.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            accounts.forEach { account ->
                BankAccountCard(
                    account = account,
                    database = database,
                    assetLedgers = assetLedgers,
                    onArchive = {
                        scope.launch {
                            database.bankAccountDao().setActive(account.accountId, false)
                        }
                    }
                )
            }
        }

        if (archivedAccounts.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Archived bank accounts", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Archived accounts are hidden from the dashboard. Their ledgers, vouchers and reports are preserved.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    archivedAccounts.forEach { account ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(account.bankName, style = MaterialTheme.typography.bodyMedium)
                                Text("Account ending ${account.accountLast4}", style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        database.bankAccountDao().setActive(account.accountId, true)
                                    }
                                }
                            ) { Text("Restore") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BankAccountCard(
    account: BankAccountEntity,
    database: AppDatabase,
    assetLedgers: List<LedgerEntity>,
    onArchive: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedLedgerId by remember(account.accountId) {
        mutableStateOf(account.ledgerId.orEmpty())
    }
    var ledgerMenuExpanded by remember { mutableStateOf(false) }
    var isSavingLink by remember { mutableStateOf(false) }
    var linkMessage by remember { mutableStateOf("") }

    val transactions by database.draftTransactionDao()
        .getByBankAccount(
            bankName = account.bankName,
            accountLast4 = account.accountLast4
        )
        .collectAsState(initial = emptyList())

    val result = BankAccountBalanceCalculator.calculate(
        account = account,
        transactions = transactions
    )

    // The posted accounting ledger is the source for the book balance. Keep it
    // separate from the SMS-derived estimate so imported/unposted drafts cannot
    // silently change the accounting balance shown to the user.
    val bookBalancePaise by produceState<Long?>(initialValue = null, account.ledgerId) {
        value = try {
            val ledgerId = account.ledgerId
            if (ledgerId.isNullOrBlank()) {
                null
            } else {
                val ledger = database.ledgerDao().getById(ledgerId)
                val postedLines = database.journalLineDao().getAll()
                ledger?.let { BankLedgerBalanceCalculator.calculate(it, postedLines) }
            }
        } catch (_: Exception) {
            null
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            Text(
                text = account.bankName,
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = "Account ending ${account.accountLast4}",
                style = MaterialTheme.typography.bodySmall
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Transactions")
                Text(result.includedTransactionCount.toString())
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Total credits")
                Text(formatRupees(result.creditTotalPaise))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Total debits")
                Text(formatRupees(result.debitTotalPaise))
            }

            androidx.compose.material3.HorizontalDivider()

            Text(
                text = "SMS-based estimated balance",
                style = MaterialTheme.typography.labelLarge
            )

            Text(
                text = result.calculatedBalancePaise?.let {
                    formatRupees(it)
                } ?: "Not available",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = "Book balance (posted vouchers)",
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                text = if (account.ledgerId.isNullOrBlank()) {
                    "Link an accounting ledger to view the book balance."
                } else {
                    bookBalancePaise?.let(::formatRupees) ?: "Not available — check the linked ledger."
                },
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = result.message + " This estimate is separate from the posted book balance.",
                style = MaterialTheme.typography.bodySmall
            )

            account.lastSmsBalancePaise?.let { balance ->
                Text(
                    text = "Last bank SMS balance: ${formatRupees(balance)}",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (account.openingBalancePaise == null) {
                Text(
                    text = "Opening balance not entered. " +
                        "Enter it before relying on the calculated balance.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Text("Accounting ledger link", style = MaterialTheme.typography.titleSmall)
            OutlinedButton(
                onClick = { ledgerMenuExpanded = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = assetLedgers.isNotEmpty() && !isSavingLink
            ) {
                Text(
                    assetLedgers.firstOrNull { it.ledgerId == selectedLedgerId }?.ledgerName
                        ?: "Select the matching bank ledger"
                )
            }
            DropdownMenu(
                expanded = ledgerMenuExpanded,
                onDismissRequest = { ledgerMenuExpanded = false }
            ) {
                assetLedgers.forEach { ledger ->
                    DropdownMenuItem(
                        text = { Text(ledger.ledgerName) },
                        onClick = {
                            selectedLedgerId = ledger.ledgerId
                            ledgerMenuExpanded = false
                            linkMessage = ""
                        }
                    )
                }
            }
            Button(
                onClick = {
                    if (selectedLedgerId.isNotBlank() && !isSavingLink) {
                        isSavingLink = true
                        scope.launch {
                            try {
                                val otherAccountUsesLedger = database.bankAccountDao()
                                    .getAllForLookup()
                                    .any { it.accountId != account.accountId && it.isActive && it.ledgerId == selectedLedgerId }
                                if (otherAccountUsesLedger) {
                                    throw IllegalArgumentException("This accounting ledger is already linked to another active bank account. Select a separate bank ledger.")
                                }
                                database.bankAccountDao().linkLedger(
                                    accountId = account.accountId,
                                    ledgerId = selectedLedgerId
                                )
                                linkMessage = "Bank account linked successfully. SMS drafts can now select this ledger automatically."
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                linkMessage = exception.message ?: "Unable to link bank ledger."
                            } finally {
                                isSavingLink = false
                            }
                        }
                    }
                },
                enabled = selectedLedgerId.isNotBlank() && !isSavingLink,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isSavingLink) "Saving link..." else "Save Bank Ledger Link")
            }
            if (linkMessage.isNotBlank()) {
                Text(linkMessage, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(
                onClick = onArchive,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Archive from dashboard (keep history)")
            }
        }
    }
}

private fun formatRupees(amountPaise: Long): String {
    val amount = amountPaise / 100.0
    return NumberFormat.getCurrencyInstance(
        Locale("en", "IN")
    ).format(amount)
}
