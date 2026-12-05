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
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private data class RecurringPatternRow(
    val counterparty: String,
    val purpose: String,
    val direction: String,
    val monthsSeen: Int,
    val transactionCount: Int,
    val averageAmountPaise: Long,
    val latestDate: Long
)

@Composable
fun RecurringPatternReportScreen(refreshKey: Int = 0) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<RecurringPatternRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(refreshKey) {
        loading = true
        error = ""
        try {
            rows = withContext(Dispatchers.IO) {
                val today = LocalDate.now()
                val cutoff = today.minusMonths(6)
                    .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val endOfToday = today.plusDays(1).atStartOfDay(ZoneId.systemDefault())
                    .toInstant().toEpochMilli() - 1L
                val drafts = DatabaseProvider.getDatabase(context.applicationContext)
                    .draftTransactionDao().getAll().first()
                    .filter {
                        it.status == "POSTED" &&
                            it.sourceType == "SMS" &&
                            it.transactionDate in cutoff..endOfToday &&
                            !it.merchantOrParty.isNullOrBlank() &&
                            it.confirmedPurpose !in setOf(
                                "LOAN_GIVEN", "LOAN_RECEIVED", "LOAN_REPAYMENT",
                                "LOAN_RECOVERY", "OWN_ACCOUNT_TRANSFER",
                                "CASH_WITHDRAWAL", "CASH_DEPOSIT", "CARD_BILL_SETTLEMENT",
                                "REFUND"
                            )
                    }
                drafts.groupBy {
                    listOf(
                        it.merchantOrParty!!.trim().lowercase(Locale.ROOT),
                        it.direction.uppercase(Locale.ROOT),
                        it.confirmedPurpose.orEmpty().uppercase(Locale.ROOT)
                    ).joinToString("|")
                }.mapNotNull { (_, transactions) ->
                    val months = transactions.map {
                        Instant.ofEpochMilli(it.transactionDate).atZone(ZoneId.systemDefault())
                            .toLocalDate().let { date -> date.year * 100 + date.monthValue }
                    }.distinct()
                    if (months.size < 3) return@mapNotNull null
                    val amountTotal = transactions.fold(0L) { total, item ->
                        Math.addExact(total, item.amountPaise)
                    }
                    RecurringPatternRow(
                        counterparty = transactions.first().merchantOrParty!!.trim(),
                        purpose = transactions.first().confirmedPurpose.orEmpty(),
                        direction = transactions.first().direction,
                        monthsSeen = months.size,
                        transactionCount = transactions.size,
                        averageAmountPaise = amountTotal / transactions.size,
                        latestDate = transactions.maxOf { it.transactionDate }
                    )
                }.sortedWith(compareByDescending<RecurringPatternRow> { it.monthsSeen }
                    .thenByDescending { it.transactionCount })
            }
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to analyse recurring patterns."
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Potential recurring payments and income", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Pattern detection from your posted SMS-originated records over the last six months. These are suggestions only, not confirmed mandates or scheduled transactions. No automatic voucher is created.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (loading) {
            CircularProgressIndicator()
        } else if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        } else if (rows.isEmpty()) {
            Text("No repeated monthly pattern found yet. More confirmed posted transactions may be needed.")
            ReportTableExcelExportActions(
                reportTitle = "Recurring Patterns",
                headers = listOf("Counterparty", "Purpose", "Direction", "Months Seen", "Transactions", "Average Amount", "Latest Date"),
                rows = emptyList(),
                numericColumns = setOf(3, 4),
                currencyColumns = setOf(5)
            )
        } else {
            ReportTableExcelExportActions(
                reportTitle = "Recurring Patterns",
                headers = listOf("Counterparty", "Purpose", "Direction", "Months Seen", "Transactions", "Average Amount", "Latest Date"),
                rows = rows.map { row ->
                    listOf(
                        row.counterparty,
                        row.purpose,
                        row.direction,
                        row.monthsSeen.toString(),
                        row.transactionCount.toString(),
                        BigDecimal.valueOf(row.averageAmountPaise, 2).toPlainString(),
                        Instant.ofEpochMilli(row.latestDate).atZone(ZoneId.systemDefault()).toLocalDate().toString()
                    )
                },
                numericColumns = setOf(3, 4),
                currencyColumns = setOf(5)
            )
            rows.forEach { row ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(row.counterparty, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${row.direction} • ${row.purpose.replace('_', ' ')}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Average amount: ${formatRecurringMoney(row.averageAmountPaise)}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "Seen in ${row.monthsSeen} different months • ${row.transactionCount} transactions",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Latest: ${Instant.ofEpochMilli(row.latestDate).atZone(ZoneId.systemDefault()).toLocalDate()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun formatRecurringMoney(paise: Long): String =
    java.text.NumberFormat.getCurrencyInstance(Locale("en", "IN"))
        .format(BigDecimal.valueOf(paise, 2))
