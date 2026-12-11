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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerBalanceCalculator
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerSelector
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityResult
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.repository.GeneralLedgerRepository
import com.acctnaveen.familyaccounting.domain.accounting.BankIdentityNormalizer
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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
    var accountSearchQuery by rememberSaveable { mutableStateOf("") }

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

    val validatedGl by remember(database) {
        GeneralLedgerRepository(context.applicationContext).observeValidatedPostedLines()
    }.collectAsState(
        initial = GeneralLedgerIntegrityResult(
            validLines = emptyList(),
            quarantinedEntryIds = emptySet(),
            issues = emptyList()
        )
    )
    val bankLedgerBalances = remember(validatedGl, assetLedgers) {
        val postedJournalLines = validatedGl.validLines.map { line ->
            JournalLineEntity(
                lineId = line.lineId,
                entryId = line.entryId,
                ledgerId = line.ledgerId,
                debitAmountPaise = line.debitAmountPaise,
                creditAmountPaise = line.creditAmountPaise
            )
        }
        assetLedgers.associate { ledger ->
            ledger.ledgerId to BankLedgerBalanceCalculator.calculate(ledger, postedJournalLines)
        }
    }

    val allAccounts by database.bankAccountDao()
        .getAll()
        .collectAsState(initial = emptyList())
    val accounts = allAccounts.filter { it.isActive }
    val archivedAccounts = allAccounts.filterNot { it.isActive }
    val normalizedAccountQuery = accountSearchQuery.trim()
    val visibleAccounts = accounts.filter { account ->
        normalizedAccountQuery.isBlank() || account.bankName.contains(normalizedAccountQuery, ignoreCase = true) || account.accountLast4.contains(normalizedAccountQuery)
    }
    val linkedAccountCount = accounts.count { !it.ledgerId.isNullOrBlank() }
    val accountsWithSmsBalanceCount = accounts.count { it.lastSmsBalancePaise != null }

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
                description = "Manage verified bank accounts. Balance-bearing SMS update the bank-reported snapshot; transaction SMS remain review-only and never post vouchers."
            )
            if (ledgerLoadError.isNotBlank()) {
                Text(
                    text = ledgerLoadError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (validatedGl.issues.isNotEmpty()) {
                Text(
                    text = "${validatedGl.quarantinedEntryIds.size} journal entries are excluded from bank book balances because they failed General Ledger integrity checks. Review the accounting integrity report before reconciliation.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Account health", style = MaterialTheme.typography.titleSmall)
                Text("${accounts.size} active • $linkedAccountCount ledger-linked • ${accounts.size - linkedAccountCount} awaiting ledger link", style = MaterialTheme.typography.bodyMedium)
                Text("$accountsWithSmsBalanceCount of ${accounts.size} accounts have a verified SMS balance snapshot. This is not a reconciliation status.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        OutlinedTextField(
            value = accountSearchQuery,
            onValueChange = { accountSearchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Search bank accounts") },
            placeholder = { Text("Bank name or last 4 digits") }
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Add Bank Account Manually", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Add verified personal bank accounts here. SMS never creates accounts; it updates a balance only when the bank and account ending match one existing active account.",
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
                        val bankName = BankIdentityNormalizer.canonicalize(newBankName.trim().replace(Regex("\\s+"), " "))
                        when {
                            bankName.isBlank() -> createAccountMessage = "Enter the bank name."
                            !newAccountLast4.matches(Regex("[0-9]{4}")) -> createAccountMessage = "Enter exactly four account digits."
                            isCreatingAccount -> Unit
                            else -> {
                                isCreatingAccount = true
                                scope.launch {
                                    try {
                                        val existing = database.bankAccountDao().getAllForLookup()
                                            .firstOrNull {
                                                BankIdentityNormalizer.canonicalize(it.bankName) == bankName &&
                                                    it.accountLast4 == newAccountLast4
                                            }
                                        if (existing != null) {
                                            createAccountMessage = "This bank account already exists as ${existing.bankName} ending ${existing.accountLast4}. Use the existing record instead of adding another alias."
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
                        text = "Add a verified bank account manually above. Incoming SMS will only match an account after its bank identity and last four digits are verified.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else if (visibleAccounts.isEmpty()) {
            Text("No bank accounts match this search.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            visibleAccounts.forEach { account ->
                BankAccountCard(
                    account = account,
                    database = database,
                    assetLedgers = assetLedgers,
                    bookBalancePaise = account.ledgerId?.let { bankLedgerBalances[it] },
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
    bookBalancePaise: Long?,
    onArchive: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedLedgerId by remember(account.accountId) {
        mutableStateOf(account.ledgerId.orEmpty())
    }
    var ledgerMenuExpanded by remember { mutableStateOf(false) }
    var isSavingLink by remember { mutableStateOf(false) }
    var linkMessage by remember { mutableStateOf("") }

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
            Text(account.bankName, style = MaterialTheme.typography.titleMedium)
            Text("Account ending ${account.accountLast4}", style = MaterialTheme.typography.bodySmall)
            Text(
                "Book balance and bank-reported SMS balance are separate figures. An SMS snapshot is not a reconciliation result; use Balance Check with a statement date to compare them correctly.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("Book balance (posted vouchers)", style = MaterialTheme.typography.labelLarge)
            Text(
                if (account.ledgerId.isNullOrBlank()) {
                    "Link an accounting ledger to view the book balance."
                } else {
                    bookBalancePaise?.let(::formatRupees) ?: "Not available — check the linked ledger."
                },
                style = MaterialTheme.typography.titleMedium
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text("Bank-reported balance (latest SMS)", style = MaterialTheme.typography.labelLarge)
                    Text(
                        account.lastSmsBalancePaise?.let(::formatRupees) ?: "No verified balance SMS received",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        account.lastSmsBalanceDate?.let(::formatBankSnapshotDate)
                            ?: "Snapshot date not available",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Opening balance: " + (account.openingBalancePaise?.let(::formatRupees) ?: "Not set"),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (account.openingBalancePaise == null && account.lastSmsBalancePaise == null) {
                Text(
                    "No bank opening balance or explicit bank balance SMS is available yet. The SMS activity estimate will remain unavailable until a verified starting balance is known.",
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
                                    throw IllegalArgumentException(
                                        "This accounting ledger is already linked to another active bank account. Select a separate bank ledger."
                                    )
                                }
                                database.bankAccountDao().linkLedger(
                                    accountId = account.accountId,
                                    ledgerId = selectedLedgerId
                                )
                                linkMessage = "Bank account linked successfully. SMS drafts may suggest this existing ledger; verify it before posting."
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
                Text("Hide from dashboard (archive; keep accounting history)")
            }
        }
    }
}

private fun formatBankSnapshotDate(timestamp: Long): String = try {
    "Received " + Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.of("Asia/Kolkata"))
        .format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a"))
} catch (_: Exception) {
    "Snapshot date unavailable"
}

private fun formatRupees(amountPaise: Long): String {
    val amount = amountPaise / 100.0
    return NumberFormat.getCurrencyInstance(
        Locale("en", "IN")
    ).format(amount)
}
