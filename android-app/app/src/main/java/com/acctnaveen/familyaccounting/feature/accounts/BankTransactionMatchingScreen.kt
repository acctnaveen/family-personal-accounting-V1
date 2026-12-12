package com.acctnaveen.familyaccounting.feature.accounts


import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.BankStatementTransactionEntity
import com.acctnaveen.familyaccounting.domain.accounting.BankTransactionMatchSuggestion
import com.acctnaveen.familyaccounting.data.repository.BankTransactionMatchingRepository
import com.acctnaveen.familyaccounting.data.repository.AutonomousBankReconciliationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun BankTransactionMatchingScreen(
    bankLedgerId: String,
    refreshKey: Int
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember(context) {
        DatabaseProvider.getDatabase(context.applicationContext)
    }
    var suggestions by remember { mutableStateOf<List<BankTransactionMatchSuggestion>>(emptyList()) }
    var possibleDuplicates by remember { mutableStateOf<List<BankStatementTransactionEntity>>(emptyList()) }
    var matchedRows by remember { mutableStateOf<List<BankStatementTransactionEntity>>(emptyList()) }
    var unmatchTarget by remember { mutableStateOf<BankStatementTransactionEntity?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var localRefresh by remember { mutableStateOf(0) }
    var integrityIssueCount by remember { mutableStateOf(0) }

    LaunchedEffect(bankLedgerId, refreshKey, localRefresh) {
        if (bankLedgerId.isBlank()) {
            suggestions = emptyList()
            possibleDuplicates = emptyList()
            matchedRows = emptyList()
            integrityIssueCount = 0
            return@LaunchedEffect
        }
        isLoading = true
        message = ""
        try {
            val loaded = withContext(Dispatchers.IO) {
                val allStatementRows = database.bankStatementTransactionDao()
                    .getByBankLedgerSnapshot(bankLedgerId)
                val matching = BankTransactionMatchingRepository(context.applicationContext)
                    .getSuggestions(
                        bankLedgerId = bankLedgerId,
                        statementRows = allStatementRows
                    )
                val duplicates = allStatementRows.filter { it.status == "POSSIBLE_DUPLICATE" }
                Triple(
                    matching,
                    duplicates,
                    allStatementRows.filter { it.status == "MATCHED" }
                )
            }
            suggestions = loaded.first.suggestions
            integrityIssueCount = loaded.first.integrityIssueCount
            possibleDuplicates = loaded.second
            matchedRows = loaded.third
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            error = true
            message = exception.message ?: "Unable to prepare match suggestions."
        } finally {
            isLoading = false
        }
    }

    if (unmatchTarget != null) {
        val target = unmatchTarget!!
        AlertDialog(
            onDismissRequest = { unmatchTarget = null },
            title = { Text("Unmatch statement transaction?") },
            text = {
                Text(
                    "This removes only the link between this statement row and its journal entry. " +
                        "It does not delete, edit or reverse the accounting voucher. The row will return to matching review."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                val changed = withContext(Dispatchers.IO) {
                                    database.bankStatementTransactionDao()
                                        .unmatchIfMatched(target.statementRowId)
                                }
                                require(changed == 1) {
                                    "This statement row is no longer matched. Refresh and review again."
                                }
                                message = "Match removed. Statement row returned to matching review."
                                error = false
                                localRefresh++
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                error = true
                                message = exception.message ?: "Unable to remove this match."
                            } finally {
                                unmatchTarget = null
                            }
                        }
                    }
                ) { Text("Unmatch") }
            },
            dismissButton = {
                OutlinedButton(onClick = { unmatchTarget = null }) { Text("Keep match") }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Statement Transaction Matching", style = MaterialTheme.typography.titleMedium)
        Text(
            "Match suggestions compare amount, direction, date and description. A match is saved only after your confirmation.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (bankLedgerId.isNotBlank()) {
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = !isLoading,
                onClick = {
                    scope.launch {
                        isLoading = true
                        error = false
                        message = ""
                        try {
                            val outcome = withContext(Dispatchers.IO) {
                                AutonomousBankReconciliationRepository(context.applicationContext)
                                    .matchExactReferences(bankLedgerId)
                            }
                            message = buildString {
                                append("Auto-match complete: ${outcome.matchedCount} exact match(es) linked.")
                                if (outcome.ambiguousCount > 0 || outcome.conflictingEntryCount > 0) {
                                    append(" Ambiguous rows: ${outcome.ambiguousCount}; conflicting entries: ${outcome.conflictingEntryCount}.")
                                }
                                if (outcome.manualReviewCount > 0) {
                                    append(" ${outcome.manualReviewCount} statement row(s) remain for manual review.")
                                }
                                if (outcome.integrityIssueCount > 0) {
                                    append(" ${outcome.integrityIssueCount} invalid journal group(s) were excluded.")
                                }
                                append(" No voucher or journal entry was changed.")
                            }
                            localRefresh++
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            error = true
                            message = exception.message ?: "Unable to run safe auto-matching."
                        } finally {
                            isLoading = false
                        }
                    }
                }
            ) {
                Text("Auto-match exact bank references")
            }
            Text(
                "Only exact bank reference, amount, direction, bank ledger and a balanced posted entry within 48 hours are eligible. Ambiguous or incomplete matches stay for manual review.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (integrityIssueCount > 0) {
            Text(
                "$integrityIssueCount invalid or incomplete journal entry group(s) were excluded from match suggestions. Review Settings → Accounting Data Integrity.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        if (bankLedgerId.isBlank()) {
            Text("Select a bank ledger above to see imported transactions.")
        } else if (isLoading) {
            CircularProgressIndicator()
        } else if (suggestions.isEmpty()) {
            Text("No imported unmatched statement transactions for this bank ledger.")
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = suggestions,
                    key = { it.statementRow.statementRowId }
                ) { suggestion ->
                    val row = suggestion.statementRow
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(row.narration, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${row.direction} • ₹${formatMatchAmount(row.amountPaise)} • ${formatMatchDate(row.transactionDate)}"
                            )
                            if (suggestion.candidates.isEmpty()) {
                                Text(
                                    "No safe automatic suggestion. Review this transaction manually.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                if (suggestion.isAmbiguous) {
                                    Text(
                                        "Multiple entries have the same match score. Verify the details carefully.",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                suggestion.candidates.take(3).forEach { candidate ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "${candidate.voucherNumber} • ${formatMatchDate(candidate.postingDate)}",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(candidate.narration)
                                        Text(
                                            "Amount ₹${formatMatchAmount(candidate.amountPaise)} • Score ${candidate.confidenceScore}% • Date gap ${candidate.dateDifferenceDays} day(s)",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Button(
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = {
                                                scope.launch {
                                                    try {
                                                        withContext(Dispatchers.IO) {
                                                            val dao = database.bankStatementTransactionDao()
                                                            val latestRow = dao.getById(row.statementRowId)
                                                                ?: throw IllegalStateException("Statement row no longer exists.")
                                                            require(latestRow.status == "IMPORTED") {
                                                                "This statement row has already been processed."
                                                            }
                                                            val changed = dao.confirmMatchIfAvailable(
                                                                rowId = row.statementRowId,
                                                                bankLedgerId = bankLedgerId,
                                                                journalEntryId = candidate.journalEntryId
                                                            )
                                                            require(changed == 1) {
                                                                "This statement row or journal entry has already been matched."
                                                            }
                                                        }
                                                        error = false
                                                        message = "Match confirmed for ${candidate.voucherNumber}."
                                                        localRefresh++
                                                    } catch (exception: CancellationException) {
                                                        throw exception
                                                    } catch (exception: Exception) {
                                                        error = true
                                                        message = exception.message ?: "Unable to confirm match."
                                                    }
                                                }
                                            }
                                        ) {
                                            Text("Confirm this match")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (matchedRows.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Matched statement transactions (${matchedRows.size})", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Unmatching removes only the statement link. The posted voucher remains unchanged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(matchedRows, key = { it.statementRowId }) { matched ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(matched.narration, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${matched.direction} • ₹${formatMatchAmount(matched.amountPaise)} • ${formatMatchDate(matched.transactionDate)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        "Linked journal entry: ${matched.matchedJournalEntryId}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    OutlinedButton(
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { unmatchTarget = matched }
                                    ) { Text("Unmatch") }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (possibleDuplicates.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Possible duplicate review (${possibleDuplicates.size})", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "These rows were not added to normal matching suggestions. Review each one before deciding.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = possibleDuplicates,
                            key = { it.statementRowId }
                        ) { duplicate ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(duplicate.narration, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${duplicate.direction} • ₹${formatMatchAmount(duplicate.amountPaise)} • ${formatMatchDate(duplicate.transactionDate)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text("CSV row ${duplicate.sourceRowNumber} • ${duplicate.sourceFileName}", style = MaterialTheme.typography.bodySmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                scope.launch {
                                                    try {
                                                        withContext(Dispatchers.IO) {
                                                            database.bankStatementTransactionDao()
                                                                .updateStatus(duplicate.statementRowId, "IMPORTED")
                                                        }
                                                        message = "Transaction retained for matching."
                                                        error = false
                                                        localRefresh++
                                                    } catch (exception: Exception) {
                                                        error = true
                                                        message = exception.message ?: "Unable to update duplicate status."
                                                    }
                                                }
                                            }
                                        ) { Text("Not a duplicate") }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                scope.launch {
                                                    try {
                                                        withContext(Dispatchers.IO) {
                                                            database.bankStatementTransactionDao()
                                                                .updateStatus(duplicate.statementRowId, "IGNORED")
                                                        }
                                                        message = "Possible duplicate ignored."
                                                        error = false
                                                        localRefresh++
                                                    } catch (exception: Exception) {
                                                        error = true
                                                        message = exception.message ?: "Unable to ignore duplicate."
                                                    }
                                                }
                                            }
                                        ) { Text("Ignore") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (message.isNotBlank()) {
            Text(
                message,
                color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }
        if (bankLedgerId.isNotBlank()) {
            OutlinedButton(
                onClick = { localRefresh++ },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isLoading
            ) {
                Text("Refresh match suggestions")
            }
        }
    }
}

private fun formatMatchAmount(paise: Long): String =
    BigDecimal.valueOf(paise, 2).toPlainString()

private fun formatMatchDate(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.of("Asia/Kolkata"))
        .toLocalDate().format(DateTimeFormatter.ofPattern("dd MMM yyyy"))
