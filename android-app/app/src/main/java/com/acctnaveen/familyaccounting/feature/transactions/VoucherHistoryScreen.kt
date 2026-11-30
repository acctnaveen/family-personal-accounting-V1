
package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun VoucherHistoryScreen(externalRefreshKey: Int = 0) {

    val context = LocalContext.current

    var vouchers by remember {
        mutableStateOf<List<VoucherEntity>>(emptyList())
    }

    var linesByVoucher by remember {
        mutableStateOf<Map<String, List<JournalLineEntity>>>(emptyMap())
    }

    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf("") }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(externalRefreshKey) {
        refreshKey++
    }

    LaunchedEffect(refreshKey) {
        loading = true
        errorMessage = ""

        try {
            val loaded = withContext(Dispatchers.IO) {
                val database = DatabaseProvider.getDatabase(
                    context.applicationContext
                )
                val loadedVouchers = database.voucherDao()
                    .getAll()
                    .sortedByDescending { it.voucherDate }
                val entriesByVoucher = database.journalEntryDao()
                    .getAll()
                    .groupBy { it.voucherId }
                val linesByEntry = database.journalLineDao()
                    .getAll()
                    .groupBy { it.entryId }

                val groupedLines = loadedVouchers.associate { voucher ->
                    val entryIds = entriesByVoucher[voucher.voucherId]
                        .orEmpty()
                        .map { it.entryId }
                    voucher.voucherId to entryIds.flatMap { entryId ->
                        linesByEntry[entryId].orEmpty()
                    }
                }
                loadedVouchers to groupedLines
            }

            vouchers = loaded.first
            linesByVoucher = loaded.second
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            errorMessage = exception.message
                ?: "Unable to load voucher history."
        } finally {
            loading = false
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Voucher History",
                    style = MaterialTheme.typography.headlineMedium
                )
                Button(
                    onClick = { refreshKey++ },
                    enabled = !loading
                ) {
                    Text("Refresh")
                }
            }
        }

        item {
            Text(
                text = "Previously posted accounting vouchers.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        if (loading) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator()
                    Text("Loading voucher records...")
                }
            }
        }

        if (errorMessage.isNotBlank()) {
            item {
                Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (!loading && errorMessage.isBlank() && vouchers.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No vouchers found",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text("Posted vouchers will appear here.")
                    }
                }
            }
        }

        if (!loading && errorMessage.isBlank()) {
            items(
                items = vouchers,
                key = { it.voucherId }
            ) { voucher ->
                VoucherHistoryCard(
                    voucher = voucher,
                    voucherLines = linesByVoucher[voucher.voucherId].orEmpty()
                )
            }
        }
    }
}

@Composable
private fun VoucherHistoryCard(
    voucher: VoucherEntity,
    voucherLines: List<JournalLineEntity>
) {

    val debitTotal = safeTotal(
        voucherLines.map { it.debitAmountPaise }
    )

    val creditTotal = safeTotal(
        voucherLines.map { it.creditAmountPaise }
    )

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {

            Text(
                text = voucher.voucherNumber,
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = voucher.voucherType,
                style = MaterialTheme.typography.labelMedium
            )

            Text(
                text = "Date: ${formatVoucherDate(voucher.voucherDate)}",
                style = MaterialTheme.typography.bodySmall
            )

            Text(
                text = voucher.narration,
                style = MaterialTheme.typography.bodyMedium
            )

            if (voucherLines.isEmpty()) {
                Text(
                    text = "No journal entries found for this voucher.",
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Total Debit")

                    Text(
                        debitTotal?.let { formatPaise(it) }
                            ?: "Amount overflow"
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Total Credit")

                    Text(
                        creditTotal?.let { formatPaise(it) }
                            ?: "Amount overflow"
                    )
                }

                if (debitTotal != null && creditTotal != null) {
                    Text(
                        text = if (
                            debitTotal > 0L &&
                            debitTotal == creditTotal
                        ) {
                            "Balanced"
                        } else {
                            "Unbalanced"
                        },
                        color = if (
                            debitTotal > 0L &&
                            debitTotal == creditTotal
                        ) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }
        }
    }
}

private fun safeTotal(amounts: List<Long>): Long? {
    return try {
        amounts.fold(0L) { total, amount ->
            Math.addExact(total, amount)
        }
    } catch (_: ArithmeticException) {
        null
    }
}

private fun formatPaise(value: Long): String {
    return "₹" + BigDecimal.valueOf(value, 2).toPlainString()
}

private fun formatVoucherDate(value: Long): String {
    return try {
        Instant.ofEpochMilli(value)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .toString()
    } catch (_: Exception) {
        "Invalid date"
    }
}
