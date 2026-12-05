package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.FinancialYearEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.FinancialYearCloseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FinancialYearManagementSection(onChanged: () -> Unit) {
    val context = LocalContext.current
    val database = remember(context) { DatabaseProvider.getDatabase(context.applicationContext) }
    val closeService = remember(database) { FinancialYearCloseService(database) }
    val scope = rememberCoroutineScope()
    var years by remember { mutableStateOf<List<FinancialYearEntity>>(emptyList()) }
    var equityLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var selectedYearId by remember { mutableStateOf<String?>(null) }
    var selectedLedgerId by remember { mutableStateOf<String?>(null) }
    var yearMenuExpanded by remember { mutableStateOf(false) }
    var ledgerMenuExpanded by remember { mutableStateOf(false) }
    var showConfirmation by remember { mutableStateOf(false) }
    var isClosing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        val loadedYears = withContext(Dispatchers.IO) { database.financialYearDao().getAll() }
        val loadedLedgers = withContext(Dispatchers.IO) { database.ledgerDao().getAll() }
        years = loadedYears
        equityLedgers = loadedLedgers.filter {
            it.isActive &&
                it.accountType.trim().uppercase() in setOf("EQUITY", "CAPITAL", "OWNER'S EQUITY") &&
                loadedLedgers.none { child -> child.parentLedgerId == it.ledgerId }
        }
        if (selectedYearId == null || loadedYears.none { it.financialYearId == selectedYearId }) {
            selectedYearId = loadedYears.lastOrNull { it.status == "OPEN" }?.financialYearId
        }
        if (selectedLedgerId == null || equityLedgers.none { it.ledgerId == selectedLedgerId }) {
            selectedLedgerId = equityLedgers.firstOrNull()?.ledgerId
        }
    }

    LaunchedEffect(database) { reload() }

    val selectedYear = years.firstOrNull { it.financialYearId == selectedYearId }
    val selectedLedger = equityLedgers.firstOrNull { it.ledgerId == selectedLedgerId }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Financial Year & General Ledger", style = MaterialTheme.typography.titleLarge)
            Text(
                "View saved Indian financial years. Close a reconciled year only after reviewing the ledger; the app validates postings and carries forward balance-sheet balances.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (years.isEmpty()) {
                Text("No financial year is registered yet. A year is created when the first voucher is posted.")
            } else {
                Text("Saved financial years", style = MaterialTheme.typography.titleSmall)
                years.forEach { year -> Text("${year.label}  •  ${year.status}") }
                OutlinedButton(
                    onClick = { yearMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = years.any { it.status == "OPEN" }
                ) { Text(selectedYear?.label ?: "Select open financial year") }
                DropdownMenu(expanded = yearMenuExpanded, onDismissRequest = { yearMenuExpanded = false }) {
                    years.filter { it.status == "OPEN" }.forEach { year ->
                        DropdownMenuItem(
                            text = { Text(year.label) },
                            onClick = { selectedYearId = year.financialYearId; yearMenuExpanded = false; message = null }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { ledgerMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = equityLedgers.isNotEmpty()
                ) { Text(selectedLedger?.ledgerName ?: "Select Equity / Capital ledger") }
                DropdownMenu(expanded = ledgerMenuExpanded, onDismissRequest = { ledgerMenuExpanded = false }) {
                    equityLedgers.forEach { ledger ->
                        DropdownMenuItem(
                            text = { Text(ledger.ledgerName) },
                            onClick = { selectedLedgerId = ledger.ledgerId; ledgerMenuExpanded = false; message = null }
                        )
                    }
                }
                Button(
                    onClick = { showConfirmation = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = selectedYear?.status == "OPEN" && selectedLedger != null && !isClosing
                ) { Text(if (isClosing) "Validating and closing…" else "Review & Close Financial Year") }
            }
            message?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
        }
    }

    if (showConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!isClosing) showConfirmation = false },
            title = { Text("Confirm financial year close") },
            text = {
                Text("The app will validate the General Ledger, close income and expense balances to ${selectedLedger?.ledgerName ?: "the selected Equity ledger"}, and create next year's opening balances. If any integrity issue or conflicting opening voucher exists, the operation will stop without changing accounting entries.")
            },
            confirmButton = {
                TextButton(
                    enabled = !isClosing && selectedYear != null && selectedLedger != null,
                    onClick = {
                        val yearId = selectedYear?.financialYearId ?: return@TextButton
                        val ledgerId = selectedLedger?.ledgerId ?: return@TextButton
                        showConfirmation = false
                        scope.launch {
                            isClosing = true
                            message = null
                            val result = runCatching { closeService.closeFinancialYear(yearId, ledgerId) }
                            message = result.getOrNull()?.message ?: (result.exceptionOrNull()?.message ?: "Unable to close financial year.")
                            if (result.getOrNull()?.success == true) {
                                reload()
                                onChanged()
                            }
                            isClosing = false
                        }
                    }
                ) { Text("Confirm Close") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmation = false }, enabled = !isClosing) { Text("Cancel") }
            }
        )
    }
}
