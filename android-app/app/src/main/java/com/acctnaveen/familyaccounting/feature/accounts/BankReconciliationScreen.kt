
package com.acctnaveen.familyaccounting.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.repository.GeneralLedgerRepository
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerSelector
import com.acctnaveen.familyaccounting.domain.accounting.BankReconciliationCalculator
import com.acctnaveen.familyaccounting.domain.accounting.BankReconciliationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.text.NumberFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankReconciliationScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val database = remember(context) {
        DatabaseProvider.getDatabase(context.applicationContext)
    }

    val calculator = remember {
        BankReconciliationCalculator()
    }

    var ledgers by remember {
        mutableStateOf<List<LedgerEntity>>(emptyList())
    }

    var linkedBankLedgerIds by remember {
        mutableStateOf<Set<String>>(emptySet())
    }

    var selectedLedgerId by remember {
        mutableStateOf("")
    }

    var statementBalanceText by remember {
        mutableStateOf("")
    }

    var statementDate by remember {
        mutableStateOf(
            Instant.now().toEpochMilli()
        )
    }

    var showDatePicker by remember {
        mutableStateOf(false)
    }

    var showLedgerMenu by remember {
        mutableStateOf(false)
    }

    var loading by remember {
        mutableStateOf(false)
    }

    var loadingLedgers by remember {
        mutableStateOf(true)
    }

    var errorMessage by remember {
        mutableStateOf("")
    }

    var result by remember {
        mutableStateOf<BankReconciliationResult?>(null)
    }

    var integrityIssueCount by remember {
        mutableIntStateOf(0)
    }

    var refreshKey by remember {
        mutableIntStateOf(0)
    }

    val bankLedgers = BankLedgerSelector.select(
        ledgers = ledgers,
        linkedBankLedgerIds = linkedBankLedgerIds
    )

    val selectedLedger = bankLedgers.firstOrNull {
        it.ledgerId == selectedLedgerId
    }

    LaunchedEffect(refreshKey) {
        loadingLedgers = true
        errorMessage = ""

        try {
            val (refreshedLedgers, refreshedBankLedgerIds) = withContext(Dispatchers.IO) {
                val allLedgers = database.ledgerDao().getAll()
                val linkedIds = database.bankAccountDao().getAllForLookup()
                    .filter { it.isActive }
                    .mapNotNull { it.ledgerId }
                    .toSet()
                allLedgers.sortedBy { it.ledgerName.lowercase() } to linkedIds
            }
            val refreshedBankLedgers = BankLedgerSelector.select(
                ledgers = refreshedLedgers,
                linkedBankLedgerIds = refreshedBankLedgerIds
            )
            ledgers = refreshedLedgers
            linkedBankLedgerIds = refreshedBankLedgerIds

            if (refreshedBankLedgers.none {
                    it.ledgerId == selectedLedgerId
                }
            ) {
                selectedLedgerId = ""
                result = null
            }

        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            errorMessage = exception.message
                ?: "Unable to load ledgers."
        } finally {
            loadingLedgers = false
        }
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = statementDate
        )

        DatePickerDialog(
            onDismissRequest = {
                showDatePicker = false
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        dateState.selectedDateMillis?.let {
                            statementDate = it
                            result = null
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDatePicker = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = dateState)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Text(
            text = "Bank Reconciliation",
            style = MaterialTheme.typography.titleLarge
        )

        Text(
            text = "Compare your accounting book balance with " +
                "the closing balance shown on your bank statement.",
            style = MaterialTheme.typography.bodyMedium
        )

        BankTransactionMatchingScreen(
            bankLedgerId = selectedLedgerId,
            refreshKey = refreshKey
        )

        if (loadingLedgers) {
            CircularProgressIndicator()
            Text("Loading accounts...")
        } else {

            OutlinedButton(
                onClick = {
                    showLedgerMenu = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    selectedLedger?.ledgerName
                        ?: "Select Bank Ledger"
                )
            }

            DropdownMenu(
                expanded = showLedgerMenu,
                onDismissRequest = {
                    showLedgerMenu = false
                }
            ) {
                bankLedgers.forEach { ledger ->
                    DropdownMenuItem(
                        text = {
                            Text(ledger.ledgerName)
                        },
                        onClick = {
                            selectedLedgerId = ledger.ledgerId
                            result = null
                            showLedgerMenu = false
                        }
                    )
                }
            }

            if (bankLedgers.isEmpty()) {
                Text(
                    text = "No bank ledgers found. Create a Savings Bank or Current Bank ledger in Accounts, or set up your bank account from SMS review.",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        OutlinedButton(
            onClick = {
                showDatePicker = true
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !loading
        ) {
            Text(
                "Statement Date: ${
                    formatStatementDate(statementDate)
                }"
            )
        }

        OutlinedTextField(
            value = statementBalanceText,
            onValueChange = {
                statementBalanceText = it.filter { char ->
                    char.isDigit() || char == '.'
                }
                result = null
                errorMessage = ""
            },
            label = {
                Text("Bank Statement Closing Balance (₹)")
            },
            placeholder = {
                Text("Example: 125000.50")
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Button(
            onClick = {

                errorMessage = ""
                result = null

                val amountPaise = try {
                    BigDecimal(statementBalanceText.trim())
                        .setScale(2, RoundingMode.UNNECESSARY)
                        .movePointRight(2)
                        .longValueExact()
                } catch (_: Exception) {
                    null
                }

                when {
                    selectedLedgerId.isBlank() -> {
                        errorMessage = "Please select a bank ledger."
                    }

                    amountPaise == null -> {
                        errorMessage =
                            "Enter a valid statement balance with up to 2 decimal places."
                    }

                    amountPaise < 0L -> {
                        errorMessage =
                            "Statement balance cannot be negative."
                    }

                    else -> {
                        loading = true

                        scope.launch {
                            try {
                                val calculation = withContext(Dispatchers.IO) {
                                    val ledger = database.ledgerDao()
                                        .getById(selectedLedgerId)
                                        ?: throw IllegalArgumentException(
                                            "Selected ledger was not found."
                                        )

                                    // Use the same integrity boundary as financial reports.
                                    // Invalid/incomplete entry groups are quarantined rather
                                    // than silently included in the reconciliation total.
                                    val integrity = GeneralLedgerRepository(context.applicationContext)
                                        .getValidatedPostedLines(toDateInclusive = statementDate)
                                    val bankEntryIds = integrity.validLines.asSequence()
                                        .filter { it.ledgerId == selectedLedgerId }
                                        .map { it.entryId }
                                        .toSet()
                                    val entries = database.journalEntryDao()
                                        .getByPostingDateRange(toDateInclusive = statementDate)
                                        .filter { it.entryId in bankEntryIds }
                                    val entryIds = entries.map { it.entryId }.toSet()
                                    val validLines = integrity.validLines.filter { it.entryId in entryIds }
                                    val lines = validLines.map { line ->
                                        com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity(
                                            lineId = line.lineId,
                                            entryId = line.entryId,
                                            ledgerId = line.ledgerId,
                                            debitAmountPaise = line.debitAmountPaise,
                                            creditAmountPaise = line.creditAmountPaise
                                        )
                                    }
                                    val voucherIds = entries.map { it.voucherId }.distinct()
                                    val vouchers = voucherIds.chunked(500).flatMap { chunk ->
                                        database.voucherDao().getByIds(chunk)
                                    }

                                    val reconciliation = calculator.calculate(
                                        ledger = ledger,
                                        vouchers = vouchers,
                                        entries = entries,
                                        lines = lines,
                                        statementDate = statementDate,
                                        statementBalancePaise = amountPaise
                                    )
                                    reconciliation to integrity.issues.size
                                }
                                result = calculation.first
                                integrityIssueCount = calculation.second

                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                errorMessage = exception.message
                                    ?: "Unable to calculate reconciliation."
                            } finally {
                                loading = false
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !loading && !loadingLedgers
        ) {
            Text(
                if (loading) {
                    "Calculating..."
                } else {
                    "Reconcile Bank Balance"
                }
            )
        }

        OutlinedButton(
            onClick = {
                refreshKey++
                result = null
                errorMessage = ""
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !loading
        ) {
            Text("Refresh Accounts")
        }

        if (loading) {
            CircularProgressIndicator()
        }

        if (errorMessage.isNotBlank()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error
            )
        }

        result?.let { reconciliation ->

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                    Text(
                        text = "Reconciliation Result",
                        style = MaterialTheme.typography.titleLarge
                    )

                    Text("Bank: ${reconciliation.ledgerName}")

                    Text(
                        "Statement Date: ${
                            formatStatementDate(
                                reconciliation.statementDate
                            )
                        }"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Opening Book Balance")
                        Text(
                            formatMoney(
                                reconciliation.openingBalancePaise
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Transaction Movement")
                        Text(
                            formatMoney(
                                reconciliation.transactionMovementPaise
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Book Closing Balance")
                        Text(
                            formatMoney(
                                reconciliation.bookBalancePaise
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Bank Statement Balance")
                        Text(
                            formatMoney(
                                reconciliation.statementBalancePaise
                            )
                        )
                    }

                    HorizontalResultDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Difference",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            formatMoney(
                                reconciliation.differencePaise
                            ),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Text(
                        text = if (reconciliation.isMatched) {
                            "MATCHED — Book and statement balances are equal."
                        } else {
                            "DIFFERENCE — Book and statement balances do not match."
                        },
                        color = if (reconciliation.isMatched) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        "Posted transactions considered: " +
                            reconciliation.transactionCount
                    )

                    Text(
                        "Opening balance vouchers: " +
                            reconciliation.openingVoucherCount
                    )
                    if (integrityIssueCount > 0) {
                        Text(
                            "$integrityIssueCount invalid or incomplete journal entry group(s) were excluded. Review Settings → Accounting Data Integrity.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Text(
                text = "A difference is only an indication for review. " +
                    "This screen does not create adjustment entries or " +
                    "mark individual bank transactions as reconciled.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun HorizontalResultDivider() {
    androidx.compose.material3.HorizontalDivider()
}

private fun formatMoney(amountPaise: Long): String {
    return NumberFormat.getCurrencyInstance(
        Locale("en", "IN")
    ).format(
        BigDecimal.valueOf(amountPaise, 2)
    )
}

private fun formatStatementDate(value: Long): String {
    return Instant.ofEpochMilli(value)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .format(DateTimeFormatter.ISO_LOCAL_DATE)
}
