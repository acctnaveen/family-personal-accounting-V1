package com.acctnaveen.familyaccounting.feature.loans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.repository.AvailableCreditCardPayment
import com.acctnaveen.familyaccounting.data.repository.CreditCardStatementRepository
import com.acctnaveen.familyaccounting.data.repository.CreditCardStatementSummary
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.feature.reports.ReportTableExcelExportActions
import com.acctnaveen.familyaccounting.feature.reports.StandardLedgerHistoryRow
import com.acctnaveen.familyaccounting.feature.reports.StandardLedgerHistoryTable
import com.acctnaveen.familyaccounting.feature.reports.StandardHistoryExcelExportActions
import com.acctnaveen.familyaccounting.data.repository.ValidatedReportSnapshotRepository
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.text.NumberFormat

@Composable
fun CreditCardStatementManager(externalRefreshKey: Int = 0) {
    val context = LocalContext.current
    val repository = remember(context) { CreditCardStatementRepository(context) }
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now(IndianDateTime.zone) }

    var cardLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var selectedLedgerId by remember { mutableStateOf("") }
    var statements by remember { mutableStateOf<List<CreditCardStatementSummary>>(emptyList()) }
    var cardLedgerHistory by remember { mutableStateOf<List<StandardLedgerHistoryRow>>(emptyList()) }
    var historyIntegrityIssueCount by remember { mutableStateOf(0) }
    var statementDate by remember { mutableStateOf(today.toString()) }
    var dueDate by remember { mutableStateOf(today.plusDays(20).toString()) }
    var totalDue by remember { mutableStateOf("") }
    var minimumDue by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var ledgerMenuExpanded by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    var allocatingStatementId by remember { mutableStateOf<String?>(null) }
    var availablePayments by remember { mutableStateOf<List<AvailableCreditCardPayment>>(emptyList()) }
    var selectedVoucherId by remember { mutableStateOf("") }
    var allocationAmount by remember { mutableStateOf("") }
    var paymentMenuExpanded by remember { mutableStateOf(false) }
    var allocationSaving by remember { mutableStateOf(false) }
    var removeAllocationId by remember { mutableStateOf<String?>(null) }

    suspend fun refreshStatements() {
        statements = if (selectedLedgerId.isBlank()) emptyList()
        else repository.getStatements(selectedLedgerId)
    }

    LaunchedEffect(externalRefreshKey) {
        try {
            cardLedgers = repository.getCardLedgers()
            if (cardLedgers.none { it.ledgerId == selectedLedgerId }) {
                selectedLedgerId = cardLedgers.firstOrNull()?.ledgerId.orEmpty()
            }
            error = ""
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to load credit-card ledgers."
        }
    }

    LaunchedEffect(selectedLedgerId, externalRefreshKey) {
        try {
            refreshStatements()
            if (selectedLedgerId.isBlank()) {
                cardLedgerHistory = emptyList()
                historyIntegrityIssueCount = 0
            } else {
                val snapshot = ValidatedReportSnapshotRepository(context.applicationContext).load()
                historyIntegrityIssueCount = snapshot.integrityIssues.size
                val linesByEntry = snapshot.lines.groupBy { it.entryId }
                val runningByLedger = mutableMapOf<String, Long>()
                val balancesByLine = mutableMapOf<String, Long>()
                val orderedLines = snapshot.lines.sortedWith(
                    compareBy<PostedGlLine> { it.postingDate ?: Long.MIN_VALUE }
                        .thenBy { it.postingSequence ?: Long.MAX_VALUE }
                        .thenBy { it.entryId }
                        .thenBy { it.lineId }
                )
                orderedLines.forEach { line ->
                    val movement = Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                    val balance = Math.addExact(runningByLedger[line.ledgerId] ?: 0L, movement)
                    runningByLedger[line.ledgerId] = balance
                    balancesByLine[line.lineId] = balance
                }
                cardLedgerHistory = orderedLines.filter { it.ledgerId == selectedLedgerId }
                    .mapNotNull { line ->
                        val voucherId = line.voucherId ?: return@mapNotNull null
                        val date = line.postingDate ?: return@mapNotNull null
                        val counterpart = linesByEntry[line.entryId].orEmpty()
                            .filter { it.ledgerId != line.ledgerId }
                            .mapNotNull { snapshot.ledgers[it.ledgerId]?.ledgerName }
                            .distinct()
                            .joinToString(", ")
                        StandardLedgerHistoryRow(
                            id = line.lineId,
                            voucherId = voucherId,
                            date = date,
                            voucherNo = line.voucherNumber.orEmpty(),
                            particulars = listOf(counterpart, line.voucherNarration.orEmpty())
                                .filter { it.isNotBlank() }.joinToString(" • ")
                                .ifBlank { line.voucherType ?: "Journal entry" },
                            debitPaise = line.debitAmountPaise,
                            creditPaise = line.creditAmountPaise,
                            runningBalancePaise = balancesByLine[line.lineId] ?: 0L,
                            postingSequence = line.postingSequence ?: Long.MIN_VALUE
                        )
                    }
                    .sortedWith(compareByDescending<StandardLedgerHistoryRow> { it.date }.thenByDescending { it.postingSequence }.thenByDescending { it.id })
            }
        } catch (exception: Exception) {
            error = exception.message ?: "Unable to load card statements and ledger history."
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Credit-card statement register", style = MaterialTheme.typography.titleMedium)
        Text(
            "Save each actual statement and allocate existing posted card-payment vouchers. This register never creates or changes accounting entries.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (cardLedgers.isEmpty()) {
            Text(
                "Create an active liability ledger with Credit Card in its name or a code beginning with CC before adding statements.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            val selectedLedger = cardLedgers.firstOrNull { it.ledgerId == selectedLedgerId }
            OutlinedButton(
                onClick = { ledgerMenuExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedLedger?.ledgerName ?: "Select credit-card ledger")
            }
            DropdownMenu(
                expanded = ledgerMenuExpanded,
                onDismissRequest = { ledgerMenuExpanded = false }
            ) {
                cardLedgers.forEach { ledger ->
                    DropdownMenuItem(
                        text = { Text(ledger.ledgerName) },
                        onClick = {
                            selectedLedgerId = ledger.ledgerId
                            allocatingStatementId = null
                            ledgerMenuExpanded = false
                            message = ""
                            error = ""
                        }
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add statement cycle", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = statementDate,
                        onValueChange = { statementDate = it; error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Statement date (YYYY-MM-DD)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it; error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Payment due date (YYYY-MM-DD)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = totalDue,
                        onValueChange = { totalDue = it; error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Total statement due (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = minimumDue,
                        onValueChange = { minimumDue = it; error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Minimum due (₹, optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Notes (optional)") }
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                saving = true
                                try {
                                    val statementStart = IndianDateTime.startOfDay(LocalDate.parse(statementDate.trim()))
                                    val dueStart = IndianDateTime.startOfDay(LocalDate.parse(dueDate.trim()))
                                    val totalPaise = parseRupees(totalDue)
                                    val minimumPaise = minimumDue.trim().takeIf { it.isNotEmpty() }?.let { parseRupees(it, allowZero = true) }
                                    repository.createStatement(
                                        cardLedgerId = selectedLedgerId,
                                        statementDate = statementStart,
                                        dueDate = dueStart,
                                        totalDuePaise = totalPaise,
                                        minimumDuePaise = minimumPaise,
                                        notes = notes
                                    )
                                    totalDue = ""
                                    minimumDue = ""
                                    notes = ""
                                    message = "Statement saved. No accounting voucher was created."
                                    error = ""
                                    refreshStatements()
                                } catch (exception: Exception) {
                                    error = exception.message ?: "Unable to save the statement."
                                } finally {
                                    saving = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !saving && selectedLedgerId.isNotBlank()
                    ) {
                        Text(if (saving) "Saving..." else "Save statement")
                    }
                }
            }
        }

        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        if (selectedLedgerId.isNotBlank()) {
            Text("Card ledger history", style = MaterialTheme.typography.titleSmall)
            if (historyIntegrityIssueCount > 0) {
                Text(
                    "$historyIntegrityIssueCount invalid or incomplete journal record(s) were detected in the accounting data and excluded from posted reports. Review Settings → Data Integrity.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            StandardHistoryExcelExportActions("Credit Card Ledger History", cardLedgerHistory)
            if (cardLedgerHistory.isEmpty()) {
                Text("No posted transactions are available for this card ledger.")
            } else {
                StandardLedgerHistoryTable(rows = cardLedgerHistory, maxHeight = 360.dp)
            }
        }
        if (message.isNotBlank()) {
            Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }

        if (statements.isNotEmpty()) {
            Text("Saved statements", style = MaterialTheme.typography.titleSmall)
            ReportTableExcelExportActions(
                reportTitle = "Credit Card Statement Register",
                headers = listOf("Card Ledger", "Statement Date", "Due Date", "Total Due", "Minimum Due", "Allocated", "Remaining", "Ledger Balance", "Variance (Books - Statement)", "Status", "Payment Count"),
                rows = statements.map { summary ->
                    listOf(
                        cardLedgers.firstOrNull { it.ledgerId == summary.statement.cardLedgerId }?.ledgerName.orEmpty(),
                        formatCardDate(summary.statement.statementDate),
                        formatCardDate(summary.statement.dueDate),
                        BigDecimal.valueOf(summary.statement.totalDuePaise, 2).toPlainString(),
                        summary.statement.minimumDuePaise?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty(),
                        BigDecimal.valueOf(summary.allocatedPaise, 2).toPlainString(),
                        BigDecimal.valueOf(summary.remainingPaise, 2).toPlainString(),
                        BigDecimal.valueOf(summary.ledgerBalancePaise, 2).toPlainString(),
                        BigDecimal.valueOf(summary.variancePaise, 2).toPlainString(),
                        summary.status,
                        summary.allocations.count { it.isValid }.toString()
                    )
                },
                numericColumns = setOf(10),
                currencyColumns = setOf(3, 4, 5, 6, 7, 8)
            )
            ReportTableExcelExportActions(
                reportTitle = "Credit Card Payment Allocations",
                headers = listOf("Statement Date", "Due Date", "Voucher No.", "Voucher Date", "Allocated Amount", "Allocation Status"),
                rows = statements.flatMap { summary ->
                    summary.allocations.map { allocation ->
                        listOf(
                            formatCardDate(summary.statement.statementDate),
                            formatCardDate(summary.statement.dueDate),
                            allocation.voucherNumber,
                            formatCardDate(allocation.voucherDate),
                            BigDecimal.valueOf(allocation.allocatedAmountPaise, 2).toPlainString(),
                            if (allocation.isValid) "Linked" else "Invalid — payment reversed or unavailable"
                        )
                    }
                },
                currencyColumns = setOf(4)
            )
            statements.forEach { summary ->
                val statement = summary.statement
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Statement ${formatCardDate(statement.statementDate)}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                summary.status.replace('_', ' '),
                                color = when (summary.status) {
                                    "PAID" -> MaterialTheme.colorScheme.primary
                                    "PARTIALLY_PAID" -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.error
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        CardStatementRow("Due date", formatCardDate(statement.dueDate))
                        CardStatementRow("Statement total", formatCardCurrency(statement.totalDuePaise))
                        CardStatementRow("Paid / allocated", formatCardCurrency(summary.allocatedPaise))
                        CardStatementRow("Remaining due", formatCardCurrency(summary.remainingPaise))
                        CardStatementRow("Posted ledger balance (statement date)", formatCardCurrency(summary.ledgerBalancePaise))
                        CardStatementRow("Books vs statement variance", formatCardCurrency(summary.variancePaise))
                        if (summary.variancePaise != 0L) {
                            val absoluteVariance = "₹${BigDecimal.valueOf(summary.variancePaise, 2).abs().toPlainString()}"
                            Text(
                                if (summary.variancePaise > 0L)
                                    "Reconciliation difference: posted card liability is higher than the statement by $absoluteVariance."
                                else
                                    "Reconciliation difference: statement is higher than posted card liability by $absoluteVariance. Check missing purchases, fees, refunds, opening balance or statement cut-off.",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            Text("Statement and posted card ledger agree as of the statement date.", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                        }
                        statement.minimumDuePaise?.let {
                            CardStatementRow("Minimum due", formatCardCurrency(it))
                        }
                        if (summary.allocations.isNotEmpty()) {
                            Text("Linked payment vouchers", style = MaterialTheme.typography.labelLarge)
                            summary.allocations.forEach { allocation ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(allocation.voucherNumber, style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            if (allocation.isValid) formatCardDate(allocation.voucherDate)
                                            else "Invalid link • payment reversed or unavailable",
                                            color = if (allocation.isValid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    Text(
                                        formatCardCurrency(allocation.allocatedAmountPaise),
                                        color = if (allocation.isValid) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    TextButton(onClick = { removeAllocationId = allocation.allocationId }) {
                                        Text("Unlink")
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    try {
                                        allocatingStatementId = statement.statementId
                                        availablePayments = repository.getAvailablePayments(statement.cardLedgerId)
                                        selectedVoucherId = availablePayments.firstOrNull()?.voucherId.orEmpty()
                                        allocationAmount = ""
                                        error = ""
                                    } catch (exception: Exception) {
                                        error = exception.message ?: "Unable to load available card payments."
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = summary.remainingPaise > 0L
                        ) {
                            Text(if (summary.remainingPaise > 0L) "Allocate posted card payment" else "Statement fully paid")
                        }
                        if (allocatingStatementId == statement.statementId) {
                            if (availablePayments.isEmpty()) {
                                Text(
                                    "No unallocated posted payment voucher is available for this card. Record the actual card bill payment first.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                val selectedPayment = availablePayments.firstOrNull { it.voucherId == selectedVoucherId }
                                OutlinedButton(
                                    onClick = { paymentMenuExpanded = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(selectedPayment?.let {
                                        "${it.voucherNumber} • Available ${formatCardCurrency(it.availablePaise)}"
                                    } ?: "Select posted payment voucher")
                                }
                                DropdownMenu(
                                    expanded = paymentMenuExpanded,
                                    onDismissRequest = { paymentMenuExpanded = false }
                                ) {
                                    availablePayments.forEach { payment ->
                                        DropdownMenuItem(
                                            text = {
                                                Text("${payment.voucherNumber} • ${formatCardDate(payment.voucherDate)} • ${formatCardCurrency(payment.availablePaise)} available")
                                            },
                                            onClick = {
                                                selectedVoucherId = payment.voucherId
                                                paymentMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = allocationAmount,
                                    onValueChange = { allocationAmount = it; error = "" },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("Amount to allocate (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true
                                )
                                Button(
                                    onClick = {
                                        scope.launch {
                                            allocationSaving = true
                                            try {
                                                repository.allocatePayment(
                                                    statementId = statement.statementId,
                                                    voucherId = selectedVoucherId,
                                                    amountPaise = parseRupees(allocationAmount)
                                                )
                                                allocatingStatementId = null
                                                availablePayments = emptyList()
                                                allocationAmount = ""
                                                message = "Payment allocation saved. The posted voucher was not changed."
                                                error = ""
                                                refreshStatements()
                                            } catch (exception: Exception) {
                                                error = exception.message ?: "Unable to allocate this payment."
                                            } finally {
                                                allocationSaving = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = !allocationSaving && selectedVoucherId.isNotBlank()
                                ) {
                                    Text(if (allocationSaving) "Allocating..." else "Confirm allocation")
                                }
                            }
                        }
                    }
                }
            }
        } else if (selectedLedgerId.isNotBlank()) {
            Text("No statements saved for this card yet.", style = MaterialTheme.typography.bodySmall)
        }
    }

    removeAllocationId?.let { allocationId ->
        AlertDialog(
            onDismissRequest = { removeAllocationId = null },
            title = { Text("Unlink payment allocation?") },
            text = { Text("This only removes the statement link. The original posted payment voucher and accounting balances remain unchanged.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            repository.removeAllocation(allocationId)
                            removeAllocationId = null
                            message = "Payment allocation unlinked. The posted voucher remains unchanged."
                            refreshStatements()
                        } catch (exception: Exception) {
                            error = exception.message ?: "Unable to unlink payment allocation."
                        }
                    }
                }) { Text("Unlink") }
            },
            dismissButton = {
                TextButton(onClick = { removeAllocationId = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CardStatementRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

private fun parseRupees(value: String, allowZero: Boolean = false): Long =
    BigDecimal(value.trim())
        .setScale(2, RoundingMode.UNNECESSARY)
        .movePointRight(2)
        .longValueExact()
        .also { require(if (allowZero) it >= 0L else it > 0L) { "Enter a valid positive amount." } }

private fun formatCardCurrency(amountPaise: Long): String =
    NumberFormat.getCurrencyInstance(Locale("en", "IN")).format(BigDecimal.valueOf(amountPaise, 2))

private fun formatCardDate(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp).atZone(IndianDateTime.zone)
        .toLocalDate().format(DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale("en", "IN")))
