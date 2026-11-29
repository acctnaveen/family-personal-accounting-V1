
package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.repository.FinancialReportRepository
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReports
import java.text.NumberFormat
import java.util.Locale

@Composable
fun ReportsScreen() {

    val context = LocalContext.current

    val repository = remember(context) {
        FinancialReportRepository(context.applicationContext)
    }

    var reports by remember {
        mutableStateOf<FinancialReports?>(null)
    }

    var isLoading by remember {
        mutableStateOf(true)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    var refreshKey by remember {
        mutableStateOf(0)
    }

    LaunchedEffect(refreshKey) {

        isLoading = true
        errorMessage = null

        try {
            reports = repository.getReports()
        } catch (exception: Exception) {
            errorMessage = exception.message
                ?: "Unable to load financial reports."
        } finally {
            isLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {

        Text(
            text = "Financial Reports",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "Reports are calculated from posted accounting entries.",
            style = MaterialTheme.typography.bodyMedium
        )

        if (isLoading) {

            CircularProgressIndicator()

            Text("Loading financial data...")

        } else if (errorMessage != null) {

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Unable to load reports",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(errorMessage.orEmpty())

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

            val data = reports

            if (data == null) {

                Text("No report data available.")

            } else {

                ReportSection(title = "Profit & Loss") {

                    ReportValue(
                        "Total Income",
                        formatAmount(data.profitLoss.totalIncomePaise)
                    )

                    ReportValue(
                        "Total Expenses",
                        formatAmount(data.profitLoss.totalExpensePaise)
                    )

                    ReportValue(
                        "Net Profit / Loss",
                        formatAmount(data.profitLoss.netProfitPaise)
                    )
                }

                ReportSection(title = "Trial Balance") {

                    ReportValue(
                        "Total Debit",
                        formatAmount(data.trialBalance.totalDebitPaise)
                    )

                    ReportValue(
                        "Total Credit",
                        formatAmount(data.trialBalance.totalCreditPaise)
                    )

                    ReportValue(
                        "Difference",
                        formatAmount(
                            data.trialBalance.totalDebitPaise -
                                data.trialBalance.totalCreditPaise
                        )
                    )

                    Text(
                        text = if (data.trialBalance.isBalanced) {
                            "Status: Balanced"
                        } else {
                            "Status: Not Balanced"
                        },
                        color = if (data.trialBalance.isBalanced) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }

                ReportSection(title = "Balance Sheet") {

                    ReportValue(
                        "Total Assets",
                        formatAmount(data.balanceSheet.totalAssetsPaise)
                    )

                    ReportValue(
                        "Total Liabilities",
                        formatAmount(data.balanceSheet.totalLiabilitiesPaise)
                    )

                    ReportValue(
                        "Owner's Equity",
                        formatAmount(data.balanceSheet.totalEquityPaise)
                    )

                    ReportValue(
                        "Accumulated Profit / Loss",
                        formatAmount(data.balanceSheet.accumulatedProfitPaise)
                    )

                    ReportValue(
                        "Total Liabilities + Equity",
                        formatAmount(
                            data.balanceSheet.totalLiabilitiesAndEquityPaise
                        )
                    )

                    Text(
                        text = if (data.balanceSheet.isBalanced) {
                            "Status: Balanced"
                        } else {
                            "Status: Not Balanced"
                        },
                        color = if (data.balanceSheet.isBalanced) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }

                ReportSection(title = "Ledger Balances") {

                    if (data.ledgerRows.isEmpty()) {

                        Text("No ledger records found.")

                    } else {

                        data.ledgerRows.forEach { ledger ->

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                            ) {
                                Text(
                                    text = ledger.ledgerName,
                                    style = MaterialTheme.typography.titleSmall
                                )

                                Text(
                                    text = ledger.accountType,
                                    style = MaterialTheme.typography.bodySmall
                                )

                                ReportValue(
                                    "Debit Balance",
                                    formatAmount(ledger.closingDebitPaise)
                                )

                                ReportValue(
                                    "Credit Balance",
                                    formatAmount(ledger.closingCreditPaise)
                                )
                            }
                        }
                    }
                }

                ReportSection(title = "Day Book") {

                    if (data.dayBook.isEmpty()) {

                        Text("No posted transactions found.")

                    } else {

                        data.dayBook.forEach { entry ->

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                            ) {
                                Text(
                                    text = entry.voucherNumber,
                                    style = MaterialTheme.typography.titleSmall
                                )

                                Text(
                                    text = "${entry.voucherType} | " +
                                        "Date: ${entry.postingDate}"
                                )

                                if (entry.narration.isNotBlank()) {
                                    Text(entry.narration)
                                }

                                ReportValue(
                                    "Debit",
                                    formatAmount(entry.totalDebitPaise)
                                )

                                ReportValue(
                                    "Credit",
                                    formatAmount(entry.totalCreditPaise)
                                )
                            }
                        }
                    }
                }

                ReportSection(title = "Other Reports") {
                    Text(
                        "Cash Flow Statement is not connected yet."
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        refreshKey++
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Refresh Reports")
                }
            }
        }
    }
}

@Composable
private fun ReportSection(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )

            content()
        }
    }
}

@Composable
private fun ReportValue(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium
        )

        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

private fun formatAmount(paise: Long): String {
    val formatter = NumberFormat.getCurrencyInstance(
        Locale("en", "IN")
    )

    return formatter.format(paise / 100.0)
}
