package com.acctnaveen.familyaccounting.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.room.InvalidationTracker
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.acctnaveen.familyaccounting.core.ui.components.FinanceEmptyStateCard
import com.acctnaveen.familyaccounting.core.ui.components.FinanceSectionHeader
import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import com.acctnaveen.familyaccounting.core.ui.components.FinancialMetricCard
import com.acctnaveen.familyaccounting.core.ui.theme.CreditColor
import com.acctnaveen.familyaccounting.core.ui.theme.DebitColor
import com.acctnaveen.familyaccounting.data.repository.FinancialReportRepository
import com.acctnaveen.familyaccounting.data.repository.GeneralLedgerRepository
import com.acctnaveen.familyaccounting.feature.reports.ReportDrillDownDialog
import com.acctnaveen.familyaccounting.feature.reports.ReportDrillDownRequest
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerBalanceCalculator
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerSelector
import com.acctnaveen.familyaccounting.domain.accounting.BankAccountBalanceCalculator
import com.acctnaveen.familyaccounting.domain.accounting.BankIdentityNormalizer
import com.acctnaveen.familyaccounting.domain.accounting.BankBalanceGapAnalyzer
import com.acctnaveen.familyaccounting.domain.accounting.BankGapAnalysis
import com.acctnaveen.familyaccounting.domain.accounting.BankGapAnalysisStatus
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import com.acctnaveen.familyaccounting.domain.accounting.ChartOfAccountsSeeder
import com.acctnaveen.familyaccounting.domain.reporting.MoneyOutflowCalculator
import com.acctnaveen.familyaccounting.domain.reporting.MoneyOutflowReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.delay

private data class DashboardActivity(
    val entryId: String,
    val voucherNumber: String,
    val narration: String,
    val voucherType: String,
    val dateMillis: Long,
    val amountPaise: Long
)

private data class DashboardBankAccount(
    val bankName: String,
    val ledgerId: String?,
    val accountLast4: String,
    val ledgerBalancePaise: Long?,
    val lastSmsBalancePaise: Long?,
    val lastSmsBalanceDate: Long?,
    val smsEstimatedBalancePaise: Long?,
    val smsEstimatedTransactionCount: Int,
    val ledgerLinked: Boolean,
    val comparisonBookBalancePaise: Long?,
    val gapAnalysis: BankGapAnalysis?
)

