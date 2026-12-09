package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Shared presentation/export row for every posted transaction history.
 * Running balance is calculated from validated posted journal lines, never
 * from drafts or imported statement rows.
 */
data class StandardLedgerHistoryRow(
    val id: String,
    val voucherId: String = "",
    val date: Long,
    val voucherNo: String,
    val particulars: String,
    val debitPaise: Long,
    val creditPaise: Long,
    val runningBalancePaise: Long,
    val postingSequence: Long = Long.MIN_VALUE
)

@Composable
fun StandardLedgerHistoryTable(
    rows: List<StandardLedgerHistoryRow>,
    modifier: Modifier = Modifier,
    maxHeight: androidx.compose.ui.unit.Dp = 520.dp,
    onRowClick: ((StandardLedgerHistoryRow) -> Unit)? = null
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (maxWidth < 700.dp) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(rows, key = { it.id }) { row ->
                    Card(
                        modifier = Modifier.fillMaxWidth().then(
                            if (onRowClick == null) Modifier else Modifier.clickable { onRowClick(row) }
                        ),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(historyDate(row.date), style = MaterialTheme.typography.labelMedium)
                                Text(row.voucherNo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(row.particulars, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Debit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    HistoryAmountCell(row.debitPaise, 104.dp)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Credit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    HistoryAmountCell(row.creditPaise, 104.dp)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        historySignedMoney(row.runningBalancePaise),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (row.runningBalancePaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Column(modifier = Modifier.width(780.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryHeaderCell("Date", 90.dp)
                HistoryHeaderCell("Voucher No.", 110.dp)
                HistoryHeaderCell("Particulars", 240.dp)
                HistoryHeaderCell("Dr", 80.dp, true)
                HistoryHeaderCell("Cr", 80.dp, true)
                HistoryHeaderCell("Running Balance", 140.dp, true)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                items(rows, key = { it.id }) { row ->
                    val rowModifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    Row(
                        modifier = if (onRowClick == null) rowModifier else rowModifier.clickable { onRowClick(row) },
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(historyDate(row.date), Modifier.width(90.dp), style = MaterialTheme.typography.bodySmall)
                        Text(row.voucherNo, Modifier.width(110.dp), style = MaterialTheme.typography.bodySmall)
                        Text(row.particulars, Modifier.width(240.dp), style = MaterialTheme.typography.bodySmall, maxLines = 3)
                        HistoryAmountCell(row.debitPaise, 80.dp)
                        HistoryAmountCell(row.creditPaise, 80.dp)
                        Text(historySignedMoney(row.runningBalancePaise), Modifier.width(140.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall, color = if (row.runningBalancePaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
                }
            }
        }
    }
}

@Composable
private fun HistoryHeaderCell(label: String, width: androidx.compose.ui.unit.Dp, end: Boolean = false) {
    Text(label, Modifier.width(width), textAlign = if (end) TextAlign.End else TextAlign.Start, style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun HistoryAmountCell(value: Long, width: androidx.compose.ui.unit.Dp) {
    Text(if (value == 0L) "—" else historyMoney(value), Modifier.width(width), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
}

internal fun historyMoney(value: Long): String =
    "₹" + BigDecimal.valueOf(value, 2).toPlainString()

internal fun historySignedMoney(value: Long): String {
    if (value == 0L) return "₹0.00"
    val absolute = if (value == Long.MIN_VALUE) throw ArithmeticException("Balance amount is too large.") else kotlin.math.abs(value)
    return (if (value < 0L) "-" else "") + historyMoney(absolute) + if (value > 0L) " Dr" else " Cr"
}

internal fun historyDate(value: Long): String =
    runCatching {
        Instant.ofEpochMilli(value).atZone(ZoneId.of("Asia/Kolkata"))
            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT))
    }.getOrDefault("-")
