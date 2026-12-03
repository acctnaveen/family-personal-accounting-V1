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
import com.acctnaveen.familyaccounting.domain.accounting.FinancialYearCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private data class MerchantSpendRow(
    val merchant: String,
    val totalExpensePaise: Long,
    val transactionCount: Int
)

@Composable
fun MerchantSpendingReportScreen(refreshKey: Int = 0) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<MerchantSpendRow>>(emptyList()) }
    var total by remember { mutableStateOf(0L) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val period = remember { FinancialYearCalculator.forDate(LocalDate.now()) }

    LaunchedEffect(refreshKey) {
        loading = true
        error = ""
        try {
            val result = withContext(Dispatchers.IO) {
                val db = DatabaseProvider.getDatabase(context.applicationContext)
                val ledgers = db.ledgerDao().getAll().associateBy { it.ledgerId }
                val expenseIds = ledgers.values.filter {
                    it.accountType.equals("EXPENSE", true) ||
                        it.accountType.equals("EXPENSES", true) ||
                        it.accountType.equals("COST", true)
                }.map { it.ledgerId }.toSet()
                val vouchers = db.voucherDao().getAll().associateBy { it.voucherId }
                val entries = db.journalEntryDao().getAll()
                val entryById = entries.associateBy { it.entryId }
                val lines = if (entries.isEmpty()) emptyList()
                    else db.journalLineDao().getByEntryIds(entries.map { it.entryId })
                val expenseByVoucher = lines.groupBy { entryById[it.entryId]?.voucherId.orEmpty() }
                    .mapValues { (_, voucherLines) ->
                        voucherLines.filter { it.ledgerId in expenseIds }.fold(0L) { sum, line ->
                            Math.addExact(sum, Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise))
                        }.coerceAtLeast(0L)
                    }
                val start = period.startDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val end = period.endDate.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L
                val drafts = db.draftTransactionDao().getPostedForCategoryLearning().filter { draft ->
                    val voucher = draft.postedVoucherId?.let { vouchers[it] }
                    voucher != null && voucher.voucherDate in start..end &&
                        !draft.merchantOrParty.isNullOrBlank() &&
                        draft.direction.equals("DEBIT", ignoreCase = true) &&
                        draft.confirmedPurpose.orEmpty() !in setOf("LOAN_GIVEN", "LOAN_RECEIVED", "LOAN_REPAYMENT", "LOAN_RECOVERY", "OWN_ACCOUNT_TRANSFER", "CASH_WITHDRAWAL", "CASH_DEPOSIT", "CARD_BILL_SETTLEMENT", "REFUND")
                }.distinctBy { it.postedVoucherId }
                val valid = drafts.mapNotNull { draft ->
                    val voucherId = draft.postedVoucherId ?: return@mapNotNull null
                    val expense = expenseByVoucher[voucherId] ?: 0L
                    val attributableExpense = minOf(expense, draft.amountPaise)
                    if (attributableExpense <= 0L) null else draft to attributableExpense
                }
                val grouped = valid.groupBy { it.first.merchantOrParty!!.trim().lowercase(Locale.ROOT) }
                    .map { (_, items) ->
                        MerchantSpendRow(
                            merchant = items.first().first.merchantOrParty!!.trim(),
                            totalExpensePaise = items.fold(0L) { sum, item -> Math.addExact(sum, item.second) },
                            transactionCount = items.size
                        )
                    }.sortedByDescending { it.totalExpensePaise }
                grouped to grouped.fold(0L) { sum, item -> Math.addExact(sum, item.totalExpensePaise) }
            }
            rows = result.first
            total = result.second
        } catch (exception: Exception) {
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
            "Financial year ${period.label}. This view uses posted SMS-originated transactions with an identified payee and an expense ledger. It does not infer a merchant from free-text narration.",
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
                    Text("Identified merchant spending", style = MaterialTheme.typography.labelLarge)
                    Text(formatMerchantMoney(total), style = MaterialTheme.typography.headlineMedium)
                    Text("${rows.sumOf { it.transactionCount }} posted transactions across ${rows.size} payees")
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
