package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.repository.GeneralLedgerRepository
import com.acctnaveen.familyaccounting.domain.reporting.MoneyOutflowCalculator
import com.acctnaveen.familyaccounting.domain.reporting.MoneyOutflowReport
import com.acctnaveen.familyaccounting.domain.reporting.MoneyInflowCalculator
import com.acctnaveen.familyaccounting.domain.reporting.MoneyInflowReport
import com.acctnaveen.familyaccounting.domain.reporting.MoneyInflowCategory
import com.acctnaveen.familyaccounting.domain.reporting.MoneyOutflowCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private data class MoneyFlowMonth(
    val key: String,
    val label: String,
    val inflow: Long,
    val outflow: Long,
    val transactionCount: Int
)

@Composable
fun MoneyOutflowAnalysisScreen(refreshKey: Int = 0) {
    val context = LocalContext.current
    val zone = remember { ZoneId.of("Asia/Kolkata") }
    val today = remember { LocalDate.now(zone) }
    val fyStart = remember(today) { LocalDate.of(if (today.monthValue >= 4) today.year else today.year - 1, 4, 1) }
    val fyEnd = remember(fyStart) { fyStart.plusYears(1).minusDays(1) }
    val repository = remember(context) { GeneralLedgerRepository(context.applicationContext) }
    val outflowCalculator = remember { MoneyOutflowCalculator() }
    val inflowCalculator = remember { MoneyInflowCalculator() }

    var outflow by remember { mutableStateOf<MoneyOutflowReport?>(null) }
    var inflow by remember { mutableStateOf<MoneyInflowReport?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var integrityIssueCount by remember { mutableStateOf(0) }
    var localRefreshKey by rememberSaveable { mutableIntStateOf(0) }
    var selectedMonth by rememberSaveable { mutableStateOf("ALL") }
    var expandedSection by rememberSaveable { mutableStateOf<String?>(null) }
    var drillDownRequest by remember { mutableStateOf<ReportDrillDownRequest?>(null) }

    LaunchedEffect(refreshKey, localRefreshKey, fyStart) {
        loading = true
        error = null
        try {
            val start = fyStart.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = fyEnd.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
            val result = withContext(Dispatchers.IO) {
                val database = DatabaseProvider.getDatabase(context.applicationContext)
                val integrity = repository.getValidatedPostedLines(fromDateInclusive = start, toDateInclusive = end)
                val ledgers = database.ledgerDao().getAll()
                val linkedBankLedgerIds = database.bankAccountDao().getAllForLookup()
                    .filter { it.isActive }.mapNotNull { it.ledgerId }.toSet()
                Triple(
                    outflowCalculator.calculate(integrity.validLines, ledgers, start, end, linkedBankLedgerIds),
                    inflowCalculator.calculate(integrity.validLines, ledgers, start, end, linkedBankLedgerIds),
                    integrity.quarantinedEntryIds.size
                )
            }
            outflow = result.first
            inflow = result.second
            integrityIssueCount = result.third
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to calculate money flow."
        } finally {
            loading = false
        }
    }

    val monthRows = remember(outflow, inflow, fyStart) {
        (0 until 12).map { offset ->
            val month = YearMonth.from(fyStart.plusMonths(offset.toLong()))
            val inRows = inflow?.transactions.orEmpty().filter { YearMonth.from(Instant.ofEpochMilli(it.postingDate).atZone(zone).toLocalDate()) == month }
            val outRows = outflow?.transactions.orEmpty().filter { YearMonth.from(Instant.ofEpochMilli(it.postingDate).atZone(zone).toLocalDate()) == month }
            MoneyFlowMonth(
                key = month.toString(),
                label = month.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                inflow = inRows.sumOf { it.amountPaise },
                outflow = outRows.sumOf { it.amountPaise },
                transactionCount = (inRows.map { it.entryId } + outRows.map { it.entryId }).distinct().size
            )
        }
    }
    val selectedInTransactions = inflow?.transactions.orEmpty().filter {
        selectedMonth == "ALL" || YearMonth.from(Instant.ofEpochMilli(it.postingDate).atZone(zone).toLocalDate()).toString() == selectedMonth
    }
    val selectedOutTransactions = outflow?.transactions.orEmpty().filter {
        selectedMonth == "ALL" || YearMonth.from(Instant.ofEpochMilli(it.postingDate).atZone(zone).toLocalDate()).toString() == selectedMonth
    }
    val selectedInTotal = selectedInTransactions.sumOf { it.amountPaise }
    val selectedOutTotal = selectedOutTransactions.sumOf { it.amountPaise }
    val selectedLabel = if (selectedMonth == "ALL") "Full financial year" else monthRows.firstOrNull { it.key == selectedMonth }?.label ?: selectedMonth

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FinanceScreenHero(
            eyebrow = "PERSONAL FINANCE • POSTED GL ANALYSIS",
            title = "Money Inflow & Outflow",
            description = "Compare money received and money spent month by month. Select any month, category or transaction to see the underlying posted vouchers."
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("FINANCIAL YEAR", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("April ${fyStart.year} – March ${fyEnd.year}", style = MaterialTheme.typography.titleLarge)
                Text("All 12 months are shown. Months without posted activity remain visible as ₹0, so the complete year can be compared.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (loading) {
            CircularProgressIndicator()
        } else if (error != null) {
            Card(Modifier.fillMaxWidth()) {
                Text(error.orEmpty(), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            }
        } else {
            val outData = outflow
            val inData = inflow
            if (outData != null && inData != null) {
                Text("Month-wise comparison", style = MaterialTheme.typography.titleLarge)
                FilterChip(
                    selected = selectedMonth == "ALL",
                    onClick = { selectedMonth = "ALL"; expandedSection = null },
                    label = { Text("Full year") }
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(monthRows, key = { it.key }) { month ->
                        Card(
                            modifier = Modifier.clickable { selectedMonth = month.key; expandedSection = null },
                            colors = CardDefaults.cardColors(
                                containerColor = if (selectedMonth == month.key) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(month.label, style = MaterialTheme.typography.titleMedium)
                                Text("In  ${formatMoney(month.inflow)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                Text("Out ${formatMoney(month.outflow)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                Text("${month.transactionCount} entries", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                val net = selectedInTotal - selectedOutTotal
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("$selectedLabel • MONEY SUMMARY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("Money In", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatMoney(selectedInTotal), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Money Out", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatMoney(selectedOutTotal), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        Text("Net movement: ${formatMoney(net)}", style = MaterialTheme.typography.titleMedium)
                    }
                }

                Text("Money received • category-wise", style = MaterialTheme.typography.titleLarge)
                val inCategories = selectedInTransactions.groupBy { it.category }
                    .map { (category, rows) -> category to rows.sumOf { it.amountPaise } }
                    .sortedByDescending { it.second }
                if (inCategories.isEmpty()) Text("No posted money received in this period.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                inCategories.forEach { (category, amount) ->
                    val key = "IN_${category.name}"
                    val rows = selectedInTransactions.filter { it.category == category }
                    FlowCategoryCard(
                        title = category.title,
                        amount = amount,
                        count = rows.map { it.entryId }.distinct().size,
                        expanded = expandedSection == key,
                        onToggle = { expandedSection = if (expandedSection == key) null else key },
                        onTransactionClick = { transaction ->
                            drillDownRequest = ReportDrillDownRequest(
                                title = "${category.title} • ${transaction.voucherNumber}",
                                ledgerIds = emptySet(),
                                entryIds = setOf(transaction.entryId)
                            )
                        },
                        transactions = rows.map { FlowTransactionRow(it.entryId, it.voucherNumber, it.narration, it.postingDate, it.ledgerName, it.amountPaise) },
                        zone = zone
                    )
                }

                Text("Money spent • category-wise", style = MaterialTheme.typography.titleLarge)
                val outCategories = selectedOutTransactions.groupBy { it.category }
                    .map { (category, rows) -> category to rows.sumOf { it.amountPaise } }
                    .sortedByDescending { it.second }
                if (outCategories.isEmpty()) Text("No posted money outflow in this period.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                outCategories.forEach { (category, amount) ->
                    val key = "OUT_${category.name}"
                    val rows = selectedOutTransactions.filter { it.category == category }
                    FlowCategoryCard(
                        title = category.title,
                        amount = amount,
                        count = rows.map { it.entryId }.distinct().size,
                        expanded = expandedSection == key,
                        onToggle = { expandedSection = if (expandedSection == key) null else key },
                        onTransactionClick = { transaction ->
                            drillDownRequest = ReportDrillDownRequest(
                                title = "${category.title} • ${transaction.voucherNumber}",
                                ledgerIds = emptySet(),
                                entryIds = setOf(transaction.entryId)
                            )
                        },
                        transactions = rows.map { FlowTransactionRow(it.entryId, it.voucherNumber, it.narration, it.postingDate, it.ledgerName, it.amountPaise) },
                        zone = zone
                    )
                }

                val unclassifiedIn = selectedInTransactions.filter { it.category == MoneyInflowCategory.UNCLASSIFIED }.sumOf { it.amountPaise }
                val unclassifiedOut = selectedOutTransactions.filter { it.category == MoneyOutflowCategory.UNCLASSIFIED }.sumOf { it.amountPaise }
                if (unclassifiedIn > 0L || unclassifiedOut > 0L || integrityIssueCount > 0 || !inData.isReconciled || !outData.isReconciled) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Review required", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                            if (unclassifiedIn > 0L) Text("${formatMoney(unclassifiedIn)} received amount needs category review.")
                            if (unclassifiedOut > 0L) Text("${formatMoney(unclassifiedOut)} outflow amount needs category review.")
                            if (integrityIssueCount > 0) Text("$integrityIssueCount invalid or incomplete journal group(s) were excluded by accounting integrity checks.")
                            if (!inData.isReconciled || !outData.isReconciled) Text("Category allocation does not reconcile to the cash/bank movement. Review unclassified entries.")
                        }
                    }
                }
                Text(
                    "Only posted, integrity-validated GL entries are included. Opening balances, year-end closing entries and internal cash/bank/wallet transfers are excluded. Credit-card purchases and settlements follow the existing outflow classification; SMS drafts are not counted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    drillDownRequest?.let { request ->
        ReportDrillDownDialog(
            request = request,
            onDismiss = { drillDownRequest = null },
            onDataChanged = { drillDownRequest = null; localRefreshKey++ }
        )
    }
}

private data class FlowTransactionRow(
    val entryId: String,
    val voucherNumber: String,
    val narration: String,
    val postingDate: Long,
    val ledgerName: String,
    val amountPaise: Long
)

@Composable
private fun FlowCategoryCard(
    title: String,
    amount: Long,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onTransactionClick: (FlowTransactionRow) -> Unit,
    transactions: List<FlowTransactionRow>,
    zone: ZoneId
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onToggle),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text("$count transaction(s) • Tap to view details", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(formatMoney(amount), style = MaterialTheme.typography.titleMedium)
            }
            if (expanded) {
                transactions.forEach { transaction ->
                    Column(
                        Modifier.fillMaxWidth().clickable { onTransactionClick(transaction) }.padding(vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(transaction.ledgerName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(formatMoney(transaction.amountPaise), style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            "${transaction.narration.ifBlank { transaction.voucherNumber }} • ${Instant.ofEpochMilli(transaction.postingDate).atZone(zone).toLocalDate()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text("Tap to open voucher", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private fun formatMoney(amountPaise: Long): String =
    NumberFormat.getCurrencyInstance(Locale("en", "IN")).format(amountPaise / 100.0)
