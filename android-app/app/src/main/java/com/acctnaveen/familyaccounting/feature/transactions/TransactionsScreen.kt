
package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.VoucherPostingService
import com.acctnaveen.familyaccounting.domain.accounting.VoucherNumberGenerator
import com.acctnaveen.familyaccounting.domain.accounting.ChartOfAccountsSeeder
import com.acctnaveen.familyaccounting.domain.accounting.VoucherType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import java.util.UUID

private data class VoucherLineInput(
    val rowId: String = UUID.randomUUID().toString(),
    val ledgerId: String = "",
    val debit: String = "",
    val credit: String = "",
    val billReferenceType: String = "",
    val billReference: String = "",
    val costCentre: String = ""
)

@Composable
fun TransactionsScreen(
    externalRefreshKey: Int = 0,
    openSmsReview: Boolean = false,
    onSmsReviewOpened: () -> Unit = {},
) {
    var selectedTab by remember { mutableStateOf(1) }
    var childRefreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(openSmsReview) {
        if (openSmsReview) {
            selectedTab = 3
            onSmsReviewOpened()
        }
    }

    LaunchedEffect(externalRefreshKey, selectedTab) {
        childRefreshKey++
    }

    Column(modifier = Modifier.fillMaxSize()) {

        FinanceScreenHero(
            eyebrow = "Activity • Vouchers • SMS automation",
            title = "Activity & SMS Review",
            description = "Add entries, review imported transactions and inspect your complete voucher history.",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        ScrollableTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Quick Add") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Voucher Form") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Voucher History") }
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("SMS Review") }
            )
        }

        when (selectedTab) {
            0 -> QuickEntryScreen(externalRefreshKey = childRefreshKey)
            1 -> NewVoucherScreen(externalRefreshKey = childRefreshKey)
            2 -> VoucherHistoryScreen(externalRefreshKey = childRefreshKey)
            3 -> SmsReviewScreen()
        }
    }
}

