package com.acctnaveen.familyaccounting.feature.reports

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.data.repository.FinancialReportRepository
import com.acctnaveen.familyaccounting.data.repository.ValidatedReportSnapshotRepository
import com.acctnaveen.familyaccounting.domain.accounting.AccountingVoucherClassification
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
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
    val vouchers: List<ProfitLossVoucherDetail>,
    val integrityIssueCount: Int,
    val reconciliationWarning: String?
)

@Composable
fun ProfitLossDrilldownScreen(refreshKey: Int = 0) {
    val context = LocalContext.current
    var report by remember { mutableStateOf<ProfitLossDrilldownData?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var sharedDrillDownRequest by remember { mutableStateOf<ReportDrillDownRequest?>(null) }
    var localRefreshKey by remember { mutableStateOf(0) }
    val money = remember { NumberFormat.getCurrencyInstance(Locale("en", "IN")) }

    LaunchedEffect(refreshKey, localRefreshKey) {
        loading = true
        error = ""
        try {
            val zone = ZoneId.of("Asia/Kolkata")
            val today = LocalDate.now(zone)
            val from = if (today.monthValue >= 4) LocalDate.of(today.year, 4, 1)
                else LocalDate.of(today.year - 1, 4, 1)
            val to = from.plusYears(1).minusDays(1)
            val startMillis = from.atStartOfDay(zone).toInstant().toEpochMilli()
            val endMillis = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
            // Use the canonical FinancialReportCalculator for the statement totals and
            // period ledger balances. The validated snapshot supplies voucher/source drill-downs.
            val financialReports = FinancialReportRepository(context.applicationContext)
                .getReports(startMillis, endMillis)
            val snapshot = ValidatedReportSnapshotRepository(context).load(startMillis, endMillis)
            val ledgers = snapshot.ledgers
            val vouchers = snapshot.vouchers
            val lines = snapshot.lines.filter { line ->
                val voucher = line.voucherId?.let(vouchers::get)
                voucher != null && !AccountingVoucherClassification.isYearEndClosingVoucher(
                    voucher.voucherType, voucher.narration
                )
            }

            val details = lines.groupBy { it.voucherId!! }.mapNotNull { (voucherId, voucherLines) ->
                val voucher = vouchers[voucherId] ?: return@mapNotNull null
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
                val hasStatementMatch = voucherLines.any { it.entryId in snapshot.matchedEntryIds }
                val linkedSource = voucherLines.firstNotNullOfOrNull { line ->
                    line.reversalOfVoucherId?.let(snapshot.sourceByVoucher::get)
                        ?: line.correctsVoucherId?.let(snapshot.sourceByVoucher::get)
                }
                val source = snapshot.sourceByVoucher[voucherId]
                    ?: linkedSource
                    ?: if (hasStatementMatch) "BANK STATEMENT" else "MANUAL / OTHER"
                ProfitLossVoucherDetail(
                    voucher = voucher,
                    source = source,
                    incomePaise = income,
                    expensePaise = expense,
                    lines = voucherLines.map { line ->
                        ProfitLossLineDetail(
                            ledgerId = line.ledgerId,
                            ledgerName = line.ledgerName ?: "Unknown ledger",
                            debitPaise = line.debitAmountPaise,
                            creditPaise = line.creditAmountPaise
                        )
                    }
                )
            }

            val ledgerSummaries = financialReports.profitLossLedgerRows.mapNotNull { row ->
                val type = normalizeProfitLossAccountType(row.accountType)
                if (type != "INCOME" && type != "EXPENSE") return@mapNotNull null
                val amount = if (type == "INCOME") {
                    Math.subtractExact(row.totalCreditPaise, row.totalDebitPaise)
                } else {
                    Math.subtractExact(row.totalDebitPaise, row.totalCreditPaise)
                }
                if (amount == 0L) null else ProfitLossLedgerSummary(
                    row.ledgerId, row.ledgerName, type, amount
                )
            }.sortedWith(
                compareBy<ProfitLossLedgerSummary> { if (it.accountType == "INCOME") 0 else 1 }
                    .thenByDescending { it.amountPaise }
            )

            val sourceSummaries = details.groupBy { it.source }.map { (source, rows) ->
                ProfitLossSourceSummary(
                    source = source,
                    incomePaise = rows.fold(0L) { total, row -> Math.addExact(total, row.incomePaise) },
                    expensePaise = rows.fold(0L) { total, row -> Math.addExact(total, row.expensePaise) }
                )
            }.sortedBy { it.source }

            val voucherIncome = details.fold(0L) { total, row -> Math.addExact(total, row.incomePaise) }
            val voucherExpense = details.fold(0L) { total, row -> Math.addExact(total, row.expensePaise) }
            val canonicalIncome = financialReports.profitLoss.totalIncomePaise
            val canonicalExpense = financialReports.profitLoss.totalExpensePaise
            val reconciliationWarning = if (
                voucherIncome != canonicalIncome || voucherExpense != canonicalExpense
            ) {
                "Voucher detail does not reconcile to the canonical Profit & Loss totals. Refresh the report and review Accounting Data Integrity before relying on this breakdown."
            } else null

            report = ProfitLossDrilldownData(
                fromDate = from,
                toDate = to,
                incomePaise = canonicalIncome,
                expensePaise = canonicalExpense,
                ledgers = ledgerSummaries,
                sources = sourceSummaries,
                vouchers = details.sortedByDescending { it.voucher.voucherDate },
                integrityIssueCount = financialReports.integrityIssues.size,
                reconciliationWarning = reconciliationWarning
            )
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
        FinanceScreenHero(
            eyebrow = "FINANCIAL STATEMENT • DETAILED",
            title = "Profit & Loss",
            description = current?.let { "Financial year ${it.fromDate} to ${it.toDate} • income, expenses, ledger and source breakdown" }
                ?: "Detailed income and expense analysis from validated posted journal lines."
        )
        if (loading) {
            CircularProgressIndicator()
        } else if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        } else if (current != null) {
            Text("Financial year: ${current.fromDate} to ${current.toDate}", style = MaterialTheme.typography.bodySmall)
            current.reconciliationWarning?.let { warning ->
                Text(warning, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (current.integrityIssueCount > 0) {
                Text(
                    "${current.integrityIssueCount} invalid or incomplete journal record(s) were excluded from this report. Review Accounting Data Integrity in Settings.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                "Refunds and reversals reduce the original ledger category; negative balances are shown as contra balances, not silently moved to another account type.",
                style = MaterialTheme.typography.bodySmall
            )
            val net = Math.subtractExact(current.incomePaise, current.expensePaise)
            val profitLossExportRows = buildList {
                add(listOf(
                    "Summary", "Total", "",
                    BigDecimal.valueOf(current.incomePaise, 2).toPlainString(),
                    BigDecimal.valueOf(current.expensePaise, 2).toPlainString(),
                    BigDecimal.valueOf(net, 2).toPlainString()
                ))
                current.ledgers.forEach { row ->
                    val income = if (row.accountType == "INCOME") row.amountPaise else 0L
                    val expense = if (row.accountType == "EXPENSE") row.amountPaise else 0L
                    add(listOf(
                        "Ledger", row.ledgerName, row.accountType,
                        BigDecimal.valueOf(income, 2).toPlainString(),
                        BigDecimal.valueOf(expense, 2).toPlainString(),
                        BigDecimal.valueOf(Math.subtractExact(income, expense), 2).toPlainString()
                    ))
                }
                current.sources.forEach { row ->
                    add(listOf(
                        "Source", row.source, "",
                        BigDecimal.valueOf(row.incomePaise, 2).toPlainString(),
                        BigDecimal.valueOf(row.expensePaise, 2).toPlainString(),
                        BigDecimal.valueOf(Math.subtractExact(row.incomePaise, row.expensePaise), 2).toPlainString()
                    ))
                }
                current.vouchers.forEach { row ->
                    add(listOf(
                        "Voucher", "${formatProfitLossDate(row.voucher.voucherDate)} • ${row.voucher.voucherNumber} • ${row.voucher.narration}", row.source,
                        BigDecimal.valueOf(row.incomePaise, 2).toPlainString(),
                        BigDecimal.valueOf(row.expensePaise, 2).toPlainString(),
                        BigDecimal.valueOf(Math.subtractExact(row.incomePaise, row.expensePaise), 2).toPlainString()
                    ))
                }
            }
            ReportTableExcelExportActions(
                reportTitle = "Profit and Loss Detailed ${current.fromDate} to ${current.toDate}",
                headers = listOf("Section", "Particulars", "Account Type / Source", "Income", "Expense", "Net"),
                rows = profitLossExportRows,
                numericColumns = setOf(3, 4, 5),
                currencyColumns = setOf(3, 4, 5)
            )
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
                    val zone = ZoneId.of("Asia/Kolkata")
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
                    val zone = ZoneId.of("Asia/Kolkata")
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
            Text("Voucher-wise detail", style = MaterialTheme.typography.titleMedium)
            if (current.vouchers.isEmpty()) {
                Text("No income or expense vouchers were posted in this financial year.")
            } else {
                current.vouchers.forEach { row ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            val zone = ZoneId.of("Asia/Kolkata")
                            sharedDrillDownRequest = ReportDrillDownRequest(
                                title = "${row.voucher.voucherNumber} — ${row.source}",
                                ledgerIds = emptySet(),
                                fromDateInclusive = current.fromDate.atStartOfDay(zone).toInstant().toEpochMilli(),
                                toDateInclusive = current.toDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L,
                                voucherIds = setOf(row.voucher.voucherId)
                            )
                        }
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${formatProfitLossDate(row.voucher.voucherDate)} • ${row.voucher.voucherNumber}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(row.voucher.narration, style = MaterialTheme.typography.bodyMedium)
                            Text("Source: ${row.source}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            SummaryLine("Income", money.format(BigDecimal.valueOf(row.incomePaise, 2)))
                            SummaryLine("Expense", money.format(BigDecimal.valueOf(row.expensePaise, 2)))
                        }
                    }
                }
            }
            Text("Tap a ledger, source or voucher to inspect the original journal lines and complete Dr/Cr impact.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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


private fun formatProfitLossDate(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.of("Asia/Kolkata"))
        .toLocalDate()
        .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN")))
