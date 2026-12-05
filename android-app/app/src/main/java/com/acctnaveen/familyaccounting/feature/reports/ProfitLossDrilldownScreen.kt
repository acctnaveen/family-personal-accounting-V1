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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.AccountingVoucherClassification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private fun normalizeProfitLossAccountType(value: String): String = when (value.trim().uppercase(Locale.ROOT)) {
    "INCOME", "REVENUE", "SALES" -> "INCOME"
    "EXPENSE", "EXPENSES", "COST" -> "EXPENSE"
    else -> "UNKNOWN"
}

private data class ProfitLossLineDetail(
    val ledgerId: String,
    val ledgerName: String,
    val debitPaise: Long,
    val creditPaise: Long
)
private data class ProfitLossVoucherDetail(
    val voucher: VoucherEntity,
    val source: String,
    val incomePaise: Long,
    val expensePaise: Long,
    val lines: List<ProfitLossLineDetail>
)
private data class ProfitLossLedgerSummary(
    val ledgerId: String,
    val ledgerName: String,
    val accountType: String,
    val amountPaise: Long
)
private data class ProfitLossSourceSummary(
    val source: String,
    val incomePaise: Long,
    val expensePaise: Long
)
private data class ProfitLossDrilldownData(
    val fromDate: LocalDate,
    val toDate: LocalDate,
    val incomePaise: Long,
    val expensePaise: Long,
    val ledgers: List<ProfitLossLedgerSummary>,
    val sources: List<ProfitLossSourceSummary>,
    val vouchers: List<ProfitLossVoucherDetail>
)

