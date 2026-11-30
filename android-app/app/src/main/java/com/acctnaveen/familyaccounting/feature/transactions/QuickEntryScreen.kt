package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.ChartOfAccountsSeeder
import com.acctnaveen.familyaccounting.domain.accounting.VoucherPostingService
import com.acctnaveen.familyaccounting.domain.accounting.VoucherType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private enum class QuickEntryKind { EXPENSE, INCOME, TRANSFER }

@Composable
fun QuickEntryScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val postingService = remember { VoucherPostingService() }

    var allLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(QuickEntryKind.EXPENSE) }
    var categoryId by remember { mutableStateOf("") }
    var paymentAccountId by remember { mutableStateOf("") }
    var transferToAccountId by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var transactionDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var narration by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf("") }
    var saveSucceeded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            val dao = DatabaseProvider.getDatabase(context.applicationContext).ledgerDao()
            ChartOfAccountsSeeder.ensureSeeded(dao)
            allLedgers = dao.getAll().filter { it.isActive }
            val parentIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
            val postable = allLedgers.filter { it.ledgerId !in parentIds }
            categoryId = postable.firstOrNull { it.accountType == "EXPENSE" }?.ledgerId.orEmpty()
            val assetAccounts = postable.filter { it.accountType == "ASSET" }
            paymentAccountId = assetAccounts.firstOrNull()?.ledgerId.orEmpty()
            transferToAccountId = assetAccounts.firstOrNull { it.ledgerId != paymentAccountId }?.ledgerId.orEmpty()
        } catch (exception: Exception) {
            loadError = exception.message ?: "Unable to load your accounts."
        } finally {
            isLoading = false
        }
    }

    val parentIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
    val postableLedgers = allLedgers.filter { it.ledgerId !in parentIds }
    val categories = if (kind == QuickEntryKind.TRANSFER) emptyList() else postableLedgers.filter {
        it.accountType == if (kind == QuickEntryKind.EXPENSE) "EXPENSE" else "INCOME"
    }
    val paymentAccounts = postableLedgers.filter { it.accountType == "ASSET" }
    val destinationAccounts = paymentAccounts.filter { it.ledgerId != paymentAccountId }
    val selectedCategory = categories.firstOrNull { it.ledgerId == categoryId }
    val selectedPaymentAccount = paymentAccounts.firstOrNull { it.ledgerId == paymentAccountId }
    val selectedDestinationAccount = paymentAccounts.firstOrNull { it.ledgerId == transferToAccountId }

    LaunchedEffect(kind, allLedgers) {
        if (categories.none { it.ledgerId == categoryId }) {
            categoryId = categories.firstOrNull()?.ledgerId.orEmpty()
        }
        if (destinationAccounts.none { it.ledgerId == transferToAccountId }) {
            transferToAccountId = destinationAccounts.firstOrNull()?.ledgerId.orEmpty()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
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
                    }) },
                    minLines = 2
                )
            }
        }

        if (kind != QuickEntryKind.TRANSFER) {
            Text(
                if (kind == QuickEntryKind.EXPENSE) "Expense category" else "Income source",
                style = MaterialTheme.typography.titleSmall
            )
            LedgerDropdown(
                label = if (kind == QuickEntryKind.EXPENSE) "Select expense category" else "Select income source",
                items = categories,
                selectedId = categoryId,
                enabled = !isLoading,
                onSelected = { categoryId = it; resultMessage = "" }
            )
        }

        Text(
            when (kind) {
                QuickEntryKind.EXPENSE -> "Paid from"
                QuickEntryKind.INCOME -> "Received into"
                QuickEntryKind.TRANSFER -> "Transfer from"
            },
            style = MaterialTheme.typography.titleSmall
        )
        LedgerDropdown(
            label = "Select source cash, bank or wallet account",
            items = paymentAccounts,
            selectedId = paymentAccountId,
            enabled = !isLoading,
            onSelected = { paymentAccountId = it; resultMessage = "" }
        )

        if (kind == QuickEntryKind.TRANSFER) {
            Text("Transfer to", style = MaterialTheme.typography.titleSmall)
            LedgerDropdown(
                label = "Select destination account",
                items = destinationAccounts,
                selectedId = transferToAccountId,
                enabled = !isLoading && destinationAccounts.isNotEmpty(),
                onSelected = { transferToAccountId = it; resultMessage = "" }
            )
        }

        Text(
            when (kind) {
                QuickEntryKind.EXPENSE -> "Accounting: Debit the expense category and credit the selected cash/bank account."
                QuickEntryKind.INCOME -> "Accounting: Debit the selected cash/bank account and credit the income source."
                QuickEntryKind.TRANSFER -> "Accounting: Debit the destination account and credit the source account. This is not income or expense."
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
                (kind == QuickEntryKind.TRANSFER || categories.isNotEmpty()) && paymentAccounts.isNotEmpty(),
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
                        if (kind != QuickEntryKind.TRANSFER) {
                            require(selectedCategory != null) { "Select a valid category." }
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
                        val nowSuffix = System.currentTimeMillis()
                        val expense = kind == QuickEntryKind.EXPENSE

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
                        }

                        val voucher = VoucherEntity(
                            voucherId = voucherId,
                            voucherNumber = (when (kind) {
                                QuickEntryKind.EXPENSE -> "EXP-"
                                QuickEntryKind.INCOME -> "INC-"
                                QuickEntryKind.TRANSFER -> "TRF-"
                            }) + nowSuffix,
                            voucherType = when (kind) {
                                QuickEntryKind.EXPENSE -> VoucherType.PAYMENT.name
                                QuickEntryKind.INCOME -> VoucherType.RECEIPT.name
                                QuickEntryKind.TRANSFER -> VoucherType.CONTRA.name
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
                    else -> "Save Transfer"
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
    val selected = items.firstOrNull { it.ledgerId == selectedId }
    Column {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled && items.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(selected?.ledgerName ?: label)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            items.forEach { ledger ->
                DropdownMenuItem(
                    text = { Text(ledger.ledgerName) },
                    onClick = {
                        onSelected(ledger.ledgerId)
                        expanded = false
                    }
                )
            }
        }
    }
}
