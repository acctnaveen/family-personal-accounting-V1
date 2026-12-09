package com.acctnaveen.familyaccounting.feature.loans

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.repository.CreditCardBalanceRepository
import com.acctnaveen.familyaccounting.domain.accounting.CreditCardLedgerBalance
import com.acctnaveen.familyaccounting.domain.accounting.LoanEmiCalculator
import com.acctnaveen.familyaccounting.domain.accounting.LoanEmiResult
import com.acctnaveen.familyaccounting.feature.reports.ReportTableExcelExportActions
import com.acctnaveen.familyaccounting.feature.transactions.QuickLoanTransactionSection
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

@Composable
fun LoansScreen(externalRefreshKey: Int = 0) {
    val context = LocalContext.current
    var cardBalances by remember { mutableStateOf<List<CreditCardLedgerBalance>>(emptyList()) }
    var cardLoading by remember { mutableStateOf(true) }
    var cardError by remember { mutableStateOf("") }
    var cardIntegrityIssueCount by remember { mutableStateOf(0) }
    var principal by remember { mutableStateOf("") }
    var annualRate by remember { mutableStateOf("") }
    var tenureMonths by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<LoanEmiResult?>(null) }
    var errorMessage by remember { mutableStateOf("") }
    var showFullSchedule by remember { mutableStateOf(false) }
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(externalRefreshKey) {
        try {
            val snapshot = CreditCardBalanceRepository(context).getBalances()
            cardBalances = snapshot.balances
            cardIntegrityIssueCount = snapshot.quarantinedEntryCount
        } catch (exception: Exception) {
            cardError = exception.message ?: "Unable to load credit-card balances."
        } finally {
            cardLoading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Loan and EMI planner", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("Estimate monthly EMI, total interest and the principal/interest split before taking or reviewing a loan.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Loans", "Credit cards", "EMI planner", "Schedules").forEachIndexed { index, label ->
                FilterChip(
                    selected = selectedSection == index,
                    onClick = { selectedSection = index },
                    label = { Text(label) }
                )
            }
        }

        if (selectedSection == 0) {
            QuickLoanTransactionSection()
            PersonalLoanRegisterSection()
        }

        if (selectedSection == 2) {
        OutlinedTextField(
            value = principal,
            onValueChange = { principal = it; result = null; errorMessage = "" },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Loan amount (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true
        )
        OutlinedTextField(
            value = annualRate,
            onValueChange = { annualRate = it; result = null; errorMessage = "" },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Annual interest rate (%)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true
        )
        OutlinedTextField(
            value = tenureMonths,
            onValueChange = { tenureMonths = it; result = null; errorMessage = "" },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Tenure (months)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true
        )

        Button(
            onClick = {
                try {
                    val amountPaise = BigDecimal(principal.trim())
                        .setScale(2, RoundingMode.UNNECESSARY)
                        .movePointRight(2)
                        .longValueExact()
                    val rate = BigDecimal(annualRate.trim())
                    val months = tenureMonths.trim().toInt()
                    result = LoanEmiCalculator.calculate(amountPaise, rate, months)
                    errorMessage = ""
                    showFullSchedule = false
                } catch (exception: Exception) {
                    result = null
                    errorMessage = exception.message ?: "Enter a valid loan amount, interest rate and tenure."
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Calculate EMI")
        }

        if (errorMessage.isNotBlank()) {
            Text(errorMessage, color = MaterialTheme.colorScheme.error)
        }

        result?.let { calculation ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Estimated monthly EMI", style = MaterialTheme.typography.titleMedium)
                    Text(
                        formatLoanCurrency(calculation.monthlyEmiPaise),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    LoanSummaryRow("Principal", calculation.principalPaise)
                    LoanSummaryRow("Total interest", calculation.totalInterestPaise)
                    LoanSummaryRow("Total repayment", calculation.totalPaymentPaise)
                    Text(
                        calculation.tenureMonths.toString() + " months • " + calculation.annualInterestRatePercent.toPlainString() + "% p.a.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Text("Repayment schedule", style = MaterialTheme.typography.titleMedium)
            Text(
                "Interest is calculated monthly on the opening balance. The final instalment is adjusted for paise rounding.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val visibleSchedule = if (showFullSchedule) calculation.schedule else calculation.schedule.take(12)
            ReportTableExcelExportActions(
                reportTitle = "Loan EMI Schedule",
                headers = listOf("Month", "EMI", "Principal", "Interest", "Closing Balance"),
                rows = visibleSchedule.map { month ->
                    listOf(
                        month.monthNumber.toString(),
                        BigDecimal.valueOf(month.emiPaise, 2).toPlainString(),
                        BigDecimal.valueOf(month.principalPaise, 2).toPlainString(),
                        BigDecimal.valueOf(month.interestPaise, 2).toPlainString(),
                        BigDecimal.valueOf(month.closingBalancePaise, 2).toPlainString()
                    )
                },
                numericColumns = setOf(0),
                currencyColumns = setOf(1, 2, 3, 4)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Month", style = MaterialTheme.typography.labelMedium)
                Text("EMI", style = MaterialTheme.typography.labelMedium)
                Text("Principal", style = MaterialTheme.typography.labelMedium)
                Text("Interest", style = MaterialTheme.typography.labelMedium)
                Text("Balance", style = MaterialTheme.typography.labelMedium)
            }
            visibleSchedule.forEach { month ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(month.monthNumber.toString(), style = MaterialTheme.typography.bodySmall)
                    Text(formatLoanCompact(month.emiPaise), style = MaterialTheme.typography.bodySmall)
                    Text(formatLoanCompact(month.principalPaise), style = MaterialTheme.typography.bodySmall)
                    Text(formatLoanCompact(month.interestPaise), style = MaterialTheme.typography.bodySmall)
                    Text(formatLoanCompact(month.closingBalancePaise), style = MaterialTheme.typography.bodySmall)
                }
                androidx.compose.material3.HorizontalDivider()
            }
            if (calculation.schedule.size > 12) {
                TextButton(onClick = { showFullSchedule = !showFullSchedule }) {
                    Text(if (showFullSchedule) "Show first 12 months" else "Show all " + calculation.schedule.size + " months")
                }
            }
        }
        }

        if (selectedSection == 1) {
        Text("Credit card outstanding", style = MaterialTheme.typography.titleMedium)
        if (cardError.isNotBlank()) {
            Text(cardError, color = MaterialTheme.colorScheme.error)
        } else if (cardLoading) {
            Text("Loading card balances...")
        } else if (cardBalances.isEmpty()) {
            Text(
                "No credit-card liability ledgers found. Create a liability ledger with Credit Card in its name or a code beginning with CC.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            val totalCardOutstanding = cardBalances.fold(0L) { total, card ->
                Math.addExact(total, card.balancePaise)
            }
            ReportTableExcelExportActions(
                reportTitle = "Credit Card Outstanding",
                headers = listOf("Card / Ledger", "Outstanding Balance"),
                rows = cardBalances.map { card ->
                    listOf(card.ledgerName, BigDecimal.valueOf(card.balancePaise, 2).toPlainString())
                },
                currencyColumns = setOf(1)
            )
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Total outstanding", style = MaterialTheme.typography.labelLarge)
                    Text(formatLoanCurrency(totalCardOutstanding), style = MaterialTheme.typography.headlineSmall)
                    cardBalances.forEach { card ->
                        LoanSummaryRow(card.ledgerName, card.balancePaise)
                    }
                    Text(
                        "Balances are calculated from posted journal entries. Use Quick Entry → Card payment to record a bill payment.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (cardIntegrityIssueCount > 0) {
            Text(
                "$cardIntegrityIssueCount journal entries were excluded from the card balance because they need integrity review. Open Settings → Data Integrity.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        CreditCardStatementManager(externalRefreshKey)
        }

        if (selectedSection == 3) {
            FinancialScheduleManager()
        }

        if (selectedSection == 0) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("How to record a real loan in your accounts", style = MaterialTheme.typography.titleSmall)
                Text("1. Create a liability ledger under Long-term Loans or Current Liabilities.")
                Text("2. Record loan disbursement: Debit Bank, Credit Loan Liability.")
                Text("3. Record each EMI: Debit Loan Liability for principal, Debit Loan Interest Expense for interest, Credit Bank for the total EMI.")
                Text(
                    "This calculator is a planning tool only. It does not create a loan account, save a repayment schedule or post accounting entries.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        }
    }
}

@Composable
private fun LoanSummaryRow(label: String, amountPaise: Long) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(formatLoanCurrency(amountPaise), style = MaterialTheme.typography.titleSmall)
    }
}

private fun formatLoanCurrency(amountPaise: Long): String =
    NumberFormat.getCurrencyInstance(Locale("en", "IN")).format(BigDecimal.valueOf(amountPaise, 2))

private fun formatLoanCompact(amountPaise: Long): String =
    BigDecimal.valueOf(amountPaise, 2).setScale(0, RoundingMode.HALF_UP).toPlainString()