@Composable
fun ProfitLossDrilldownScreen(refreshKey: Int = 0) {
    val context = LocalContext.current
    var report by remember { mutableStateOf<ProfitLossDrilldownData?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var detailTitle by remember { mutableStateOf<String?>(null) }
    var detailVouchers by remember { mutableStateOf<List<ProfitLossVoucherDetail>>(emptyList()) }
    var sharedDrillDownRequest by remember { mutableStateOf<ReportDrillDownRequest?>(null) }
    var localRefreshKey by remember { mutableStateOf(0) }
    val money = remember { NumberFormat.getCurrencyInstance(Locale("en", "IN")) }

    LaunchedEffect(refreshKey, localRefreshKey) {
        loading = true
        error = ""
        try {
            report = withContext(Dispatchers.IO) {
                val db = DatabaseProvider.getDatabase(context.applicationContext)
                val today = LocalDate.now()
                val from = if (today.monthValue >= 4) LocalDate.of(today.year, 4, 1)
                    else LocalDate.of(today.year - 1, 4, 1)
                val to = from.plusYears(1).minusDays(1)
                val zone = ZoneId.systemDefault()
                val startMillis = from.atStartOfDay(zone).toInstant().toEpochMilli()
                val endMillis = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

                val ledgers = db.ledgerDao().getAll().associateBy { it.ledgerId }
                val vouchers = db.voucherDao().getAll().associateBy { it.voucherId }
                val entries = db.journalEntryDao().getAll().filter { entry ->
                    entry.postingDate in startMillis..endMillis &&
                        !AccountingVoucherClassification.isYearEndClosingVoucher(
                            vouchers[entry.voucherId]?.voucherType,
                            vouchers[entry.voucherId]?.narration
                        )
                }
                val entryIds = entries.map { it.entryId }.toSet()
                val lines = db.journalLineDao().getAll().filter { it.entryId in entryIds }
                val entriesByVoucher = entries.groupBy { it.voucherId }
                val linesByEntry = lines.groupBy { it.entryId }
                val drafts = db.draftTransactionDao().getAll().first()
                val statementRows = db.bankStatementTransactionDao().getAllSnapshot()
                val sourceByVoucher = mutableMapOf<String, String>()
                drafts.filter { !it.postedVoucherId.isNullOrBlank() }.forEach {
                    sourceByVoucher.putIfAbsent(it.postedVoucherId!!, it.sourceType.uppercase(Locale.ROOT))
                }

                val details = vouchers.values.mapNotNull { voucher ->
                    val voucherEntries = entriesByVoucher[voucher.voucherId].orEmpty()
                    if (voucherEntries.isEmpty()) return@mapNotNull null
                    val voucherLines = voucherEntries.flatMap { linesByEntry[it.entryId].orEmpty() }
                    var income = 0L
                    var expense = 0L
                    voucherLines.groupBy { it.ledgerId }.forEach { (ledgerId, accountLines) ->
                        when (normalizeProfitLossAccountType(ledgers[ledgerId]?.accountType.orEmpty())) {
                            "INCOME" -> income = accountLines.fold(income) { total, line ->
                                Math.addExact(total, Math.subtractExact(line.creditAmountPaise, line.debitAmountPaise))
                            }
                            "EXPENSE" -> expense = accountLines.fold(expense) { total, line ->
                                Math.addExact(total, Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise))
                            }
                        }
                    }
                    if (income == 0L && expense == 0L) return@mapNotNull null
                    val hasStatementMatch = voucherEntries.any { entry ->
                        statementRows.any { it.status == "MATCHED" && it.matchedJournalEntryId == entry.entryId }
                    }
                    val source = sourceByVoucher[voucher.voucherId]
                        ?: if (hasStatementMatch) "BANK STATEMENT" else "MANUAL / OTHER"
                    ProfitLossVoucherDetail(
                        voucher = voucher,
                        source = source,
                        incomePaise = income,
                        expensePaise = expense,
                        lines = voucherLines.map { line ->
                            ProfitLossLineDetail(
                                ledgerId = line.ledgerId,
                                ledgerName = ledgers[line.ledgerId]?.ledgerName ?: "Unknown ledger",
                                debitPaise = line.debitAmountPaise,
                                creditPaise = line.creditAmountPaise
                            )
                        }
                    )
                }

                val ledgerSummaries = lines.groupBy { it.ledgerId }.mapNotNull { (ledgerId, ledgerLines) ->
                    val ledger = ledgers[ledgerId] ?: return@mapNotNull null
                    val type = normalizeProfitLossAccountType(ledger.accountType)
                    if (type != "INCOME" && type != "EXPENSE") return@mapNotNull null
                    val amount = if (type == "INCOME") {
                        ledgerLines.fold(0L) { total, line ->
                            Math.addExact(total, Math.subtractExact(line.creditAmountPaise, line.debitAmountPaise))
                        }
                    } else {
                        ledgerLines.fold(0L) { total, line ->
                            Math.addExact(total, Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise))
                        }
                    }
                    if (amount == 0L) null else ProfitLossLedgerSummary(ledgerId, ledger.ledgerName, type, amount)
                }.sortedWith(compareBy<ProfitLossLedgerSummary> { it.accountType }.thenByDescending { it.amountPaise })

                val sourceSummaries = details.groupBy { it.source }.map { (source, rows) ->
                    ProfitLossSourceSummary(
                        source = source,
                        incomePaise = rows.fold(0L) { total, row -> Math.addExact(total, row.incomePaise) },
                        expensePaise = rows.fold(0L) { total, row -> Math.addExact(total, row.expensePaise) }
                    )
                }.sortedBy { it.source }

                ProfitLossDrilldownData(
                    fromDate = from,
                    toDate = to,
                    incomePaise = details.fold(0L) { total, row -> Math.addExact(total, row.incomePaise) },
                    expensePaise = details.fold(0L) { total, row -> Math.addExact(total, row.expensePaise) },
                    ledgers = ledgerSummaries,
                    sources = sourceSummaries,
                    vouchers = details.sortedByDescending { it.voucher.voucherDate }
                )
            }
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to load Profit & Loss details."
        } finally {
            loading = false
        }
    }

    val current = report
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Profit & Loss — detailed view", style = MaterialTheme.typography.titleLarge)
        if (loading) {
            CircularProgressIndicator()
        } else if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        } else if (current != null) {
            Text("Financial year: ${current.fromDate} to ${current.toDate}", style = MaterialTheme.typography.bodySmall)
            Text(
                "Refunds and reversals reduce the original ledger category; negative balances are shown as contra balances, not silently moved to another account type.",
                style = MaterialTheme.typography.bodySmall
            )
            val net = Math.subtractExact(current.incomePaise, current.expensePaise)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SummaryLine("Total income", money.format(BigDecimal.valueOf(current.incomePaise, 2)))
                    SummaryLine("Total expenses", money.format(BigDecimal.valueOf(current.expensePaise, 2)))
                    SummaryLine("Net surplus / (deficit)", money.format(BigDecimal.valueOf(net, 2)))
                }
            }
            Text("General-ledger wise", style = MaterialTheme.typography.titleMedium)
            if (current.ledgers.isEmpty()) Text("No income or expense postings in this financial year.")
            current.ledgers.forEach { row ->
                Card(modifier = Modifier.fillMaxWidth().clickable {
                    val zone = ZoneId.systemDefault()
                    sharedDrillDownRequest = ReportDrillDownRequest(
                        title = "${row.ledgerName} — income and expense transactions",
                        ledgerIds = setOf(row.ledgerId),
                        fromDateInclusive = current.fromDate.atStartOfDay(zone).toInstant().toEpochMilli(),
                        toDateInclusive = current.toDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
                    )
                }) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.ledgerName, style = MaterialTheme.typography.bodyLarge)
                            Text(row.accountType, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(money.format(BigDecimal.valueOf(row.amountPaise, 2)))
                    }
                }
            }
            Text("Source wise", style = MaterialTheme.typography.titleMedium)
            current.sources.forEach { row ->
                Card(modifier = Modifier.fillMaxWidth().clickable {
                    val zone = ZoneId.systemDefault()
                    val sourceVoucherIds = current.vouchers.filter { it.source == row.source }
                        .map { it.voucher.voucherId }.toSet()
                    sharedDrillDownRequest = ReportDrillDownRequest(
                        title = "${row.source} — income and expense transactions",
                        ledgerIds = emptySet(),
                        fromDateInclusive = current.fromDate.atStartOfDay(zone).toInstant().toEpochMilli(),
                        toDateInclusive = current.toDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L,
                        voucherIds = sourceVoucherIds
                    )
                }) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(row.source, style = MaterialTheme.typography.bodyLarge)
                        SummaryLine("Income", money.format(BigDecimal.valueOf(row.incomePaise, 2)))
                        SummaryLine("Expense", money.format(BigDecimal.valueOf(row.expensePaise, 2)))
                    }
                }
            }
            Text("Tap any ledger or source to see the original vouchers and every Dr/Cr ledger line.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (detailTitle != null) {
        AlertDialog(
            onDismissRequest = { detailTitle = null },
            title = { Text(detailTitle!!) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (detailVouchers.isEmpty()) Text("No voucher details found.")
                    detailVouchers.forEach { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${item.voucher.voucherNumber} • ${item.voucher.voucherType}", style = MaterialTheme.typography.titleSmall)
                            Text(item.voucher.narration, style = MaterialTheme.typography.bodySmall)
                            Text("Source: ${item.source}", style = MaterialTheme.typography.labelSmall)
                            item.lines.forEach { line ->
                                if (line.debitPaise > 0L) Text("Dr  ${line.ledgerName}  ${money.format(BigDecimal.valueOf(line.debitPaise, 2))}")
                                if (line.creditPaise > 0L) Text("Cr  ${line.ledgerName}  ${money.format(BigDecimal.valueOf(line.creditPaise, 2))}")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { detailTitle = null }) { Text("Close") } }
        )
    }

    sharedDrillDownRequest?.let { request ->
        ReportDrillDownDialog(
            request = request,
            onDismiss = { sharedDrillDownRequest = null },
            onDataChanged = {
                sharedDrillDownRequest = null
                localRefreshKey++
            }
        )
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
