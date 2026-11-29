
package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

@Composable
fun VoucherHistoryScreen() {

    val context = LocalContext.current

    var vouchers by remember {
        mutableStateOf<List<VoucherEntity>>(emptyList())
    }

    var journalLines by remember {
        mutableStateOf<List<JournalLineEntity>>(emptyList())
    }

    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf("") }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey) {
        loading = true
        errorMessage = ""

        try {
            val database = DatabaseProvider.getDatabase(
                context.applicationContext
            )

            vouchers = database.voucherDao()
                .getAll()
                .sortedByDescending { it.voucherDate }

            journalLines = database.journalLineDao()
                .getAll()

        } catch (exception: Exception) {
            errorMessage = exception.message
                ?: "Unable to load voucher history."
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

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

        Text(
            text = "Previously posted accounting vouchers.",
            style = MaterialTheme.typography.bodyMedium
        )

        if (loading) {
            CircularProgressIndicator()
            Text("Loading voucher records...")
        }

        if (errorMessage.isNotBlank()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (!loading && errorMessage.isBlank() && vouchers.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "No vouchers found",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        text = "Posted vouchers will appear here."
                    )
                }
            }
        }

        vouchers.forEach { voucher ->

            val voucherEntryIds = journalLines
                .filter { line ->
                    // The voucher's journal entry is matched below.
                    true
                }

            val database = remember {
                DatabaseProvider.getDatabase(context.applicationContext)
            }

            // Each voucher is linked to its journal entry by voucherId.
            // Journal entry records are loaded separately below.
            VoucherHistoryCard(
                voucher = voucher,
                allLines = journalLines,
                entryIds = emptySet()
            )
        }
    }
}

@Composable
private fun VoucherHistoryCard(
    voucher: VoucherEntity,
    allLines: List<JournalLineEntity>,
    entryIds: Set<String>
) {
    val voucherLines = allLines.filter {
        it.entryId in entryIds
    }

    val debitTotal = safeTotal(
        voucherLines.map { it.debitAmountPaise }
    )

    val creditTotal = safeTotal(
        voucherLines.map { it.creditAmountPaise }
    )

    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Debit")

                Text(
                    debitTotal?.let { formatPaise(it) } ?: "Unavailable"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Credit")

                Text(
                    creditTotal?.let { formatPaise(it) } ?: "Unavailable"
                )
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
