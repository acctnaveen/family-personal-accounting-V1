package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.AccountingRules
import com.acctnaveen.familyaccounting.domain.accounting.AccountSubType
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerSelector
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.ChartOfAccountsSeeder
import com.acctnaveen.familyaccounting.domain.accounting.VoucherPostingService
import com.acctnaveen.familyaccounting.domain.accounting.VoucherType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.Instant
import java.util.UUID

private enum class QuickEntryKind { EXPENSE, INCOME, TRANSFER, CARD_PAYMENT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickEntryScreen(externalRefreshKey: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val postingService = remember { VoucherPostingService() }
    val preferences = remember(context) {
        context.getSharedPreferences("family_accounting_quick_entry_preferences", android.content.Context.MODE_PRIVATE)
    }
    var favoriteAccountIds by rememberSaveable {
        mutableStateOf(preferences.getStringSet("favorite_payment_accounts", emptySet())?.toSet().orEmpty())
    }
    var lastUsedPaymentAccountId by rememberSaveable {
        mutableStateOf(preferences.getString("last_payment_account", "").orEmpty())
    }

    var allLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(QuickEntryKind.EXPENSE) }
    var categoryId by rememberSaveable { mutableStateOf("") }
    var paymentAccountId by rememberSaveable { mutableStateOf("") }
    var transferToAccountId by rememberSaveable { mutableStateOf("") }
    var creditCardAccountId by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var transactionDate by rememberSaveable { mutableStateOf(LocalDate.now(IndianDateTime.zone).toString()) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = LocalDate.parse(transactionDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    )
    var narration by rememberSaveable { mutableStateOf("") }
    var externalReference by rememberSaveable { mutableStateOf("") }
    var voucherBookName by rememberSaveable { mutableStateOf("Family Personal Accounts") }
    var referenceNumber by rememberSaveable { mutableStateOf("") }
    var referenceDate by rememberSaveable { mutableStateOf("") }
    var preparedBy by rememberSaveable { mutableStateOf("") }
    var approvedBy by rememberSaveable { mutableStateOf("") }
    var pendingCommonVoucher by remember {
        mutableStateOf<Triple<VoucherEntity, JournalEntryEntity, List<JournalLineEntity>>?>(null)
    }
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
            val eligibleBankIds = BankLedgerSelector.select(loadedLedgers)
                .map { it.ledgerId }.toSet()
            val assetAccounts = postable.filter {
                it.accountType.equals("ASSET", true) &&
                    (AccountingRules.subTypeOf(it) in setOf(AccountSubType.CASH, AccountSubType.WALLET) ||
                        it.ledgerId in eligibleBankIds)
            }

            allLedgers = loadedLedgers
            categoryId = postable.firstOrNull { it.accountType == "EXPENSE" }?.ledgerId.orEmpty()
            paymentAccountId = assetAccounts.firstOrNull { it.ledgerId == lastUsedPaymentAccountId }?.ledgerId
                ?: assetAccounts.firstOrNull()?.ledgerId.orEmpty()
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
    val eligibleBankIds = BankLedgerSelector.select(allLedgers)
        .map { it.ledgerId }.toSet()
    val paymentAccounts = postableLedgers.filter {
        it.accountType.equals("ASSET", true) &&
            (AccountingRules.subTypeOf(it) in setOf(AccountSubType.CASH, AccountSubType.WALLET) ||
                it.ledgerId in eligibleBankIds)
    }
    val creditCardAccounts = postableLedgers.filter {
        it.accountType.equals("LIABILITY", true) &&
            AccountingRules.subTypeOf(it) == AccountSubType.CREDIT_CARD
    }
    val expenseFundingAccounts = paymentAccounts + creditCardAccounts
    val fundingAccounts = if (kind == QuickEntryKind.EXPENSE) expenseFundingAccounts else paymentAccounts
    val destinationAccounts = paymentAccounts.filter { it.ledgerId != paymentAccountId }
    val selectedCategory = categories.firstOrNull { it.ledgerId == categoryId }
    val selectedPaymentAccount = fundingAccounts.firstOrNull { it.ledgerId == paymentAccountId }
    val selectedDestinationAccount = paymentAccounts.firstOrNull { it.ledgerId == transferToAccountId }
    val selectedCreditCardAccount = creditCardAccounts.firstOrNull { it.ledgerId == creditCardAccountId }
    val debitPreviewLedger = when (kind) {
        QuickEntryKind.EXPENSE -> selectedCategory?.ledgerName
        QuickEntryKind.INCOME -> selectedPaymentAccount?.ledgerName
        QuickEntryKind.TRANSFER -> selectedDestinationAccount?.ledgerName
        QuickEntryKind.CARD_PAYMENT -> selectedCreditCardAccount?.ledgerName
    }
    val creditPreviewLedger = when (kind) {
        QuickEntryKind.EXPENSE -> selectedPaymentAccount?.ledgerName
        QuickEntryKind.INCOME -> selectedCategory?.ledgerName
        QuickEntryKind.TRANSFER, QuickEntryKind.CARD_PAYMENT -> selectedPaymentAccount?.ledgerName
    }
    val previewAmount = amount.trim().toBigDecimalOrNull()
        ?.takeIf { it > BigDecimal.ZERO }
        ?.setScale(2, RoundingMode.HALF_UP)
        ?.let { "₹" + it.toPlainString() } ?: "—"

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
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        FinanceScreenHero(
            eyebrow = "Quick entry • Automatic double entry",
            title = when (kind) {
                QuickEntryKind.EXPENSE -> "Record an expense"
                QuickEntryKind.INCOME -> "Record income"
                QuickEntryKind.TRANSFER -> "Transfer between accounts"
                QuickEntryKind.CARD_PAYMENT -> "Pay a credit card"
            },
            description = "Enter the details once. The app prepares the corresponding accounting voucher for your review."
        )

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Transaction date: " + LocalDate.parse(transactionDate).format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy")) + "  •  Change")
                }
                if (showDatePicker) {
                    DatePickerDialog(
                        onDismissRequest = { showDatePicker = false },
                        confirmButton = {
                            TextButton(onClick = {
                                datePickerState.selectedDateMillis?.let { selected ->
                                    transactionDate = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate().toString()
                                    resultMessage = ""
                                }
                                showDatePicker = false
                            }) { Text("Select date") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
                        }
                    ) {
                        DatePicker(state = datePickerState)
                    }
                }
                OutlinedTextField(
                    value = externalReference,
                    onValueChange = { externalReference = it; resultMessage = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Bank / UPI Reference (optional)") },
                    placeholder = { Text("UTR / transaction reference") },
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

        VoucherMetadataFields(
            bookName = voucherBookName, onBookNameChange = { voucherBookName = it },
            referenceNumber = referenceNumber, onReferenceNumberChange = { referenceNumber = it },
            referenceDate = referenceDate, onReferenceDateChange = { referenceDate = it },
            bankReference = externalReference, onBankReferenceChange = { externalReference = it },
            preparedBy = preparedBy, onPreparedByChange = { preparedBy = it },
            approvedBy = approvedBy, onApprovedByChange = { approvedBy = it }
        )

        if (kind == QuickEntryKind.EXPENSE || kind == QuickEntryKind.INCOME) {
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
        val favouriteFundingAccounts = fundingAccounts.filter { it.ledgerId in favoriteAccountIds }
        if (favouriteFundingAccounts.isNotEmpty()) {
            Text("Favourite payment accounts", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                favouriteFundingAccounts.forEach { account ->
                    FilterChip(
                        selected = paymentAccountId == account.ledgerId,
                        onClick = { paymentAccountId = account.ledgerId; resultMessage = "" },
                        label = { Text(account.ledgerName) }
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Payment account", style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = {
                favoriteAccountIds = if (paymentAccountId in favoriteAccountIds) {
                    favoriteAccountIds - paymentAccountId
                } else {
                    favoriteAccountIds + paymentAccountId
                }
                preferences.edit().putStringSet("favorite_payment_accounts", favoriteAccountIds).apply()
            }, enabled = paymentAccountId.isNotBlank()) {
                Text(if (paymentAccountId in favoriteAccountIds) "★ Remove favourite" else "☆ Add favourite")
            }
        }
        LedgerPickerWithCreate(
            ledgers = fundingAccounts,
            selectedLedgerId = paymentAccountId,
            enabled = !isLoading,
            requiredAccountType = if (kind == QuickEntryKind.EXPENSE) null else "ASSET",
            allowedAccountTypes = if (kind == QuickEntryKind.EXPENSE) setOf("ASSET", "LIABILITY") else setOf("ASSET"),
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
                QuickEntryKind.EXPENSE -> "Accounting: Debit the expense category and credit the selected cash/bank or credit-card account."
                QuickEntryKind.INCOME -> "Accounting: Debit the selected cash/bank account and credit the income source."
                QuickEntryKind.TRANSFER -> "Accounting: Debit the destination account and credit the source account. This is not income or expense."
                QuickEntryKind.CARD_PAYMENT -> "Accounting: Debit credit card outstanding and credit the bank account. The bill payment is not recorded as a new expense."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Accounting preview", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Dr  ${debitPreviewLedger ?: "Select account"}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text(previewAmount, style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Cr  ${creditPreviewLedger ?: "Select account"}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text(previewAmount, style = MaterialTheme.typography.bodySmall)
                }
                Text("Preview only — final ledger lines can be reviewed in the voucher confirmation step.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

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

        }

        Button(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            enabled = !isLoading && !isSaving &&
                (kind == QuickEntryKind.TRANSFER || kind == QuickEntryKind.CARD_PAYMENT || categories.isNotEmpty()) &&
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
                        if (kind == QuickEntryKind.EXPENSE || kind == QuickEntryKind.INCOME) {
                            require(selectedCategory != null) { "Select a valid category." }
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
                        val dateMillis = IndianDateTime.startOfDay(date)
                        val voucherId = UUID.randomUUID().toString()
                        val entryId = UUID.randomUUID().toString()

                        val journalLines = when (kind) {
                            QuickEntryKind.EXPENSE -> listOf(
                                JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedCategory!!.ledgerId, amountPaise, 0L),
                                JournalLineEntity(UUID.randomUUID().toString(), entryId, selectedPaymentAccount.ledgerId, 0L, amountPaise)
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
                            narration = narration.trim(),
                            externalReference = externalReference.trim().takeIf { it.isNotBlank() },
                            referenceNumber = referenceNumber.trim().ifBlank { null },
                            referenceDate = referenceDate.trim().takeIf { it.isNotBlank() }?.let { IndianDateTime.startOfDay(LocalDate.parse(it)) },
                            bookName = voucherBookName.trim().ifBlank { null },
                            preparedBy = preparedBy.trim().ifBlank { null },
                            approvedBy = approvedBy.trim().ifBlank { null }
                        )
                        val entry = JournalEntryEntity(
                            entryId = entryId,
                            voucherId = voucherId,
                            postingDate = dateMillis
                        )
                        // Quick Add uses the same final ledger table as manual vouchers.
                        pendingCommonVoucher = Triple(voucher, entry, journalLines)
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

    pendingCommonVoucher?.let { draft ->
        CommonVoucherFormDialog(
            voucher = draft.first,
            entry = draft.second,
            journalLines = draft.third,
            ledgers = allLedgers.filter { it.isActive },
            title = "Review Quick Add Voucher",
            confirmLabel = "Save and Post",
            onDismiss = { if (!isSaving) pendingCommonVoucher = null },
            onSave = { updatedVoucher, updatedEntry, updatedLines ->
                if (!isSaving) {
                    isSaving = true
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) {
                                postingService.postVoucher(
                                    context = context,
                                    voucher = updatedVoucher,
                                    entry = updatedEntry,
                                    lines = updatedLines
                                )
                            }
                            saveSucceeded = result.success
                            resultMessage = result.message
                            if (result.success) {
                                lastUsedPaymentAccountId = paymentAccountId
                                preferences.edit().putString("last_payment_account", paymentAccountId).apply()
                                pendingCommonVoucher = null
                                amount = ""
                                narration = ""
                                externalReference = ""
                                referenceNumber = ""
                                referenceDate = ""
                                preparedBy = ""
                                approvedBy = ""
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
            }
        )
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
