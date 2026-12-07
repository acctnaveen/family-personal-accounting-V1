package com.acctnaveen.familyaccounting.feature.loans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.data.local.entity.FinancialScheduleEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.FinancialScheduleOccurrenceCalculator
import com.acctnaveen.familyaccounting.core.ui.components.FinanceSectionHeader
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import com.acctnaveen.familyaccounting.feature.reports.ReportTableExcelExportActions

@Composable
fun FinancialScheduleManager() {
    val context = LocalContext.current
    val database = remember(context) { DatabaseProvider.getDatabase(context.applicationContext) }
    val dao = remember(database) { database.financialScheduleDao() }
    val schedules by dao.observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var ledgers by remember { mutableStateOf(emptyList<LedgerEntity>()) }
    LaunchedEffect(database) {
        val all = database.ledgerDao().getAll()
        val parentIds = all.mapNotNull { it.parentLedgerId }.toSet()
        ledgers = all.filter { it.isActive && it.ledgerId !in parentIds }
            .sortedBy { it.ledgerName.lowercase(Locale.ROOT) }
    }

    var type by remember { mutableStateOf("RECURRING") }
    var direction by remember { mutableStateOf("EXPENSE") }
    var frequency by remember { mutableStateOf("MONTHLY") }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var nextDate by remember { mutableStateOf(LocalDate.now(IndianDateTime.zone).plusMonths(1).format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))) }
    var outstanding by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("") }
    var statementDay by remember { mutableStateOf("") }
    var minimumDue by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var linkedLedgerId by remember { mutableStateOf("") }
    var categoryLedgerId by remember { mutableStateOf("") }
    var bankLedgerId by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FinanceSectionHeader(
            title = "Recurring payments and due dates",
            subtitle = "Create personal schedules and link ledgers so SMS Review can suggest the right posting accounts."
        )
        Text(
            "Schedule matches are suggestions only. A voucher is posted only after you review and confirm the SMS entry.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text("Schedule type", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("RECURRING" to "Recurring", "EMI" to "Loan EMI", "CREDIT_CARD" to "Card bill").forEach { option ->
                if (type == option.first) Button(onClick = { type = option.first }) { Text(option.second) }
                else OutlinedButton(onClick = { type = option.first }) { Text(option.second) }
            }
        }

        if (type == "RECURRING") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("EXPENSE" to "Expense", "INCOME" to "Income").forEach { option ->
                    if (direction == option.first) Button(onClick = { direction = option.first }) { Text(option.second) }
                    else OutlinedButton(onClick = { direction = option.first }) { Text(option.second) }
                }
            }
        } else {
            Text(
                if (type == "EMI") "Loan repayment reminder" else "Credit-card payment reminder",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (type == "CREDIT_CARD") "Card / bank name" else if (type == "EMI") "Loan name" else "Income / expense name") },
            singleLine = true
        )
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (type == "CREDIT_CARD") "Total statement due (₹)" else "Expected amount (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true
        )
        OutlinedTextField(
            value = nextDate,
            onValueChange = { nextDate = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Next due date (dd-MM-yyyy)") },
            singleLine = true
        )

        if (type == "RECURRING") {
            Text("Repeat interval", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("WEEKLY", "MONTHLY", "QUARTERLY", "YEARLY").forEach { option ->
                    if (frequency == option) Button(onClick = { frequency = option }) { Text(option.lowercase().replaceFirstChar { it.titlecase() }) }
                    else OutlinedButton(onClick = { frequency = option }) { Text(option.lowercase().replaceFirstChar { it.titlecase() }) }
                }
            }
        } else {
            Text("Frequency: Monthly", style = MaterialTheme.typography.bodySmall)
        }

        if (type == "CREDIT_CARD") {
            OutlinedTextField(
                value = statementDay,
                onValueChange = { statementDay = it.filter(Char::isDigit) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Statement cycle day (1–31)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )
            OutlinedTextField(
                value = minimumDue,
                onValueChange = { minimumDue = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Minimum amount due (₹), optional") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true
            )
            Text(
                "The total statement amount and minimum due are reminders only. Record the actual card payment through Quick Entry; the card liability balance comes from posted vouchers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (type == "RECURRING") {
            val categoryOptions = ledgers.filter {
                it.accountType.equals(direction, ignoreCase = true)
            }
            ScheduleLedgerPicker(
                label = if (direction == "INCOME") "Income ledger (optional)" else "Expense ledger (optional)",
                options = categoryOptions,
                selectedId = categoryLedgerId,
                onSelected = { categoryLedgerId = it }
            )
        } else if (type == "EMI") {
            ScheduleLedgerPicker(
                label = "Loan liability ledger (optional)",
                options = ledgers.filter { it.accountType.equals("LIABILITY", true) },
                selectedId = linkedLedgerId,
                onSelected = { linkedLedgerId = it }
            )
            ScheduleLedgerPicker(
                label = "Interest expense ledger (optional)",
                options = ledgers.filter { it.accountType.equals("EXPENSE", true) },
                selectedId = categoryLedgerId,
                onSelected = { categoryLedgerId = it }
            )
        } else {
            ScheduleLedgerPicker(
                label = "Credit-card liability ledger (optional)",
                options = ledgers.filter {
                    it.accountType.equals("LIABILITY", true) &&
                        (it.accountSubType.equals("CREDIT_CARD", true) ||
                            it.ledgerName.contains("card", true))
                },
                selectedId = linkedLedgerId,
                onSelected = { linkedLedgerId = it }
            )
        }
        ScheduleLedgerPicker(
            label = "Payment bank / cash ledger (optional)",
            options = ledgers.filter {
                it.accountType.equals("ASSET", true) &&
                    (it.accountSubType.equals("BANK", true) ||
                        it.accountSubType.equals("CASH", true) ||
                        it.ledgerName.contains("bank", true) ||
                        it.ledgerName.contains("cash", true))
            },
            selectedId = bankLedgerId,
            onSelected = { bankLedgerId = it }
        )
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Merchant / SMS aliases (optional)") },
            supportingText = { Text("Add alternate names found in bank SMS to improve schedule matching.") },
            singleLine = false,
            maxLines = 2
        )

        if (type == "EMI") {
            OutlinedTextField(
                value = outstanding,
                onValueChange = { outstanding = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Outstanding principal (₹), optional") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true
            )
            OutlinedTextField(
                value = rate,
                onValueChange = { rate = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Annual interest rate (%), optional") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true
            )
        }

        Button(
            enabled = !saving && title.isNotBlank() && amount.isNotBlank() && nextDate.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                saving = true
                message = ""
                scope.launch {
                    try {
                        val dueDate = LocalDate.parse(nextDate.trim(), DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ROOT))
                        val amountPaise = BigDecimal(amount.trim()).setScale(2, RoundingMode.UNNECESSARY)
                            .movePointRight(2).longValueExact()
                        require(amountPaise > 0L) { "Amount must be greater than zero." }
                        val outstandingPaise = outstanding.trim().takeIf { it.isNotEmpty() }?.let {
                            BigDecimal(it).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
                        }
                        val rateBps = rate.trim().takeIf { it.isNotEmpty() }?.let {
                            BigDecimal(it).multiply(BigDecimal("100")).setScale(0, RoundingMode.HALF_UP).intValueExact()
                        }
                        val statementDayValue = statementDay.trim().takeIf { it.isNotEmpty() }?.toInt()
                        val minimumDuePaise = minimumDue.trim().takeIf { it.isNotEmpty() }?.let {
                            BigDecimal(it).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
                        }
                        require(outstandingPaise == null || outstandingPaise >= 0L) { "Outstanding principal cannot be negative." }
                        require(rateBps == null || rateBps in 0..10000) { "Interest rate must be between 0% and 100%." }
                        if (type == "CREDIT_CARD") {
                            require(statementDayValue != null && statementDayValue in 1..31) { "Enter the card statement cycle day between 1 and 31." }
                            require(minimumDuePaise == null || minimumDuePaise in 0L..amountPaise) { "Minimum due cannot exceed the total statement amount." }
                        }
                        val now = System.currentTimeMillis()
                        val item = FinancialScheduleEntity(
                            scheduleId = UUID.randomUUID().toString(),
                            scheduleType = type,
                            title = title.trim(),
                            amountPaise = amountPaise,
                            direction = if (type == "RECURRING") direction else "PAYMENT",
                            frequency = if (type == "RECURRING") frequency else "MONTHLY",
                            nextDueDate = IndianDateTime.startOfDay(dueDate),
                            principalOutstandingPaise = outstandingPaise,
                            annualInterestRateBps = rateBps,
                            dueDay = if (type == "CREDIT_CARD") dueDate.dayOfMonth else null,
                            statementDay = if (type == "CREDIT_CARD") statementDayValue else null,
                            minimumDuePaise = if (type == "CREDIT_CARD") minimumDuePaise else null,
                            linkedLedgerId = linkedLedgerId.takeIf { it.isNotBlank() },
                            categoryLedgerId = categoryLedgerId.takeIf { it.isNotBlank() },
                            bankLedgerId = bankLedgerId.takeIf { it.isNotBlank() },
                            notes = notes.trim().takeIf { it.isNotBlank() },
                            createdAt = now,
                            updatedAt = now
                        )
                        dao.insert(item)
                        title = ""
                        amount = ""
                        outstanding = ""
                        rate = ""
                        statementDay = ""
                        minimumDue = ""
                        notes = ""
                        linkedLedgerId = ""
                        categoryLedgerId = ""
                        bankLedgerId = ""
                        message = "Schedule saved. SMS Review can now suggest its linked ledgers after a matching transaction is confirmed."
                    } catch (error: Exception) {
                        message = error.message ?: "Unable to save schedule. Check the entered values."
                    } finally {
                        saving = false
                    }
                }
            }
        ) { Text(if (saving) "Saving..." else "Save schedule") }

        if (message.isNotBlank()) {
            Text(message, color = if (message.startsWith("Schedule saved")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }

        Text("Saved schedules", style = MaterialTheme.typography.titleMedium)
        ReportTableExcelExportActions(
            reportTitle = "Financial Schedules",
            headers = listOf("Title", "Type", "Direction", "Frequency", "Amount", "Next Due", "Linked Ledger", "Category / Interest Ledger", "Bank Ledger", "Merchant Aliases", "Outstanding Principal", "Interest Rate BPS", "Statement Day", "Minimum Due"),
            rows = schedules.map { item ->
                listOf(
                    item.title,
                    item.scheduleType,
                    item.direction,
                    item.frequency,
                    BigDecimal.valueOf(item.amountPaise, 2).toPlainString(),
                    formatScheduleDate(item.nextDueDate),
                    ledgers.firstOrNull { it.ledgerId == item.linkedLedgerId }?.ledgerName.orEmpty(),
                    ledgers.firstOrNull { it.ledgerId == item.categoryLedgerId }?.ledgerName.orEmpty(),
                    ledgers.firstOrNull { it.ledgerId == item.bankLedgerId }?.ledgerName.orEmpty(),
                    item.notes.orEmpty(),
                    item.principalOutstandingPaise?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty(),
                    item.annualInterestRateBps?.toString().orEmpty(),
                    item.statementDay?.toString().orEmpty(),
                    item.minimumDuePaise?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty()
                )
            },
            currencyColumns = setOf(4, 10, 13),
            numericColumns = setOf(11, 12)
        )
        if (schedules.isEmpty()) {
            Text("No recurring or due-date schedules saved yet.", style = MaterialTheme.typography.bodySmall)
        } else {
            schedules.forEach { item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${item.scheduleType.replace('_', ' ')} • ₹${BigDecimal.valueOf(item.amountPaise, 2).toPlainString()} • ${item.frequency.lowercase()}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Next due: ${formatScheduleDate(item.nextDueDate)}" +
                                (item.dueDay?.let { " • Due day $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall
                        )
                        val linkedNames = listOfNotNull(
                            item.linkedLedgerId?.let { id -> ledgers.firstOrNull { it.ledgerId == id }?.ledgerName },
                            item.categoryLedgerId?.let { id -> ledgers.firstOrNull { it.ledgerId == id }?.ledgerName },
                            item.bankLedgerId?.let { id -> ledgers.firstOrNull { it.ledgerId == id }?.ledgerName }
                        )
                        if (linkedNames.isNotEmpty()) Text("Linked ledgers: " + linkedNames.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
                        if (!item.notes.isNullOrBlank()) Text("SMS aliases: ${item.notes}", style = MaterialTheme.typography.bodySmall)
                        if (item.principalOutstandingPaise != null) {
                            Text("Outstanding principal: ₹${BigDecimal.valueOf(item.principalOutstandingPaise, 2).toPlainString()}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (item.statementDay != null) {
                            Text(
                                "Statement day: ${item.statementDay}" +
                                    (item.minimumDuePaise?.let { " • Minimum due: ₹${BigDecimal.valueOf(it, 2).toPlainString()}" } ?: ""),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                scope.launch {
                                    try {
                                        val advance = FinancialScheduleOccurrenceCalculator.afterPostedTransaction(
                                            item, System.currentTimeMillis()
                                        )
                                        if (advance.shouldDeactivate || advance.nextDueDate == null) {
                                            dao.deactivate(item.scheduleId)
                                            message = "Schedule completed and paused."
                                        } else {
                                            dao.updateNextDueDate(item.scheduleId, advance.nextDueDate)
                                            message = "Reminder advanced to ${formatScheduleDate(advance.nextDueDate)}."
                                        }
                                    } catch (error: Exception) {
                                        message = error.message ?: "Unable to advance schedule."
                                    }
                                }
                            }) { Text("Advance reminder") }
                            OutlinedButton(onClick = { scope.launch { dao.deactivate(item.scheduleId) } }) { Text("Pause") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleLedgerPicker(
    label: String,
    options: List<LedgerEntity>,
    selectedId: String,
    onSelected: (String) -> Unit
) {
    var expanded by remember(label) { mutableStateOf(false) }
    val selected = options.firstOrNull { it.ledgerId == selectedId }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.ledgerName ?: "Choose ledger (optional)")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Not linked") },
                onClick = { onSelected(""); expanded = false }
            )
            options.forEach { ledger ->
                DropdownMenuItem(
                    text = { Text("${ledger.ledgerName} • ${ledger.accountType}") },
                    onClick = { onSelected(ledger.ledgerId); expanded = false }
                )
            }
        }
    }
}

private fun formatScheduleDate(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp).atZone(IndianDateTime.zone)
        .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN")))
