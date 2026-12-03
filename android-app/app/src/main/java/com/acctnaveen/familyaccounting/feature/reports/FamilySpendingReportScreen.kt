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
    var invalidAllocationVouchers by remember { mutableStateOf(0) }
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
                val ledgers = database.ledgerDao().getAll().associateBy { it.ledgerId }
                val entries = database.journalEntryDao().getAll()
                val voucherIdByEntryId = entries.associate { entry -> entry.entryId to entry.voucherId }
                val allEntryIds = entries.map { it.entryId }
                val journalLines = if (allEntryIds.isEmpty()) emptyList()
                    else database.journalLineDao().getByEntryIds(allEntryIds)
                val expenseLedgerIds = ledgers.values.filter {
                    it.accountType.equals("EXPENSE", true) ||
                        it.accountType.equals("EXPENSES", true) ||
                        it.accountType.equals("COST", true)
                }.map { it.ledgerId }.toSet()
                val expenseByVoucher = journalLines.groupBy { line ->
                    voucherIdByEntryId[line.entryId].orEmpty()
                }.mapValues { (_, voucherLines) ->
                    voucherLines.filter { it.ledgerId in expenseLedgerIds }.fold(0L) { total, line ->
                        Math.addExact(total, Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise))
                    }.coerceAtLeast(0L)
                }
                val start = period.startDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val end = period.endDate.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L
                val periodVoucherIds = vouchers.values.filter { it.voucherDate in start..end }
                    .map { it.voucherId }.toSet()
                val periodAllocations = database.expenseAllocationDao().getAll()
                    .filter { it.voucherId in periodVoucherIds }
                val allocationTotalsByVoucher = periodAllocations.groupBy { it.voucherId }.mapValues { (_, items) ->
                    items.fold(0L) { total, item -> Math.addExact(total, item.allocatedAmountPaise) }
                }
                val invalidVoucherIds = allocationTotalsByVoucher.filter { (voucherId, allocated) ->
                    allocated < 0L ||
                        periodAllocations.any { it.voucherId == voucherId && it.allocatedAmountPaise < 0L } ||
                        allocated > (expenseByVoucher[voucherId] ?: 0L)
                }.keys
                val allocations = periodAllocations.filter { it.voucherId !in invalidVoucherIds }
                val grouped = allocations.groupBy { it.memberId }.map { (memberId, memberAllocations) ->
                    FamilyMemberSpendingRow(
                        memberName = members[memberId]?.displayName ?: "Unknown family member",
                        totalAllocatedPaise = memberAllocations.fold(0L) { total, item ->
                            Math.addExact(total, item.allocatedAmountPaise)
                        },
                        allocationCount = memberAllocations.size
                    )
                }.sortedByDescending { it.totalAllocatedPaise }
                Triple(
                    grouped,
                    allocations.fold(0L) { total, item -> Math.addExact(total, item.allocatedAmountPaise) },
                    invalidVoucherIds.size
                )
            }
            rows = result.first
            totalAllocated = result.second
            invalidAllocationVouchers = result.third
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
            if (invalidAllocationVouchers > 0) {
                Text(
                    "$invalidAllocationVouchers voucher allocation(s) were excluded because allocated amounts exceed the posted expense amount or are not linked to an expense.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (rows.isEmpty()) {
                Text("No valid family expense allocations were recorded in this financial year. Allocate posted expense vouchers to family members to build this report.")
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
