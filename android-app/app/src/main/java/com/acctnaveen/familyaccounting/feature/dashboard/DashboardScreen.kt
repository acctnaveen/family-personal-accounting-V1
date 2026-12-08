package com.acctnaveen.familyaccounting.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.util.Locale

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
    val ledgerLinked: Boolean,
    val comparisonBookBalancePaise: Long?,
    val gapAnalysis: BankGapAnalysis?
)

private data class DashboardData(
    val activeLedgers: Int = 0,
    val totalVouchers: Int = 0,
    val monthlyIncomePaise: Long = 0L,
    val monthlyExpensePaise: Long = 0L,
    val totalAssetsPaise: Long = 0L,
    val totalLiabilitiesPaise: Long = 0L,
    val assetRegisterValuePaise: Long = 0L,
    val assetRegisterCount: Int = 0,
    val isBalanceSheetBalanced: Boolean = true,
    val integrityIssueCount: Int = 0,
    val hasTransactionsThisMonth: Boolean = false,
    val draftsAwaitingReview: Int = 0,
    val possibleDuplicateDrafts: Int = 0,
    val bankAccounts: List<DashboardBankAccount> = emptyList(),
    val recentActivities: List<DashboardActivity> = emptyList(),
    val incomeLedgerIds: Set<String> = emptySet(),
    val expenseLedgerIds: Set<String> = emptySet(),
    val assetLedgerIds: Set<String> = emptySet(),
    val liabilityLedgerIds: Set<String> = emptySet()
) {
    val monthlySurplusPaise: Long
        get() = monthlyIncomePaise - monthlyExpensePaise

    val netWorthPaise: Long
        get() = totalAssetsPaise - totalLiabilitiesPaise
}

