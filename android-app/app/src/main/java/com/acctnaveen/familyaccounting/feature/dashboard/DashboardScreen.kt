package com.acctnaveen.familyaccounting.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.room.InvalidationTracker
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.core.ui.theme.CreditColor
import com.acctnaveen.familyaccounting.core.ui.theme.DebitColor
import com.acctnaveen.familyaccounting.data.repository.FinancialReportRepository
import com.acctnaveen.familyaccounting.feature.reports.ReportDrillDownDialog
import com.acctnaveen.familyaccounting.feature.reports.ReportDrillDownRequest
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerBalanceCalculator
import com.acctnaveen.familyaccounting.domain.accounting.BankBalanceGapAnalyzer
import com.acctnaveen.familyaccounting.domain.accounting.BankGapAnalysis
import com.acctnaveen.familyaccounting.domain.accounting.BankGapAnalysisStatus
import com.acctnaveen.familyaccounting.domain.accounting.BankReconciliationCalculator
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
                        val today = LocalDate.now()
                        val monthStart = today.withDayOfMonth(1)
                            .atStartOfDay(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                        val now = System.currentTimeMillis()

                        val reports = FinancialReportRepository(context.applicationContext)
                            .getReports(monthStart, now)

                        val ledgers = database.ledgerDao().getAll()
                        val vouchers = database.voucherDao().getAll()
                        val registeredAssets = database.assetDao().getActive()
                        val entries = database.journalEntryDao().getAll()
                        val journalLines = database.journalLineDao().getAll()
                        val bankAccounts = database.bankAccountDao().getAllForLookup()
                            .filter { it.isActive }
                        val pendingDrafts = database.draftTransactionDao()
                            .getPendingForReview().first()
                        val parentLedgerIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
                        val vouchersByIdForReconciliation = vouchers.associateBy { it.voucherId }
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
                                    val bankEntryIds = journalLines.asSequence()
                                        .filter { it.ledgerId == validBankLedger.ledgerId }
                                        .map { it.entryId }
                                        .toSet()
                                    val bankEntries = entries.filter { entry ->
                                        entry.entryId in bankEntryIds &&
                                            (entry.postingDate <= statementDate ||
                                                vouchersByIdForReconciliation[entry.voucherId]?.voucherType.equals("OPENING_BALANCE", true))
                                    }
                                    val relevantEntryIds = bankEntries.map { it.entryId }.toSet()
                                    val relevantVoucherIds = bankEntries.map { it.voucherId }.toSet()
                                    BankReconciliationCalculator().calculate(
                                        ledger = validBankLedger,
                                        vouchers = relevantVoucherIds.mapNotNull(vouchersByIdForReconciliation::get),
                                        entries = bankEntries,
                                        lines = journalLines.filter { it.entryId in relevantEntryIds },
                                        statementDate = statementDate,
                                        statementBalancePaise = account.lastSmsBalancePaise
                                    ).bookBalancePaise
                                } catch (_: Exception) {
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
                        val vouchersById = vouchers.associateBy { it.voucherId }
                        // Aggregate once instead of filtering every journal line for every entry.
                        // This keeps dashboard refresh work linear as transaction history grows.
                        val debitTotalByEntryId = journalLines
                            .groupingBy { it.entryId }
                            .fold(0L) { total, line ->
                                Math.addExact(total, line.debitAmountPaise)
                            }
                        val recentActivities = entries
                            .asSequence()
                            .sortedByDescending { it.postingDate }
                            .mapNotNull { entry ->
                                val voucher = vouchersById[entry.voucherId] ?: return@mapNotNull null
                                val amount = debitTotalByEntryId[entry.entryId] ?: 0L
                                if (amount <= 0L) return@mapNotNull null
                                DashboardActivity(
                                    entryId = entry.entryId,
                                    voucherNumber = voucher.voucherNumber,
                                    narration = voucher.narration,
                                    voucherType = voucher.voucherType,
                                    dateMillis = entry.postingDate,
                                    amountPaise = amount
                                )
                            }
                            .take(5)
                            .toList()

                        DashboardData(
                            activeLedgers = ledgers.count { it.isActive },
                            totalVouchers = vouchers.size,
                            monthlyIncomePaise = reports.profitLoss.totalIncomePaise,
                            monthlyExpensePaise = reports.profitLoss.totalExpensePaise,
                            totalAssetsPaise = reports.balanceSheet.totalAssetsPaise,
                            totalLiabilitiesPaise = reports.balanceSheet.totalLiabilitiesPaise,
                            assetRegisterValuePaise = registeredAssets.fold(0L) { total, asset ->
                                Math.addExact(total, asset.currentValuePaise)
                            },
                            assetRegisterCount = registeredAssets.size,
                            isBalanceSheetBalanced = reports.balanceSheet.isBalanced,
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Family Finance Overview",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "One clear view of your money, accounts, loans and everyday spending",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Text("Quick actions", style = MaterialTheme.typography.titleLarge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onAddTransaction, modifier = Modifier.weight(1f)) {
                Text("＋ Add entry")
            }
            OutlinedButton(onClick = onOpenSmsReview, modifier = Modifier.weight(1f)) {
                Text("Review UPI / SMS")
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onOpenAccounts, modifier = Modifier.weight(1f)) {
                Text("Accounts")
            }
            OutlinedButton(onClick = onOpenReports, modifier = Modifier.weight(1f)) {
                Text("Reports")
            }
        }

        if (isLoading) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text("Preparing your financial overview...")
                }
            }
        } else if (errorMessage != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Text(
                    text = errorMessage.orEmpty(),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        } else {
            val data = dashboardData ?: DashboardData()

            Card(
                modifier = Modifier.fillMaxWidth().clickable {
                    drillDownRequest = ReportDrillDownRequest(
                        title = "Net worth — asset and liability transactions",
                        ledgerIds = data.assetLedgerIds + data.liabilityLedgerIds
                    )
                },
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "NET WORTH  ·  TAP FOR TRANSACTIONS",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                    )
                    Text(
                        formatRupees(data.netWorthPaise),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        "Assets minus outstanding liabilities",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                    )
                }
            }

            Text("This month", style = MaterialTheme.typography.titleLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricCard(
                    title = "Income",
                    value = formatRupees(data.monthlyIncomePaise),
                    accent = CreditColor,
                    modifier = Modifier.weight(1f),
                    onClick = { drillDownRequest = ReportDrillDownRequest("This month's income transactions", data.incomeLedgerIds, fromDateInclusive = LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()) }
                )
                MetricCard(
                    title = "Expenses",
                    value = formatRupees(data.monthlyExpensePaise),
                    accent = DebitColor,
                    modifier = Modifier.weight(1f),
                    onClick = { drillDownRequest = ReportDrillDownRequest("This month's expense transactions", data.expenseLedgerIds, fromDateInclusive = LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()) }
                )
            }
            MetricCard(
                title = "Monthly surplus",
                value = formatRupees(data.monthlySurplusPaise),
                accent = if (data.monthlySurplusPaise >= 0L) CreditColor else DebitColor,
                modifier = Modifier.fillMaxWidth(),
                onClick = { drillDownRequest = ReportDrillDownRequest("This month's income and expense transactions", data.incomeLedgerIds + data.expenseLedgerIds, fromDateInclusive = LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()) }
            )

            Text("Your financial position", style = MaterialTheme.typography.titleLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricCard(
                    title = "Assets",
                    value = formatRupees(data.totalAssetsPaise),
                    modifier = Modifier.weight(1f),
                    onClick = { drillDownRequest = ReportDrillDownRequest("Asset transactions", data.assetLedgerIds) }
                )
                MetricCard(
                    title = "Liabilities",
                    value = formatRupees(data.totalLiabilitiesPaise),
                    modifier = Modifier.weight(1f),
                    onClick = { drillDownRequest = ReportDrillDownRequest("Liability transactions", data.liabilityLedgerIds) }
                )
            }

            Text("Asset register", style = MaterialTheme.typography.titleLarge)
            MetricCard(
                title = "Recorded asset value • " + data.assetRegisterCount + " items",
                value = formatRupees(data.assetRegisterValuePaise),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Asset-register values are kept separate from the balance sheet. Record the related opening or purchase voucher to include an asset in accounting balances.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text("Accounts overview", style = MaterialTheme.typography.titleLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricCard(
                    title = "Active ledgers",
                    value = data.activeLedgers.toString(),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Posted vouchers",
                    value = data.totalVouchers.toString(),
                    modifier = Modifier.weight(1f)
                )
            }

            Text("Bank balances • account-wise", style = MaterialTheme.typography.titleLarge)
            if (data.bankAccounts.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No bank accounts identified yet. Import bank SMS and link each account to its Savings Bank ledger.",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                data.bankAccounts.forEach { account ->
                    Card(modifier = Modifier.fillMaxWidth().clickable(enabled = account.ledgerId != null) {
                        account.ledgerId?.let { id ->
                            drillDownRequest = ReportDrillDownRequest(
                                title = account.bankName + " bank transactions",
                                ledgerIds = setOf(id)
                            )
                        }
                    }) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                account.bankName + " • XXXX" + account.accountLast4,
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (account.ledgerLinked) {
                                Text("Current posted accounting balance")
                                Text(
                                    account.ledgerBalancePaise?.let(::formatRupees) ?: "Balance unavailable — review ledger",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Text(
                                    "Accounting ledger not linked",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Text(
                                account.lastSmsBalancePaise?.let { "Latest bank-reported balance: " + formatRupees(it) }
                                    ?: "No labelled bank balance SMS received yet",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (account.ledgerBalancePaise != null && account.lastSmsBalancePaise != null) {
                                val currentVsLatest = try {
                                    Math.subtractExact(account.ledgerBalancePaise, account.lastSmsBalancePaise)
                                } catch (_: ArithmeticException) {
                                    null
                                }
                                Text(
                                    currentVsLatest?.let { "Current ledger minus latest bank SMS: " + formatRupees(it) }
                                        ?: "Current balance comparison unavailable",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "This current comparison may include transactions posted after the bank SMS. Use the date-aligned comparison below to investigate a real gap.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            account.lastSmsBalanceDate?.let { balanceDate ->
                                Text(
                                    "Bank balance message date: " + formatActivityDate(balanceDate),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (account.comparisonBookBalancePaise != null && account.lastSmsBalancePaise != null) {
                                val difference = try {
                                    Math.subtractExact(account.lastSmsBalancePaise, account.comparisonBookBalancePaise)
                                } catch (_: ArithmeticException) {
                                    null
                                }
                                Text("Accounting balance at bank SMS date: " + formatRupees(account.comparisonBookBalancePaise))
                                Text(
                                    difference?.let { "Bank minus books at same date: " + formatRupees(it) }
                                        ?: "Date-aligned difference unavailable",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (difference == 0L) CreditColor else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                when (account.gapAnalysis?.status) {
                                    BankGapAnalysisStatus.NO_GAP -> Text(
                                        "Reconciliation assistant: balances match at this date.",
                                        color = CreditColor,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    BankGapAnalysisStatus.EXACT_PENDING_MATCH -> {
                                        Text(
                                            "Possible gap explanation: pending SMS transactions exactly match the difference.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        account.gapAnalysis?.matchedDrafts.orEmpty().forEach { draft ->
                                            Text(
                                                "• " + (draft.merchantOrParty ?: draft.narration) +
                                                    " — " + formatRupees(draft.amountPaise) +
                                                    " (" + draft.direction + ")",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        Text(
                                            "Review these original SMS drafts before posting; no voucher was created automatically.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    BankGapAnalysisStatus.MULTIPLE_POSSIBLE_MATCHES -> Text(
                                        "Reconciliation assistant: several combinations could explain the gap. Manual review required; no guess was made.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    BankGapAnalysisStatus.NO_PENDING_MATCH -> Text(
                                        "Reconciliation assistant: no exact pending SMS match. Check missing SMS, bank charges, cash withdrawals, opening balance and date differences.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    BankGapAnalysisStatus.TOO_MANY_CANDIDATES -> Text(
                                        "Reconciliation assistant: too many candidates for a safe automatic match. Review the bank statement.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
                Text(
                    "Accounting balance uses posted journal entries only. Bank SMS balance is the latest explicitly reported bank balance; compare the dates before treating any difference as an error.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text("Draft and posting queue", style = MaterialTheme.typography.titleLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricCard(
                    title = "Drafts to review",
                    value = data.draftsAwaitingReview.toString(),
                    modifier = Modifier.weight(1f),
                    accent = if (data.draftsAwaitingReview > 0) DebitColor else CreditColor
                )
                MetricCard(
                    title = "Possible duplicates",
                    value = data.possibleDuplicateDrafts.toString(),
                    modifier = Modifier.weight(1f),
                    accent = if (data.possibleDuplicateDrafts > 0) DebitColor else CreditColor
                )
            }

            Text("Recent activity", style = MaterialTheme.typography.titleLarge)
            if (data.recentActivities.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Your latest income, expenses and transfers will appear here after you post them.",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                data.recentActivities.forEach { activity ->
                    Card(modifier = Modifier.fillMaxWidth().clickable {
                        drillDownRequest = ReportDrillDownRequest(
                            title = activity.voucherNumber + " transaction details",
                            ledgerIds = emptySet(),
                            entryIds = setOf(activity.entryId)
                        )
                    }) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(activity.narration, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    activity.voucherNumber + " • " + activity.voucherType + " • " + formatActivityDate(activity.dateMillis),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(formatRupees(activity.amountPaise), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (data.isBalanceSheetBalanced) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        if (data.isBalanceSheetBalanced) {
                            "Balance sheet check: Balanced"
                        } else {
                            "Balance sheet check: Review required"
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        if (data.hasTransactionsThisMonth) {
                            "Figures are calculated from posted journal entries. Draft SMS and unposted imports are excluded."
                        } else {
                            "Your chart of accounts is ready. Add your opening balances and record your first income or expense to see meaningful figures here."
                        },
                        style = MaterialTheme.typography.bodySmall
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

@Composable
private fun MetricCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                color = accent
            )
        }
    }
}

private fun formatActivityDate(value: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN"))
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(value))

private fun formatRupees(amountPaise: Long): String {
    val amount = BigDecimal.valueOf(amountPaise, 2)
    return NumberFormat
        .getCurrencyInstance(Locale("en", "IN"))
        .format(amount)
}
