package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@Composable
fun MoneyOutflowAnalysisScreen(refreshKey: Int = 0) {
    val context = LocalContext.current
    val zone = remember { ZoneId.of("Asia/Kolkata") }
    val today = remember { LocalDate.now(zone) }
    val repository = remember(context) { GeneralLedgerRepository(context.applicationContext) }
    val calculator = remember { MoneyOutflowCalculator() }

    var fromDate by rememberSaveable { mutableStateOf(today.withDayOfMonth(1).toString()) }
    var toDate by rememberSaveable { mutableStateOf(today.toString()) }
    var appliedFrom by rememberSaveable { mutableStateOf(today.withDayOfMonth(1).toString()) }
    var appliedTo by rememberSaveable { mutableStateOf(today.toString()) }
    var report by remember { mutableStateOf<MoneyOutflowReport?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var integrityIssueCount by remember { mutableStateOf(0) }
    var localRefreshKey by rememberSaveable { mutableIntStateOf(0) }
    var expandedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var drillDownRequest by remember { mutableStateOf<ReportDrillDownRequest?>(null) }

    LaunchedEffect(refreshKey, localRefreshKey, appliedFrom, appliedTo) {
        loading = true
        error = null
        try {
            val startDate = LocalDate.parse(appliedFrom)
            val endDate = LocalDate.parse(appliedTo)
            require(!startDate.isAfter(endDate)) { "Start date cannot be after end date." }
            val start = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
            val result = withContext(Dispatchers.IO) {
                val database = DatabaseProvider.getDatabase(context.applicationContext)
                val integrity = repository.getValidatedPostedLines(fromDateInclusive = start, toDateInclusive = end)
                val ledgers = database.ledgerDao().getAll()
                val linkedBankLedgerIds = database.bankAccountDao().getAllForLookup()
                    .filter { it.isActive }.mapNotNull { it.ledgerId }.toSet()
                calculator.calculate(integrity.validLines, ledgers, start, end, linkedBankLedgerIds) to integrity.quarantinedEntryIds.size
            }
            report = result.first
            integrityIssueCount = result.second
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to calculate money outflow."
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FinanceScreenHero(
            eyebrow = "PERSONAL FINANCE • POSTED GL ANALYSIS",
            title = "Money Outflow Analysis",
            description = "See where cash and bank money actually went — expenses, assets, loans, repayments and other uses. Calculated automatically from posted accounting entries."
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = appliedFrom == today.withDayOfMonth(1).toString() && appliedTo == today.toString(),
                onClick = {
                    fromDate = today.withDayOfMonth(1).toString()
                    toDate = today.toString()
                    appliedFrom = fromDate
                    appliedTo = toDate
                },
                label = { Text("This month") }
            )
            FilterChip(
                selected = appliedFrom == LocalDate.of(
                    if (today.monthValue >= 4) today.year else today.year - 1, 4, 1
                ).toString() && appliedTo == today.toString(),
                onClick = {
                    val fyStart = LocalDate.of(if (today.monthValue >= 4) today.year else today.year - 1, 4, 1)
                    fromDate = fyStart.toString()
                    toDate = today.toString()
                    appliedFrom = fromDate
                    appliedTo = toDate
                },
                label = { Text("FY to date") }
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = fromDate,
                onValueChange = { fromDate = it },
                modifier = Modifier.weight(1f),
                label = { Text("From date") },
                placeholder = { Text("YYYY-MM-DD") },
                singleLine = true
            )
            OutlinedTextField(
                value = toDate,
                onValueChange = { toDate = it },
                modifier = Modifier.weight(1f),
                label = { Text("To date") },
                placeholder = { Text("YYYY-MM-DD") },
                singleLine = true
            )
        }
        OutlinedButton(
            onClick = {
                appliedFrom = fromDate.trim()
                appliedTo = toDate.trim()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Apply date range") }

        if (loading) {
            CircularProgressIndicator()
        } else if (error != null) {
            Card(Modifier.fillMaxWidth()) {
                Text(error.orEmpty(), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            }
        } else {
            val data = report
            if (data != null) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("TOTAL EXTERNAL MONEY OUT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatOutflow(data.totalOutflowPaise), style = MaterialTheme.typography.headlineLarge)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Expenses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatOutflow(data.expenseOutflowPaise), style = MaterialTheme.typography.titleMedium)
                            }
                            Column {
                                Text("Non-expense outflow", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatOutflow(data.nonExpenseOutflowPaise), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }

                Text("Where did the money go?", style = MaterialTheme.typography.titleLarge)
                if (data.categories.isEmpty()) {
                    Text("No posted cash or bank outflow found for this period.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                data.categories.forEach { category ->
                    val key = category.category.name
                    val expanded = expandedCategory == key
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    expandedCategory = if (expanded) null else key
                                },
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(category.category.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${category.transactionCount} transaction(s) • Tap to view details", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(formatOutflow(category.amountPaise), style = MaterialTheme.typography.titleMedium)
                            }
                            if (expanded) {
                                data.transactions.filter { it.category == category.category }.forEach { transaction ->
                                    Column(
                                        Modifier.fillMaxWidth().clickable {
                                            drillDownRequest = ReportDrillDownRequest(
                                                title = "${category.category.title} • ${transaction.voucherNumber}",
                                                ledgerIds = emptySet(),
                                                entryIds = setOf(transaction.entryId)
                                            )
                                        }.padding(vertical = 5.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(transaction.ledgerName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                            Text(formatOutflow(transaction.amountPaise), style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Text(
                                            "${transaction.narration.ifBlank { transaction.voucherNumber }} • ${java.time.Instant.ofEpochMilli(transaction.postingDate).atZone(zone).toLocalDate()}",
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

                if (data.unclassifiedOutflowPaise > 0L || integrityIssueCount > 0 || !data.isReconciled) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Review required", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                            if (data.unclassifiedOutflowPaise > 0L) Text("${formatOutflow(data.unclassifiedOutflowPaise)} is not assigned to a recognised category.")
                            if (integrityIssueCount > 0) Text("$integrityIssueCount invalid or incomplete journal group(s) were excluded by the accounting integrity check.")
                            if (!data.isReconciled) Text("Category allocation does not reconcile to total cash/bank outflow. Review the unclassified entries.")
                        }
                    }
                } else {
                    Text("All posted external outflow is allocated to a category.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    "Internal cash/bank/wallet transfers are excluded. SMS drafts are not counted; only posted, integrity-validated GL entries are included.",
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

private fun formatOutflow(amountPaise: Long): String =
    NumberFormat.getCurrencyInstance(Locale("en", "IN")).format(amountPaise / 100.0)