@Composable
fun DashboardScreen(
    refreshKey: Int = 0,
    onAddTransaction: () -> Unit = {},
    onOpenSmsReview: () -> Unit = {},
    onOpenAccounts: () -> Unit = {},
    onOpenReports: () -> Unit = {}
) {
    val context = LocalContext.current
    var dashboardData by remember { mutableStateOf<DashboardData?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var drillDownRequest by remember { mutableStateOf<ReportDrillDownRequest?>(null) }
    var showBalances by remember { mutableStateOf(true) }

    LaunchedEffect(refreshKey) {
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
                        val indiaZone = ZoneId.of("Asia/Kolkata")
                        val today = LocalDate.now(indiaZone)
                        val monthStart = today.withDayOfMonth(1)
                            .atStartOfDay(indiaZone)
                            .toInstant()
                            .toEpochMilli()
                        val now = System.currentTimeMillis()

                        val reports = FinancialReportRepository(context.applicationContext)
                            .getReports(monthStart, now)

                        val ledgers = database.ledgerDao().getAll()
                        val registeredAssets = database.assetDao().getActive()
                        val ledgerRepository = GeneralLedgerRepository(context.applicationContext)
                        val integrity = ledgerRepository.getValidatedPostedLines(toDateInclusive = now)
                        // Keep the full validated snapshot for lifetime bank balances and
                        // integrity counts, but fetch recent activity as a bounded entry slice.
                        val recentActivityIntegrity = ledgerRepository.getValidatedRecentPostedLines(5)
                        val postedLines = integrity.validLines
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
                        val bankAccounts = database.bankAccountDao().getAllForLookup()
                            .filter { it.isActive }
                        val pendingDrafts = database.draftTransactionDao()
                            .getPendingForReview().first()
                        val parentLedgerIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
                        val bankAccountSummaries = bankAccounts.map { account ->
                            val linkedLedger = account.ledgerId?.let { ledgerId ->
                                ledgers.firstOrNull { it.ledgerId == ledgerId }
                            }
                            val validBankLedger = linkedLedger?.takeIf {
                                it.isActive &&
                                    it.accountType.equals("ASSET", ignoreCase = true) &&
                                    it.ledgerId !in parentLedgerIds
                            }
                            val currentLedgerBalance = validBankLedger?.let {
                                BankLedgerBalanceCalculator.calculate(it, journalLines)
                            }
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
                                lastSmsBalancePaise = account.lastSmsBalancePaise,
                                lastSmsBalanceDate = account.lastSmsBalanceDate,
                                ledgerLinked = validBankLedger != null,
                                comparisonBookBalancePaise = comparisonBookBalance,
                                gapAnalysis = if (comparisonBookBalance != null) {
                                    BankBalanceGapAnalyzer.analyze(account, comparisonBookBalance, pendingDrafts)
                                } else null
                            )
                        }.sortedWith(compareBy<DashboardBankAccount> { it.bankName.lowercase() }.thenBy { it.accountLast4 })
                        val draftsAwaitingReview = pendingDrafts.size
                        val possibleDuplicateDrafts = database.draftTransactionDao()
                            .getByStatus("DUPLICATE").first().size
                        val recentActivities = recentActivityIntegrity.validLines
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
                            .take(5)

                        DashboardData(
                            activeLedgers = ledgers.count { it.isActive },
                            totalVouchers = postedLines.mapNotNull { it.voucherId }.distinct().size,
                            monthlyIncomePaise = reports.profitLoss.totalIncomePaise,
                            monthlyExpensePaise = reports.profitLoss.totalExpensePaise,
                            totalAssetsPaise = reports.balanceSheet.totalAssetsPaise,
                            totalLiabilitiesPaise = reports.balanceSheet.totalLiabilitiesPaise,
                            assetRegisterValuePaise = registeredAssets.fold(0L) { total, asset ->
                                Math.addExact(total, asset.currentValuePaise)
                            },
                            assetRegisterCount = registeredAssets.size,
                            isBalanceSheetBalanced = reports.balanceSheet.isBalanced,
                            integrityIssueCount = integrity.quarantinedEntryIds.size,
                            hasTransactionsThisMonth = reports.dayBook.isNotEmpty(),
                            draftsAwaitingReview = draftsAwaitingReview,
                            possibleDuplicateDrafts = possibleDuplicateDrafts,
                            bankAccounts = bankAccountSummaries,
                            recentActivities = recentActivities,
                            incomeLedgerIds = ledgers.filter { it.isActive && it.ledgerId !in parentLedgerIds && it.accountType.equals("INCOME", true) }.map { it.ledgerId }.toSet(),
                            expenseLedgerIds = ledgers.filter { it.isActive && it.ledgerId !in parentLedgerIds && it.accountType.equals("EXPENSE", true) }.map { it.ledgerId }.toSet(),
                            assetLedgerIds = ledgers.filter { it.isActive && it.ledgerId !in parentLedgerIds && it.accountType.equals("ASSET", true) }.map { it.ledgerId }.toSet(),
                            liabilityLedgerIds = ledgers.filter { it.isActive && it.ledgerId !in parentLedgerIds && it.accountType.equals("LIABILITY", true) }.map { it.ledgerId }.toSet()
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "FAMILY ACCOUNTING",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text("Your money, at a glance", style = MaterialTheme.typography.headlineSmall)
                Text(
                    LocalDate.now(ZoneId.of("Asia/Kolkata")).format(DateTimeFormatter.ofPattern("EEEE, dd MMMM", Locale("en", "IN"))),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(onClick = { showBalances = !showBalances }) {
                Text(if (showBalances) "Hide" else "Show")
            }
        }

        if (isLoading) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Preparing your dashboard", style = MaterialTheme.typography.titleMedium)
                        Text("Updating balances from posted entries", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else if (errorMessage != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Dashboard could not be refreshed", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                    Text(errorMessage.orEmpty(), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        } else {
            val data = dashboardData ?: DashboardData()
            val monthStart = LocalDate.now(ZoneId.of("Asia/Kolkata"))
                .withDayOfMonth(1)
                .atStartOfDay(ZoneId.of("Asia/Kolkata"))
                .toInstant()
                .toEpochMilli()

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        drillDownRequest = ReportDrillDownRequest(
                            title = "Net worth — asset and liability transactions",
                            ledgerIds = data.assetLedgerIds + data.liabilityLedgerIds
                        )
                    },
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF12243B)),
                elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("TOTAL NET WORTH", color = Color(0xFFB8C9DE), style = MaterialTheme.typography.labelLarge)
                        Text("VIEW LEDGER  ↗", color = Color(0xFF8EDBD1), style = MaterialTheme.typography.labelSmall)
                    }
                    Text(
                        if (showBalances) formatRupees(data.netWorthPaise) else "₹ ••••••",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White
                    )
                    Text("Assets less outstanding liabilities", color = Color(0xFFB8C9DE), style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("ASSETS", color = Color(0xFFB8C9DE), style = MaterialTheme.typography.labelSmall)
                            Text(if (showBalances) formatRupees(data.totalAssetsPaise) else "₹ ••••••", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("LIABILITIES", color = Color(0xFFB8C9DE), style = MaterialTheme.typography.labelSmall)
                            Text(if (showBalances) formatRupees(data.totalLiabilitiesPaise) else "₹ ••••••", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                androidx.compose.material3.Button(
                    onClick = onAddTransaction,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp)
                ) { Text("+ Add transaction") }
                OutlinedButton(
                    onClick = onOpenSmsReview,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp)
                ) { Text("SMS / UPI review") }
            }

            FinanceSectionHeader(
                title = "This month",
                subtitle = "Income and spending from posted transactions"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FinancialMetricCard(
                    title = "Income",
                    value = if (showBalances) formatRupees(data.monthlyIncomePaise) else "₹ ••••••",
                    accent = CreditColor,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        drillDownRequest = ReportDrillDownRequest(
                            "This month's income transactions",
                            data.incomeLedgerIds,
                            fromDateInclusive = monthStart
                        )
                    }
                )
                FinancialMetricCard(
                    title = "Expenses",
                    value = if (showBalances) formatRupees(data.monthlyExpensePaise) else "₹ ••••••",
                    accent = DebitColor,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        drillDownRequest = ReportDrillDownRequest(
                            "This month's expense transactions",
                            data.expenseLedgerIds,
                            fromDateInclusive = monthStart
                        )
                    }
                )
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        drillDownRequest = ReportDrillDownRequest(
                            "This month's income and expense transactions",
                            data.incomeLedgerIds + data.expenseLedgerIds,
                            fromDateInclusive = monthStart
                        )
                    },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(17.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("MONTHLY SURPLUS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text(
                            if (showBalances) formatRupees(data.monthlySurplusPaise) else "₹ ••••••",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Text(if (data.monthlySurplusPaise >= 0L) "Positive" else "Deficit", color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.labelLarge)
                }
            }

            FinanceSectionHeader(
                title = "Your accounts",
                subtitle = "${data.activeLedgers} active ledgers  •  ${data.totalVouchers} posted vouchers"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FinancialMetricCard(
                    title = "Assets",
                    value = if (showBalances) formatRupees(data.totalAssetsPaise) else "₹ ••••••",
                    modifier = Modifier.weight(1f),
                    onClick = { drillDownRequest = ReportDrillDownRequest("Asset transactions", data.assetLedgerIds) }
                )
                FinancialMetricCard(
                    title = "Liabilities",
                    value = if (showBalances) formatRupees(data.totalLiabilitiesPaise) else "₹ ••••••",
                    modifier = Modifier.weight(1f),
                    onClick = { drillDownRequest = ReportDrillDownRequest("Liability transactions", data.liabilityLedgerIds) }
                )
            }

            FinanceSectionHeader(
                title = "Bank accounts",
                subtitle = "Posted book balances and latest bank-reported balances"
            )
            if (data.bankAccounts.isEmpty()) {
                FinanceEmptyStateCard(
                    title = "No bank accounts linked yet",
                    description = "Add a bank ledger in Accounts and link your bank account to see its balance here.",
                    actionLabel = "Manage accounts",
                    onAction = onOpenAccounts
                )
            } else {
                data.bankAccounts.forEach { account ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = account.ledgerId != null) {
                                account.ledgerId?.let { id ->
                                    drillDownRequest = ReportDrillDownRequest(
                                        title = account.bankName + " bank transactions",
                                        ledgerIds = setOf(id)
                                    )
                                }
                            },
                        shape = RoundedCornerShape(20.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(account.bankName, style = MaterialTheme.typography.titleMedium)
                                    Text("Account •••• ${account.accountLast4}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(if (account.ledgerLinked) "LINKED" else "NOT LINKED", style = MaterialTheme.typography.labelSmall, color = if (account.ledgerLinked) CreditColor else DebitColor)
                            }
                            Text(
                                if (showBalances) account.ledgerBalancePaise?.let(::formatRupees) ?: "Book balance unavailable" else "₹ ••••••",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text("Current posted book balance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (account.lastSmsBalancePaise != null) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Latest bank SMS", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(if (showBalances) formatRupees(account.lastSmsBalancePaise) else "₹ ••••••", style = MaterialTheme.typography.bodyMedium)
                                }
                                account.lastSmsBalanceDate?.let { date ->
                                    Text("Bank message: ${formatActivityDate(date)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                Text("No bank balance SMS received yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (account.comparisonBookBalancePaise != null && account.lastSmsBalancePaise != null) {
                                val difference = try {
                                    Math.subtractExact(account.lastSmsBalancePaise, account.comparisonBookBalancePaise)
                                } catch (_: ArithmeticException) { null }
                                Text(
                                    difference?.let { "Date-aligned bank vs books: ${if (showBalances) formatRupees(it) else "₹ ••••••"}" } ?: "Date-aligned comparison unavailable",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (difference == 0L) CreditColor else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                when (account.gapAnalysis?.status) {
                                    BankGapAnalysisStatus.NO_GAP -> Text("Reconciliation: matched at bank message date", style = MaterialTheme.typography.bodySmall, color = CreditColor)
                                    BankGapAnalysisStatus.EXACT_PENDING_MATCH -> Text("Reconciliation: pending SMS drafts may explain the gap — review before posting", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    BankGapAnalysisStatus.MULTIPLE_POSSIBLE_MATCHES -> Text("Reconciliation: multiple possible matches; manual review needed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    BankGapAnalysisStatus.NO_PENDING_MATCH -> Text("Reconciliation: no pending SMS match found", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    BankGapAnalysisStatus.TOO_MANY_CANDIDATES -> Text("Reconciliation: too many candidates; use the bank statement", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
                Text(
                    "Balances are based on validated posted journal entries. Bank SMS values are shown separately and must be compared using the same date.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FinanceSectionHeader(
                title = "Automation inbox",
                subtitle = "Imported messages remain drafts until you review and post them"
            )
            Card(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenSmsReview),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Needs your review", style = MaterialTheme.typography.titleMedium)
                        Text("Check suggested categories, ledgers and possible duplicate messages.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(data.draftsAwaitingReview.toString(), style = MaterialTheme.typography.headlineMedium, color = if (data.draftsAwaitingReview > 0) DebitColor else CreditColor)
                        Text("DRAFTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (data.possibleDuplicateDrafts > 0) {
                Text(
                    "${data.possibleDuplicateDrafts} possible duplicate(s) need attention. Review them before posting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = DebitColor
                )
            }

            FinanceSectionHeader(title = "Recent activity", subtitle = "Your latest posted transactions")
            if (data.recentActivities.isEmpty()) {
                FinanceEmptyStateCard(
                    title = "Your activity will appear here",
                    description = "After you post your first transaction, the latest entries will be listed here.",
                    actionLabel = "Add your first entry",
                    onAction = onAddTransaction
                )
            } else {
                data.recentActivities.forEach { activity ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            drillDownRequest = ReportDrillDownRequest(
                                title = activity.voucherNumber + " transaction details",
                                ledgerIds = emptySet(),
                                entryIds = setOf(activity.entryId)
                            )
                        },
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(15.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(activity.narration.ifBlank { activity.voucherType }, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${activity.voucherNumber}  •  ${formatActivityDate(activity.dateMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                if (showBalances) formatRupees(activity.amountPaise) else "₹ ••••••",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (data.isBalanceSheetBalanced) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (data.isBalanceSheetBalanced) "ACCOUNTING CHECK  •  BALANCED" else "ACCOUNTING CHECK  •  REVIEW NEEDED",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (data.isBalanceSheetBalanced) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        if (data.hasTransactionsThisMonth) {
                            "Dashboard figures use validated posted journal entries. Draft SMS and unposted imports are excluded."
                        } else {
                            "Your chart of accounts is ready. Add opening balances and record transactions to populate your dashboard."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (data.isBalanceSheetBalanced) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
                    )
                    if (data.integrityIssueCount > 0) {
                        Text(
                            "${data.integrityIssueCount} invalid or incomplete journal entry group(s) were excluded. Review Settings → Accounting Data Integrity.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            FinanceSectionHeader(title = "More in your books")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onOpenAccounts, modifier = Modifier.weight(1f)) { Text("Chart of accounts") }
                OutlinedButton(onClick = onOpenReports, modifier = Modifier.weight(1f)) { Text("All reports") }
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Asset register", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${data.assetRegisterCount} recorded item(s)  •  ${if (showBalances) formatRupees(data.assetRegisterValuePaise) else "₹ ••••••"}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Asset-register values are separate from Balance Sheet balances until their related accounting vouchers are posted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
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
