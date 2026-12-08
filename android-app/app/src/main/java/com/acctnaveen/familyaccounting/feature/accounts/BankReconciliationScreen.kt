package com.acctnaveen.familyaccounting.feature.accounts

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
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
import com.acctnaveen.familyaccounting.data.repository.BankReconciliationRepository
import com.acctnaveen.familyaccounting.data.local.dao.BankStatementUnmatchedTotals
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerSelector
import com.acctnaveen.familyaccounting.domain.accounting.BankReconciliationResult
import com.acctnaveen.familyaccounting.feature.reports.ReportTableExcelExportActions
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
            IndianDateTime.todayEndOfDay()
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

    var unmatchedStatementTotals by remember {
        mutableStateOf(BankStatementUnmatchedTotals(0L, 0L, 0, 0))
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
            initialSelectedDateMillis = IndianDateTime.epochMillisToDatePickerMillis(statementDate)
        )

        DatePickerDialog(
            onDismissRequest = {
                showDatePicker = false
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        dateState.selectedDateMillis?.let {
                            statementDate = IndianDateTime.datePickerMillisToEndOfDay(it)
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

        FinanceScreenHero(
            eyebrow = "BANKING • ACCOUNT CONTROL",
            title = "Bank Reconciliation",
            description = "Compare your personal bank ledger balance with the closing balance on your statement and review unmatched movements."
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
                statementBalanceText = buildString {
                    it.forEachIndexed { index, char ->
                        if (char.isDigit() || char == '.' || (char == '-' && index == 0)) {
                            append(char)
                        }
                    }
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

                    else -> {
                        loading = true

                        scope.launch {
                            try {
                                val calculation = BankReconciliationRepository(context.applicationContext)
                                    .reconcile(
                                        ledgerId = selectedLedgerId,
                                        statementDate = statementDate,
                                        statementBalancePaise = amountPaise
                                    )
                                result = calculation.result
                                unmatchedStatementTotals = calculation.unmatchedStatementTotals
                                integrityIssueCount = calculation.integrityIssueCount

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
            ReportTableExcelExportActions(
                reportTitle = "Bank Reconciliation",
                headers = listOf("Particulars", "Amount", "Count / Status"),
                rows = listOf(
                    listOf("Bank", reconciliation.ledgerName, ""),
                    listOf("Statement Date", formatStatementDate(reconciliation.statementDate), ""),
                    listOf("Opening Book Balance", BigDecimal.valueOf(reconciliation.openingBalancePaise, 2).toPlainString(), ""),
                    listOf("Transaction Movement", BigDecimal.valueOf(reconciliation.transactionMovementPaise, 2).toPlainString(), reconciliation.transactionCount.toString()),
                    listOf("Unmatched Deposits", BigDecimal.valueOf(unmatchedStatementTotals.unmatchedDepositPaise, 2).toPlainString(), unmatchedStatementTotals.unmatchedDepositCount.toString()),
                    listOf("Unmatched Withdrawals", BigDecimal.valueOf(unmatchedStatementTotals.unmatchedWithdrawalPaise, 2).toPlainString(), unmatchedStatementTotals.unmatchedWithdrawalCount.toString()),
                    listOf("Book Closing Balance", BigDecimal.valueOf(reconciliation.bookBalancePaise, 2).toPlainString(), ""),
                    listOf("Bank Statement Balance", BigDecimal.valueOf(reconciliation.statementBalancePaise, 2).toPlainString(), ""),
                    listOf("Difference", BigDecimal.valueOf(reconciliation.differencePaise, 2).toPlainString(), ""),
                    listOf("Reconciliation Status", if (reconciliation.isMatched) "Matched" else "Difference", ""),
                    listOf("Opening Balance Vouchers", "", reconciliation.openingVoucherCount.toString())
                ),
                currencyColumns = setOf(1),
                numericColumns = setOf(2)
            )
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
                            formatMoney(reconciliation.openingBalancePaise),
                            color = if (reconciliation.openingBalancePaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Transaction Movement")
                        Text(
                            formatMoney(reconciliation.transactionMovementPaise),
                            color = if (reconciliation.transactionMovementPaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    val unmatched = unmatchedStatementTotals

                    Text(
                        "Unmatched statement transactions",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Imported statement rows through this date that are not yet linked to a posted accounting entry. These amounts are not added to the book balance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Unmatched deposits (${unmatched.unmatchedDepositCount})")
                        Text(formatMoney(unmatched.unmatchedDepositPaise), color = if (unmatched.unmatchedDepositPaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Unmatched withdrawals (${unmatched.unmatchedWithdrawalCount})")
                        Text(formatMoney(unmatched.unmatchedWithdrawalPaise), color = if (unmatched.unmatchedWithdrawalPaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Book Closing Balance")
                        Text(
                            formatMoney(reconciliation.bookBalancePaise),
                            color = if (reconciliation.bookBalancePaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Bank Statement Balance")
                        Text(
                            formatMoney(reconciliation.statementBalancePaise),
                            color = if (reconciliation.statementBalancePaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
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
                            formatMoney(reconciliation.differencePaise),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (reconciliation.differencePaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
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
