package com.acctnaveen.familyaccounting.feature.loans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.PersonalLoanAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import com.acctnaveen.familyaccounting.feature.reports.ReportTableExcelExportActions

@Composable
fun PersonalLoanRegisterSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { DatabaseProvider.getDatabase(context.applicationContext).personalLoanAccountDao() }
    val loans by dao.observeAll().collectAsState(initial = emptyList())

    var partyName by remember { mutableStateOf("") }
    var direction by remember { mutableStateOf("GIVEN") }
    var principal by remember { mutableStateOf("") }
    var interestRate by remember { mutableStateOf("") }
    var emiAmount by remember { mutableStateOf("") }
    var nextDueDate by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var availableLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var selectedLedgerId by remember { mutableStateOf("") }
    var ledgerMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        availableLedgers = runCatching {
            DatabaseProvider.getDatabase(context.applicationContext).ledgerDao().getAll()
                .filter { it.isActive }
        }.getOrDefault(emptyList())
    }
    val groupLedgerIds = availableLedgers.mapNotNull { it.parentLedgerId }.toSet()
    val expectedLedgerType = if (direction == "GIVEN") "ASSET" else "LIABILITY"
    val eligibleLedgers = availableLedgers.filter {
        it.accountType.equals(expectedLedgerType, ignoreCase = true) &&
            it.ledgerId !in groupLedgerIds
    }
    val selectedLedgerName = eligibleLedgers.firstOrNull { it.ledgerId == selectedLedgerId }?.ledgerName

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Personal loan register", style = MaterialTheme.typography.titleLarge)
            Text(
                "Track money lent to people and money borrowed from people separately. A UPI transfer is not added here automatically; confirm its purpose in SMS Review first.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { direction = "GIVEN"; selectedLedgerId = "" }) {
                    Text(if (direction == "GIVEN") "✓ Money I lent" else "Money I lent")
                }
                TextButton(onClick = { direction = "TAKEN"; selectedLedgerId = "" }) {
                    Text(if (direction == "TAKEN") "✓ Money I borrowed" else "Money I borrowed")
                }
            }
            OutlinedTextField(
                value = partyName,
                onValueChange = { partyName = it; message = "" },
                label = { Text(if (direction == "GIVEN") "Borrower / person" else "Lender / person") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = principal,
                onValueChange = { principal = it; message = "" },
                label = { Text("Original principal (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = interestRate,
                    onValueChange = { interestRate = it },
                    label = { Text("Annual interest % (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = emiAmount,
                    onValueChange = { emiAmount = it },
                    label = { Text("Monthly instalment ₹ (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Text("Link to accounting ledger (optional)", style = MaterialTheme.typography.labelLarge)
            OutlinedButton(
                onClick = { ledgerMenuExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedLedgerName ?: "Select $expectedLedgerType loan ledger")
            }
            DropdownMenu(
                expanded = ledgerMenuExpanded,
                onDismissRequest = { ledgerMenuExpanded = false }
            ) {
                eligibleLedgers.forEach { ledger ->
                    DropdownMenuItem(
                        text = { Text(ledger.ledgerName) },
                        onClick = {
                            selectedLedgerId = ledger.ledgerId
                            ledgerMenuExpanded = false
                        }
                    )
                }
            }
            Text(
                if (direction == "GIVEN") "Choose an ASSET ledger such as Loans Given / Loan Receivable."
                else "Choose a LIABILITY ledger such as Personal Loan / Loan Payable.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = nextDueDate,
                onValueChange = { nextDueDate = it },
                label = { Text("Next due date (dd-MM-yyyy, optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val principalPaise = parseLoanAmountPaise(principal)
                    val emiPaise = if (emiAmount.isBlank()) null else parseLoanAmountPaise(emiAmount)
                    val dueMillis = if (nextDueDate.isBlank()) null else runCatching {
                        java.time.LocalDate.parse(
                            nextDueDate.trim(),
                            java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy")
                        ).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    }.getOrNull()
                    val rateValid = interestRate.isBlank() || runCatching {
                        BigDecimal(interestRate.trim()).signum() >= 0
                    }.getOrDefault(false)
                    if (partyName.isBlank() || principalPaise == null || principalPaise <= 0L ||
                        (emiAmount.isNotBlank() && (emiPaise == null || emiPaise <= 0L)) ||
                        (nextDueDate.isNotBlank() && dueMillis == null) || !rateValid
                    ) {
                        message = "Enter a person, valid principal, and valid optional interest/instalment/due date."
                    } else {
                        saving = true
                        message = ""
                        scope.launch {
                            try {
                                val now = System.currentTimeMillis()
                                dao.insert(
                                    PersonalLoanAccountEntity(
                                        loanId = UUID.randomUUID().toString(),
                                        partyName = partyName.trim(),
                                        loanDirection = direction,
                                        principalPaise = principalPaise,
                                        outstandingPaise = principalPaise,
                                        annualInterestRatePercent = interestRate.trim().ifBlank { null },
                                        startDate = now,
                                        nextDueDate = dueMillis,
                                        emiAmountPaise = emiPaise,
                                        linkedLedgerId = selectedLedgerId.ifBlank { null },
                                        notes = notes.trim().ifBlank { null },
                                        createdAt = now,
                                        updatedAt = now
                                    )
                                )
                                partyName = ""
                                principal = ""
                                interestRate = ""
                                emiAmount = ""
                                nextDueDate = ""
                                notes = ""
                                message = "Loan saved in your personal loan register."
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                message = exception.message ?: "Unable to save loan."
                            } finally {
                                saving = false
                            }
                        }
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (saving) "Saving..." else "Add loan record") }
            if (message.isNotBlank()) {
                Text(message, color = if (message.startsWith("Loan saved")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            }
        }
    }

    val given = loans.filter { it.loanDirection == "GIVEN" && it.status == "ACTIVE" }
    val taken = loans.filter { it.loanDirection == "TAKEN" && it.status == "ACTIVE" }
    val totalGiven = given.sumOf { it.outstandingPaise }
    val totalTaken = taken.sumOf { it.outstandingPaise }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Loan position", style = MaterialTheme.typography.titleMedium)
            LoanPositionRow("Outstanding loans given", totalGiven)
            LoanPositionRow("Outstanding loans taken", totalTaken)
            Text("Net loan receivable / (payable): " + loanCurrency(totalGiven - totalTaken), style = MaterialTheme.typography.titleSmall)
        }
    }

    if (loans.isNotEmpty()) {
        Text("Loan accounts", style = MaterialTheme.typography.titleMedium)
        ReportTableExcelExportActions(
            reportTitle = "Personal Loan Register",
            headers = listOf("Person", "Direction", "Original Principal", "Outstanding", "Interest Rate", "Instalment", "Next Due", "Status", "Linked Ledger", "Notes"),
            rows = loans.map { loan ->
                listOf(
                    loan.partyName,
                    if (loan.loanDirection == "GIVEN") "Money lent / Receivable" else "Money borrowed / Payable",
                    BigDecimal.valueOf(loan.principalPaise, 2).toPlainString(),
                    BigDecimal.valueOf(loan.outstandingPaise, 2).toPlainString(),
                    loan.annualInterestRatePercent.orEmpty(),
                    loan.emiAmountPaise?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty(),
                    loan.nextDueDate?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() }.orEmpty(),
                    loan.status,
                    availableLedgers.firstOrNull { it.ledgerId == loan.linkedLedgerId }?.ledgerName.orEmpty(),
                    loan.notes.orEmpty()
                )
            },
            currencyColumns = setOf(2, 3, 5)
        )
        loans.forEach { loan ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(loan.partyName, style = MaterialTheme.typography.titleMedium)
                    Text(if (loan.loanDirection == "GIVEN") "Money lent • Receivable" else "Money borrowed • Payable", style = MaterialTheme.typography.bodySmall)
                    LoanPositionRow("Original principal", loan.principalPaise)
                    LoanPositionRow("Current outstanding", loan.outstandingPaise)
                    loan.annualInterestRatePercent?.let { Text("Annual interest: $it%") }
                    loan.emiAmountPaise?.let { LoanPositionRow("Instalment", it) }
                    loan.nextDueDate?.let { Text("Next due: " + java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate()) }
                    if (!loan.notes.isNullOrBlank()) Text(loan.notes, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun LoanPositionRow(label: String, amountPaise: Long) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(loanCurrency(amountPaise), style = MaterialTheme.typography.titleSmall)
    }
}

private fun parseLoanAmountPaise(value: String): Long? = runCatching {
    BigDecimal(value.trim()).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
}.getOrNull()

private fun loanCurrency(value: Long): String =
    NumberFormat.getCurrencyInstance(Locale("en", "IN")).format(BigDecimal.valueOf(value, 2))
