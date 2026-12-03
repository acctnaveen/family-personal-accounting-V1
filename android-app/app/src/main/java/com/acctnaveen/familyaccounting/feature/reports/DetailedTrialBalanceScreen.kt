
package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class TrialBalanceRow(
    val ledgerId: String,
    val ledgerName: String,
    val ledgerCode: String,
    val accountType: String,
    val debitBalance: Long,
    val creditBalance: Long
)

@Composable
fun DetailedTrialBalanceScreen(externalRefreshKey: Int = 0) {

    val context = LocalContext.current

    var rows by remember {
        mutableStateOf<List<TrialBalanceRow>>(emptyList())
    }

    var totalDebit by remember {
        mutableStateOf(0L)
    }

    var totalCredit by remember {
        mutableStateOf(0L)
    }

    var loading by remember {
        mutableStateOf(true)
    }

    var errorMessage by remember {
        mutableStateOf("")
    }

    var refreshKey by remember {
        mutableIntStateOf(0)
    }

    LaunchedEffect(externalRefreshKey) {
        refreshKey++
    }

    var selectedDate by remember {
        mutableStateOf<Long?>(null)
    }

    var showDatePicker by remember {
        mutableStateOf(false)
    }

    var drillDownRequest by remember { mutableStateOf<ReportDrillDownRequest?>(null) }

    LaunchedEffect(refreshKey, selectedDate) {

        loading = true
        errorMessage = ""

        try {

            val calculated = withContext(Dispatchers.IO) {
    
                val database = DatabaseProvider.getDatabase(
                    context.applicationContext
                )
    
                val ledgers = database.ledgerDao().getAll()
                val entries = database.journalEntryDao().getAll()
                val lines = database.journalLineDao().getAll()
    
                val endTime = selectedDate?.let {
                    endOfSelectedDay(it)
                }
    
                val eligibleEntryIds = entries
                    .filter { entry ->
                        endTime == null || entry.postingDate <= endTime
                    }
                    .map { it.entryId }
                    .toSet()
    
                val eligibleLines = lines.filter {
                    it.entryId in eligibleEntryIds
                }
    
                val linesByLedger = eligibleLines.groupBy {
                    it.ledgerId
                }
    
                val result = mutableListOf<TrialBalanceRow>()
    
                var debitTotal = 0L
                var creditTotal = 0L
    
                val sortedLedgers = ledgers.sortedBy {
                    it.ledgerName.lowercase()
                }
    
                for (ledger in sortedLedgers) {
    
                    val ledgerLines = linesByLedger[ledger.ledgerId]
                        .orEmpty()
    
                    var debit = 0L
                    var credit = 0L
    
                    for (line in ledgerLines) {
    
                        require(
                            line.debitAmountPaise >= 0L &&
                                line.creditAmountPaise >= 0L
                        ) {
                            "Negative amount found in journal entries."
                        }
    
                        require(
                            (line.debitAmountPaise == 0L) !=
                                (line.creditAmountPaise == 0L)
                        ) {
                            "Invalid debit or credit entry found."
                        }
    
                        debit = Math.addExact(
                            debit,
                            line.debitAmountPaise
                        )
    
                        credit = Math.addExact(
                            credit,
                            line.creditAmountPaise
                        )
                    }
    
                    val netBalance = Math.subtractExact(
                        debit,
                        credit
                    )
    
                    val closingDebit = if (netBalance > 0L) {
                        netBalance
                    } else {
                        0L
                    }
    
                    val closingCredit = if (netBalance < 0L) {
                        Math.negateExact(netBalance)
                    } else {
                        0L
                    }
    
                    result.add(
                        TrialBalanceRow(
                            ledgerId = ledger.ledgerId,
                            ledgerName = ledger.ledgerName,
                            ledgerCode = ledger.ledgerCode,
                            accountType = ledger.accountType,
                            debitBalance = closingDebit,
                            creditBalance = closingCredit
                        )
                    )
    
                    debitTotal = Math.addExact(
                        debitTotal,
                        closingDebit
                    )
    
                    creditTotal = Math.addExact(
                        creditTotal,
                        closingCredit
                    )
                }
                Triple(result, debitTotal, creditTotal)
            }
            rows = calculated.first
            totalDebit = calculated.second
            totalCredit = calculated.third
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {

            rows = emptyList()
            totalDebit = 0L
            totalCredit = 0L

            errorMessage = exception.message
                ?: "Unable to calculate trial balance."

        } finally {

            loading = false
        }
    }

    val isBalanced = totalDebit == totalCredit

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Text(
            text = "Detailed Trial Balance",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "Ledger-wise closing debit and credit balances.",
            style = MaterialTheme.typography.bodyMedium
        )

        OutlinedButton(
            onClick = {
                showDatePicker = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                selectedDate?.let {
                    "As on: ${formatTrialDate(it)}"
                } ?: "As on: All available dates"
            )
        }

        OutlinedButton(
            onClick = {
                selectedDate = null
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = selectedDate != null
        ) {
            Text("Clear Date Filter")
        }

        OutlinedButton(
            onClick = {
                refreshKey++
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !loading
        ) {
            Text("Refresh Trial Balance")
        }

        if (loading) {

            CircularProgressIndicator()

            Text("Calculating ledger balances...")

        } else if (errorMessage.isNotBlank()) {

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    Text(
                        "Unable to calculate Trial Balance",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        errorMessage,
                        color = MaterialTheme.colorScheme.error
                    )

                    Button(
                        onClick = {
                            refreshKey++
                        }
                    ) {
                        Text("Retry")
                    }
                }
            }

        } else {

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    Text(
                        "Trial Balance Summary",
                        style = MaterialTheme.typography.titleLarge
                    )

                    SummaryRow(
                        "Total Debit Balance",
                        formatTrialMoney(totalDebit),
                        onClick = {
                            drillDownRequest = ReportDrillDownRequest(
                                title = "Trial balance debit transactions",
                                ledgerIds = rows.filter { it.debitBalance > 0L }.map { it.ledgerId }.toSet(),
                                toDateInclusive = selectedDate?.let(::endOfSelectedDay)
                            )
                        }
                    )

                    SummaryRow(
                        "Total Credit Balance",
                        formatTrialMoney(totalCredit),
                        onClick = {
                            drillDownRequest = ReportDrillDownRequest(
                                title = "Trial balance credit transactions",
                                ledgerIds = rows.filter { it.creditBalance > 0L }.map { it.ledgerId }.toSet(),
                                toDateInclusive = selectedDate?.let(::endOfSelectedDay)
                            )
                        }
                    )

                    SummaryRow(
                        "Difference",
                        formatTrialMoney(
                            Math.subtractExact(
                                totalDebit,
                                totalCredit
                            )
                        ),
                        onClick = {
                            drillDownRequest = ReportDrillDownRequest(
                                title = "Trial balance transactions",
                                ledgerIds = rows.map { it.ledgerId }.toSet(),
                                toDateInclusive = selectedDate?.let(::endOfSelectedDay)
                            )
                        }
                    )

                    Text(
                        text = if (isBalanced) {
                            "Status: Balanced"
                        } else {
                            "Status: Not Balanced"
                        },
                        color = if (isBalanced) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text("Total Ledgers: ${rows.size}")
                }
            }

            Text(
                "Ledger Details",
                style = MaterialTheme.typography.titleLarge
            )

            if (rows.isEmpty()) {

                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "No ledger records found. Create ledgers and post vouchers first.",
                        modifier = Modifier.padding(16.dp)
                    )
                }

            } else {

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(rows, key = { it.ledgerId }) { row ->
                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    row.ledgerName,
                                    modifier = Modifier.clickable {
                                        drillDownRequest = ReportDrillDownRequest(
                                            title = row.ledgerName + " transactions",
                                            ledgerIds = setOf(row.ledgerId),
                                            toDateInclusive = selectedDate?.let(::endOfSelectedDay)
                                        )
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "${row.accountType} | Code: ${row.ledgerCode}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                SummaryRow(
                                    "Closing Debit",
                                    formatTrialMoney(row.debitBalance),
                                    onClick = {
                                        drillDownRequest = ReportDrillDownRequest(
                                            title = row.ledgerName + " debit transactions",
                                            ledgerIds = setOf(row.ledgerId),
                                            toDateInclusive = selectedDate?.let(::endOfSelectedDay)
                                        )
                                    }
                                )
                                SummaryRow(
                                    "Closing Credit",
                                    formatTrialMoney(row.creditBalance),
                                    onClick = {
                                        drillDownRequest = ReportDrillDownRequest(
                                            title = row.ledgerName + " credit transactions",
                                            ledgerIds = setOf(row.ledgerId),
                                            toDateInclusive = selectedDate?.let(::endOfSelectedDay)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    drillDownRequest?.let { request ->
        ReportDrillDownDialog(
            request = request,
            onDismiss = { drillDownRequest = null },
            onDataChanged = { refreshKey++ }
        )
    }

    if (showDatePicker) {

        TrialBalanceDatePicker(
            initialDate = selectedDate,
            onDismiss = {
                showDatePicker = false
            },
            onDateSelected = {
                selectedDate = it
                showDatePicker = false
            }
        )
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {

        Text(
            label,
            modifier = Modifier.weight(1f)
        )

        Text(
            value,
            modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun TrialBalanceDatePicker(
    initialDate: Long?,
    onDismiss: () -> Unit,
    onDateSelected: (Long) -> Unit
) {

    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialDate
            ?: System.currentTimeMillis()
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let {
                        onDateSelected(it)
                    }
                }
            ) {
                Text("Select")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = state)
    }
}

private fun endOfSelectedDay(value: Long): Long {

    val date = Instant.ofEpochMilli(value)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()

    return date.plusDays(1)
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli() - 1L
}

private fun formatTrialDate(value: Long): String {

    val date = Instant.ofEpochMilli(value)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()

    return date.format(
        DateTimeFormatter.ofPattern(
            "dd MMM yyyy",
            Locale("en", "IN")
        )
    )
}

private fun formatTrialMoney(amountPaise: Long): String {

    return NumberFormat.getCurrencyInstance(
        Locale("en", "IN")
    ).format(
        BigDecimal.valueOf(amountPaise, 2)
    )
}
