package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import com.acctnaveen.familyaccounting.feature.accounts.LedgerStatementScreen
import com.acctnaveen.familyaccounting.feature.accounts.BankReconciliationScreen
import com.acctnaveen.familyaccounting.feature.accounts.AssetRegisterScreen
import com.acctnaveen.familyaccounting.feature.loans.LoansScreen
import com.acctnaveen.familyaccounting.feature.transactions.VoucherHistoryScreen

private enum class ReportDestination { CATALOGUE, FINANCIAL_STATEMENTS, TRIAL_BALANCE, SPENDING, BUDGETS, FAMILY_SPENDING, MERCHANT_SPENDING, RECURRING_PATTERNS, VOUCHER_REGISTER, LEDGER_STATEMENT, BANK_RECONCILIATION, ASSET_REGISTER, LOAN_REGISTER, EXPENSE_ANALYSIS, CASH_BOOK, BANK_BOOK, LEDGER_BOOK }
private data class ReportLink(val name: String, val category: String, val description: String, val destination: ReportDestination)

private val reportLinks = listOf(
    ReportLink("Profit & Loss", "Financial Statements", "Income, expenses and net surplus or deficit.", ReportDestination.FINANCIAL_STATEMENTS),
    ReportLink("Balance Sheet", "Financial Statements", "Assets, liabilities and accumulated surplus.", ReportDestination.FINANCIAL_STATEMENTS),
    ReportLink("Cash Flow Statement", "Financial Statements", "Cash movement grouped by operating, investing and financing activity.", ReportDestination.FINANCIAL_STATEMENTS),
    ReportLink("Day Book", "Transactions", "Posted vouchers and journal activity for the selected period.", ReportDestination.FINANCIAL_STATEMENTS),
    ReportLink("Ledger Balances", "Accounts", "Closing debit and credit balances for individual ledgers.", ReportDestination.FINANCIAL_STATEMENTS),
    ReportLink("Trial Balance", "Accounts", "Debit and credit balances used to verify the books.", ReportDestination.TRIAL_BALANCE),
    ReportLink("Detailed Ledger Balances", "Accounts", "Ledger-wise balance detail and debit/credit position.", ReportDestination.TRIAL_BALANCE),
    ReportLink("Ledger Book", "Accounts", "Select any ledger to inspect its opening, debit, credit and running balance.", ReportDestination.LEDGER_BOOK),
    ReportLink("Detailed Profit & Loss", "Financial Statements", "Detailed income, expense, ledger and source breakdown with voucher drill-down.", ReportDestination.SPENDING),
    ReportLink("Income & Spending Analysis", "Spending", "Income and expense movement with category drill-down.", ReportDestination.SPENDING),
    ReportLink("Expense Analysis", "Spending", "Date-filtered expense and paid-to-merchant details with Excel export.", ReportDestination.EXPENSE_ANALYSIS),
    ReportLink("Budget vs Actual", "Planning", "Compare budget amounts with recorded spending.", ReportDestination.BUDGETS),
    ReportLink("Family Member Spending", "Family", "Review expenses explicitly allocated to each family member.", ReportDestination.FAMILY_SPENDING),
    ReportLink("Merchant-wise Spending", "Merchants", "Analyse posted SMS expenses by confirmed merchant or payee.", ReportDestination.MERCHANT_SPENDING),
    ReportLink("Recurring Payment Patterns", "Planning", "Identify repeated posted transactions; suggestions never create automatic vouchers.", ReportDestination.RECURRING_PATTERNS),
    ReportLink("Voucher Register", "Activity", "Search posted vouchers and inspect their accounting entries.", ReportDestination.VOUCHER_REGISTER),
    ReportLink("Ledger Statement", "Accounts", "Select a ledger to inspect its opening balance, posted transactions and running balance.", ReportDestination.LEDGER_STATEMENT),
    ReportLink("Cash Book", "Banking", "Review cash transactions with opening and running balances.", ReportDestination.CASH_BOOK),
    ReportLink("Bank Book", "Banking", "Review bank transactions with opening and running balances.", ReportDestination.BANK_BOOK),
    ReportLink("Bank Reconciliation", "Banking", "Compare the selected bank ledger with its statement balance.", ReportDestination.BANK_RECONCILIATION),
    ReportLink("Asset Register", "Assets", "Review personal assets and their recorded current values.", ReportDestination.ASSET_REGISTER),
    ReportLink("Loan Register", "Loans", "Review personal loans, linked ledgers and outstanding balances.", ReportDestination.LOAN_REGISTER)
)