@Composable
private fun NewVoucherScreen(externalRefreshKey: Int = 0) {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val postingService = remember { VoucherPostingService() }

    var ledgers by remember {
        mutableStateOf<List<LedgerEntity>>(emptyList())
    }

    var loadingLedgers by remember { mutableStateOf(true) }
    var ledgerError by remember { mutableStateOf("") }

    var voucherNumberPreview by remember { mutableStateOf("") }
    var manualVoucherNumber by remember { mutableStateOf("") }
    var previewRefreshKey by remember { mutableStateOf(0) }

    var voucherDate by remember {
        mutableStateOf(LocalDate.now(IndianDateTime.zone).toString())
    }

    var narration by remember { mutableStateOf("") }
    var bookName by remember { mutableStateOf("Family Personal Accounts") }
    var referenceNo by remember { mutableStateOf("") }
    var bankReference by remember { mutableStateOf("") }
    var referenceDate by remember { mutableStateOf("") }
    var preparedBy by remember { mutableStateOf("") }
    var approvedBy by remember { mutableStateOf("") }
    var invoiceMode by remember { mutableStateOf(false) }

    var selectedType by remember {
        mutableStateOf(VoucherType.RECEIPT.name)
    }
    var singleEntryMode by remember { mutableStateOf(true) }
    var selectedAccountId by remember { mutableStateOf("") }

    val lines = remember {
        mutableStateListOf(VoucherLineInput())
    }

    LaunchedEffect(selectedType, singleEntryMode) {
        val requiresTwoLines = selectedType == VoucherType.JOURNAL.name || !singleEntryMode
        if (requiresTwoLines && lines.size < 2) {
            lines.add(VoucherLineInput())
        } else if (!requiresTwoLines && lines.size > 1) {
            val firstLine = lines.firstOrNull() ?: VoucherLineInput()
            lines.clear()
            lines.add(firstLine)
        }
    }

    var isPosting by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf("") }
    var postingSucceeded by remember { mutableStateOf(false) }
    var pendingCommonVoucher by remember {
        mutableStateOf<Triple<VoucherEntity, JournalEntryEntity, List<JournalLineEntity>>?>(null)
    }

    LaunchedEffect(externalRefreshKey) {
        try {
            val loadedLedgers = withContext(Dispatchers.IO) {
                val ledgerDao = DatabaseProvider
                    .getDatabase(context.applicationContext)
                    .ledgerDao()
                ChartOfAccountsSeeder.ensureSeeded(ledgerDao)
                val activeLedgers = ledgerDao.getAll().filter { it.isActive }
                val parentIds = activeLedgers.mapNotNull { it.parentLedgerId }.toSet()
                activeLedgers
                    .filter { it.ledgerId !in parentIds }
                    .sortedBy { it.ledgerName.lowercase() }
            }
            ledgers = loadedLedgers
            ledgerError = if (loadedLedgers.isEmpty()) {
                "No active ledgers found. Create accounts first in Accounts."
            } else {
                ""
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            ledgerError = exception.message
                ?: "Unable to load accounts."
        } finally {
            loadingLedgers = false
        }
    }

    LaunchedEffect(selectedType, voucherDate, externalRefreshKey, previewRefreshKey) {
        voucherNumberPreview = try {
            val dateMillis = LocalDate.parse(voucherDate)
                .atStartOfDay(IndianDateTime.zone)
                .toInstant()
                .toEpochMilli()
            val database = DatabaseProvider.getDatabase(context.applicationContext)
            val numberStem = VoucherNumberGenerator.numberStem(
                voucherType = selectedType,
                voucherDateMillis = dateMillis
            )
            val matchingVouchers = database.voucherDao()
                .getByVoucherNumberPrefix(numberStem)
            VoucherNumberGenerator.nextNumber(
                voucherType = selectedType,
                voucherDateMillis = dateMillis,
                existingVouchers = matchingVouchers
            )
        } catch (_: Exception) {
            "Enter a valid voucher date"
        }
    }

    val enteredAmountTotal = runCatching {
        lines.fold(0L) { total, line ->
            val amount = if (singleEntryMode && selectedType != VoucherType.JOURNAL.name) {
                if (selectedType == VoucherType.PAYMENT.name) line.debit else line.credit
            } else line.debit
            Math.addExact(total, parseAmountPaise(amount))
        }
    }.getOrNull()
    val debitTotal = if (singleEntryMode && selectedType != VoucherType.JOURNAL.name) enteredAmountTotal else runCatching {
        lines.fold(0L) { total, line -> Math.addExact(total, parseAmountPaise(line.debit)) }
    }.getOrNull()
    val creditTotal = if (singleEntryMode && selectedType != VoucherType.JOURNAL.name) enteredAmountTotal else runCatching {
        lines.fold(0L) { total, line -> Math.addExact(total, parseAmountPaise(line.credit)) }
    }.getOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Text(
            text = "Manual voucher entry",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "Enter each ledger on the correct Dr or Cr side, just like a traditional accounting voucher.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                VoucherTypePicker(
                    selectedType = selectedType,
                    onSelected = { newType ->
                        if (newType != selectedType) {
                            selectedType = newType
                            singleEntryMode = newType !in setOf(VoucherType.JOURNAL.name, VoucherType.SALES.name, VoucherType.PURCHASE.name)
                            invoiceMode = newType in setOf(VoucherType.SALES.name, VoucherType.PURCHASE.name)
                            selectedAccountId = ""
                            lines.clear()
                            lines.add(VoucherLineInput())
                            resultMessage = ""
                            postingSucceeded = false
                        }
                    }
                )
                if (selectedType != VoucherType.JOURNAL.name) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = singleEntryMode, onClick = { singleEntryMode = true }, label = { Text("Single Entry") })
                        FilterChip(selected = !singleEntryMode, onClick = { singleEntryMode = false }, label = { Text("Double Entry") })
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("AUTO VOUCHER NO.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        voucherNumberPreview.ifBlank { "Generated on posting" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = manualVoucherNumber,
                    onValueChange = { manualVoucherNumber = it; resultMessage = "" },
                    label = { Text("Manual Voucher No. (optional)") },
                    placeholder = { Text("Leave blank to use auto number") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = voucherDate,
                    onValueChange = { voucherDate = it; resultMessage = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Voucher date (YYYY-MM-DD)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = bookName,
                    onValueChange = { bookName = it; resultMessage = "" },
                    label = { Text("Book / Family Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text("Voucher Mode", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !invoiceMode, onClick = { invoiceMode = false }, label = { Text("Accounting Voucher") })
                    FilterChip(selected = invoiceMode, onClick = { invoiceMode = true }, label = { Text("As Invoice") })
                }
                OutlinedTextField(
                    value = referenceNo,
                    onValueChange = { referenceNo = it; resultMessage = "" },
                    label = { Text("Reference / Invoice / Cheque / UTR No.") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = bankReference,
                    onValueChange = { bankReference = it; resultMessage = "" },
                    label = { Text("Bank / UTR Reference (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = referenceDate,
                    onValueChange = { referenceDate = it; resultMessage = "" },
                    label = { Text("Reference Date (YYYY-MM-DD, optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = narration,
                    onValueChange = { narration = it; resultMessage = "" },
                    label = { Text("Narration / Particulars") },
                    placeholder = { Text("What is this voucher for?") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                OutlinedTextField(
                    value = preparedBy,
                    onValueChange = { preparedBy = it; resultMessage = "" },
                    label = { Text("Prepared By (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = approvedBy,
                    onValueChange = { approvedBy = it; resultMessage = "" },
                    label = { Text("Approved By (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        }

        Text(
            text = "Ledger / Accounting Particulars",
            style = MaterialTheme.typography.titleMedium
        )

        if (loadingLedgers) {
            Text("Loading accounts...")
        }

        if (ledgerError.isNotBlank()) {
            Text(
                text = ledgerError,
                color = MaterialTheme.colorScheme.error
            )
        }


        if (singleEntryMode && selectedType != VoucherType.JOURNAL.name) {
            val cashBankLedgers = ledgers.filter { ledger -> ledger.accountType == "ASSET" && (ledger.ledgerCode in setOf("1010", "1020", "1030", "1040") || ledger.ledgerName.contains("cash", true) || ledger.ledgerName.contains("bank", true) || ledger.ledgerName.contains("wallet", true) || ledger.ledgerName.contains("upi", true)) }
            Text(if (selectedType == VoucherType.PAYMENT.name) "Account (Credit)" else "Account (Debit)", style = MaterialTheme.typography.titleSmall)
            LedgerPicker(cashBankLedgers, selectedAccountId, !loadingLedgers && cashBankLedgers.isNotEmpty()) {
                selectedAccountId = it
                resultMessage = ""
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    lines.forEachIndexed { index, line ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LedgerPicker(
                                (if (selectedType == VoucherType.CONTRA.name) cashBankLedgers else ledgers)
                                    .filter { it.ledgerId != selectedAccountId },
                                line.ledgerId,
                                !loadingLedgers,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                lines[index] = line.copy(ledgerId = it)
                                resultMessage = ""
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = line.debit,
                                    onValueChange = { amount ->
                                        lines[index] = line.copy(debit = amount, credit = "")
                                        resultMessage = ""
                                    },
                                    label = { Text("Debit ₹") },
                                    modifier = Modifier.weight(1f),
                                    enabled = selectedType == VoucherType.PAYMENT.name,
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = line.credit,
                                    onValueChange = { amount ->
                                        lines[index] = line.copy(credit = amount, debit = "")
                                        resultMessage = ""
                                    },
                                    label = { Text("Credit ₹") },
                                    modifier = Modifier.weight(1f),
                                    enabled = selectedType != VoucherType.PAYMENT.name,
                                    singleLine = true
                                )
                                if (lines.size > 1) {
                                    TextButton(onClick = { lines.removeAt(index) }) { Text("×") }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = line.billReferenceType,
                            onValueChange = { lines[index] = line.copy(billReferenceType = it); resultMessage = "" },
                            label = { Text("Bill Reference Type (New Ref / Agst Ref)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = line.billReference,
                            onValueChange = { lines[index] = line.copy(billReference = it); resultMessage = "" },
                            label = { Text("Bill / Invoice Reference") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = line.costCentre,
                            onValueChange = { lines[index] = line.copy(costCentre = it); resultMessage = "" },
                            label = { Text("Cost Centre (optional)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                }
            }
            OutlinedButton(onClick = { lines.add(VoucherLineInput()) }, modifier = Modifier.fillMaxWidth()) {
                Text("Add Another Particular")
            }
            Text(
                when (selectedType) {
                    VoucherType.PAYMENT.name -> "Payment: debit the particulars and credit the selected cash/bank account."
                    VoucherType.RECEIPT.name -> "Receipt: debit the selected cash/bank account and credit the particulars."
                    else -> "Contra: debit the receiving cash/bank account and credit the source account."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text("Accounting Entries (Dr / Cr)", style = MaterialTheme.typography.titleSmall)
            lines.forEachIndexed { index, line ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Entry ${index + 1}", style = MaterialTheme.typography.titleSmall)
                            if (lines.size > 2) TextButton(onClick = { lines.removeAt(index) }) { Text("Remove") }
                        }
                        LedgerPicker(ledgers, line.ledgerId, !loadingLedgers && ledgers.isNotEmpty()) { lines[index] = line.copy(ledgerId = it) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = line.debit, onValueChange = { value -> lines[index] = line.copy(debit = value, credit = if (value.isNotBlank()) "" else line.credit) }, label = { Text("Debit ₹") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = line.credit, onValueChange = { value -> lines[index] = line.copy(credit = value, debit = if (value.isNotBlank()) "" else line.debit) }, label = { Text("Credit ₹") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        OutlinedTextField(value = line.billReferenceType, onValueChange = { lines[index] = line.copy(billReferenceType = it) }, label = { Text("Bill Reference Type (New Ref / Agst Ref)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = line.billReference, onValueChange = { lines[index] = line.copy(billReference = it) }, label = { Text("Bill / Invoice Reference") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = line.costCentre, onValueChange = { lines[index] = line.copy(costCentre = it) }, label = { Text("Cost Centre (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    }
                }
            }
            OutlinedButton(onClick = { lines.add(VoucherLineInput()) }, modifier = Modifier.fillMaxWidth()) { Text("Add Another Entry") }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                Text(
                    text = "Voucher Summary",
                    style = MaterialTheme.typography.titleMedium
                )

                SummaryRow(
                    label = "Total Debit",
                    amount = debitTotal?.let {
                        formatPaise(it)
                    } ?: "Invalid amount"
                )

                SummaryRow(
                    label = "Total Credit",
                    amount = creditTotal?.let {
                        formatPaise(it)
                    } ?: "Invalid amount"
                )

                val balanced = debitTotal != null &&
                    creditTotal != null &&
                    debitTotal > 0L &&
                    debitTotal == creditTotal

                Text(
                    text = if (balanced) {
                        "Debit and Credit are balanced."
                    } else {
                        "Debit and Credit must be equal and non-zero."
                    },
                    color = if (balanced) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
        }

        if (resultMessage.isNotBlank()) {
            Text(
                text = resultMessage,
                color = if (postingSucceeded) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }

        Button(
            onClick = {
                if (isPosting) return@Button

                isPosting = true
                resultMessage = ""

                scope.launch {
                    try {
                        if (ledgers.isEmpty()) {
                            throw IllegalArgumentException(
                                "Create at least one active account first."
                            )
                        }

                        if (narration.isBlank()) {
                            throw IllegalArgumentException(
                                "Narration is required."
                            )
                        }

                        val parsedDate = LocalDate.parse(voucherDate)

                        val dateMillis = parsedDate
                            .atStartOfDay(IndianDateTime.zone)
                            .toInstant()
                            .toEpochMilli()
                        val parsedReferenceDate = referenceDate.trim().takeIf { it.isNotBlank() }?.let {
                            LocalDate.parse(it).atStartOfDay(IndianDateTime.zone).toInstant().toEpochMilli()
                        }

                        val voucherId = UUID.randomUUID().toString()
                        val entryId = UUID.randomUUID().toString()

                        val journalLines = if (singleEntryMode && selectedType != VoucherType.JOURNAL.name) {
                            require(selectedAccountId.isNotBlank()) { "Select the cash or bank account." }
                            val particulars = lines.map { line ->
                                require(line.ledgerId.isNotBlank()) { "Select a ledger for every particular." }
                                val amount = parseAmountPaise(if (selectedType == VoucherType.PAYMENT.name) line.debit else line.credit)
                                require(amount > 0L) { "Enter an amount greater than zero for every particular." }
                                JournalLineEntity(
                                    lineId = UUID.randomUUID().toString(),
                                    entryId = entryId,
                                    ledgerId = line.ledgerId,
                                    debitAmountPaise = if (selectedType == VoucherType.PAYMENT.name) amount else 0L,
                                    creditAmountPaise = if (selectedType == VoucherType.PAYMENT.name) 0L else amount,
                                    billReferenceType = line.billReferenceType.trim().ifBlank { null },
                                    billReference = line.billReference.trim().ifBlank { null },
                                    costCentre = line.costCentre.trim().ifBlank { null }
                                )
                            }
                            val total = particulars.fold(0L) { sum, item -> Math.addExact(sum, Math.addExact(item.debitAmountPaise, item.creditAmountPaise)) }
                            val accountLine = JournalLineEntity(
                                lineId = UUID.randomUUID().toString(),
                                entryId = entryId,
                                ledgerId = selectedAccountId,
                                debitAmountPaise = if (selectedType == VoucherType.PAYMENT.name) 0L else total,
                                creditAmountPaise = if (selectedType == VoucherType.PAYMENT.name) total else 0L
                            )
                            particulars + accountLine
                        } else {
                            lines.map { line ->
                                require(line.ledgerId.isNotBlank()) { "Select an account for every entry." }
                                JournalLineEntity(
                                    lineId = UUID.randomUUID().toString(),
                                    entryId = entryId,
                                    ledgerId = line.ledgerId,
                                    debitAmountPaise = parseAmountPaise(line.debit),
                                    creditAmountPaise = parseAmountPaise(line.credit),
                                    billReferenceType = line.billReferenceType.trim().ifBlank { null },
                                    billReference = line.billReference.trim().ifBlank { null },
                                    costCentre = line.costCentre.trim().ifBlank { null }
                                )
                            }
                        }

                        val voucher = VoucherEntity(
                            voucherId = voucherId,
                            voucherNumber = manualVoucherNumber.trim(),
                            voucherType = selectedType,
                            voucherDate = dateMillis,
                            narration = narration.trim(),
                            externalReference = bankReference.trim().ifBlank { null },
                            referenceNumber = referenceNo.trim().ifBlank { null },
                            referenceDate = parsedReferenceDate,
                            voucherMode = if (invoiceMode) {
                                if (singleEntryMode) "INVOICE_SINGLE" else "INVOICE_DOUBLE"
                            } else {
                                if (singleEntryMode) "ACCOUNTING_SINGLE" else "ACCOUNTING_DOUBLE"
                            },
                            bookName = bookName.trim().ifBlank { null },
                            preparedBy = preparedBy.trim().ifBlank { null },
                            approvedBy = approvedBy.trim().ifBlank { null }
                        )

                        val entry = JournalEntryEntity(
                            entryId = entryId,
                            voucherId = voucherId,
                            postingDate = dateMillis
                        )

                        // All manual vouchers pass through the common final form
                        // before the canonical posting service is called.
                        pendingCommonVoucher = Triple(voucher, entry, journalLines)

                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        postingSucceeded = false
                        resultMessage = exception.message
                            ?: "Unable to post voucher."
                    } finally {
                        isPosting = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isPosting &&
                !loadingLedgers &&
                ledgers.isNotEmpty()
        ) {
            Text(
                if (isPosting) {
                    "Posting Voucher..."
                } else {
                    "Validate and Post Voucher"
                }
            )
        }

        Text(
            text = "Posted vouchers are saved in the accounting database. Check Reports after posting.",
            style = MaterialTheme.typography.bodySmall
        )
    }

    pendingCommonVoucher?.let { draft ->
        CommonVoucherFormDialog(
            voucher = draft.first,
            entry = draft.second,
            journalLines = draft.third,
            ledgers = ledgers,
            title = "Review Manual Voucher",
            confirmLabel = "Validate and Post Voucher",
            onDismiss = { if (!isPosting) pendingCommonVoucher = null },
            onSave = { updatedVoucher, updatedEntry, updatedLines ->
                if (!isPosting) {
                    isPosting = true
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) {
                                postingService.postVoucher(
                                    context = context,
                                    voucher = updatedVoucher,
                                    entry = updatedEntry,
                                    lines = updatedLines
                                )
                            }
                            postingSucceeded = result.success
                            resultMessage = result.message
                            if (result.success) {
                                pendingCommonVoucher = null
                                previewRefreshKey += 1
                                narration = ""
                                manualVoucherNumber = ""
                                selectedAccountId = ""
                                lines.clear()
                                lines.add(VoucherLineInput())
                                if (selectedType == VoucherType.JOURNAL.name || !singleEntryMode) {
                                    lines.add(VoucherLineInput())
                                }
                            }
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            postingSucceeded = false
                            resultMessage = exception.message ?: "Unable to post voucher."
                        } finally {
                            isPosting = false
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun VoucherTypePicker(
    selectedType: String,
    onSelected: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("VOUCHER TYPE", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VoucherType.values().filter { it != VoucherType.YEAR_END_CLOSE }.forEach { type ->
                FilterChip(
                    selected = selectedType == type.name,
                    onClick = { onSelected(type.name) },
                    label = { Text(when (type) {
                        VoucherType.CONTRA -> "Contra"
                        VoucherType.PAYMENT -> "Payment"
                        VoucherType.RECEIPT -> "Receipt"
                        VoucherType.JOURNAL -> "Journal"
                        VoucherType.SALES -> "Sales"
                        VoucherType.PURCHASE -> "Purchase"
                        VoucherType.YEAR_END_CLOSE -> "Year-end Close"
                    }) }
                )
            }
        }
    }
}

@Composable
private fun LedgerPicker(
    ledgers: List<LedgerEntity>,
    selectedLedgerId: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val selectedLedger = ledgers.firstOrNull {
        it.ledgerId == selectedLedgerId
    }
    val matchingLedgers = remember(ledgers, searchQuery) {
        if (searchQuery.isBlank()) {
            ledgers
        } else {
            ledgers.filter { ledger ->
                ledger.ledgerName.contains(searchQuery, ignoreCase = true) ||
                    ledger.ledgerCode.contains(searchQuery, ignoreCase = true) ||
                    ledger.accountType.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    Column {
        OutlinedButton(
            onClick = {
                searchQuery = ""
                expanded = true
            },
            enabled = enabled,
            modifier = modifier.fillMaxWidth()
        ) {
            Text(
                selectedLedger?.let {
                    "${it.ledgerName} (${it.accountType})"
                } ?: "Search and select account"
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                searchQuery = ""
            }
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search account") },
                placeholder = { Text("Name, code or account type") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (matchingLedgers.isEmpty()) {
                    Text(
                        "No matching accounts",
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    matchingLedgers.forEach { ledger ->
                        DropdownMenuItem(
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(ledger.ledgerName)
                                    Text(
                                        "${ledger.ledgerCode} • ${ledger.accountType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                onSelected(ledger.ledgerId)
                                expanded = false
                                searchQuery = ""
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(
    label: String,
    amount: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label)
        Text(amount)
    }
}

private fun parseAmountPaise(value: String): Long {
    if (value.isBlank()) return 0L

    return BigDecimal(value.trim())
        .setScale(2, RoundingMode.UNNECESSARY)
        .movePointRight(2)
        .longValueExact()
}

private fun formatPaise(value: Long): String {
    return BigDecimal.valueOf(value, 2).toPlainString()
}
