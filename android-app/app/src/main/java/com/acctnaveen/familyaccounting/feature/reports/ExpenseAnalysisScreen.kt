package com.acctnaveen.familyaccounting.feature.reports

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
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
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

private data class ExpenseActivityRow(
    val voucherId: String,
    val voucherNumber: String,
    val voucherType: String,
    val dateMillis: Long,
    val merchant: String,
    val category: String,
    val narration: String,
    val amountPaise: Long
)

@Composable
fun ExpenseAnalysisScreen(refreshKey: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    var fromDate by rememberSaveable { mutableStateOf(today.withDayOfMonth(1).toString()) }
    var toDate by rememberSaveable { mutableStateOf(today.toString()) }
    var appliedFrom by rememberSaveable { mutableStateOf(today.withDayOfMonth(1).toString()) }
    var appliedTo by rememberSaveable { mutableStateOf(today.toString()) }
    var merchantFilter by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var expenseRows by remember { mutableStateOf<List<ExpenseActivityRow>>(emptyList()) }
    var paymentRows by remember { mutableStateOf<List<ExpenseActivityRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var exportMessage by remember { mutableStateOf("") }

    LaunchedEffect(refreshKey, appliedFrom, appliedTo) {
        loading = true
        error = ""
        try {
            val start = LocalDate.parse(appliedFrom).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val end = LocalDate.parse(appliedTo).plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L
            require(start <= end) { "Start date cannot be after end date." }
            val result = withContext(Dispatchers.IO) {
                val db = DatabaseProvider.getDatabase(context.applicationContext)
                val ledgers = db.ledgerDao().getAll().associateBy { it.ledgerId }
                val vouchers = db.voucherDao().getAll()
                val permanentReversalLinks = entries.mapNotNull { it.reversalOfVoucherId }.toSet()
                val legacyReversalLinks = vouchers.asSequence()
                    .filter { it.voucherType == "REVERSAL" }
                    .mapNotNull { reversal ->
                        vouchers.firstOrNull { original ->
                            original.voucherId != reversal.voucherId &&
                                reversal.narration.startsWith("Reversal of ${original.voucherNumber} |")
                        }?.voucherId
                    }
                    .toSet()
                val reversedIds = permanentReversalLinks + legacyReversalLinks
                val entries = db.journalEntryDao().getAll()
                val allLines = db.journalLineDao().getAll().groupBy { it.entryId }
                val entriesByVoucher = entries.groupBy { it.voucherId }
                val expenses = mutableListOf<ExpenseActivityRow>()
                val payments = mutableListOf<ExpenseActivityRow>()

                vouchers.asSequence()
                    .filter { it.voucherType != "REVERSAL" && it.voucherId !in reversedIds }
                    .forEach { voucher ->
                        val voucherEntries = entriesByVoucher[voucher.voucherId].orEmpty()
                            .filter { it.postingDate in start..end }
                        if (voucherEntries.isEmpty()) return@forEach
                        val lines = voucherEntries.flatMap { allLines[it.entryId].orEmpty() }
                        val expenseLines = lines.filter { line ->
                            val type = ledgers[line.ledgerId]?.accountType?.uppercase(Locale.ROOT)
                            type in setOf("EXPENSE", "EXPENSES", "COST") && line.debitAmountPaise > 0L
                        }
                        val partyLines = lines.filter { line ->
                            val ledger = ledgers[line.ledgerId] ?: return@filter false
                            ledger.accountType.equals("LIABILITY", true) &&
                                !ledger.ledgerName.contains("credit card", true) &&
                                !ledger.ledgerCode.startsWith("CC", true) &&
                                (line.debitAmountPaise > 0L || line.creditAmountPaise > 0L)
                        }
                        val merchant = partyLines.firstNotNullOfOrNull { ledgers[it.ledgerId]?.ledgerName }
                            ?: voucher.narration.takeIf { it.isNotBlank() }
                            ?: "Not specified"
                        val date = voucherEntries.maxOfOrNull { it.postingDate } ?: voucher.voucherDate
                        if (expenseLines.isNotEmpty()) {
                            expenses += ExpenseActivityRow(
                                voucherId = voucher.voucherId,
                                voucherNumber = voucher.voucherNumber,
                                voucherType = voucher.voucherType,
                                dateMillis = date,
                                merchant = merchant,
                                category = expenseLines.mapNotNull { ledgers[it.ledgerId]?.ledgerName }.distinct().joinToString(", "),
                                narration = voucher.narration,
                                amountPaise = expenseLines.sumOf { it.debitAmountPaise }
                            )
                        }
                        partyLines.filter { it.debitAmountPaise > 0L }.forEach partyLoop@ { partyLine ->
                            val party = ledgers[partyLine.ledgerId] ?: return@partyLoop
                            payments += ExpenseActivityRow(
                                voucherId = voucher.voucherId,
                                voucherNumber = voucher.voucherNumber,
                                voucherType = voucher.voucherType,
                                dateMillis = date,
                                merchant = party.ledgerName,
                                category = "Vendor / party ledger",
                                narration = voucher.narration,
                                amountPaise = partyLine.debitAmountPaise
                            )
                        }
                    }
                Pair(
                    expenses.sortedByDescending { it.dateMillis },
                    payments.sortedByDescending { it.dateMillis }
                )
            }
            expenseRows = result.first
            paymentRows = result.second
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
    val totalPaise = visibleRows.sumOf { it.amountPaise }
    val merchantTotals = visibleRows.groupBy { it.merchant }
        .mapValues { (_, rows) -> rows.sumOf { it.amountPaise } }
        .toList().sortedByDescending { it.second }

    fun csvEscape(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
    fun exportFile(uri: Uri?) {
        if (uri == null) return
        exportMessage = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val header = "Date,Voucher No,Merchant,Expense Category,Description,Amount (INR),Voucher Type"
                    val body = visibleRows.joinToString("\n") { row ->
                        val date = Instant.ofEpochMilli(row.dateMillis).atZone(ZoneId.systemDefault()).toLocalDate().toString()
                        listOf(
                            date, row.voucherNumber, row.merchant, row.category, row.narration,
                            BigDecimal.valueOf(row.amountPaise, 2).toPlainString(), row.voucherType
                        ).joinToString(",") { csvEscape(it) }
                    }
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                        it.write("\uFEFF")
                        it.write(header)
                        it.newLine()
                        it.write(body)
                    } ?: throw IllegalStateException("Unable to open the selected file.")
                }
                exportMessage = "CSV export saved with ${visibleRows.size} transaction(s)."
            } catch (exception: Exception) {
                exportMessage = exception.message ?: "Unable to export transactions."
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> exportFile(uri) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Expense & merchant analysis", style = MaterialTheme.typography.titleLarge)
        Text(
            "Review expense transactions by category and see payments posted against vendor / liability ledgers.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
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
            Button(
                onClick = {
                    val name = if (selectedTab == 0) "Expenses" else "Merchant-Payments"
                    exportLauncher.launch("$name-${appliedFrom}-to-${appliedTo}.csv")
                },
                enabled = !loading && visibleRows.isNotEmpty()
            ) { Text("Export CSV") }
        }
        if (loading) Text("Loading posted transactions...")
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        if (exportMessage.isNotBlank()) Text(exportMessage, color = MaterialTheme.colorScheme.primary)
        visibleRows.forEach { row ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(row.merchant, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(money(row.amountPaise), style = MaterialTheme.typography.titleSmall)
                    }
                    Text("${row.voucherNumber} • ${formatDate(row.dateMillis)} • ${row.voucherType}", style = MaterialTheme.typography.bodySmall)
                    if (row.category.isNotBlank()) Text(row.category, style = MaterialTheme.typography.bodySmall)
                    if (row.narration.isNotBlank()) Text(row.narration, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

private fun money(paise: Long): String = "₹" + BigDecimal.valueOf(paise, 2).toPlainString()

private fun formatDate(value: Long): String =
    DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN"))
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(value))