@Composable
fun ReportsHubScreen(refreshKey: Int = 0, professionalMode: Boolean = false) {
    var destination by rememberSaveable { mutableStateOf(ReportDestination.CATALOGUE) }
    var searchText by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var selectedFinancialReport by rememberSaveable { mutableStateOf("All Reports") }
    val categories = listOf("All", "Financial Statements", "Accounts", "Transactions", "Activity", "Banking", "Spending", "Planning", "Family", "Merchants", "Assets", "Loans")
    val visibleReports = reportLinks.filter {
        (selectedCategory == "All" || it.category == selectedCategory) &&
            (searchText.isBlank() || it.name.contains(searchText, true) || it.description.contains(searchText, true))
    }

    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        if (destination == ReportDestination.CATALOGUE) {
            FinanceScreenHero(
                eyebrow = "Insights • Statements • Analysis",
                title = if (professionalMode) "Professional Reports Centre" else "Reports Centre",
                description = if (professionalMode) {
                    "Search financial statements, ledger reports and transaction analysis. All reports remain available in both modes."
                } else {
                    "Explore your financial position, spending and account activity. Open any report to inspect its supporting transactions."
                },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                label = { Text("Search reports") },
                placeholder = { Text("Balance Sheet, Cash Flow, Trial Balance…") },
                singleLine = true
            )
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { category ->
                    FilterChip(selected = selectedCategory == category, onClick = { selectedCategory = category }, label = { Text(category) })
                }
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(visibleReports.size.toString() + " reports listed", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                visibleReports.forEach { report ->
                    Card(Modifier.fillMaxWidth().clickable {
                        if (report.destination == ReportDestination.FINANCIAL_STATEMENTS) {
                            selectedFinancialReport = report.name
                        }
                        destination = report.destination
                    },
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(report.name, style = MaterialTheme.typography.titleMedium)
                            Text(report.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(report.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Open report →", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (visibleReports.isEmpty()) Text("No report matches this search. Try another name or select All.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Some reports are grouped in the Financial Statements screen. Their individual sections and date filters are available there.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { destination = ReportDestination.CATALOGUE }) { Text("← All Reports") }
                Text(
                    when (destination) {
                        ReportDestination.FINANCIAL_STATEMENTS -> if (selectedFinancialReport == "All Reports") "Financial Reports" else selectedFinancialReport
                        ReportDestination.TRIAL_BALANCE -> "Trial Balance"
                        ReportDestination.SPENDING -> "Detailed Profit & Loss"
                        ReportDestination.BUDGETS -> "Budget vs Actual"
                        ReportDestination.FAMILY_SPENDING -> "Family Member Spending"
                        ReportDestination.MERCHANT_SPENDING -> "Merchant-wise Spending"
                        ReportDestination.RECURRING_PATTERNS -> "Recurring Payment Patterns"
                        ReportDestination.VOUCHER_REGISTER -> "Voucher Register"
                        ReportDestination.LEDGER_STATEMENT -> "Ledger Statement"
                        ReportDestination.BANK_RECONCILIATION -> "Bank Reconciliation"
                        ReportDestination.ASSET_REGISTER -> "Asset Register"
                        ReportDestination.LOAN_REGISTER -> "Loan Register"
                        ReportDestination.EXPENSE_ANALYSIS -> "Expense Analysis"
                        ReportDestination.CASH_BOOK -> "Cash Book"
                        ReportDestination.BANK_BOOK -> "Bank Book"
                        ReportDestination.LEDGER_BOOK -> "Ledger Book"
                        ReportDestination.CATALOGUE -> "Reports"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }
            when (destination) {
                ReportDestination.FINANCIAL_STATEMENTS -> ReportsScreen(externalRefreshKey = refreshKey, initialReport = selectedFinancialReport)
                ReportDestination.TRIAL_BALANCE -> DetailedTrialBalanceScreen(externalRefreshKey = refreshKey)
                ReportDestination.SPENDING -> ProfitLossDrilldownScreen(refreshKey = refreshKey)
                ReportDestination.BUDGETS -> BudgetScreen(externalRefreshKey = refreshKey)
                ReportDestination.FAMILY_SPENDING -> FamilySpendingReportScreen(refreshKey = refreshKey)
                ReportDestination.MERCHANT_SPENDING -> MerchantSpendingReportScreen(refreshKey = refreshKey)
                ReportDestination.RECURRING_PATTERNS -> RecurringPatternReportScreen(refreshKey = refreshKey)
                ReportDestination.VOUCHER_REGISTER -> VoucherHistoryScreen(externalRefreshKey = refreshKey)
                ReportDestination.LEDGER_STATEMENT -> LedgerStatementScreen()
                ReportDestination.BANK_RECONCILIATION -> BankReconciliationScreen()
                ReportDestination.ASSET_REGISTER -> AssetRegisterScreen()
                ReportDestination.LOAN_REGISTER -> LoansScreen(externalRefreshKey = refreshKey)
                ReportDestination.EXPENSE_ANALYSIS -> ExpenseAnalysisScreen(refreshKey = refreshKey)
                ReportDestination.CASH_BOOK -> LedgerBookScreen(bookType = "Cash", externalRefreshKey = refreshKey)
                ReportDestination.BANK_BOOK -> LedgerBookScreen(bookType = "Bank", externalRefreshKey = refreshKey)
                ReportDestination.LEDGER_BOOK -> LedgerBookScreen(bookType = "Ledger", externalRefreshKey = refreshKey)
                ReportDestination.CATALOGUE -> Unit
            }
        }
    }
}
