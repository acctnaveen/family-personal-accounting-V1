package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.acctnaveen.familyaccounting.data.repository.MerchantSpendingReportRepository
import com.acctnaveen.familyaccounting.domain.accounting.FinancialYearCalculator
import kotlinx.coroutines.CancellationException
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@Composable
fun MerchantSpendingReportScreen(refreshKey: Int = 0) {
    val context = LocalContext.current
    val repository = remember(context) {
        MerchantSpendingReportRepository(context.applicationContext)
    }
    var rows by remember { mutableStateOf<List<com.acctnaveen.familyaccounting.domain.reporting.MerchantSpendingRow>>(emptyList()) }
    var total by remember { mutableStateOf(0L) }
    var transactionCount by remember { mutableStateOf(0) }
    var quarantinedEntryCount by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val reportingZone = remember { ZoneId.of("Asia/Kolkata") }
    val period = remember {
        FinancialYearCalculator.forDate(LocalDate.now(reportingZone))
    }

    LaunchedEffect(refreshKey, period) {
        loading = true
        error = ""
        try {
            val start = period.startDate.atStartOfDay(reportingZone).toInstant().toEpochMilli()
            val end = period.endDate.plusDays(1).atStartOfDay(reportingZone).toInstant().toEpochMilli() - 1L
            val report = repository.getReport(start, end)
            rows = report.rows
            total = report.totalExpensePaise
            transactionCount = report.transactionCount
            quarantinedEntryCount = report.quarantinedEntryCount
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            rows = emptyList()
            total = 0L
            transactionCount = 0
            quarantinedEntryCount = 0
            error = exception.message ?: "Unable to load merchant spending."
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Spending by merchant / payee", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Financial year ${period.label}. Merchant names come from confirmed SMS review; amounts come only from integrity-validated posted expense ledgers. Refunds reduce net spending.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (loading) {
            CircularProgressIndicator()
        } else if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        } else {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Net identified merchant spending", style = MaterialTheme.typography.labelLarge)
                    Text(formatMerchantMoney(total), style = MaterialTheme.typography.headlineMedium)
                    Text("$transactionCount posted transactions across ${rows.size} payees")
                }
            }
            if (quarantinedEntryCount > 0) {
                Text(
                    "$quarantinedEntryCount invalid journal entry group(s) were excluded. Review Settings → Data Integrity.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            ReportTableExcelExportActions(
                reportTitle = "Merchant Spending",
                headers = listOf("Merchant / Payee", "Net Spending", "Transaction Count"),
                rows = rows.map { row ->
                    listOf(
                        row.merchant,
                        BigDecimal.valueOf(row.totalExpensePaise, 2).toPlainString(),
                        row.transactionCount.toString()
                    )
                },
                numericColumns = setOf(2),
                currencyColumns = setOf(1)
            )
            if (rows.isEmpty()) {
                Text("No posted SMS transactions with a confirmed merchant/payee were found in this financial year.")
            } else {
                rows.forEach { row ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(row.merchant, style = MaterialTheme.typography.titleMedium)
                            Text(formatMerchantMoney(row.totalExpensePaise), style = MaterialTheme.typography.titleLarge)
                            Text("${row.transactionCount} posted transactions", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private fun formatMerchantMoney(paise: Long): String =
    java.text.NumberFormat.getCurrencyInstance(Locale("en", "IN"))
        .format(BigDecimal.valueOf(paise, 2))
