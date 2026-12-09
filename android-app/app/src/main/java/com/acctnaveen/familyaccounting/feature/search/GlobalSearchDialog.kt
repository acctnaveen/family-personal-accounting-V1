package com.acctnaveen.familyaccounting.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import kotlinx.coroutines.flow.first
import java.text.NumberFormat
import java.util.Locale

private data class SearchRow(val title: String, val subtitle: String, val status: String, val onOpen: () -> Unit)

@Composable
fun GlobalSearchDialog(
    database: AppDatabase,
    onDismiss: () -> Unit,
    onOpenVoucher: (String) -> Unit,
    onOpenLedger: (String) -> Unit,
    onOpenDraft: (String) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("ALL") }
    var vouchers by remember { mutableStateOf<List<VoucherEntity>>(emptyList()) }
    var ledgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var drafts by remember { mutableStateOf<List<DraftTransactionEntity>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(database) {
        loading = true
        vouchers = database.voucherDao().getAll()
        ledgers = database.ledgerDao().getAll()
        drafts = database.draftTransactionDao().getAll().first()
        loading = false
    }

    val term = query.trim().lowercase(Locale.ROOT)
    val rows = remember(term, vouchers, ledgers, drafts, onOpenVoucher, onOpenLedger, onOpenDraft) {
        if (term.isBlank()) emptyList() else buildList {
            vouchers.asSequence()
                .filter { it.voucherNumber.contains(term, true) || it.narration.contains(term, true) ||
                    it.externalReference.orEmpty().contains(term, true) || it.referenceNumber.orEmpty().contains(term, true) }
                .take(30).forEach { v ->
                    add(SearchRow("${v.voucherNumber} • ${v.voucherType}", v.narration, "POSTED") {
                        onOpenVoucher(v.voucherId)
                    })
                }
            ledgers.asSequence()
                .filter { it.ledgerName.contains(term, true) || it.ledgerCode.contains(term, true) }
                .take(30).forEach { l ->
                    add(SearchRow(l.ledgerName, "${l.ledgerCode} • ${l.accountType}",
                        if (l.isActive) "ACCOUNT" else "INACTIVE") { onOpenLedger(l.ledgerId) })
                }
            drafts.asSequence()
                .filter { it.merchantOrParty.orEmpty().contains(term, true) || it.narration.contains(term, true) ||
                    it.transactionReference.orEmpty().contains(term, true) || it.originalMessage.orEmpty().contains(term, true) }
                .take(40).forEach { d ->
                    val state = when (d.status.uppercase(Locale.ROOT)) {
                        "POSTED" -> "POSTED SMS"
                        "IGNORED" -> "IGNORED"
                        "DUPLICATE" -> "DUPLICATE"
                        else -> "DRAFT • ${d.status}"
                    }
                    val amount = NumberFormat.getNumberInstance(Locale("en", "IN")).format(d.amountPaise / 100.0)
                    add(SearchRow(d.merchantOrParty?.takeIf { it.isNotBlank() } ?: d.narration.take(72),
                        "${d.direction} • ₹$amount • ${d.bankName.orEmpty()}", state) {
                            if (d.status.equals("POSTED", true) && !d.postedVoucherId.isNullOrBlank()) {
                                onOpenVoucher(d.postedVoucherId)
                            } else onOpenDraft(d.draftId)
                        })
                }
        }.distinctBy { "${it.status}|${it.title}|${it.subtitle}" }.take(80)
    }

    val categoryCounts = mapOf(
        "ALL" to rows.size,
        "VOUCHERS" to rows.count { it.status == "POSTED" || it.status == "POSTED SMS" },
        "LEDGERS" to rows.count { it.status == "ACCOUNT" || it.status == "INACTIVE" },
        "SMS" to rows.count { it.status !in setOf("POSTED", "POSTED SMS", "ACCOUNT", "INACTIVE") }
    )
    val visibleRows = when (selectedCategory) {
        "VOUCHERS" -> rows.filter { it.status == "POSTED" || it.status == "POSTED SMS" }
        "LEDGERS" -> rows.filter { it.status == "ACCOUNT" || it.status == "INACTIVE" }
        "SMS" -> rows.filter { it.status !in setOf("POSTED", "POSTED SMS", "ACCOUNT", "INACTIVE") }
        else -> rows
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search your accounts") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("Voucher no., ledger, merchant, UTR...") })
                if (term.isNotBlank() && !loading) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL" to "All", "VOUCHERS" to "Vouchers", "LEDGERS" to "Ledgers", "SMS" to "SMS").forEach { (key, label) ->
                            FilterChip(
                                selected = selectedCategory == key,
                                onClick = { selectedCategory = key },
                                label = { Text("$label ${categoryCounts[key] ?: 0}") }
                            )
                        }
                    }
                }
                when {
                    loading -> Text("Loading your accounting records…")
                    term.isBlank() -> Text("Search posted vouchers, ledger names/codes and SMS drafts.")
                    rows.isEmpty() -> Text("No matching records found.")
                    visibleRows.isEmpty() -> Text("No results in this category.")
                    else -> LazyColumn(
                        modifier = Modifier.heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(visibleRows) { row ->
                            Column(
                                modifier = Modifier.fillMaxWidth().clickable(onClick = row.onOpen).padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(row.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    Text(row.status, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                                Text(row.subtitle, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
