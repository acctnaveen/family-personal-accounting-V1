

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import com.acctnaveen.familyaccounting.data.repository.FinancialReportRepository
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.domain.accounting.ReportIntegrityIssue
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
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

private data class TrialBalanceCalculation(
    val rows: List<TrialBalanceRow>,
    val totalDebitPaise: Long,
    val totalCreditPaise: Long,
    val integrityIssues: List<ReportIntegrityIssue>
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

    var integrityIssues by remember {
        mutableStateOf<List<ReportIntegrityIssue>>(emptyList())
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

            val endTime = selectedDate?.let(::endOfSelectedDay)
            val calculated = withContext(Dispatchers.IO) {
                // All report data, including ledger codes, comes through
                // the repository snapshot. Compose must not issue direct
                // Room reads or rebuild a second data-access path.
                val report = FinancialReportRepository(
                    context.applicationContext
                ).getReports(toDateInclusive = endTime)

                val mappedRows = report.trialBalance.rows.map { row ->
                    TrialBalanceRow(
                        ledgerId = row.ledgerId,
                        ledgerName = row.ledgerName,
                        ledgerCode = row.ledgerCode.ifBlank { "Unlinked" },
                        accountType = row.accountType,
                        debitBalance = row.closingDebitPaise,
                        creditBalance = row.closingCreditPaise
                    )
                }

                TrialBalanceCalculation(
                    rows = mappedRows,
                    totalDebitPaise = report.trialBalance.totalDebitPaise,
                    totalCreditPaise = report.trialBalance.totalCreditPaise,
                    integrityIssues = report.integrityIssues
                )
            }
            rows = calculated.rows
            totalDebit = calculated.totalDebitPaise
            totalCredit = calculated.totalCreditPaise
            integrityIssues = calculated.integrityIssues
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {

            rows = emptyList()
            totalDebit = 0L
            totalCredit = 0L
            integrityIssues = emptyList()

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

        FinanceScreenHero(
            eyebrow = "FINANCIAL STATEMENT • ALL LEDGERS",
            title = "Detailed Trial Balance",
            description = "Review closing debit and credit balances for every posting ledger and verify that total debits equal total credits."
        )

        if (integrityIssues.isNotEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Accounting data needs attention",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    integrityIssues.take(5).forEach { issue ->
                        Text(
                            issue.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (integrityIssues.size > 5) {
                        Text(
                            "${integrityIssues.size - 5} additional issues require review.",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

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
                    ReportTableExcelExportActions(
                        reportTitle = "Trial Balance",
                        headers = listOf("Ledger", "Ledger Code", "Account Type", "Closing Dr", "Closing Cr"),
                        rows = rows.map { row ->
                            listOf(
                                row.ledgerName,
                                row.ledgerCode,
                                row.accountType,
                                BigDecimal.valueOf(row.debitBalance, 2).toPlainString(),
                                BigDecimal.valueOf(row.creditBalance, 2).toPlainString()
                            )
                        },
                        currencyColumns = setOf(3, 4)
                    )
                }
            }

            Text(
                "Ledger Details",
                style = MaterialTheme.typography.titleLarge
            )

            if (rows.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No ledger records found. Create ledgers and post vouchers first.",
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                // Accounting reports use a real ledger table. On narrow phones the
                // table scrolls horizontally; on tablets the columns are visible
                // together without turning every ledger into a tall card.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    Column(modifier = Modifier.width(700.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Ledger / Particulars", modifier = Modifier.width(250.dp), style = MaterialTheme.typography.titleSmall)
                            Text("Group", modifier = Modifier.width(130.dp), style = MaterialTheme.typography.titleSmall)
                            Text("Debit (Dr)", modifier = Modifier.width(145.dp), style = MaterialTheme.typography.titleSmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            Text("Credit (Cr)", modifier = Modifier.width(145.dp), style = MaterialTheme.typography.titleSmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        }
                        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        drillDownRequest = ReportDrillDownRequest(
                                            title = row.ledgerName + " transactions",
                                            ledgerIds = setOf(row.ledgerId),
                                            toDateInclusive = selectedDate?.let(::endOfSelectedDay)
                                        )
                                    }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.width(250.dp)) {
                                    Text(row.ledgerName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                    Text("Code: ${row.ledgerCode}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(row.accountType, modifier = Modifier.width(130.dp), style = MaterialTheme.typography.bodySmall)
                                Text(formatTrialMoney(row.debitBalance), modifier = Modifier.width(145.dp), style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                                Text(formatTrialMoney(row.creditBalance), modifier = Modifier.width(145.dp), style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                            }
                            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
            ?: IndianDateTime.epochMillisToDatePickerMillis(System.currentTimeMillis())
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

private fun endOfSelectedDay(value: Long): Long =
    IndianDateTime.datePickerMillisToEndOfDay(value)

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
