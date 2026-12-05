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
import com.acctnaveen.familyaccounting.domain.reporting.MerchantSpendingRow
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
    val indiaZone = remember { ZoneId.of("Asia/Kolkata") }
    val period = remember { FinancialYearCalculator.forDate(LocalDate.now(indiaZone)) }
    val startDate = remember(period) {
        period.startDate.atStartOfDay(indiaZone).toInstant().toEpochMilli()
    }
    val endDate = remember(period) {
        period.endDate.plusDays(1).atStartOfDay(indiaZone).toInstant().toEpochMilli() - 1L
    }

    var rows by remember { mutableStateOf<List<MerchantSpendingRow>>(emptyList()) }
    var total by remember { mutableStateOf(0L) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var integrityWarningCount by remember { mutableStateOf(0) }

    LaunchedEffect(refreshKey, startDate, endDate) {
        loading = true
        error = ""
        try {
            val snapshot = repository.load(startDate, endDate)
            rows = snapshot.calculation.rows
            total = snapshot.calculation.totalExpensePaise
            integrityWarningCount = snapshot.quarantinedEntryCount
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            rows = emptyList()
            total = 0L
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
            "Financial year ${period.label}. This view uses confirmed SMS payees linked to integrity-validated posted expense entries. Reversals and corrected vouchers are attributed to the original payee.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (loading) {
            CircularProgressIndicator()
        } else if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        } else {
            if (integrityWarningCount > 0) {
                Text(
                    "$integrityWarningCount invalid journal entry group(s) were excluded. Review Settings → Data Integrity.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Identified merchant spending", style = MaterialTheme.typography.labelLarge)
                    Text(formatMerchantMoney(total), style = MaterialTheme.typography.headlineMedium)
                    Text("${rows.sumOf { it.transactionCount }} posted movements across ${rows.size} payees")
                }
            }
            if (rows.isEmpty()) {
                Text("No posted SMS transactions with a confirmed merchant/payee were found in this financial year.")
            } else {
                rows.forEach { row ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(row.merchant, style = MaterialTheme.typography.titleMedium)
                            Text(formatMerchantMoney(row.totalExpensePaise), style = MaterialTheme.typography.titleLarge)
                            Text("${row.transactionCount} posted movements", style = MaterialTheme.typography.bodySmall)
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
