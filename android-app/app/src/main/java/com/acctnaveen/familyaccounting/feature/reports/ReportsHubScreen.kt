package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.feature.accounts.AssetRegisterScreen
import com.acctnaveen.familyaccounting.feature.accounts.BankReconciliationScreen
import com.acctnaveen.familyaccounting.feature.accounts.LedgerStatementScreen
import com.acctnaveen.familyaccounting.feature.loans.LoansScreen

private enum class ReportDestination {
    CATALOGUE,
    FINANCIAL_OVERVIEW,
    BUDGETS,
    TRIAL_BALANCE,
    PROFIT_LOSS_DETAIL,
    LOANS_AND_CARDS,
    FAMILY_SPENDING,
    MERCHANT_SPENDING,
    RECURRING_PATTERNS,
    ASSETS_AND_INVESTMENTS,
    BANK_RECONCILIATION,
    ACCOUNT_STATEMENT
}

private data class ReportLink(
    val title: String,
    val description: String,
    val destination: ReportDestination,
    val professionalOnly: Boolean = false
)

@Composable
fun ReportsHubScreen(
    refreshKey: Int = 0,
    professionalMode: Boolean = false
) {
    var destination by rememberSaveable { mutableStateOf(ReportDestination.CATALOGUE) }

    if (destination != ReportDestination.CATALOGUE) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            OutlinedButton(
                onClick = { destination = ReportDestination.CATALOGUE },
                modifier = Modifier.fillMaxWidth()
            ) { Text("← All reports") }
            when (destination) {
                ReportDestination.FINANCIAL_OVERVIEW -> ReportsScreen(externalRefreshKey = refreshKey)
                ReportDestination.BUDGETS -> BudgetScreen(externalRefreshKey = refreshKey)
                ReportDestination.TRIAL_BALANCE -> DetailedTrialBalanceScreen(externalRefreshKey = refreshKey)
                ReportDestination.PROFIT_LOSS_DETAIL -> ProfitLossDrilldownScreen(refreshKey = refreshKey)
                ReportDestination.LOANS_AND_CARDS -> LoansScreen(externalRefreshKey = refreshKey)
                ReportDestination.FAMILY_SPENDING -> FamilySpendingReportScreen(refreshKey = refreshKey)
                ReportDestination.MERCHANT_SPENDING -> MerchantSpendingReportScreen(refreshKey = refreshKey)
                ReportDestination.RECURRING_PATTERNS -> RecurringPatternReportScreen(refreshKey = refreshKey)
                ReportDestination.ASSETS_AND_INVESTMENTS -> AssetRegisterScreen()
                ReportDestination.BANK_RECONCILIATION -> BankReconciliationScreen()
                ReportDestination.ACCOUNT_STATEMENT -> LedgerStatementScreen()
                ReportDestination.CATALOGUE -> Unit
            }
        }
        return
    }

    val everydayReports = listOf(
        ReportLink("Financial overview", "Income, spending, surplus, balance sheet and cash-flow summary.", ReportDestination.FINANCIAL_OVERVIEW),
        ReportLink("Budgets and spending limits", "Track category budgets, usage, alerts and overspending.", ReportDestination.BUDGETS),
        ReportLink("Loans and credit cards", "Person-wise loans, outstanding principal, EMI planner and card balances.", ReportDestination.LOANS_AND_CARDS),
        ReportLink("Family spending allocation", "Compare expenses explicitly allocated to each family member for the current financial year.", ReportDestination.FAMILY_SPENDING),
        ReportLink("Spending by merchant / payee", "Analyse posted SMS transactions by confirmed merchant or payee without guessing from narration.", ReportDestination.MERCHANT_SPENDING),
        ReportLink("Potential recurring payments", "Find repeated monthly patterns in posted transactions; suggestions never create automatic vouchers.", ReportDestination.RECURRING_PATTERNS),
        ReportLink("Assets and investments", "Maintain a register of property, vehicles, deposits and personal assets.", ReportDestination.ASSETS_AND_INVESTMENTS),
        ReportLink("Bank reconciliation", "Compare the bank statement balance with the posted book balance.", ReportDestination.BANK_RECONCILIATION),
        ReportLink("Account statement", "View account-wise opening balance, voucher movement and running balance.", ReportDestination.ACCOUNT_STATEMENT)
    )
    val professionalReports = listOf(
        ReportLink("Trial Balance", "Ledger-wise debit and credit closing balances with a balance check.", ReportDestination.TRIAL_BALANCE, true),
        ReportLink("Profit & Loss drill-down", "Trace income and expenses to ledger groups and source vouchers.", ReportDestination.PROFIT_LOSS_DETAIL, true),
        ReportLink("Day Book and financial statements", "View dated voucher activity, Balance Sheet and detailed financial reports.", ReportDestination.FINANCIAL_OVERVIEW, true)
    )

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Your financial reports", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Choose what you want to understand. Every figure is calculated from posted accounting entries; pending SMS suggestions are not included as posted transactions.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("Personal finance", style = MaterialTheme.typography.titleLarge)
        everydayReports.forEach { report ->
            ReportCatalogueCard(report) { destination = report.destination }
        }
        if (professionalMode) {
            Text("Professional accounting reports", style = MaterialTheme.typography.titleLarge)
            professionalReports.forEach { report ->
                ReportCatalogueCard(report) { destination = report.destination }
            }
        } else {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Professional reports are available", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Switch to Professional Mode from the top bar to access Trial Balance, detailed Profit & Loss and the Day Book.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Text(
            "Report availability note: this catalogue links to reports and registers currently present in the app. Additional V7 reports such as merchant analytics, family allocation analysis, recurring-payment trends and a complete audit-trail report still require dedicated implementations and validation.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ReportCatalogueCard(
    report: ReportLink,
    onClick: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(report.title, style = MaterialTheme.typography.titleMedium)
            Text(report.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
                Text("Open report")
            }
        }
    }
}
