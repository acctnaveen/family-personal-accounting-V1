package com.acctnaveen.familyaccounting.feature.reports

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero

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
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

internal fun recurringPatternDateRange(nowEpochMillis: Long): LongRange {
    val today = Instant.ofEpochMilli(nowEpochMillis).atZone(IndianDateTime.zone).toLocalDate()
    return IndianDateTime.startOfDay(today.minusMonths(6))..IndianDateTime.endOfDay(today)
}

internal fun recurringPatternDate(epochMillis: Long): LocalDate =
    Instant.ofEpochMilli(epochMillis).atZone(IndianDateTime.zone).toLocalDate()

internal fun isRecurringPatternCandidate(
    draft: com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
): Boolean {
    val purpose = draft.confirmedPurpose.orEmpty().uppercase(Locale.ROOT)
    val eventKind = draft.eventKind.uppercase(Locale.ROOT)
    return draft.status == "POSTED" &&
        draft.sourceType == "SMS" &&
        draft.amountPaise > 0L &&
        draft.currencyCode.equals("INR", ignoreCase = true) &&
        draft.direction.uppercase(Locale.ROOT) in setOf("DEBIT", "CREDIT") &&
        !draft.merchantOrParty.isNullOrBlank() &&
        eventKind !in setOf(
            "REFUND", "REVERSAL", "FAILED_TRANSACTION", "UPCOMING_REMINDER",
            "BALANCE_INFORMATION", "MANDATE_INFORMATION", "NON_FINANCIAL"
        ) &&
        purpose !in setOf(
            "LOAN_GIVEN", "LOAN_RECEIVED", "LOAN_REPAYMENT",
            "LOAN_RECOVERY", "OWN_ACCOUNT_TRANSFER",
            "CASH_WITHDRAWAL", "CASH_DEPOSIT", "CARD_BILL_SETTLEMENT",
            "REFUND", "REVERSAL"
        )
}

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
                val dateRange = recurringPatternDateRange(System.currentTimeMillis())
                val drafts = DatabaseProvider.getDatabase(context.applicationContext)
                    .draftTransactionDao().getAll().first()
                    .filter { it.transactionDate in dateRange && isRecurringPatternCandidate(it) }
                drafts.groupBy {
                    listOf(
                        it.merchantOrParty!!.trim().lowercase(Locale.ROOT),
                        it.direction.uppercase(Locale.ROOT),
                        it.confirmedPurpose.orEmpty().uppercase(Locale.ROOT)
                    ).joinToString("|")
                }.mapNotNull { (_, transactions) ->
                    val months = transactions.map {
                        Instant.ofEpochMilli(it.transactionDate).atZone(IndianDateTime.zone)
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
        FinanceScreenHero(
            eyebrow = "PERSONAL FINANCIAL AUTOMATION • LAST SIX MONTHS",
            title = "Recurring Payment Patterns",
            description = "Suggestions from posted SMS-originated records only. These are not confirmed mandates and never create vouchers automatically."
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
                        recurringPatternDate(row.latestDate).toString()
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
                            "Latest: ${recurringPatternDate(row.latestDate)}",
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
