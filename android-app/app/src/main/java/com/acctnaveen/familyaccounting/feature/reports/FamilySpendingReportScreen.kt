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

private data class FamilyMemberSpendingRow(
    val memberName: String,
    val totalAllocatedPaise: Long,
    val allocationCount: Int
)

@Composable
fun FamilySpendingReportScreen(refreshKey: Int = 0) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<FamilyMemberSpendingRow>>(emptyList()) }
    var totalAllocated by remember { mutableStateOf(0L) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val period = remember { FinancialYearCalculator.forDate(LocalDate.now()) }

    LaunchedEffect(refreshKey) {
        loading = true
        error = ""
        try {
            val result = withContext(Dispatchers.IO) {
                val database = DatabaseProvider.getDatabase(context.applicationContext)
                val members = database.familyMemberDao().getAll().associateBy { it.memberId }
                val vouchers = database.voucherDao().getAll().associateBy { it.voucherId }
                val start = period.startDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val end = period.endDate.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L
                val allocations = database.expenseAllocationDao().getAll().filter { allocation ->
                    val voucher = vouchers[allocation.voucherId]
                    voucher != null && voucher.voucherDate in start..end
                }
                val grouped = allocations.groupBy { it.memberId }.map { (memberId, memberAllocations) ->
                    FamilyMemberSpendingRow(
                        memberName = members[memberId]?.displayName ?: "Unknown family member",
                        totalAllocatedPaise = memberAllocations.fold(0L) { total, item ->
                            Math.addExact(total, item.allocatedAmountPaise)
                        },
                        allocationCount = memberAllocations.size
                    )
                }.sortedByDescending { it.totalAllocatedPaise }
                grouped to allocations.fold(0L) { total, item ->
                    Math.addExact(total, item.allocatedAmountPaise)
                }
            }
            rows = result.first
            totalAllocated = result.second
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to load family allocation report."
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Family spending allocation", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Financial year ${period.label}. This report totals only expenses explicitly allocated to family members; it does not assume that every household expense has been allocated.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (loading) {
            CircularProgressIndicator()
        } else if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
        } else {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Total allocated spending", style = MaterialTheme.typography.labelLarge)
                    Text(formatFamilyMoney(totalAllocated), style = MaterialTheme.typography.headlineMedium)
                    Text("${rows.sumOf { it.allocationCount }} allocations across ${rows.size} members")
                }
            }
            if (rows.isEmpty()) {
                Text("No family expense allocations were recorded in this financial year. Add allocations to expense vouchers to build this report.")
            } else {
                rows.forEach { row ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(row.memberName, style = MaterialTheme.typography.titleMedium)
                            Text(formatFamilyMoney(row.totalAllocatedPaise), style = MaterialTheme.typography.titleLarge)
                            Text("${row.allocationCount} allocated expense entries", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private fun formatFamilyMoney(paise: Long): String =
    java.text.NumberFormat.getCurrencyInstance(Locale("en", "IN"))
        .format(BigDecimal.valueOf(paise, 2))
