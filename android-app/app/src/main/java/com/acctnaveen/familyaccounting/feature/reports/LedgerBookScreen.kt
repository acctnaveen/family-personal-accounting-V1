package com.acctnaveen.familyaccounting.feature.reports

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.AccountingRules
import com.acctnaveen.familyaccounting.domain.accounting.AccountSubType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class BookRow(
    val date: Long, val voucher: String, val type: String, val narration: String,
    val debit: Long, val credit: Long, val balance: Long
)
private data class BookReport(
    val ledger: LedgerEntity, val opening: Long, val debit: Long,
    val credit: Long, val closing: Long, val rows: List<BookRow>
)

@Composable
fun LedgerBookScreen(bookType: String, externalRefreshKey: Int = 0) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    var ledgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var ledgerId by rememberSaveable { mutableStateOf("") }
    var fromDate by rememberSaveable { mutableStateOf(today.withDayOfMonth(1).toString()) }
    var toDate by rememberSaveable { mutableStateOf(today.toString()) }
    var appliedFrom by rememberSaveable { mutableStateOf(today.withDayOfMonth(1).toString()) }
    var appliedTo by rememberSaveable { mutableStateOf(today.toString()) }
    var report by remember { mutableStateOf<BookReport?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var fromPicker by remember { mutableStateOf(false) }
    var toPicker by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(externalRefreshKey) { refresh++ }
    LaunchedEffect(refresh, bookType, ledgerId, appliedFrom, appliedTo) {
        loading = true
        error = ""
        try {
            val loaded = withContext(Dispatchers.IO) {
                val db = DatabaseProvider.getDatabase(context.applicationContext)
                val allLedgers = db.ledgerDao().getAll().filter { it.isActive }
                val matches = allLedgers.filter {
                    val subtype = AccountingRules.subTypeOf(it)
                    if (bookType.equals("Cash", true)) {
                        subtype == AccountSubType.CASH || it.ledgerName.contains("cash", true)
                    } else if (bookType.equals("Bank", true)) {
                        subtype == AccountSubType.BANK || it.ledgerName.contains("bank", true)
                    } else true
                }
                val candidates = when {
                    bookType.equals("Ledger", true) -> allLedgers
                    else -> matches
                }
                val ledger = candidates.firstOrNull { it.ledgerId == ledgerId }
                    ?: candidates.firstOrNull()
                    ?: throw IllegalStateException(
                        if (bookType.equals("Cash", true)) "No active Cash ledger was found. Create or activate a cash ledger first."
                        else if (bookType.equals("Bank", true)) "No active Bank ledger was found. Create or activate a bank ledger first."
                        else "No active ledgers are available."
                    )
                val from = LocalDate.parse(appliedFrom).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val to = LocalDate.parse(appliedTo).plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L
                require(from <= to) { "Start date cannot be after end date." }
                val entries = db.journalEntryDao().getAll()
                val linesByEntry = db.journalLineDao().getAll()
                    .filter { it.ledgerId == ledger.ledgerId }.groupBy { it.entryId }
                val vouchers = db.voucherDao().getAll().associateBy { it.voucherId }
                var opening = 0L
                entries.filter { it.postingDate < from }.forEach { entry ->
                    linesByEntry[entry.entryId].orEmpty().forEach { line ->
                        opening = Math.addExact(opening, Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise))
                    }
                }
                var running = opening
                var debitTotal = 0L
                var creditTotal = 0L
                val rows = entries.filter { it.postingDate in from..to }
                    .sortedWith(compareBy({ it.postingDate }, { it.postingSequence ?: Long.MAX_VALUE }, { it.entryId }))
                    .mapNotNull { entry ->
                        val lines = linesByEntry[entry.entryId].orEmpty()
                        if (lines.isEmpty()) return@mapNotNull null
                        val debit = lines.fold(0L) { sum, line -> Math.addExact(sum, line.debitAmountPaise) }
                        val credit = lines.fold(0L) { sum, line -> Math.addExact(sum, line.creditAmountPaise) }
                        require(debit >= 0L && credit >= 0L) { "Invalid negative journal amount." }
                        debitTotal = Math.addExact(debitTotal, debit)
                        creditTotal = Math.addExact(creditTotal, credit)
                        running = Math.addExact(running, Math.subtractExact(debit, credit))
                        val voucher = vouchers[entry.voucherId]
                        BookRow(entry.postingDate, voucher?.voucherNumber ?: entry.voucherId,
                            voucher?.voucherType ?: "UNKNOWN", voucher?.narration.orEmpty(),
                            debit, credit, running)
                    }
                BookReport(ledger, opening, debitTotal, creditTotal, running, rows) to candidates
            }
            report = loaded.first
            ledgers = loaded.second.sortedBy { it.ledgerName.lowercase(Locale.ROOT) }
            ledgerId = loaded.first.ledger.ledgerId
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { report = null; error = e.message ?: "Unable to load report." }
        finally { loading = false }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("$bookType Book", style = MaterialTheme.typography.headlineMedium)
        Text("Ledger balances and posted transactions", style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
            Text(report?.ledger?.ledgerName ?: "Select ledger")
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            ledgers.forEach { ledger ->
                DropdownMenuItem(text = { Text(ledger.ledgerName) }, onClick = {
                    ledgerId = ledger.ledgerId
                    menu = false
                })
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Reporting period", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { fromPicker = true }, modifier = Modifier.weight(1f)) { Text("From: $fromDate") }
                    OutlinedButton(onClick = { toPicker = true }, modifier = Modifier.weight(1f)) { Text("To: $toDate") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        try {
                            require(LocalDate.parse(fromDate) <= LocalDate.parse(toDate)) { "Start date cannot be after end date." }
                            appliedFrom = fromDate; appliedTo = toDate
                        } catch (e: Exception) { error = e.message ?: "Invalid date range." }
                    }, modifier = Modifier.weight(1f)) { Text("Apply") }
                    OutlinedButton(onClick = {
                        fromDate = today.withDayOfMonth(1).toString(); toDate = today.toString()
                        appliedFrom = fromDate; appliedTo = toDate
                    }, modifier = Modifier.weight(1f)) { Text("This month") }
                }
            }
        }
        if (fromPicker) BookDatePicker("Start date", fromDate, { fromPicker = false }) {
            fromDate = it; fromPicker = false
        }
        if (toPicker) BookDatePicker("End date", toDate, { toPicker = false }) {
            toDate = it; toPicker = false
        }
        if (loading) CircularProgressIndicator()
        else if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
            Button(onClick = { refresh++ }) { Text("Retry") }
        } else report?.let { data ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(data.ledger.ledgerName, style = MaterialTheme.typography.titleLarge)
                    BookAmountRow("Opening balance", data.opening)
                    BookAmountRow("Period debit", data.debit)
                    BookAmountRow("Period credit", data.credit)
                    BookAmountRow("Closing balance", data.closing, true)
                    Text("Dr is positive; Cr is negative. Balances come from posted journal lines.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("Transactions: " + data.rows.size, style = MaterialTheme.typography.titleLarge)
            if (data.rows.isEmpty()) Text("No posted transactions in this period.")
            data.rows.forEach { row ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(row.voucher, style = MaterialTheme.typography.titleMedium)
                            Text(formatBookDate(row.date), style = MaterialTheme.typography.bodySmall)
                        }
                        Text(row.type, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        if (row.narration.isNotBlank()) Text(row.narration)
                        BookAmountRow("Debit", row.debit)
                        BookAmountRow("Credit", row.credit)
                        BookAmountRow("Running balance", row.balance, true)
                    }
                }
            }
        }
    }
}

@Composable
private fun BookAmountRow(label: String, paise: Long, showSide: Boolean = false) {
    val amount = if (showSide) kotlin.math.abs(paise) else paise
    val side = if (!showSide) "" else if (paise < 0L) " Cr" else " Dr"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(formatBookMoney(amount) + side)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookDatePicker(title: String, date: String, dismiss: () -> Unit, selected: (String) -> Unit) {
    val millis = remember(date) { LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
    val state = rememberDatePickerState(initialSelectedDateMillis = millis)
    DatePickerDialog(onDismissRequest = dismiss, confirmButton = {
        TextButton(onClick = {
            state.selectedDateMillis?.let { selected(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
        }) { Text("Select") }
    }, dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } }) {
        DatePicker(state = state)
    }
}

private fun formatBookMoney(paise: Long): String =
    NumberFormat.getCurrencyInstance(Locale("en", "IN")).format(java.math.BigDecimal.valueOf(paise).movePointLeft(2))

private fun formatBookDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
        .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))
