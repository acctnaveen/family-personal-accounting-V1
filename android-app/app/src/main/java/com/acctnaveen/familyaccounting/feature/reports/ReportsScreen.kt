
package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.room.InvalidationTracker
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.FinancialYearEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.withContext
import com.acctnaveen.familyaccounting.data.repository.FinancialReportRepository
import com.acctnaveen.familyaccounting.domain.accounting.CashFlowReport
import com.acctnaveen.familyaccounting.domain.accounting.CashFlowCategory
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReports
import com.acctnaveen.familyaccounting.domain.accounting.FinancialYearCalculator
import com.acctnaveen.familyaccounting.domain.accounting.FinancialYearCloseService
import com.acctnaveen.familyaccounting.domain.accounting.FinancialYearPeriod
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ReportsScreen(externalRefreshKey: Int = 0, initialReport: String? = null) {
    val context = LocalContext.current

    val repository = remember(context) {
        FinancialReportRepository(context.applicationContext)
    }

    var persistedFinancialYears by remember { mutableStateOf<List<FinancialYearEntity>>(emptyList()) }
    var equityLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var selectedCloseYearId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedRetainedLedgerId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCloseConfirmation by rememberSaveable { mutableStateOf(false) }
    var isClosingFinancialYear by rememberSaveable { mutableStateOf(false) }
    var closeResultMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val closeScope = rememberCoroutineScope()
    val closeService = remember(context) { FinancialYearCloseService(context.applicationContext) }
    var reports by remember { mutableStateOf<FinancialReports?>(null) }
    var cashFlowReport by remember { mutableStateOf<CashFlowReport?>(null) }

    var isLoading by remember { mutableStateOf(true) }
    var cashFlowLoading by remember { mutableStateOf(true) }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var cashFlowError by remember { mutableStateOf<String?>(null) }

    var refreshKey by rememberSaveable { mutableStateOf(0) }
    val reportSections = listOf("All Reports", "Profit & Loss", "Trial Balance", "Balance Sheet", "Ledger Balances", "Day Book", "Cash Flow Statement")
    var selectedReport by rememberSaveable(initialReport) { mutableStateOf(initialReport ?: "All Reports") }
    if (selectedReport !in reportSections) selectedReport = "All Reports"

    LaunchedEffect(externalRefreshKey) {
        refreshKey++
    }

    var selectedFromDate by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedToDate by rememberSaveable { mutableStateOf<Long?>(null) }

    var appliedFromDate by rememberSaveable { mutableStateOf<Long?>(null) }
    var appliedToDate by rememberSaveable { mutableStateOf<Long?>(null) }

    var showFromDatePicker by rememberSaveable { mutableStateOf(false) }
    var showToDatePicker by rememberSaveable { mutableStateOf(false) }

    var filterError by rememberSaveable { mutableStateOf<String?>(null) }
    var drillDownRequest by remember { mutableStateOf<ReportDrillDownRequest?>(null) }

    val currentFinancialYear = remember {
        FinancialYearCalculator.forDate(LocalDate.now())
    }

    val previousFinancialYear = remember(currentFinancialYear.startYear) {
        FinancialYearCalculator.forStartYear(
            currentFinancialYear.startYear - 1
        )
    }

    val exportPeriodLabel = remember(appliedFromDate, appliedToDate) {
        if (appliedFromDate == null && appliedToDate == null) {
            "All Dates"
        } else {
            val fromLabel = appliedFromDate?.let { formatSelectedDate(it) }
                ?: "Beginning"
            val toLabel = appliedToDate?.let { formatSelectedDate(it) }
                ?: "Latest"
            "$fromLabel to $toLabel"
        }
    }

    fun applyFinancialYear(period: FinancialYearPeriod) {
        val from = toPickerMillis(period.startDate)
        val to = toPickerMillis(period.endDate)

        selectedFromDate = from
        selectedToDate = to
        appliedFromDate = from
        appliedToDate = to
        filterError = null
    }

    LaunchedEffect(refreshKey, appliedFromDate, appliedToDate) {
        val database = withContext(Dispatchers.IO) {
            DatabaseProvider.getDatabase(context.applicationContext)
        }

        val fromDate = appliedFromDate?.let {
            startOfSelectedDay(it)
        }
        val toDate = appliedToDate?.let {
            endOfSelectedDay(it)
        }

        // Keep reports in sync with posted vouchers and ledger changes.
        // Room notifies this observer after committed database writes.
        callbackFlow {
            val observer = object : InvalidationTracker.Observer(
                "ledgers",
                "vouchers",
                "journal_entries",
                "journal_lines",
                "financial_years"
            ) {
                override fun onInvalidated(tables: Set<String>) {
                    trySend(Unit)
                }
            }
            database.invalidationTracker.addObserver(observer)
            trySend(Unit)
            awaitClose {
                database.invalidationTracker.removeObserver(observer)
            }
        }
            .debounce(300)
            .collectLatest {
                persistedFinancialYears = withContext(Dispatchers.IO) {
                    database.financialYearDao().getAll()
                }
                val allLedgers = withContext(Dispatchers.IO) {
                    database.ledgerDao().getAll()
                }
                equityLedgers = allLedgers.filter { ledger ->
                    ledger.isActive &&
                        ledger.accountType.trim().uppercase() in setOf("EQUITY", "CAPITAL", "OWNER'S EQUITY") &&
                        allLedgers.none { it.parentLedgerId == ledger.ledgerId }
                }
                if (selectedCloseYearId == null ||
                    persistedFinancialYears.none { it.financialYearId == selectedCloseYearId }
                ) {
                    selectedCloseYearId = persistedFinancialYears
                        .lastOrNull { it.status == "OPEN" }?.financialYearId
                }
                isLoading = true
                cashFlowLoading = true
                errorMessage = null
                cashFlowError = null

                try {
                    reports = withContext(Dispatchers.IO) {
                        repository.getReports(
                            fromDateInclusive = fromDate,
                            toDateInclusive = toDate
                        )
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    errorMessage = exception.message
                        ?: "Unable to load financial reports."
                } finally {
                    isLoading = false
                }

                try {
                    cashFlowReport = withContext(Dispatchers.IO) {
                        repository.getCashFlowReport(
                            fromDateInclusive = fromDate,
                            toDateInclusive = toDate
                        )
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    cashFlowReport = null
                    cashFlowError = exception.message
                        ?: "Unable to calculate Cash Flow Statement."
                } finally {
                    cashFlowLoading = false
                }
            }
    }

    if (showFromDatePicker) {
        ReportDatePickerDialog(
            title = "Select start date",
            initialDate = selectedFromDate,
            onDismiss = { showFromDatePicker = false },
            onDateSelected = {
                selectedFromDate = it
                showFromDatePicker = false
            }
        )
    }

    if (showToDatePicker) {
        ReportDatePickerDialog(
            title = "Select end date",
            initialDate = selectedToDate,
            onDismiss = { showToDatePicker = false },
            onDateSelected = {
                selectedToDate = it
                showToDatePicker = false
            }
        )
    }

    if (showCloseConfirmation) {
        val year = persistedFinancialYears.firstOrNull {
            it.financialYearId == selectedCloseYearId
        }
        val retainedLedger = equityLedgers.firstOrNull {
            it.ledgerId == selectedRetainedLedgerId
        }
        AlertDialog(
            onDismissRequest = { showCloseConfirmation = false },
            title = { Text("Close ${year?.label ?: "financial year"}?") },
            text = {
                Text(
                    "This will validate the posted General Ledger, close income and expense balances to ${retainedLedger?.ledgerName ?: "the selected Equity ledger"}, mark the year read-only, and create the next year's opening balances. This action cannot be undone from the app."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isClosingFinancialYear,
                    onClick = {
                        val yearId = year?.financialYearId
                        val ledgerId = retainedLedger?.ledgerId
                        if (yearId != null && ledgerId != null) {
                            showCloseConfirmation = false
                            closeScope.launch {
                                isClosingFinancialYear = true
                                closeResultMessage = null
                                val result = closeService.closeFinancialYear(yearId, ledgerId)
                                closeResultMessage = result.message
                                isClosingFinancialYear = false
                                refreshKey++
                            }
                        }
                    }
                ) { Text("Confirm Close") }
            },
            dismissButton = {
                TextButton(onClick = { showCloseConfirmation = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = if (selectedReport == "All Reports") "Financial Reports" else selectedReport,
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "View your accounting reports for any date range.",
            style = MaterialTheme.typography.bodyMedium
        )

        reports?.integrityIssues?.takeIf { it.isNotEmpty() }?.let { issues ->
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
                    issues.take(5).forEach { issue ->
                        Text(
                            issue.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (issues.size > 5) {
                        Text(
                            "${issues.size - 5} additional issues require review.",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        ReportSection(title = "Report Period") {
            Text(
                text = "Indian Financial Year",
                style = MaterialTheme.typography.titleMedium
            )

            Button(
                onClick = {
                    applyFinancialYear(currentFinancialYear)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Current FY ${currentFinancialYear.label}")
            }

            OutlinedButton(
                onClick = {
                    applyFinancialYear(previousFinancialYear)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Previous FY ${previousFinancialYear.label}")
            }

            if (persistedFinancialYears.isNotEmpty()) {
                Text(
                    text = "Saved financial years",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    persistedFinancialYears.forEach { year ->
                        val yearStart = Instant.ofEpochMilli(year.startDate)
                            .atZone(ZoneId.systemDefault()).toLocalDate()
                        val yearEnd = Instant.ofEpochMilli(year.endDate)
                            .atZone(ZoneId.systemDefault()).toLocalDate()
                        val startPickerDate = toPickerMillis(yearStart)
                        val endPickerDate = toPickerMillis(yearEnd)
                        FilterChip(
                            selected = appliedFromDate == startPickerDate &&
                                appliedToDate == endPickerDate,
                            onClick = {
                                selectedFromDate = startPickerDate
                                selectedToDate = endPickerDate
                                appliedFromDate = startPickerDate
                                appliedToDate = endPickerDate
                                filterError = null
                            },
                            label = {
                                Text("${year.label} · ${year.status.lowercase()}")
                            }
                        )
                    }
                }
            }

            Text(
                text = "Or select a custom date range:",
                style = MaterialTheme.typography.bodyMedium
            )

            OutlinedButton(
                onClick = { showFromDatePicker = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "From: ${
                        selectedFromDate?.let {
                            formatSelectedDate(it)
                        } ?: "All dates"
                    }"
                )
            }

            OutlinedButton(
                onClick = { showToDatePicker = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "To: ${
                        selectedToDate?.let {
                            formatSelectedDate(it)
                        } ?: "All dates"
                    }"
                )
            }

            if (filterError != null) {
                Text(
                    text = filterError.orEmpty(),
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (
                            selectedFromDate != null &&
                            selectedToDate != null &&
                            selectedFromDate!! > selectedToDate!!
                        ) {
                            filterError =
                                "Start date cannot be after end date."
                        } else {
                            filterError = null
                            appliedFromDate = selectedFromDate
                            appliedToDate = selectedToDate
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Apply")
                }

                OutlinedButton(
                    onClick = {
                        selectedFromDate = null
                        selectedToDate = null
                        appliedFromDate = null
                        appliedToDate = null
                        filterError = null
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear")
                }
            }

            Text(
                text = "All financial-year dates use the Indian " +
                    "1 April to 31 March accounting period.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        ReportSection(title = "Year-End Closing & Carry-Forward") {
            Text(
                "Close a reconciled financial year to transfer its net result to Equity/Capital and create the next year's balance-sheet opening entry.",
                style = MaterialTheme.typography.bodySmall
            )
            if (persistedFinancialYears.isEmpty()) {
                Text("A financial year will appear here after the first voucher is posted.")
            } else {
                Text("Financial year to close", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    persistedFinancialYears.forEach { year ->
                        FilterChip(
                            selected = selectedCloseYearId == year.financialYearId,
                            onClick = {
                                selectedCloseYearId = year.financialYearId
                                closeResultMessage = null
                            },
                            label = { Text("${year.label} · ${year.status.lowercase()}") }
                        )
                    }
                }
                Text("Transfer current-year result to", style = MaterialTheme.typography.titleSmall)
                if (equityLedgers.isEmpty()) {
                    Text(
                        "No active posting Equity/Capital ledger is available. Create one in Accounts before closing.",
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        equityLedgers.forEach { ledger ->
                            FilterChip(
                                selected = selectedRetainedLedgerId == ledger.ledgerId,
                                onClick = {
                                    selectedRetainedLedgerId = ledger.ledgerId
                                    closeResultMessage = null
                                },
                                label = { Text(ledger.ledgerName) }
                            )
                        }
                    }
                }
                val selectedCloseYear = persistedFinancialYears.firstOrNull {
                    it.financialYearId == selectedCloseYearId
                }
                Button(
                    onClick = { showCloseConfirmation = true },
                    enabled = selectedCloseYear?.status == "OPEN" &&
                        selectedRetainedLedgerId != null &&
                        equityLedgers.any { it.ledgerId == selectedRetainedLedgerId } &&
                        !isClosingFinancialYear,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isClosingFinancialYear) "Closing financial year…" else "Review & Close Financial Year")
                }
                closeResultMessage?.let { message ->
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (message.startsWith("Financial year", true) ||
                            message.contains("already closed", true)
                        ) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        ReportSection(title = "Choose Report") {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                reportSections.forEach { reportName ->
                    FilterChip(
                        selected = selectedReport == reportName,
                        onClick = { selectedReport = reportName },
                        label = { Text(reportName) }
                    )
                }
            }
        }

        if (isLoading) {
            CircularProgressIndicator()
            Text("Loading financial reports...")
        } else if (errorMessage != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Unable to load reports",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(errorMessage.orEmpty())
                    Button(onClick = { refreshKey++ }) {
                        Text("Retry")
                    }
                }
            }
        } else {
            val data = reports

            if (data == null) {
                Text("No report data available.")
            } else {
                ReportSection(title = "Profit & Loss", visible = selectedReport == "All Reports" || selectedReport == "Profit & Loss") {
                    Text(
                        "Refunds and reversals reduce the same income or expense ledger; signed contra balances remain in their original category.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    ReportValue(
                        "Total Income",
                        formatAmount(data.profitLoss.totalIncomePaise),
                        onClick = { drillDownRequest = ReportDrillDownRequest("Income transactions", data.ledgerRows.filter {
                            val type = it.accountType.trim().uppercase()
                            (type in setOf("INCOME", "REVENUE", "SALES") && it.totalCreditPaise > it.totalDebitPaise) ||
                                (type in setOf("EXPENSE", "EXPENSES", "COST") && it.totalCreditPaise > it.totalDebitPaise)
                        }.map { it.ledgerId }.toSet(), appliedFromDate?.let(::startOfSelectedDay), appliedToDate?.let(::endOfSelectedDay)) }
                    )
                    ReportValue(
                        "Total Expenses",
                        formatAmount(data.profitLoss.totalExpensePaise),
                        onClick = { drillDownRequest = ReportDrillDownRequest("Expense transactions", data.ledgerRows.filter {
                            val type = it.accountType.trim().uppercase()
                            (type in setOf("EXPENSE", "EXPENSES", "COST") && it.totalDebitPaise > it.totalCreditPaise) ||
                                (type in setOf("INCOME", "REVENUE", "SALES") && it.totalDebitPaise > it.totalCreditPaise)
                        }.map { it.ledgerId }.toSet(), appliedFromDate?.let(::startOfSelectedDay), appliedToDate?.let(::endOfSelectedDay)) }
                    )
                    ReportValue(
                        "Net Profit / Loss",
                        formatAmount(data.profitLoss.netProfitPaise),
                        onClick = { drillDownRequest = ReportDrillDownRequest("Profit and loss transactions", data.ledgerRows.filter { it.accountType.uppercase() in setOf("INCOME", "REVENUE", "SALES", "EXPENSE", "EXPENSES", "COST") }.map { it.ledgerId }.toSet(), appliedFromDate?.let(::startOfSelectedDay), appliedToDate?.let(::endOfSelectedDay)) }
                    )
                }

                ReportSection(title = "Trial Balance", visible = selectedReport == "All Reports" || selectedReport == "Trial Balance") {
                    ReportValue(
                        "Total Debit",
                        formatAmount(data.trialBalance.totalDebitPaise),
                        onClick = { drillDownRequest = ReportDrillDownRequest("Trial balance debit transactions", data.ledgerRows.filter { it.closingDebitPaise > 0L }.map { it.ledgerId }.toSet(), toDateInclusive = appliedToDate?.let(::endOfSelectedDay)) }
                    )
                    ReportValue(
                        "Total Credit",
                        formatAmount(data.trialBalance.totalCreditPaise),
                        onClick = { drillDownRequest = ReportDrillDownRequest("Trial balance credit transactions", data.ledgerRows.filter { it.closingCreditPaise > 0L }.map { it.ledgerId }.toSet(), toDateInclusive = appliedToDate?.let(::endOfSelectedDay)) }
                    )
                    ReportValue(
                        "Difference",
                        formatAmount(
                            data.trialBalance.totalDebitPaise -
                                data.trialBalance.totalCreditPaise
                        ),
                        onClick = { drillDownRequest = ReportDrillDownRequest("Trial balance transactions", data.ledgerRows.map { it.ledgerId }.toSet(), toDateInclusive = appliedToDate?.let(::endOfSelectedDay)) }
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

                ReportSection(title = "Balance Sheet", visible = selectedReport == "All Reports" || selectedReport == "Balance Sheet") {
                    Text(
                        "Abnormal credit balances in asset ledgers are included under liabilities; abnormal debit balances in liability ledgers are included under assets.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    ReportValue(
                        "Total Assets",
                        formatAmount(data.balanceSheet.totalAssetsPaise),
                        onClick = { drillDownRequest = ReportDrillDownRequest("Asset transactions", data.ledgerRows.filter {
                            val type = it.accountType.trim().uppercase()
                            (type in setOf("ASSET", "ASSETS") && it.totalDebitPaise >= it.totalCreditPaise) ||
                                (type in setOf("LIABILITY", "LIABILITIES") && it.totalDebitPaise > it.totalCreditPaise)
                        }.map { it.ledgerId }.toSet(), toDateInclusive = appliedToDate?.let(::endOfSelectedDay)) }
                    )
                    ReportValue(
                        "Total Liabilities",
                        formatAmount(data.balanceSheet.totalLiabilitiesPaise),
                        onClick = { drillDownRequest = ReportDrillDownRequest("Liability transactions", data.ledgerRows.filter {
                            val type = it.accountType.trim().uppercase()
                            (type in setOf("LIABILITY", "LIABILITIES") && it.totalCreditPaise >= it.totalDebitPaise) ||
                                (type in setOf("ASSET", "ASSETS") && it.totalCreditPaise > it.totalDebitPaise)
                        }.map { it.ledgerId }.toSet(), toDateInclusive = appliedToDate?.let(::endOfSelectedDay)) }
                    )
                    ReportValue(
                        "Owner's Equity",
                        formatAmount(data.balanceSheet.totalEquityPaise),
                        onClick = { drillDownRequest = ReportDrillDownRequest("Equity transactions", data.ledgerRows.filter { it.accountType.uppercase() in setOf("EQUITY", "CAPITAL", "OWNER'S EQUITY") }.map { it.ledgerId }.toSet(), toDateInclusive = appliedToDate?.let(::endOfSelectedDay)) }
                    )
                    ReportValue(
                        "Accumulated Profit / Loss",
                        formatAmount(data.balanceSheet.accumulatedProfitPaise),
                        onClick = { drillDownRequest = ReportDrillDownRequest("Accumulated profit and loss transactions", data.ledgerRows.filter { it.accountType.uppercase() in setOf("INCOME", "REVENUE", "SALES", "EXPENSE", "EXPENSES", "COST") }.map { it.ledgerId }.toSet(), toDateInclusive = appliedToDate?.let(::endOfSelectedDay)) }
                    )
                    ReportValue(
                        "Total Liabilities + Equity",
                        formatAmount(
                            data.balanceSheet.totalLiabilitiesAndEquityPaise
                        ),
                        onClick = { drillDownRequest = ReportDrillDownRequest("Liabilities and equity transactions", data.ledgerRows.filter { it.accountType.uppercase() in setOf("LIABILITY", "LIABILITIES", "EQUITY", "CAPITAL", "OWNER'S EQUITY", "INCOME", "REVENUE", "SALES", "EXPENSE", "EXPENSES", "COST") }.map { it.ledgerId }.toSet(), toDateInclusive = appliedToDate?.let(::endOfSelectedDay)) }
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

                ReportSection(title = "Ledger Balances", visible = selectedReport == "All Reports" || selectedReport == "Ledger Balances") {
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
                                    formatAmount(ledger.closingDebitPaise),
                                    onClick = { drillDownRequest = ReportDrillDownRequest(ledger.ledgerName + " debit transactions", setOf(ledger.ledgerId), toDateInclusive = appliedToDate?.let(::endOfSelectedDay)) }
                                )
                                ReportValue(
                                    "Credit Balance",
                                    formatAmount(ledger.closingCreditPaise),
                                    onClick = { drillDownRequest = ReportDrillDownRequest(ledger.ledgerName + " credit transactions", setOf(ledger.ledgerId), toDateInclusive = appliedToDate?.let(::endOfSelectedDay)) }
                                )
                            }
                        }
                    }
                }

                ReportSection(title = "Day Book", visible = selectedReport == "All Reports" || selectedReport == "Day Book") {
                    Text(
                        "Posted journal lines in date order. Running balances are shown only in individual Ledger Statements.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (data.dayBook.isEmpty()) {
                        Text("No posted transactions found.")
                    } else {
                        data.dayBook.forEach { line ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        formatTimestamp(line.postingDate),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Text(
                                        "${line.voucherNumber} • ${line.voucherType}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                Text(line.ledgerName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Particulars: ${line.particulars}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (line.narration.isNotBlank()) {
                                    Text(line.narration, style = MaterialTheme.typography.bodySmall)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Dr: ${formatAmount(line.debitAmountPaise)}")
                                    Text("Cr: ${formatAmount(line.creditAmountPaise)}")
                                }
                                TextButton(
                                    onClick = {
                                        drillDownRequest = ReportDrillDownRequest(
                                            line.voucherNumber + " transaction details",
                                            emptySet(),
                                            appliedFromDate?.let(::startOfSelectedDay),
                                            appliedToDate?.let(::endOfSelectedDay),
                                            setOf(line.entryId)
                                        )
                                    }
                                ) {
                                    Text("View voucher")
                                }
                            }
                        }
                    }
                }

                ReportSection(title = "Cash Flow Statement", visible = selectedReport == "All Reports" || selectedReport == "Cash Flow Statement") {
                    Text(
                        text = "Cash and bank movements for the selected period.",
                        style = MaterialTheme.typography.bodySmall
                    )

                    if (cashFlowLoading) {
                        CircularProgressIndicator()
                        Text("Calculating Cash Flow...")
                    } else if (cashFlowError != null) {
                        Text(
                            text = "Cash Flow is unavailable.",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = cashFlowError.orEmpty(),
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "Create an active Asset ledger with a " +
                                "recognizable Cash or Bank name, then refresh.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(
                            onClick = { refreshKey++ },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Retry Cash Flow")
                        }
                    } else {
                        val cashFlow = cashFlowReport
                        fun openCashFlowDetails(label: String, entryIds: Set<String>, includePriorEntries: Boolean = false) {
                            drillDownRequest = ReportDrillDownRequest(
                                title = "$label — contributing cash flow transactions",
                                ledgerIds = emptySet(),
                                entryIds = entryIds,
                                fromDateInclusive = if (includePriorEntries) null else appliedFromDate?.let(::startOfSelectedDay),
                                toDateInclusive = appliedToDate?.let(::endOfSelectedDay),
                                helperText = "These are the journal entries used to calculate this cash flow figure or balance. Open each voucher to see its full debit and credit lines."
                            )
                        }

                        if (cashFlow == null) {
                            Text("No Cash Flow data available.")
                        } else {
                            ReportValue(
                                "Cash / Bank Ledgers",
                                cashFlow.cashLedgerCount.toString()
                            )
                            ReportValue(
                                "Opening Cash Balance",
                                formatAmount(cashFlow.openingCashBalancePaise),
                                onClick = { openCashFlowDetails("Opening cash balance", cashFlow.openingBalanceEntryIds, includePriorEntries = true) }
                            )

                            CashFlowCategorySection(
                                title = "Operating Activities",
                                inflow = cashFlow.operating.totalInflowPaise,
                                outflow = cashFlow.operating.totalOutflowPaise,
                                net = cashFlow.operating.netFlowPaise,
                                onValueClick = { openCashFlowDetails("Operating activities", cashFlow.entryIdsByCategory[CashFlowCategory.OPERATING].orEmpty()) }
                            )
                            CashFlowCategorySection(
                                title = "Investing Activities",
                                inflow = cashFlow.investing.totalInflowPaise,
                                outflow = cashFlow.investing.totalOutflowPaise,
                                net = cashFlow.investing.netFlowPaise,
                                onValueClick = { openCashFlowDetails("Investing activities", cashFlow.entryIdsByCategory[CashFlowCategory.INVESTING].orEmpty()) }
                            )
                            CashFlowCategorySection(
                                title = "Financing Activities",
                                inflow = cashFlow.financing.totalInflowPaise,
                                outflow = cashFlow.financing.totalOutflowPaise,
                                net = cashFlow.financing.netFlowPaise,
                                onValueClick = { openCashFlowDetails("Financing activities", cashFlow.entryIdsByCategory[CashFlowCategory.FINANCING].orEmpty()) }
                            )
                            CashFlowCategorySection(
                                title = "Unclassified Activities",
                                inflow = cashFlow.unclassified.totalInflowPaise,
                                outflow = cashFlow.unclassified.totalOutflowPaise,
                                net = cashFlow.unclassified.netFlowPaise,
                                onValueClick = { openCashFlowDetails("Unclassified activities", cashFlow.entryIdsByCategory[CashFlowCategory.UNCLASSIFIED].orEmpty()) }
                            )

                            ReportValue(
                                "Total Inflow",
                                formatAmount(cashFlow.totalInflowPaise),
                                onClick = { openCashFlowDetails("Total Inflow", cashFlow.inflowEntryIds) }
                            )
                            ReportValue(
                                "Total Outflow",
                                formatAmount(cashFlow.totalOutflowPaise),
                                onClick = { openCashFlowDetails("Total Outflow", cashFlow.outflowEntryIds) }
                            )
                            ReportValue(
                                "Net Cash Movement",
                                formatAmount(cashFlow.netCashMovementPaise),
                                onClick = { openCashFlowDetails("Net Cash Movement", cashFlow.inflowEntryIds + cashFlow.outflowEntryIds) }
                            )
                            ReportValue(
                                "Closing Cash Balance",
                                formatAmount(cashFlow.closingCashBalancePaise),
                                onClick = { openCashFlowDetails("Closing Cash Balance", cashFlow.closingBalanceEntryIds, includePriorEntries = true) }
                            )

                            Text(
                                text = if (cashFlow.isReconciled) {
                                    "Reconciliation: Balanced"
                                } else {
                                    "Reconciliation: Not Balanced"
                                },
                                color = if (cashFlow.isReconciled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                style = MaterialTheme.typography.titleSmall
                            )

                            Text(
                                text = "Classification currently uses " +
                                    "account types and ledger-name rules. " +
                                    "Unclassified amounts should be reviewed.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                ReportExportActions(
                    reports = data,
                    cashFlow = cashFlowReport,
                    periodLabel = exportPeriodLabel,
                    isBusy = cashFlowLoading
                )

                Button(
                    onClick = { refreshKey++ },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Refresh Reports")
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
}

@Composable
private fun CashFlowCategorySection(
    title: String,
    inflow: Long,
    outflow: Long,
    net: Long,
    onValueClick: (() -> Unit)? = null
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall
            )
            ReportValue("Inflow", formatAmount(inflow), onClick = onValueClick)
            ReportValue("Outflow", formatAmount(outflow), onClick = onValueClick)
            ReportValue("Net Movement", formatAmount(net), onClick = onValueClick)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportDatePickerDialog(
    title: String,
    initialDate: Long?,
    onDismiss: () -> Unit,
    onDateSelected: (Long) -> Unit
) {
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDate
            ?: System.currentTimeMillis()
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    pickerState.selectedDateMillis?.let {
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
        Column {
            Text(
                text = title,
                modifier = Modifier.padding(
                    start = 24.dp,
                    top = 16.dp
                ),
                style = MaterialTheme.typography.titleMedium
            )
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun ReportSection(
    title: String,
    visible: Boolean = true,
    content: @Composable () -> Unit
) {
    if (visible) {
        Card(modifier = Modifier.fillMaxWidth()) {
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
}

@Composable
private fun ReportValue(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null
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
            modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

private fun toPickerMillis(date: LocalDate): Long {
    return date.atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
}

private fun startOfSelectedDay(pickerDateMillis: Long): Long {
    val date = Instant.ofEpochMilli(pickerDateMillis)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()

    return date.atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
}

private fun endOfSelectedDay(pickerDateMillis: Long): Long {
    val date = Instant.ofEpochMilli(pickerDateMillis)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()

    return date.plusDays(1)
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli() - 1L
}

private fun formatSelectedDate(pickerDateMillis: Long): String {
    val date = Instant.ofEpochMilli(pickerDateMillis)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()

    return date.format(
        DateTimeFormatter.ofPattern(
            "dd MMM yyyy",
            Locale("en", "IN")
        )
    )
}

private fun formatTimestamp(timestamp: Long): String {
    return runCatching {
        Instant.ofEpochMilli(timestamp)
            .atZone(ZoneId.systemDefault())
            .format(
                DateTimeFormatter.ofPattern(
                    "dd MMM yyyy",
                    Locale("en", "IN")
                )
            )
    }.getOrDefault("-")
}

private fun formatAmount(paise: Long): String {
    val formatter = NumberFormat.getCurrencyInstance(
        Locale("en", "IN")
    )
    return formatter.format(paise / 100.0)
}
