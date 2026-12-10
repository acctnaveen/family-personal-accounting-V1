package com.acctnaveen.familyaccounting.feature.reports

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import com.acctnaveen.familyaccounting.data.repository.GeneralLedgerRepository
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.AccountSubType
import com.acctnaveen.familyaccounting.domain.accounting.AccountingRules
import com.acctnaveen.familyaccounting.domain.reporting.ExpenseAnalysisCalculator
import com.acctnaveen.familyaccounting.domain.reporting.ExpenseAnalysisRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ExpenseAnalysisScreen(refreshKey: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { GeneralLedgerRepository(context.applicationContext) }
    val calculator = remember { ExpenseAnalysisCalculator() }
    val today = remember { LocalDate.now(ZoneId.of("Asia/Kolkata")) }
    var fromDate by rememberSaveable { mutableStateOf(today.withDayOfMonth(1).toString()) }
    var toDate by rememberSaveable { mutableStateOf(today.toString()) }
    var appliedFrom by rememberSaveable { mutableStateOf(today.withDayOfMonth(1).toString()) }
    var appliedTo by rememberSaveable { mutableStateOf(today.toString()) }
    var merchantFilter by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var expenseRows by remember { mutableStateOf<List<ExpenseAnalysisRow>>(emptyList()) }
    var paymentRows by remember { mutableStateOf<List<ExpenseAnalysisRow>>(emptyList()) }
    var validatedLines by remember { mutableStateOf<List<com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine>>(emptyList()) }
    var reportLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var exportMessage by remember { mutableStateOf("") }
    var integrityWarningCount by remember { mutableStateOf(0) }

    LaunchedEffect(refreshKey, appliedFrom, appliedTo) {
        loading = true
        error = ""
        try {
            val indiaZone = ZoneId.of("Asia/Kolkata")
            val start = LocalDate.parse(appliedFrom).atStartOfDay(indiaZone).toInstant().toEpochMilli()
            val end = LocalDate.parse(appliedTo).plusDays(1).atStartOfDay(indiaZone).toInstant().toEpochMilli() - 1L
            require(start <= end) { "Start date cannot be after end date." }
            // Keep the validated snapshot through the report end date so each
            // displayed ledger row can show its true cumulative running balance.
            val integrity = repository.getValidatedPostedLines(toDateInclusive = end)
            validatedLines = integrity.validLines
            reportLedgers = DatabaseProvider.getDatabase(context.applicationContext).ledgerDao().getAll()
            val periodLines = integrity.validLines.filter {
                val date = it.postingDate ?: return@filter false
                date in start..end
            }
            val result = calculator.calculate(periodLines, reportLedgers)
            expenseRows = result.expenseRows
            paymentRows = result.paymentRows
            integrityWarningCount = integrity.issues.size
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to load expense transactions."
        } finally {
            loading = false
        }
    }

    val sourceRows = if (selectedTab == 0) expenseRows else paymentRows
    val visibleRows = sourceRows.filter {
        merchantFilter.isBlank() || it.merchant.contains(merchantFilter, ignoreCase = true)
    }
    val totalPaise = visibleRows.fold(0L) { total, row -> Math.addExact(total, row.amountPaise) }
    val merchantTotals = visibleRows.groupBy { it.merchant }
        .mapValues { (_, rows) -> rows.fold(0L) { total, row -> Math.addExact(total, row.amountPaise) } }
        .toList().sortedByDescending { it.second }

    val historyRows = remember(validatedLines, visibleRows, selectedTab, reportLedgers) {
        buildExpenseHistoryRows(validatedLines, visibleRows, selectedTab == 0, reportLedgers)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FinanceScreenHero(
            eyebrow = "SPENDING ANALYSIS • DATE FILTERED",
            title = "Expense & Merchant Analysis",
            description = "Review posted expense ledgers, counterparties and transaction-level history for the selected period."
        )
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Expenses") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Paid to merchants") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = fromDate,
                onValueChange = { fromDate = it },
                modifier = Modifier.weight(1f),
                label = { Text("From (YYYY-MM-DD)") },
                singleLine = true
            )
            OutlinedTextField(
                value = toDate,
                onValueChange = { toDate = it },
                modifier = Modifier.weight(1f),
                label = { Text("To (YYYY-MM-DD)") },
                singleLine = true
            )
        }
        Button(
            onClick = {
                try {
                    LocalDate.parse(fromDate)
                    LocalDate.parse(toDate)
                    require(fromDate <= toDate) { "Start date cannot be after end date." }
                    appliedFrom = fromDate
                    appliedTo = toDate
                } catch (exception: Exception) {
                    error = exception.message ?: "Enter valid dates in YYYY-MM-DD format."
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Apply date range") }
        OutlinedTextField(
            value = merchantFilter,
            onValueChange = { merchantFilter = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Filter by merchant / party name") },
            placeholder = { Text("e.g. Sonam or Rema") },
            singleLine = true
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (selectedTab == 0) "Total expenses" else "Total paid to merchants", style = MaterialTheme.typography.labelLarge)
                Text(money(totalPaise), style = MaterialTheme.typography.headlineSmall)
                Text("${visibleRows.size} transaction(s) • ${merchantTotals.size} merchant(s)", style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("Merchant-wise summary", style = MaterialTheme.typography.titleMedium)
        if (merchantTotals.isEmpty() && !loading) {
            Text("No transactions found for this date range and merchant filter.")
        }
        merchantTotals.forEach { (merchant, amount) ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(merchant, modifier = Modifier.weight(1f))
                Text(money(amount), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Transaction details", style = MaterialTheme.typography.titleMedium)
        }
        StandardHistoryExcelExportActions(
            reportTitle = if (selectedTab == 0) "Expense History" else "Merchant Payments",
            rows = historyRows
        )
        if (loading) Text("Loading posted transactions...")
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        if (integrityWarningCount > 0) {
            Text(
                text = "${integrityWarningCount} invalid journal entry group(s) were excluded. Review Settings → Data Integrity.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (historyRows.isEmpty() && !loading) {
            Text("No transaction rows are available for this selection.")
        } else {
            StandardLedgerHistoryTable(rows = historyRows)
        }
    }
}

private fun money(paise: Long): String = "₹" + BigDecimal.valueOf(paise, 2).toPlainString()

private fun formatDate(value: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN"))
        .withZone(ZoneId.of("Asia/Kolkata"))
        .format(Instant.ofEpochMilli(value))


private fun buildExpenseHistoryRows(
    allValidatedLines: List<com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine>,
    reportRows: List<ExpenseAnalysisRow>,
    isExpense: Boolean,
    ledgers: List<LedgerEntity>
): List<StandardLedgerHistoryRow> {
    if (reportRows.isEmpty() || allValidatedLines.isEmpty()) return emptyList()
    val reportKeys = reportRows.map { it.voucherId to if (isExpense) it.category else it.merchant }.toSet()
    val linesByEntry = allValidatedLines.groupBy { it.entryId }
    val ledgersById = ledgers.associateBy { it.ledgerId }
    val ordered = allValidatedLines.sortedWith(
        compareBy<com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine> { it.postingDate ?: Long.MIN_VALUE }
            .thenBy { it.postingSequence ?: Long.MAX_VALUE }
            .thenBy { it.entryId }
            .thenBy { it.lineId }
    )
    val runningByLedger = mutableMapOf<String, Long>()
    val balanceByLine = mutableMapOf<String, Long>()
    ordered.forEach { line ->
        val movement = Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
        val balance = Math.addExact(runningByLedger[line.ledgerId] ?: 0L, movement)
        runningByLedger[line.ledgerId] = balance
        balanceByLine[line.lineId] = balance
    }
    return ordered.filter { line ->
        val voucherId = line.voucherId ?: return@filter false
        val ledgerName = line.ledgerName.orEmpty()
        val isTargetLedger = if (isExpense) {
            line.accountType.equals("EXPENSE", true) ||
                line.accountType.equals("EXPENSES", true) ||
                line.accountType.equals("COST", true)
        } else {
            line.accountType.equals("LIABILITY", true) &&
                when (ledgersById[line.ledgerId]?.let(AccountingRules::subTypeOf)) {
                    AccountSubType.PAYABLE, AccountSubType.GENERAL -> true
                    else -> false
                }
        }
        isTargetLedger && reportKeys.any { (id, targetName) ->
            id == voucherId && targetName.equals(ledgerName, true)
        }
    }.mapNotNull { line ->
        val voucherId = line.voucherId ?: return@mapNotNull null
        val date = line.postingDate ?: return@mapNotNull null
        val counterpart = linesByEntry[line.entryId].orEmpty()
            .filter { it.ledgerId != line.ledgerId }
            .mapNotNull { it.ledgerName }
            .distinct()
            .joinToString(", ")
        StandardLedgerHistoryRow(
            id = line.lineId,
            voucherId = voucherId,
            date = date,
            voucherNo = line.voucherNumber.orEmpty(),
            particulars = listOf(counterpart, line.voucherNarration.orEmpty())
                .filter { it.isNotBlank() }.joinToString(" • ")
                .ifBlank { line.voucherType ?: "Journal entry" },
            debitPaise = line.debitAmountPaise,
            creditPaise = line.creditAmountPaise,
            runningBalancePaise = balanceByLine[line.lineId] ?: 0L,
            postingSequence = line.postingSequence ?: Long.MIN_VALUE
        )
    }.sortedWith(compareByDescending<StandardLedgerHistoryRow> { it.date }.thenByDescending { it.postingSequence }.thenByDescending { it.id })
}