private data class DashboardData(
    val activeLedgers: Int = 0,
    val totalVouchers: Int = 0,
    val periodIncomePaise: Long = 0L,
    val periodExpensePaise: Long = 0L,
    val totalAssetsPaise: Long = 0L,
    val totalLiabilitiesPaise: Long = 0L,
    val assetRegisterValuePaise: Long = 0L,
    val assetRegisterCount: Int = 0,
    val isBalanceSheetBalanced: Boolean = true,
    val integrityIssueCount: Int = 0,
    val hasTransactionsInSelectedRange: Boolean = false,
    val draftsAwaitingReview: Int = 0,
    val possibleDuplicateDrafts: Int = 0,
    val bankAccounts: List<DashboardBankAccount> = emptyList(),
    val recentActivities: List<DashboardActivity> = emptyList(),
    val moneyOutflowReport: MoneyOutflowReport? = null
) {
    val periodSurplusPaise: Long
        get() = periodIncomePaise - periodExpensePaise

    val netWorthPaise: Long
        get() = totalAssetsPaise - totalLiabilitiesPaise

    val totalBankBalancePaise: Long?
        get() = runCatching {
            bankAccounts.distinctBy { it.ledgerId ?: "${it.bankName}:${it.accountLast4}" }
                .mapNotNull { it.ledgerBalancePaise }
                .fold(0L) { total, balance -> Math.addExact(total, balance) }
        }.getOrNull()
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun DashboardScreen(
    refreshKey: Int = 0,
    onAddTransaction: () -> Unit = {},
    onOpenSmsReview: () -> Unit = {},
    onOpenAccounts: () -> Unit = {},
    onOpenReports: () -> Unit = {},
    onOpenMoneyOutflow: () -> Unit = {}
) {
    val context = LocalContext.current
    var dashboardData by remember { mutableStateOf<DashboardData?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var retryKey by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var drillDownRequest by remember { mutableStateOf<ReportDrillDownRequest?>(null) }
    // Hierarchical Home-tab navigation: head -> sub-head -> account -> vouchers.
    var accountDrill by remember { mutableStateOf<AccountDrillRequest?>(null) }
    var showBalances by remember { mutableStateOf(true) }
    var expandedBankKey by rememberSaveable { mutableStateOf<String?>(null) }
    var dateFilterMode by rememberSaveable { mutableStateOf("TODAY") }
    var selectedFromDateMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedToDateMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var showFromDatePicker by rememberSaveable { mutableStateOf(false) }
    var showToDatePicker by rememberSaveable { mutableStateOf(false) }
    val indiaZone = remember { ZoneId.of("Asia/Kolkata") }
    var currentHour by remember { mutableStateOf(LocalTime.now(indiaZone).hour) }
    var currentIndiaDate by remember { mutableStateOf(LocalDate.now(indiaZone)) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            currentHour = LocalTime.now(indiaZone).hour
            val today = LocalDate.now(indiaZone)
            if (today != currentIndiaDate) currentIndiaDate = today
        }
    }

    LaunchedEffect(refreshKey, retryKey, dateFilterMode, selectedFromDateMillis, selectedToDateMillis, currentIndiaDate) {
        val database = withContext(Dispatchers.IO) {
            DatabaseProvider.getDatabase(context.applicationContext)
        }

        withContext(Dispatchers.IO) {
            ChartOfAccountsSeeder.ensureSeeded(database.ledgerDao())
        }

        // Observe Room table invalidations directly. This API is supported by
        // the Room version used in this project and emits immediately on changes.
        // awaitClose removes the observer when this screen leaves composition.
        callbackFlow {
            val observer = object : InvalidationTracker.Observer(
                "ledgers",
                "vouchers",
                "journal_entries",
                "journal_lines",
                "assets",
                "bank_accounts",
                "draft_transactions"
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
                try {
                    val result = withContext(Dispatchers.IO) {
                        val dateRange = resolveDashboardDateRange(
                            mode = dateFilterMode,
                            today = currentIndiaDate,
                            fromDate = selectedFromDateMillis?.let {
                                Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                            },
                            toDate = selectedToDateMillis?.let {
                                Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                            },
                            zone = indiaZone
                        )
                        val rangeStartMillis = dateRange.startInclusiveMillis
                        val asOfDate = dateRange.endInclusiveMillis

                        val reports = FinancialReportRepository(context.applicationContext)
                            .getReports(rangeStartMillis, asOfDate)

                        val ledgers = database.ledgerDao().getAll()
                        val registeredAssets = database.assetDao().getActive()
                        val ledgerRepository = GeneralLedgerRepository(context.applicationContext)
                        val integrity = ledgerRepository.getValidatedPostedLines(toDateInclusive = asOfDate)
                        // Keep the full validated snapshot for lifetime bank balances and
                        // integrity counts, but fetch recent activity as a bounded entry slice.
                        val recentActivityLines = integrity.validLines.filter {
                            val postingDate = it.postingDate ?: Long.MAX_VALUE
                            postingDate in rangeStartMillis..asOfDate
                        }
                        val postedLines = integrity.validLines
                        val bankAccounts = database.bankAccountDao().getAllForLookup()
                            .filter { it.isActive }
                        // Home's money-utilisation summary is month-to-date and independent
                        // of the Income/Expense card's selected date filter.
                        val outflowToday = LocalDate.now(indiaZone)
                        val outflowStart = outflowToday.withDayOfMonth(1)
                            .atStartOfDay(indiaZone).toInstant().toEpochMilli()
                        val outflowAsOf = System.currentTimeMillis()
                        val outflowSnapshot = if (asOfDate >= outflowAsOf) {
                            integrity
                        } else {
                            ledgerRepository.getValidatedPostedLines(toDateInclusive = outflowAsOf)
                        }
                        val moneyOutflowReport = MoneyOutflowCalculator().calculate(
                            postedLines = outflowSnapshot.validLines,
                            ledgers = ledgers,
                            fromDateInclusive = outflowStart,
                            toDateInclusive = outflowAsOf,
                            linkedBankLedgerIds = bankAccounts.mapNotNull { it.ledgerId }.toSet()
                        )
                        // Only integrity-validated posted lines may drive dashboard
                        // balances, bank comparisons and recent transaction amounts.
                        val journalLines = postedLines.map { line ->
                            com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity(
                                lineId = line.lineId,
                                entryId = line.entryId,
                                ledgerId = line.ledgerId,
                                debitAmountPaise = line.debitAmountPaise,
                                creditAmountPaise = line.creditAmountPaise
                            )
                        }
                        val pendingDrafts = database.draftTransactionDao()
                            .getPendingForReview().first()
                        val allSmsDrafts = database.draftTransactionDao()
                            .getAll().first().filter { it.sourceType == "SMS" }
                        val eligibleBankLedgerIds = BankLedgerSelector.select(
                            ledgers,
                            bankAccounts.mapNotNull { it.ledgerId }.toSet()
                        ).map { it.ledgerId }.toSet()
                        val bankAccountSummaries = bankAccounts.map { account ->
                            val linkedLedger = account.ledgerId?.let { ledgerId ->
                                ledgers.firstOrNull { it.ledgerId == ledgerId }
                            }
                            val validBankLedger = linkedLedger?.takeIf {
                                it.ledgerId in eligibleBankLedgerIds
                            }
                            val currentLedgerBalance = validBankLedger?.let {
                                BankLedgerBalanceCalculator.calculate(it, journalLines)
                            }
                            val estimateBase = BankAccountBalanceCalculator.latestAvailableBase(account, asOfDate)
                            val smsEstimate = BankAccountBalanceCalculator.calculate(
                                estimateBase,
                                allSmsDrafts,
                                asOfDate
                            )
                            val comparisonBookBalance = if (
                                validBankLedger != null &&
                                account.lastSmsBalanceDate != null &&
                                account.lastSmsBalancePaise != null
                            ) {
                                try {
                                    val statementDate = account.lastSmsBalanceDate
                                    postedLines.asSequence()
                                        .filter { line ->
                                            line.ledgerId == validBankLedger.ledgerId &&
                                                (line.postingDate ?: Long.MAX_VALUE) <= statementDate
                                        }
                                        .fold(0L) { total, line ->
                                            Math.addExact(
                                                total,
                                                Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                                            )
                                        }
                                } catch (_: ArithmeticException) {
                                    null
                                }
                            } else null
                            DashboardBankAccount(
                                bankName = account.bankName,
                                ledgerId = validBankLedger?.ledgerId,
                                accountLast4 = account.accountLast4,
                                ledgerBalancePaise = currentLedgerBalance,
                                lastSmsBalancePaise = account.lastSmsBalancePaise.takeIf {
                                    account.lastSmsBalanceDate != null && account.lastSmsBalanceDate <= asOfDate
                                },
                                lastSmsBalanceDate = account.lastSmsBalanceDate?.takeIf { it <= asOfDate },
                                smsEstimatedBalancePaise = smsEstimate.calculatedBalancePaise,
                                smsEstimatedTransactionCount = smsEstimate.includedTransactionCount,
                                ledgerLinked = validBankLedger != null,
                                comparisonBookBalancePaise = comparisonBookBalance,
                                gapAnalysis = if (comparisonBookBalance != null) {
                                    val comparisonAccount = account.copy(
                                        lastSmsBalancePaise = account.lastSmsBalancePaise.takeIf {
                                            account.lastSmsBalanceDate != null && account.lastSmsBalanceDate <= asOfDate
                                        },
                                        lastSmsBalanceDate = account.lastSmsBalanceDate?.takeIf { it <= asOfDate }
                                    )
                                    BankBalanceGapAnalyzer.analyze(comparisonAccount, comparisonBookBalance, pendingDrafts)
                                } else null
                            )
                        }.sortedWith(compareBy<DashboardBankAccount> { it.bankName.lowercase() }.thenBy { it.accountLast4 })
                        val draftsAwaitingReview = pendingDrafts.size
                        val possibleDuplicateDrafts = database.draftTransactionDao()
                            .getByStatus("DUPLICATE").first().size
                        val recentActivities = recentActivityLines
                            .groupBy { it.entryId }
                            .values
                            .mapNotNull { group ->
                                val first = group.firstOrNull() ?: return@mapNotNull null
                                val amount = group.fold(0L) { total, line ->
                                    Math.addExact(total, line.debitAmountPaise)
                                }
                                if (amount <= 0L || first.voucherId.isNullOrBlank()) return@mapNotNull null
                                DashboardActivity(
                                    entryId = first.entryId,
                                    voucherNumber = first.voucherNumber.orEmpty(),
                                    narration = first.voucherNarration.orEmpty(),
                                    voucherType = first.voucherType.orEmpty(),
                                    dateMillis = first.postingDate ?: return@mapNotNull null,
                                    amountPaise = amount
                                )
                            }
                            .sortedByDescending { it.dateMillis }
                            .take(5)

                        DashboardData(
                            activeLedgers = ledgers.count { it.isActive },
                            totalVouchers = postedLines.mapNotNull { it.voucherId }.distinct().size,
                            periodIncomePaise = reports.profitLoss.totalIncomePaise,
                            periodExpensePaise = reports.profitLoss.totalExpensePaise,
                            totalAssetsPaise = reports.balanceSheet.totalAssetsPaise,
                            totalLiabilitiesPaise = reports.balanceSheet.totalLiabilitiesPaise,
                            assetRegisterValuePaise = registeredAssets.fold(0L) { total, asset ->
                                Math.addExact(total, asset.currentValuePaise)
                            },
                            assetRegisterCount = registeredAssets.size,
                            isBalanceSheetBalanced = reports.balanceSheet.isBalanced,
                            integrityIssueCount = integrity.quarantinedEntryIds.size,
                            hasTransactionsInSelectedRange = reports.dayBook.isNotEmpty(),
                            draftsAwaitingReview = draftsAwaitingReview,
                            possibleDuplicateDrafts = possibleDuplicateDrafts,
                            bankAccounts = bankAccountSummaries,
                            recentActivities = recentActivities,
                            moneyOutflowReport = moneyOutflowReport
                        )
                    }
                    dashboardData = result
                    errorMessage = null
                } catch (exception: Exception) {
                    errorMessage = exception.localizedMessage
                        ?: "Unable to load accounting information."
                } finally {
                    isLoading = false
                }
            }
    }

    if (showFromDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedFromDateMillis
                ?: LocalDate.now(indiaZone)
                    .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showFromDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { picked ->
                        selectedFromDateMillis = picked
                        val pickedDate = Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate()
                        val currentTo = selectedToDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        if (currentTo == null || currentTo.isBefore(pickedDate)) selectedToDateMillis = picked
                    }
                    showFromDatePicker = false
                    showToDatePicker = true
                }) { Text("Next: end date") }
            },
            dismissButton = { TextButton(onClick = { showFromDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }

    if (showToDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedToDateMillis ?: selectedFromDateMillis
                ?: LocalDate.now(indiaZone)
                    .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showToDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = pickerState.selectedDateMillis
                    val from = selectedFromDateMillis
                    if (picked != null && (from == null ||
                        !Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate()
                            .isBefore(Instant.ofEpochMilli(from).atZone(ZoneOffset.UTC).toLocalDate()))) {
                        selectedToDateMillis = picked
                        dateFilterMode = "CUSTOM"
                    }
                    showToDatePicker = false
                }) { Text("Apply range") }
            },
            dismissButton = { TextButton(onClick = { showToDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        val data = dashboardData ?: DashboardData()
        val dashboardZone = ZoneId.of("Asia/Kolkata")
        val dateRange = resolveDashboardDateRange(
            mode = dateFilterMode,
            today = LocalDate.now(dashboardZone),
            fromDate = selectedFromDateMillis?.let {
                Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
            },
            toDate = selectedToDateMillis?.let {
                Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
            },
            zone = dashboardZone
        )
        val displayedFrom = dateRange.fromDate
        val displayedTo = dateRange.toDate
        val rangeStartMillis = dateRange.startInclusiveMillis
        val asOfDate = dateRange.endInclusiveMillis
        val dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN"))
        val statusDateLabel = when (dateFilterMode) {
            "UP_TO_TODAY" -> "FY ${displayedFrom.year}-${(displayedFrom.year + 1).toString().takeLast(2)} • Up to ${displayedTo.format(dateFormatter)}"
            "CUSTOM" -> "${displayedFrom.format(dateFormatter)} – ${displayedTo.format(dateFormatter)}"
            else -> "Today • ${displayedTo.format(dateFormatter)}"
        }
        val periodTitle = when (dateFilterMode) {
            "UP_TO_TODAY" -> "Financial year to date"
            "CUSTOM" -> "Selected period"
            else -> "Today's"
        }
        val greeting = when (currentHour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("YOUR FAMILY FINANCES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(greeting, style = MaterialTheme.typography.headlineMedium)
                Text("Financial position • $statusDateLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = { showBalances = !showBalances }) {
                Text(if (showBalances) "Hide amounts" else "Show amounts")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = dateFilterMode == "TODAY", onClick = { dateFilterMode = "TODAY" }, label = { Text("Today") })
            FilterChip(selected = dateFilterMode == "UP_TO_TODAY", onClick = { dateFilterMode = "UP_TO_TODAY" }, label = { Text("Up to today") })
            FilterChip(selected = dateFilterMode == "CUSTOM", onClick = {
                dateFilterMode = "CUSTOM"
                showFromDatePicker = true
            }, label = { Text("From–To") })
        }
        if (dateFilterMode == "CUSTOM") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showFromDatePicker = true }, modifier = Modifier.weight(1f)) {
                    Text("From: ${displayedFrom.format(dateFormatter)}")
                }
                OutlinedButton(onClick = { showToDatePicker = true }, modifier = Modifier.weight(1f)) {
                    Text("To: ${displayedTo.format(dateFormatter)}")
                }
            }
        }

        if (isLoading) {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
                Row(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Preparing your financial picture", style = MaterialTheme.typography.titleMedium)
                        Text("Checking validated posted entries", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else if (errorMessage != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Could not refresh your books", style = MaterialTheme.typography.titleMedium)
                    Text(errorMessage.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = {
                            isLoading = true
                            errorMessage = null
                            retryKey++
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Retry dashboard refresh")
                    }
                }
            }
        } else {
            // A portfolio-style hero replaces the old stack of dashboard metric cards.
            // Opens Assets + Liabilities as heads, so the user picks one before any voucher list.
            Card(
                modifier = Modifier.fillMaxWidth().clickable {
                    accountDrill = AccountDrillRequest(
                        title = "Net worth",
                        rootAccountTypes = setOf("ASSET", "LIABILITY"),
                        toDateInclusive = asOfDate
                    )
                },
                shape = RoundedCornerShape(30.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14263D))
            ) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("TOTAL NET WORTH", style = MaterialTheme.typography.labelMedium, color = Color(0xFFB8C8D9))
                        Text("VIEW POSITION  ↗", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB8D8CE))
                    }
                    Text(
                        if (showBalances) formatRupees(data.netWorthPaise) else "₹ ••••••••",
                        style = MaterialTheme.typography.headlineLarge,
                        color = if (showBalances && data.netWorthPaise < 0L) Color(0xFFFF8A80) else Color.White
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("ASSETS", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB8C8D9))
                            Text(if (showBalances) formatRupees(data.totalAssetsPaise) else "₹ •••••", color = if (showBalances && data.totalAssetsPaise < 0L) Color(0xFFFF8A80) else Color.White, style = MaterialTheme.typography.titleMedium)
                            Text("Normally Debit (Dr) • Credit balance is abnormal", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB8C8D9))
                        }
                        Column(Modifier.weight(1f)) {
                            Text("LIABILITIES", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB8C8D9))
                            Text(if (showBalances) formatRupees(data.totalLiabilitiesPaise) else "₹ •••••", color = if (showBalances && data.totalLiabilitiesPaise < 0L) Color(0xFFFF8A80) else Color.White, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Text("Based on validated posted journal entries", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB8C8D9))
                }
            }

            // Two clear primary tasks, rather than burying actions below the reports.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(
                    modifier = Modifier.weight(1f).clickable(onClick = onAddTransaction),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("＋", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Add transaction", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Payment, receipt or transfer", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Card(
                    modifier = Modifier.weight(1f).clickable(onClick = onOpenSmsReview),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("↳", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text("SMS review", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text("${data.draftsAwaitingReview} waiting for review", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
            }

            // A separate month-to-date utilisation view: expenses are not confused
            // with assets, loans given or liability principal repayments.
            data.moneyOutflowReport?.let { outflow ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Money out this month", style = MaterialTheme.typography.titleLarge)
                            Text("Actual cash and bank utilisation", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = onOpenMoneyOutflow) { Text("View details") }
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenMoneyOutflow),
                        shape = RoundedCornerShape(22.dp)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("TOTAL EXTERNAL OUTFLOW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        if (showBalances) formatRupees(outflow.totalOutflowPaise) else "₹ •••••",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                }
                                Column(horizontalAlignment = androidx.compose.ui.Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Expenses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        if (showBalances) formatRupees(outflow.expenseOutflowPaise) else "₹ •••••",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = DebitColor
                                    )
                                }
                            }
                            androidx.compose.material3.HorizontalDivider()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Non-expense use", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    if (showBalances) formatRupees(outflow.nonExpenseOutflowPaise) else "₹ •••••",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            outflow.categories.take(3).forEach { category ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(category.category.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text(if (showBalances) formatRupees(category.amountPaise) else "₹ •••••", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (outflow.unclassifiedOutflowPaise > 0L) {
                                Text(
                                    "Some outflow needs classification review.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // Cash-flow is presented as one visual story, not three disconnected cards.
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${periodTitle} cash flow", style = MaterialTheme.typography.titleLarge)
                        Text("From posted income and expense ledgers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        when (dateFilterMode) { "UP_TO_TODAY" -> "FY TO DATE"; "CUSTOM" -> "CUSTOM RANGE"; else -> "TODAY" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Card(shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        val totalFlow = (data.periodIncomePaise.coerceAtLeast(0L) + data.periodExpensePaise.coerceAtLeast(0L)).coerceAtLeast(1L)
                        val incomeWeight = (data.periodIncomePaise.coerceAtLeast(0L).toDouble() / totalFlow).toFloat().coerceIn(0.02f, 0.98f)
                        val expenseWeight = 1f - incomeWeight
                        Row(Modifier.fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            androidx.compose.foundation.layout.Box(Modifier.weight(incomeWeight).fillMaxSize().background(CreditColor, RoundedCornerShape(8.dp)))
                            androidx.compose.foundation.layout.Box(Modifier.weight(expenseWeight).fillMaxSize().background(DebitColor, RoundedCornerShape(8.dp)))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f).clickable {
                                accountDrill = AccountDrillRequest(
                                    title = "Income • ${periodTitle}",
                                    rootAccountTypes = setOf("INCOME"),
                                    fromDateInclusive = rangeStartMillis,
                                    toDateInclusive = asOfDate
                                )
                            }) {
                                Text("INCOME", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (showBalances) formatRupees(data.periodIncomePaise) else "₹ •••••", style = MaterialTheme.typography.titleMedium, color = if (showBalances && data.periodIncomePaise < 0L) MaterialTheme.colorScheme.error else CreditColor)
                            }
                            Column(Modifier.weight(1f).clickable {
                                accountDrill = AccountDrillRequest(
                                    title = "Spending • ${periodTitle}",
                                    rootAccountTypes = setOf("EXPENSE"),
                                    fromDateInclusive = rangeStartMillis,
                                    toDateInclusive = asOfDate
                                )
                            }) {
                                Text("SPENT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (showBalances) formatRupees(data.periodExpensePaise) else "₹ •••••", style = MaterialTheme.typography.titleMedium, color = if (showBalances && data.periodExpensePaise < 0L) MaterialTheme.colorScheme.error else DebitColor)
                            }
                        }
                        androidx.compose.material3.HorizontalDivider()
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                accountDrill = AccountDrillRequest(
                                    title = "Income and spending • ${periodTitle}",
                                    rootAccountTypes = setOf("INCOME", "EXPENSE"),
                                    fromDateInclusive = rangeStartMillis,
                                    toDateInclusive = asOfDate
                                )
                            },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("SURPLUS IN PERIOD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (showBalances) formatRupees(data.periodSurplusPaise) else "₹ •••••", style = MaterialTheme.typography.headlineSmall, color = if (showBalances && data.periodSurplusPaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                            }
                            Text(if (data.periodSurplusPaise >= 0L) "You are ahead  →" else "Spending is higher  →", style = MaterialTheme.typography.labelMedium, color = if (data.periodSurplusPaise >= 0L) CreditColor else DebitColor)
                        }
                    }
                }
            }

            // Compact bank overview: keep the headline small and reveal reconciliation
            // evidence only when a specific account is expanded.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Bank accounts", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${data.bankAccounts.size} account(s) • ${data.bankAccounts.count { it.ledgerLinked }} linked",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onOpenAccounts) { Text("Manage") }
                }
                if (data.bankAccounts.isEmpty()) {
                    FinanceEmptyStateCard(
                        title = "No bank accounts linked",
                        description = "Link a bank account to see its book balance and bank SMS comparison.",
                        actionLabel = "Open accounts",
                        onAction = onOpenAccounts
                    )
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Text("Total book balance", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(
                                if (showBalances) data.totalBankBalancePaise?.let(::formatRupees) ?: "Unavailable" else "₹ •••••",
                                style = MaterialTheme.typography.titleLarge,
                                color = if (showBalances && (data.totalBankBalancePaise ?: 0L) < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    data.bankAccounts.forEach { account ->
                        val bankKey = account.ledgerId ?: "${account.bankName}:${account.accountLast4}"
                        val isExpanded = expandedBankKey == bankKey
                        val gapStatus = account.gapAnalysis?.status
                        val statusText = when (gapStatus) {
                            BankGapAnalysisStatus.NO_GAP -> "Matched"
                            BankGapAnalysisStatus.EXACT_PENDING_MATCH -> "Pending item may explain difference"
                            BankGapAnalysisStatus.MULTIPLE_POSSIBLE_MATCHES -> "Multiple possible matches"
                            BankGapAnalysisStatus.NO_PENDING_MATCH -> "Difference needs review"
                            BankGapAnalysisStatus.TOO_MANY_CANDIDATES -> "Manual check needed"
                            else -> if (account.ledgerLinked) "Not reconciled" else "Ledger not linked"
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                expandedBankKey = if (isExpanded) null else bankKey
                            },
                            shape = RoundedCornerShape(14.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(account.bankName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "•••• ${account.accountLast4}  •  ${if (account.ledgerLinked) "Linked" else "Unlinked"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        if (showBalances) account.ledgerBalancePaise?.let(::formatRupees) ?: "Not linked" else "₹ •••••",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (showBalances && (account.ledgerBalancePaise ?: 0L) < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(if (isExpanded) "⌃" else "⌄", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Text("Book balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (gapStatus == BankGapAnalysisStatus.NO_GAP) CreditColor else MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (isExpanded) {
                                    androidx.compose.material3.HorizontalDivider()
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Bank SMS balance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            account.lastSmsBalancePaise?.let { if (showBalances) formatRupees(it) else "₹ •••••" } ?: "Not received",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    account.lastSmsBalanceDate?.let { snapshotTime ->
                                        Text(
                                            "Bank SMS date: ${formatActivityDate(snapshotTime)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    account.comparisonBookBalancePaise?.let { comparisonBook ->
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("Books on SMS date", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(if (showBalances) formatRupees(comparisonBook) else "₹ •••••", style = MaterialTheme.typography.bodySmall)
                                            }
                                            account.lastSmsBalanceDate?.let { snapshotDate ->
                                                Text(
                                                    "Both figures are compared as of ${formatActivityDate(snapshotDate)}. Current Book Balance may be from a later date.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    account.gapAnalysis?.differencePaise?.let { difference ->
                                        val absoluteDifference = if (difference == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(difference)
                                        Text(
                                            when {
                                                difference > 0L -> "Bank was higher than books by ${if (showBalances) formatRupees(absoluteDifference) else "₹ •••••"} on the SMS date"
                                                difference < 0L -> "Bank was lower than books by ${if (showBalances) formatRupees(absoluteDifference) else "₹ •••••"} on the SMS date"
                                                else -> "Bank and books matched on the SMS date"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (difference == 0L) CreditColor else DebitColor
                                        )
                                    }
                                    account.smsEstimatedBalancePaise?.let { estimate ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("SMS activity estimate", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(if (showBalances) formatRupees(estimate) else "₹ •••••", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text(
                                            "Indicative only • based on ${account.smsEstimatedTransactionCount} imported SMS movement(s); not a live bank feed.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (account.ledgerId != null) {
                                        TextButton(
                                            onClick = {
                                                accountDrill = AccountDrillRequest(
                                                    title = "Bank accounts",
                                                    rootAccountTypes = setOf("ASSET"),
                                                    startLedgerId = account.ledgerId,
                                                    toDateInclusive = asOfDate
                                                )
                                            },
                                            modifier = Modifier.align(androidx.compose.ui.Alignment.End)
                                        ) { Text("Open ledger") }
                                    } else {
                                        Text("Link this bank to a ledger from Accounts.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        "Book balance comes from posted vouchers. Bank balance is the last explicit balance received by SMS. SMS activity estimate is indicative, not real-time bank data.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // A single review queue makes exceptions visible before routine activity.
            Card(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenSmsReview),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Action centre", style = MaterialTheme.typography.titleLarge)
                            Text("Items that need your attention", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("OPEN  ↗", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(data.draftsAwaitingReview.toString(), style = MaterialTheme.typography.headlineMedium)
                            Text("Pending drafts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(data.possibleDuplicateDrafts.toString(), style = MaterialTheme.typography.headlineMedium, color = if (data.possibleDuplicateDrafts > 0) DebitColor else MaterialTheme.colorScheme.onSurface)
                            Text("Possible duplicates", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    when {
                        data.possibleDuplicateDrafts > 0 -> Text(
                            "Priority: review ${data.possibleDuplicateDrafts} possible duplicate(s) before posting. Open the review queue to compare matching evidence.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        data.draftsAwaitingReview > 0 -> Text(
                            "Next step: review pending drafts and confirm only the transactions you recognise.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        else -> Text(
                            "No SMS drafts are waiting. Imported SMS never creates a posted voucher without your confirmation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Timeline treatment replaces the previous repeated transaction cards.
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Latest activity", style = MaterialTheme.typography.titleLarge)
                        Text("Recently posted entries", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onOpenReports) { Text("Day book") }
                }
                if (data.recentActivities.isEmpty()) {
                    FinanceEmptyStateCard(
                        title = "No posted activity yet",
                        description = "Your latest posted entries will appear here.",
                        actionLabel = "Add transaction",
                        onAction = onAddTransaction
                    )
                } else {
                    data.recentActivities.forEachIndexed { index, activity ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                drillDownRequest = ReportDrillDownRequest(
                                    title = "${activity.voucherNumber} transaction details",
                                    ledgerIds = emptySet(),
                                    entryIds = setOf(activity.entryId)
                                )
                            }.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                Text(if (activity.voucherType.contains("RECEIPT", true)) "↓" else "↑", style = MaterialTheme.typography.titleLarge, color = if (activity.voucherType.contains("RECEIPT", true)) CreditColor else DebitColor)
                                if (index < data.recentActivities.lastIndex) androidx.compose.foundation.layout.Box(Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outlineVariant))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(activity.narration.ifBlank { activity.voucherType }, style = MaterialTheme.typography.titleSmall)
                                Text("${activity.voucherNumber}  •  ${formatActivityDate(activity.dateMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(if (showBalances) formatRupees(activity.amountPaise) else "₹ •••••", style = MaterialTheme.typography.titleSmall, color = if (showBalances && activity.amountPaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        }
                        if (index < data.recentActivities.lastIndex) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = if (data.isBalanceSheetBalanced && data.integrityIssueCount == 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (data.isBalanceSheetBalanced && data.integrityIssueCount == 0) "BOOKS CHECKED  •  LOOKS GOOD" else "BOOKS NEED ATTENTION", style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            data.integrityIssueCount > 0 -> "${data.integrityIssueCount} invalid or incomplete journal group(s) were excluded. Review Accounting Data Integrity."
                            !data.isBalanceSheetBalanced -> "The Balance Sheet is not balanced. Open reports and investigate the difference."
                            data.hasTransactionsInSelectedRange -> "Figures for the selected date range come from validated posted journal entries. Drafts are excluded."
                            else -> "Your chart of accounts is ready. Add opening balances and post transactions to build your financial picture."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onOpenAccounts, modifier = Modifier.weight(1f)) { Text("Accounts") }
                OutlinedButton(onClick = onOpenReports, modifier = Modifier.weight(1f)) { Text("Financial reports") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Current asset register: ${data.assetRegisterCount} item(s)  •",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    if (showBalances) formatRupees(data.assetRegisterValuePaise) else "₹ •••••",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (showBalances && data.assetRegisterValuePaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }

    accountDrill?.let { request ->
        AccountHierarchyDialog(
            request = request,
            onDismiss = { accountDrill = null },
            onOpenVouchers = { voucherRequest ->
                accountDrill = null
                drillDownRequest = voucherRequest
            }
        )
    }

    drillDownRequest?.let { request ->
        ReportDrillDownDialog(
            request = request,
            onDismiss = { drillDownRequest = null },
            onDataChanged = { drillDownRequest = null }
        )
    }
}

private fun formatActivityDate(value: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN"))
        .withZone(ZoneId.of("Asia/Kolkata"))
        .format(Instant.ofEpochMilli(value))

private fun formatRupees(amountPaise: Long): String {
    val amount = BigDecimal.valueOf(amountPaise, 2)
    return NumberFormat
        .getCurrencyInstance(Locale("en", "IN"))
        .format(amount)
}
