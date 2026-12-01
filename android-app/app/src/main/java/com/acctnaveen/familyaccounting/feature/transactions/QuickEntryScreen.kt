package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.feature.accounts.LedgerPickerWithCreate
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.ChartOfAccountsSeeder
import com.acctnaveen.familyaccounting.domain.accounting.ExpenseVoucherLinesBuilder
import com.acctnaveen.familyaccounting.domain.accounting.VoucherPostingService
import com.acctnaveen.familyaccounting.domain.accounting.VoucherType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private enum class QuickEntryKind { EXPENSE, INCOME, TRANSFER, CARD_PAYMENT }

@Composable
fun QuickEntryScreen(externalRefreshKey: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val postingService = remember { VoucherPostingService() }

    var allLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(QuickEntryKind.EXPENSE) }
    var categoryId by rememberSaveable { mutableStateOf("") }
    var partyLedgerId by rememberSaveable { mutableStateOf("") }
    var settleExistingPayable by rememberSaveable { mutableStateOf(false) }
    var paymentAccountId by rememberSaveable { mutableStateOf("") }
    var transferToAccountId by rememberSaveable { mutableStateOf("") }
    var creditCardAccountId by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var transactionDate by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var narration by rememberSaveable { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var resultMessage by rememberSaveable { mutableStateOf("") }
    var saveSucceeded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(externalRefreshKey) {
        try {
            val loadedLedgers = withContext(Dispatchers.IO) {
                val dao = DatabaseProvider.getDatabase(context.applicationContext).ledgerDao()
                ChartOfAccountsSeeder.ensureSeeded(dao)
                dao.getAll().filter { it.isActive }
            }
            val parentIds = loadedLedgers.mapNotNull { it.parentLedgerId }.toSet()
            val postable = loadedLedgers.filter { it.ledgerId !in parentIds }
            val assetAccounts = postable.filter { it.accountType == "ASSET" }

            allLedgers = loadedLedgers
            categoryId = postable.firstOrNull { it.accountType == "EXPENSE" }?.ledgerId.orEmpty()
            paymentAccountId = assetAccounts.firstOrNull()?.ledgerId.orEmpty()
            transferToAccountId = assetAccounts.firstOrNull { it.ledgerId != paymentAccountId }?.ledgerId.orEmpty()
            loadError = ""
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            loadError = exception.message ?: "Unable to load your accounts."
        } finally {
            isLoading = false
        }
    }

    val parentIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
    val postableLedgers = allLedgers.filter { it.ledgerId !in parentIds }
    val categories = if (kind == QuickEntryKind.TRANSFER || kind == QuickEntryKind.CARD_PAYMENT) emptyList() else postableLedgers.filter {
        it.accountType == if (kind == QuickEntryKind.EXPENSE) "EXPENSE" else "INCOME"
    }
    val paymentAccounts = postableLedgers.filter { it.accountType == "ASSET" }
    val creditCardAccounts = postableLedgers.filter {
        it.accountType == "LIABILITY" &&
            (it.accountSubType.equals("CREDIT_CARD", ignoreCase = true) ||
                it.ledgerName.contains("credit card", ignoreCase = true) ||
                it.ledgerCode.startsWith("CC", ignoreCase = true))
    }
    val partyLedgers = postableLedgers.filter {
        it.accountType.equals("LIABILITY", ignoreCase = true) &&
            it !in creditCardAccounts &&
            !it.ledgerName.contains("credit card", ignoreCase = true)
    }
    val selectedPartyLedger = partyLedgers.firstOrNull { it.ledgerId == partyLedgerId }
    val expenseFundingAccounts = postableLedgers.filter {
        it.accountType == "ASSET" || it in creditCardAccounts
    }
    val fundingAccounts = if (kind == QuickEntryKind.EXPENSE) expenseFundingAccounts else paymentAccounts
    val destinationAccounts = paymentAccounts.filter { it.ledgerId != paymentAccountId }
    val selectedCategory = categories.firstOrNull { it.ledgerId == categoryId }
    val selectedPaymentAccount = fundingAccounts.firstOrNull { it.ledgerId == paymentAccountId }
    val selectedDestinationAccount = paymentAccounts.firstOrNull { it.ledgerId == transferToAccountId }
    val selectedCreditCardAccount = creditCardAccounts.firstOrNull { it.ledgerId == creditCardAccountId }

    LaunchedEffect(kind, allLedgers) {
        if (categories.none { it.ledgerId == categoryId }) {
            categoryId = categories.firstOrNull()?.ledgerId.orEmpty()
        }
        if (destinationAccounts.none { it.ledgerId == transferToAccountId }) {
            transferToAccountId = destinationAccounts.firstOrNull()?.ledgerId.orEmpty()
        }
        if (creditCardAccounts.none { it.ledgerId == creditCardAccountId }) {
            creditCardAccountId = creditCardAccounts.firstOrNull()?.ledgerId.orEmpty()
        }
        if (partyLedgers.none { it.ledgerId == partyLedgerId }) {
            partyLedgerId = ""
            settleExistingPayable = false
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Add income or expense",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            "A simple entry screen. The app creates the correct double-entry voucher automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
                selected = kind == QuickEntryKind.EXPENSE,
                onClick = {
                    kind = QuickEntryKind.EXPENSE
                    resultMessage = ""
                },
                label = { Text("Expense") }
            )
            FilterChip(
                selected = kind == QuickEntryKind.INCOME,
                onClick = {
                    kind = QuickEntryKind.INCOME
                    resultMessage = ""
                },
                label = { Text("Income") }
            )
            FilterChip(
                selected = kind == QuickEntryKind.TRANSFER,
                onClick = {
                    kind = QuickEntryKind.TRANSFER
                    resultMessage = ""
                },
                label = { Text("Transfer") }
            )
            FilterChip(
                selected = kind == QuickEntryKind.CARD_PAYMENT,
                onClick = {
                    kind = QuickEntryKind.CARD_PAYMENT
                    resultMessage = ""
                },
                label = { Text("Card payment") }
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    when (kind) {
                        QuickEntryKind.EXPENSE -> "Money spent"
                        QuickEntryKind.INCOME -> "Money received"
                        QuickEntryKind.TRANSFER -> "Move money between accounts"
                        QuickEntryKind.CARD_PAYMENT -> "Pay credit card bill"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it; resultMessage = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Amount (₹)") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = transactionDate,
                    onValueChange = { transactionDate = it; resultMessage = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = narration,
                    onValueChange = { narration = it; resultMessage = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Description") },
                    placeholder = { Text(when (kind) {
                        QuickEntryKind.EXPENSE -> "e.g. Monthly groceries"
                        QuickEntryKind.INCOME -> "e.g. November salary"
                        QuickEntryKind.TRANSFER -> "e.g. Transfer to savings"
                        QuickEntryKind.CARD_PAYMENT -> "e.g. November card bill"
                    }) },
                    minLines = 2
                )
            }
        }

        if (kind == QuickEntryKind.EXPENSE) {
            Text("Paid to / Merchant (optional)", style = MaterialTheme.typography.titleSmall)
            LedgerPickerWithCreate(
                ledgers = partyLedgers,
                selectedLedgerId = partyLedgerId,
                enabled = !isLoading,
                requiredAccountType = "LIABILITY",
                initialAccountType = "LIABILITY",
                placeholder = "Select vendor / party ledger",
                onSelected = {
                    partyLedgerId = it
                    settleExistingPayable = false
                    resultMessage = ""
                },
                onLedgerCreated = { created -> allLedgers = (allLedgers + created).distinctBy { it.ledgerId } }
            )
            if (selectedPartyLedger != null) {
                Text(
                    "Party ledger: ${selectedPartyLedger.ledgerName}. Choose whether this is a new expense paid now or settlement of an existing payable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !settleExistingPayable,
                        onClick = { settleExistingPayable = false; resultMessage = "" },
                        label = { Text("New expense") }
                    )
                    FilterChip(
                        selected = settleExistingPayable,
                        onClick = { settleExistingPayable = true; resultMessage = "" },
                        label = { Text("Settle payable") }
                    )
                }
            }
        }

        if ((kind == QuickEntryKind.EXPENSE && !settleExistingPayable) || kind == QuickEntryKind.INCOME) {
            Text(
                if (kind == QuickEntryKind.EXPENSE) "Expense category" else "Income source",
                style = MaterialTheme.typography.titleSmall
            )
            LedgerPickerWithCreate(
                ledgers = categories,
                selectedLedgerId = categoryId,
                enabled = !isLoading,
                requiredAccountType = if (kind == QuickEntryKind.EXPENSE) "EXPENSE" else "INCOME",
                initialAccountType = if (kind == QuickEntryKind.EXPENSE) "EXPENSE" else "INCOME",
                placeholder = if (kind == QuickEntryKind.EXPENSE) "Select expense category" else "Select income source",
                onSelected = { categoryId = it; resultMessage = "" },
                onLedgerCreated = { created -> allLedgers = (allLedgers + created).distinctBy { it.ledgerId } }
            )
        }

        Text(
            when (kind) {
                QuickEntryKind.EXPENSE -> "Paid from / credit card"
                QuickEntryKind.INCOME -> "Received into"
                QuickEntryKind.TRANSFER -> "Transfer from"
                QuickEntryKind.CARD_PAYMENT -> "Paid from bank"
            },
            style = MaterialTheme.typography.titleSmall
        )
        LedgerPickerWithCreate(
            ledgers = fundingAccounts,
            selectedLedgerId = paymentAccountId,
            enabled = !isLoading,
            requiredAccountType = if (kind == QuickEntryKind.EXPENSE) null else "ASSET",
            initialAccountType = "ASSET",
            placeholder = when (kind) {
                QuickEntryKind.EXPENSE -> "Select payment mode / paid from account"
                QuickEntryKind.INCOME -> "Select receiving cash or bank account"
                QuickEntryKind.TRANSFER -> "Select source account"
                QuickEntryKind.CARD_PAYMENT -> "Select bank account"
            },
            onSelected = { paymentAccountId = it; resultMessage = "" },
            onLedgerCreated = { created -> allLedgers = (allLedgers + created).distinctBy { it.ledgerId } }
        )

        if (kind == QuickEntryKind.TRANSFER) {
            Text("Transfer to", style = MaterialTheme.typography.titleSmall)
            LedgerPickerWithCreate(
                ledgers = destinationAccounts,
                selectedLedgerId = transferToAccountId,
                enabled = !isLoading,
                requiredAccountType = "ASSET",
                initialAccountType = "ASSET",
                placeholder = "Select destination account",
                onSelected = { transferToAccountId = it; resultMessage = "" },
                onLedgerCreated = { created -> allLedgers = (allLedgers + created).distinctBy { it.ledgerId } }
            )
        } else if (kind == QuickEntryKind.CARD_PAYMENT) {
            Text("Credit card account", style = MaterialTheme.typography.titleSmall)
            LedgerPickerWithCreate(
                ledgers = creditCardAccounts,
                selectedLedgerId = creditCardAccountId,
                enabled = !isLoading,
                requiredAccountType = "LIABILITY",
                initialAccountType = "LIABILITY",
                placeholder = "Select credit card liability ledger",
                onSelected = { creditCardAccountId = it; resultMessage = "" },
                onLedgerCreated = { created -> allLedgers = (allLedgers + created).distinctBy { it.ledgerId } }
            )
        }

        Text(
            when (kind) {
                QuickEntryKind.EXPENSE -> if (selectedPartyLedger == null) {
                    "Accounting: Debit the expense category and credit the selected cash/bank or credit-card account."
                } else if (settleExistingPayable) {
                    "Accounting: Debit the selected vendor liability and credit the bank/cash account. This reduces an existing payable and does not create a new expense."
                } else {
                    "Accounting: Record the expense and vendor payable, then clear the payable against the selected bank/cash account. The vendor ledger records the payment for merchant-wise reporting."
                }
                QuickEntryKind.INCOME -> "Accounting: Debit the selected cash/bank account and credit the income source."
                QuickEntryKind.TRANSFER -> "Accounting: Debit the destination account and credit the source account. This is not income or expense."
                QuickEntryKind.CARD_PAYMENT -> "Accounting: Debit credit card outstanding and credit the bank account. The bill payment is not recorded as a new expense."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (isLoading) Text("Loading your chart of accounts...")
        if (loadError.isNotBlank()) {
            Text(loadError, color = MaterialTheme.colorScheme.error)
        }
        if (resultMessage.isNotBlank()) {
            Text(
                resultMessage,
                color = if (saveSucceeded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }

        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading && !isSaving &&
                (kind == QuickEntryKind.TRANSFER || kind == QuickEntryKind.CARD_PAYMENT ||
                    (kind == QuickEntryKind.EXPENSE && settleExistingPayable && selectedPartyLedger != null) ||
                    (kind == QuickEntryKind.EXPENSE && !settleExistingPayable && categories.isNotEmpty()) ||
                    (kind == QuickEntryKind.INCOME && categories.isNotEmpty())) &&
                fundingAccounts.isNotEmpty() &&
                (kind != QuickEntryKind.TRANSFER || destinationAccounts.isNotEmpty()) &&
                (kind != QuickEntryKind.CARD_PAYMENT || creditCardAccounts.isNotEmpty()),
            onClick = {
                if (isSaving) return@Button
                isSaving = true
                resultMessage = ""
                scope.launch {
                    try {
                        val amountPaise = BigDecimal(amount.trim())
                            .setScale(2, RoundingMode.UNNECESSARY)
                            .movePointRight(2)
                            .longValueExact()
                        require(amountPaise > 0L) { "Enter an amount greater than zero." }
                        require(selectedPaymentAccount != null) { "Select a valid cash or bank account." }
                        if (kind == QuickEntryKind.INCOME ||
                            (kind == QuickEntryKind.EXPENSE && !settleExistingPayable)
                        ) {
                            require(selectedCategory != null) { "Select a valid category." }
                        }
                        if (kind == QuickEntryKind.EXPENSE && settleExistingPayable) {
                            require(selectedPartyLedger != null) { "Select the vendor liability ledger to settle." }
                        }
                        if (kind == QuickEntryKind.CARD_PAYMENT) {
                            require(selectedCreditCardAccount != null) { "Create or select a credit card liability ledger first." }
                        }
                        if (kind == QuickEntryKind.TRANSFER) {
                            require(selectedDestinationAccount != null) { "Select a destination account." }
                            require(selectedDestinationAccount.ledgerId != selectedPaymentAccount.ledgerId) { "Source and destination accounts must be different." }
                        }
                        require(narration.isNotBlank()) { "Enter a short description." }

                        val date = LocalDate.parse(transactionDate)
                        val dateMillis = date.atStartOfDay(ZoneId.systemDefault())
                            .toInstant().toEpochMilli()
                        val voucherId = UUID.randomUUID().toString()
                        val entryId = UUID.randomUUID().toString()

                        val journalLines = when (kind) {
                            QuickEntryKind.EXPENSE -> ExpenseVoucherLinesBuilder.build(
                                entryId = entryId,
                                amountPaise = amountPaise,
                                expenseLedgerId = selectedCategory?.ledgerId,
                                fundingLedgerId = selectedPaymentAccount.ledgerId,
                                partyLedgerId = selectedPartyLedger?.ledgerId,
                                settleExistingPayable = settleExistingPayable
                            )
                            QuickEntryKind.INCOME -> listOf(
                                JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedPaymentAccount.ledgerId, amountPaise, 0L),
                                JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedCategory!!.ledgerId, 0L, amountPaise)
                            )
                            QuickEntryKind.TRANSFER -> listOf(
                                JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedDestinationAccount!!.ledgerId, amountPaise, 0L),
                                JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedPaymentAccount.ledgerId, 0L, amountPaise)
                            )
                            QuickEntryKind.CARD_PAYMENT -> listOf(
                                JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedCreditCardAccount!!.ledgerId, amountPaise, 0L),
                                JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedPaymentAccount.ledgerId, 0L, amountPaise)
                            )
                        }

                        val voucher = VoucherEntity(
                            voucherId = voucherId,
                            voucherNumber = "",
                            voucherType = when (kind) {
                                QuickEntryKind.EXPENSE -> VoucherType.PAYMENT.name
                                QuickEntryKind.INCOME -> VoucherType.RECEIPT.name
                                QuickEntryKind.TRANSFER -> VoucherType.CONTRA.name
                                QuickEntryKind.CARD_PAYMENT -> VoucherType.PAYMENT.name
                            },
                            voucherDate = dateMillis,
                            narration = narration.trim()
                        )
                        val entry = JournalEntryEntity(
                            entryId = entryId,
                            voucherId = voucherId,
                            postingDate = dateMillis
                        )
                        val result = postingService.postVoucher(
                            context = context,
                            voucher = voucher,
                            entry = entry,
                            lines = journalLines
                        )
                        saveSucceeded = result.success
                        resultMessage = result.message
                        if (result.success) {
                            amount = ""
                            narration = ""
                        }
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        saveSucceeded = false
                        resultMessage = exception.message ?: "Unable to save transaction."
                    } finally {
                        isSaving = false
                    }
                }
            }
        ) {
            Text(
                when {
                    isSaving -> "Saving..."
                    kind == QuickEntryKind.EXPENSE -> "Save Expense"
                    kind == QuickEntryKind.INCOME -> "Save Income"
                    kind == QuickEntryKind.TRANSFER -> "Save Transfer"
                    else -> "Record Card Payment"
                }
            )
        }
    }
}

@Composable
private fun LedgerDropdown(
    label: String,
    items: List<LedgerEntity>,
    selectedId: String,
    enabled: Boolean,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val selected = items.firstOrNull { it.ledgerId == selectedId }
    val matchingItems = remember(items, searchQuery) {
        if (searchQuery.isBlank()) {
            items
        } else {
            items.filter { ledger ->
                ledger.ledgerName.contains(searchQuery, ignoreCase = true) ||
                    ledger.ledgerCode.contains(searchQuery, ignoreCase = true) ||
                    ledger.accountType.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    Column {
        OutlinedButton(
            onClick = {
                searchQuery = ""
                expanded = true
            },
            enabled = enabled && items.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(selected?.ledgerName ?: label)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                searchQuery = ""
            }
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search account") },
                placeholder = { Text("Name, code or account type") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (matchingItems.isEmpty()) {
                    Text(
                        "No matching accounts",
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    matchingItems.forEach { ledger ->
                        DropdownMenuItem(
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(ledger.ledgerName)
                                    Text(
                                        "${ledger.ledgerCode} • ${ledger.accountType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                onSelected(ledger.ledgerId)
                                expanded = false
                                searchQuery = ""
                            }
                        )
                    }
                }
            }
        }
    }
}
