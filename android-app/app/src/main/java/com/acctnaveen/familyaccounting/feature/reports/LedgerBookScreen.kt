package com.acctnaveen.familyaccounting.feature.reports

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.data.repository.GeneralLedgerRepository
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.domain.accounting.AccountingRules
import com.acctnaveen.familyaccounting.domain.accounting.AccountSubType
import com.acctnaveen.familyaccounting.domain.reporting.LedgerBookCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class BookRow(
    val date: Long, val voucherId: String, val voucher: String, val type: String, val narration: String,
    val particulars: String, val debit: Long, val credit: Long, val balance: Long
)
private data class BookReport(
    val ledger: LedgerEntity, val opening: Long, val debit: Long,
    val credit: Long, val closing: Long, val rows: List<BookRow>,
    val integrityWarnings: List<String> = emptyList()
)

@Composable
fun LedgerBookScreen(bookType: String, externalRefreshKey: Int = 0) {
    val context = LocalContext.current
    val today = remember { LocalDate.now(IndianDateTime.zone) }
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
    var selectedVoucherId by remember { mutableStateOf<String?>(null) }
    var editingVoucherId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(externalRefreshKey) { refresh++ }
    LaunchedEffect(refresh, bookType, ledgerId, appliedFrom, appliedTo) {
        loading = true
        error = ""
        try {
            val loaded = withContext(Dispatchers.IO) {
                val db = DatabaseProvider.getDatabase(context.applicationContext)
                val allLedgers = db.ledgerDao().getAll()
                val matches = allLedgers.filter {
                    val subtype = AccountingRules.subTypeOf(it)
                    if (bookType.equals("Cash", true)) {
                        subtype == AccountSubType.CASH || it.ledgerName.contains("cash", true)
                    } else if (bookType.equals("Bank", true)) {
                        subtype == AccountSubType.BANK || it.ledgerName.contains("bank", true)
                    } else true
                }
                val candidates = (if (bookType.equals("Ledger", true)) allLedgers else matches)
                    .filter { it.ledgerId !in allLedgers.mapNotNull(LedgerEntity::parentLedgerId).toSet() }
                    .sortedWith(compareBy<LedgerEntity> { !it.isActive }.thenBy { it.ledgerName.lowercase(Locale.ROOT) })
                val ledger = candidates.firstOrNull { it.ledgerId == ledgerId }
                    ?: candidates.firstOrNull()
                    ?: throw IllegalStateException(
                        if (bookType.equals("Cash", true)) "No Cash ledger was found. Create a Cash ledger first."
                        else if (bookType.equals("Bank", true)) "No Bank ledger was found. Create a Bank ledger first."
                        else "No ledgers are available."
                    )
                val from = IndianDateTime.startOfDay(LocalDate.parse(appliedFrom))
                val to = IndianDateTime.endOfDay(LocalDate.parse(appliedTo))
                require(from <= to) { "Start date cannot be after end date." }
                val integrity = GeneralLedgerRepository(context.applicationContext)
                    .getValidatedPostedLines(toDateInclusive = to)
                val allLinesByEntry = integrity.validLines.groupBy { it.entryId }
                val selectedLines = integrity.validLines.filter { it.ledgerId == ledger.ledgerId }
                val entries = selectedLines.distinctBy { it.entryId }.mapNotNull { line ->
                    val voucherId = line.voucherId ?: return@mapNotNull null
                    val postingDate = line.postingDate ?: return@mapNotNull null
                    JournalEntryEntity(
                        entryId = line.entryId,
                        voucherId = voucherId,
                        postingDate = postingDate,
                        financialYearId = line.financialYearId,
                        postingSequence = line.postingSequence
                    )
                }
                val journalLines = selectedLines.map { line ->
                    JournalLineEntity(
                        lineId = line.lineId,
                        entryId = line.entryId,
                        ledgerId = line.ledgerId,
                        debitAmountPaise = line.debitAmountPaise,
                        creditAmountPaise = line.creditAmountPaise
                    )
                }
                val vouchers = selectedLines.distinctBy { it.voucherId }.mapNotNull { line ->
                    val voucherId = line.voucherId ?: return@mapNotNull null
                    val voucherNumber = line.voucherNumber ?: return@mapNotNull null
                    VoucherEntity(
                        voucherId = voucherId,
                        voucherNumber = voucherNumber,
                        voucherType = line.voucherType ?: "UNKNOWN",
                        voucherDate = line.postingDate ?: 0L,
                        narration = line.voucherNarration.orEmpty()
                    )
                }
                val calculation = LedgerBookCalculator.calculate(
                    ledgerId = ledger.ledgerId,
                    fromInclusiveMillis = from,
                    toInclusiveMillis = to,
                    entries = entries,
                    lines = journalLines,
                    vouchers = vouchers
                )
                val rows = calculation.rows.map { row ->
                    BookRow(
                        date = row.postingDate,
                        voucherId = entries.firstOrNull { it.entryId == row.entryId }?.voucherId.orEmpty(),
                        voucher = row.voucherNumber,
                        type = row.voucherType,
                        narration = row.narration,
                        particulars = listOf(
                            ledger.ledgerName,
                            allLinesByEntry[row.entryId].orEmpty()
                                .filter { it.ledgerId != ledger.ledgerId }
                                .mapNotNull { it.ledgerName }
                                .distinct()
                                .joinToString(", "),
                            row.narration
                        ).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { row.voucherType },
                        debit = row.debitPaise,
                        credit = row.creditPaise,
                        balance = row.runningBalancePaise
                    )
                }
                BookReport(
                    ledger = ledger,
                    opening = calculation.openingBalancePaise,
                    debit = calculation.periodDebitPaise,
                    credit = calculation.periodCreditPaise,
                    closing = calculation.closingBalancePaise,
                    rows = rows,
                    integrityWarnings = integrity.issues.map { it.message }.distinct()
                ) to candidates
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
        FinanceScreenHero(
            eyebrow = "PERSONAL ACCOUNT • $bookType BOOK",
            title = report?.ledger?.ledgerName ?: "$bookType Book",
            description = report?.let { "Code ${it.ledger.ledgerCode} • ${it.ledger.accountType}" + (if (it.ledger.isActive) "" else " • Inactive — historical postings only") + " • $appliedFrom to $appliedTo • Opening, movement and ledger-wise running balance" }
                ?: "Choose a ledger to review its posted activity and running balance."
        )
        OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
            Text(report?.ledger?.let { (if (it.isActive) "" else "Inactive • ") + it.ledgerName } ?: "Select ledger")
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            ledgers.forEach { ledger ->
                DropdownMenuItem(text = { Text((if (ledger.isActive) "" else "Inactive • ") + ledger.ledgerName) }, onClick = {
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
                    if (data.integrityWarnings.isNotEmpty()) {
                        Text(
                            "Some entries were excluded because of accounting data issues: " +
                                data.integrityWarnings.size + ". Review Settings → Data Integrity.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text("Dr is positive; Cr is negative. Balances come from validated posted journal lines.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("Transactions: " + data.rows.size, style = MaterialTheme.typography.titleLarge)
            if (data.rows.isEmpty()) {
                Text("No posted transactions in this period.")
            } else {
                StandardLedgerHistoryTable(
                    rows = data.rows.mapIndexed { index, row ->
                        StandardLedgerHistoryRow(
                            id = "${row.voucher}:${row.date}:$index",
                            voucherId = row.voucherId,
                            date = row.date,
                            voucherNo = row.voucher,
                            particulars = row.particulars,
                            debitPaise = row.debit,
                            creditPaise = row.credit,
                            runningBalancePaise = row.balance
                        )
                    },
                    onRowClick = { row -> selectedVoucherId = row.voucherId }
                )
            }
            LedgerStatementExportActions(
                ledgerName = data.ledger.ledgerName,
                periodLabel = "$appliedFrom to $appliedTo",
                openingBalancePaise = data.opening,
                rows = data.rows.map { row ->
                    LedgerStatementExportRow(
                        date = row.date,
                        voucherNumber = row.voucher,
                        voucherType = row.type,
                        narration = row.narration,
                        ledgerName = data.ledger.ledgerName,
                        particulars = row.particulars,
                        debitPaise = row.debit,
                        creditPaise = row.credit,
                        runningBalancePaise = row.balance
                    )
                },
                closingBalancePaise = data.closing
            )
        }
    }

    selectedVoucherId?.let { voucherId ->
        PostedVoucherDetailDialog(
            voucherId = voucherId,
            onDismiss = { selectedVoucherId = null },
            onEditRequested = {
                editingVoucherId = voucherId
                selectedVoucherId = null
            }
        )
    }

    editingVoucherId?.let { voucherId ->
        VoucherCorrectionDialog(
            voucherId = voucherId,
            onDismiss = { editingVoucherId = null },
            onCorrected = {
                editingVoucherId = null
                refresh++
            }
        )
    }
}


@Composable
private fun LedgerBookTable(rows: List<BookRow>) {
    val tableWidth = 1040.dp
    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Row(Modifier.width(tableWidth).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Date", Modifier.width(105.dp), style = MaterialTheme.typography.labelLarge)
            Text("Voucher No.", Modifier.width(150.dp), style = MaterialTheme.typography.labelLarge)
            Text("Particulars", Modifier.width(300.dp), style = MaterialTheme.typography.labelLarge)
            Text("Dr", Modifier.width(125.dp), style = MaterialTheme.typography.labelLarge)
            Text("Cr", Modifier.width(125.dp), style = MaterialTheme.typography.labelLarge)
            Text("Running Balance", Modifier.width(190.dp), style = MaterialTheme.typography.labelLarge)
        }
        HorizontalDivider()
        rows.forEachIndexed { index, row ->
            Row(Modifier.width(tableWidth).padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(formatBookDate(row.date), Modifier.width(105.dp), style = MaterialTheme.typography.bodySmall)
                Text(row.voucher, Modifier.width(150.dp), style = MaterialTheme.typography.bodySmall)
                Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(row.particulars, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
                }
                Text(if (row.debit == 0L) "—" else formatBookMoney(row.debit), Modifier.width(125.dp), style = MaterialTheme.typography.bodySmall)
                Text(if (row.credit == 0L) "—" else formatBookMoney(row.credit), Modifier.width(125.dp), style = MaterialTheme.typography.bodySmall)
                val balanceSide = if (row.balance < 0L) " Cr" else " Dr"
                Text(formatBookMoney(row.balance) + balanceSide, Modifier.width(190.dp), style = MaterialTheme.typography.bodySmall, color = if (row.balance < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }
            if (index < rows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun BookAmountRow(label: String, paise: Long, showSide: Boolean = false) {
    val side = if (!showSide) "" else if (paise < 0L) " Cr" else " Dr"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(
            formatBookMoney(paise) + side,
            color = if (paise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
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
    Instant.ofEpochMilli(millis).atZone(IndianDateTime.zone).toLocalDate()
        .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))
