package com.acctnaveen.familyaccounting.feature.accounts

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.feature.transactions.CommonVoucherFormDialog
import com.acctnaveen.familyaccounting.domain.accounting.OpeningBalanceJournalBuilder
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.domain.accounting.OpeningBalanceInput
import com.acctnaveen.familyaccounting.domain.accounting.OpeningBalanceService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

private data class OpeningBalanceRow(
    val ledgerId: String,
    val ledgerName: String,
    val amountPaise: Long,
    val isDebitBalance: Boolean,
    val billReferenceType: String? = null,
    val billReference: String? = null,
    val costCentre: String? = null
)

@Composable
fun OpeningBalanceScreen(initialLedgerId: String? = null) {
    val context = LocalContext.current
    val database = remember(context) { DatabaseProvider.getDatabase(context.applicationContext) }
    var section by rememberSaveable { mutableStateOf("HOME") }
    var eligibleOpeningLedgerCount by remember { mutableStateOf<Int?>(null) }
    var postedOpeningLedgerCount by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(database) {
        try {
            val ledgers = withContext(Dispatchers.IO) { database.ledgerDao().getAll() }
            val parentIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
            val eligibleTypes = setOf("ASSET", "LIABILITY", "EQUITY")
            val eligibleIds = ledgers.filter {
                it.isActive && it.ledgerId !in parentIds &&
                    it.accountType.trim().uppercase() in eligibleTypes
            }.map { it.ledgerId }.toSet()
            val postedIds = withContext(Dispatchers.IO) {
                database.journalLineDao().getAllLedgerIdsWithPostedOpeningBalance().toSet()
            }
            postedOpeningLedgerCount = eligibleIds.count { it in postedIds }
            eligibleOpeningLedgerCount = eligibleIds.count { it !in postedIds }
        } catch (_: Exception) {
            eligibleOpeningLedgerCount = null
            postedOpeningLedgerCount = null
        }
    }

    when (section) {
        "NEW" -> OpeningBalanceEntryForm(
            initialLedgerId = initialLedgerId,
            onBack = { section = "HOME" }
        )
        "EDIT" -> PostedOpeningBalanceCorrectionScreen(
            initialLedgerId = initialLedgerId,
            onBack = { section = "HOME" }
        )
        else -> Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FinanceScreenHero(
                eyebrow = "ACCOUNT SETUP",
                title = "Opening Balance",
                description = "Enter starting balances or find and edit an opening-balance voucher already posted in your books."
            )
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text("Opening balance setup status", style = MaterialTheme.typography.titleMedium)
                    if (eligibleOpeningLedgerCount == null || postedOpeningLedgerCount == null) {
                        Text(
                            "Opening balance status is not available right now. Refresh this section to try again.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text("Ledgers still to set up: $eligibleOpeningLedgerCount")
                        Text("Ledgers with a posted opening balance: $postedOpeningLedgerCount")
                        Text(
                            "Only active, postable Asset, Liability and Equity ledgers are included. Group headings are excluded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("1. Enter Opening Balance", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Create a new opening-balance voucher using the guided classic accounting entry form.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = { section = "NEW" }, modifier = Modifier.fillMaxWidth()) {
                        Text("Enter Opening Balance")
                    }
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("2. Edit Opening Balance", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "View posted opening-balance vouchers. Select any voucher to open its existing entry in edit mode.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = { section = "EDIT" }, modifier = Modifier.fillMaxWidth()) {
                        Text("View Posted Opening Balances")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpeningBalanceEntryForm(initialLedgerId: String? = null, onBack: () -> Unit) {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val database = remember(context) {
        DatabaseProvider.getDatabase(context.applicationContext)
    }

    val service = remember {
        OpeningBalanceService()
    }

    var ledgers by remember {
        mutableStateOf<List<LedgerEntity>>(emptyList())
    }
    var postedOpeningLedgerIds by remember {
        mutableStateOf<Set<String>>(emptySet())
    }

    val rows = remember {
        mutableStateListOf<OpeningBalanceRow>()
    }

    var selectedLedgerId by remember(initialLedgerId) {
        mutableStateOf(initialLedgerId.orEmpty())
    }

    var selectedEquityId by remember {
        mutableStateOf("")
    }

    var amountText by remember {
        mutableStateOf("")
    }
    var billReferenceType by remember { mutableStateOf("") }
    var billReference by remember { mutableStateOf("") }
    var costCentre by remember { mutableStateOf("") }
    var bookName by remember { mutableStateOf("Family Personal Accounts") }
    var referenceNo by remember { mutableStateOf("") }
    var bankReference by remember { mutableStateOf("") }
    var referenceDate by remember { mutableStateOf("") }
    var preparedBy by remember { mutableStateOf("") }
    var approvedBy by remember { mutableStateOf("") }
    var openingNarration by remember { mutableStateOf("Opening balances") }

    var isDebit by remember {
        mutableStateOf(true)
    }

    var ledgerMenu by remember {
        mutableStateOf(false)
    }

    var equityMenu by remember {
        mutableStateOf(false)
    }

    var showDatePicker by remember {
        mutableStateOf(false)
    }

    // DatePicker uses UTC-midnight milliseconds. Keep the default calendar
    // date aligned with India so the displayed/effective date cannot roll back
    // to the previous day during the early IST hours.
    var openingDate by remember {
        mutableStateOf(
            LocalDate.now(IndianDateTime.zone)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        )
    }

    var datePickerState by remember {
        mutableStateOf<Long?>(null)
    }

    var isPosting by remember {
        mutableStateOf(false)
    }

    var message by remember {
        mutableStateOf<String?>(null)
    }

    var isError by remember {
        mutableStateOf(false)
    }

    var refreshKey by remember {
        mutableStateOf(0)
    }
    var pendingCommonVoucher by remember {
        mutableStateOf<Triple<VoucherEntity, JournalEntryEntity, List<JournalLineEntity>>?>(null)
    }
    var pendingBalancingLineId by remember { mutableStateOf<String?>(null) }

    val parentLedgerIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
    // Opening balances belong to postable leaf ledgers, never to chart groups.
    val activeLedgers = ledgers.filter {
        it.isActive &&
            it.ledgerId !in parentLedgerIds &&
            it.ledgerId !in postedOpeningLedgerIds &&
            it.accountType.trim().uppercase() in setOf("ASSET", "LIABILITY", "EQUITY")
    }

    // The balancing ledger remains selectable even if it already appears on a
    // prior opening voucher; it must only be excluded from normal balance rows.
    val equityLedgers = ledgers.filter {
        it.isActive &&
            it.ledgerId !in parentLedgerIds &&
            it.accountType.equals("EQUITY", ignoreCase = true)
    }

    LaunchedEffect(refreshKey, database) {
        try {
            val loadedLedgers = withContext(Dispatchers.IO) {
                database.ledgerDao()
                    .getAll()
                    .sortedBy { it.ledgerName.lowercase() }
            }
            ledgers = loadedLedgers

            // One indexed join returns only ledgers that already have an
            // opening-balance journal line. The posting service repeats the
            // duplicate check inside its write transaction; this is UI guidance.
            postedOpeningLedgerIds = withContext(Dispatchers.IO) {
                database.journalLineDao()
                    .getAllLedgerIdsWithPostedOpeningBalance()
                    .toSet()
            }

            val activeIds = loadedLedgers
                .filter { it.isActive }
                .mapTo(hashSetOf()) { it.ledgerId }
            val equityIds = loadedLedgers
                .filter {
                    it.isActive &&
                        it.accountType.equals("EQUITY", ignoreCase = true)
                }
                .mapTo(hashSetOf()) { it.ledgerId }

            if (selectedLedgerId !in activeIds) {
                selectedLedgerId = ""
            }
            if (selectedEquityId !in equityIds) {
                selectedEquityId = ""
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            message = exception.message ?: "Unable to load ledgers."
            isError = true
        }
    }

    if (showDatePicker) {

        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = datePickerState ?: openingDate
        )

        DatePickerDialog(
            onDismissRequest = {
                showDatePicker = false
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            datePickerState = it
                            openingDate = it
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDatePicker = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text("← Back to Opening Balance")
        }

        FinanceScreenHero(
            eyebrow = "ACCOUNT SETUP • OPENING JOURNAL",
            title = "Opening Balances",
            description = "Manage existing starting balances or add balances for accounts that have not been set up yet."
        )

        Text("Enter New Opening Balances", style = MaterialTheme.typography.titleLarge)

        OutlinedButton(
            onClick = {
                showDatePicker = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Opening Balance As Of: ${
                    Instant.ofEpochMilli(openingDate)
                        .atZone(ZoneOffset.UTC)
                        .toLocalDate()
                }"
            )
        }
        Text(
            "Enter the date these balances become the starting position in your books. " +
                "Example: 30 Nov closing balance becomes 1 Dec opening balance. " +
                "This is an opening position, not a bank payment or money-out transaction.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Voucher Header", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = referenceNo, onValueChange = { referenceNo = it }, label = { Text("Reference / Document No. (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = bankReference, onValueChange = { bankReference = it }, label = { Text("Bank / UTR Reference (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = openingNarration, onValueChange = { openingNarration = it }, label = { Text("Narration") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                Text(
                    text = "Add Account Balance",
                    style = MaterialTheme.typography.titleMedium
                )

                OutlinedButton(
                    onClick = {
                        ledgerMenu = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        activeLedgers.firstOrNull {
                            it.ledgerId == selectedLedgerId
                        }?.ledgerName ?: "Select Ledger"
                    )
                }

                DropdownMenu(
                    expanded = ledgerMenu,
                    onDismissRequest = {
                        ledgerMenu = false
                    }
                ) {
                    activeLedgers.forEach { ledger ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "${ledger.ledgerName} (${ledger.accountType} • Code ${ledger.ledgerCode})"
                                )
                            },
                            onClick = {
                                selectedLedgerId = ledger.ledgerId
                                ledgerMenu = false
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter { char ->
                            char.isDigit() || char == '.'
                        }
                        message = null
                    },
                    label = {
                        Text("Opening Amount (₹)")
                    },
                    placeholder = {
                        Text("Example: 25000.00")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            isDebit = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            if (isDebit) "✓ Debit" else "Debit"
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            isDebit = false
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            if (!isDebit) "✓ Credit" else "Credit"
                        )
                    }
                }


                Button(
                    onClick = {

                        val amount = try {
                            BigDecimal(amountText.trim())
                                .setScale(2, RoundingMode.UNNECESSARY)
                                .movePointRight(2)
                                .longValueExact()
                        } catch (_: Exception) {
                            null
                        }

                        when {
                            selectedLedgerId.isBlank() -> {
                                message = "Select a ledger."
                                isError = true
                            }

                            amount == null || amount <= 0L -> {
                                message =
                                    "Enter a valid amount with up to 2 decimal places."
                                isError = true
                            }

                            rows.any {
                                it.ledgerId == selectedLedgerId
                            } -> {
                                message =
                                    "This ledger is already in the opening balance list."
                                isError = true
                            }

                            else -> {
                                val selected = activeLedgers.first {
                                    it.ledgerId == selectedLedgerId
                                }

                                rows.add(
                                    OpeningBalanceRow(
                                        ledgerId = selected.ledgerId,
                                        ledgerName = selected.ledgerName,
                                        amountPaise = amount,
                                        isDebitBalance = isDebit,
                                        billReferenceType = billReferenceType.trim().ifBlank { null },
                                        billReference = billReference.trim().ifBlank { null },
                                        costCentre = costCentre.trim().ifBlank { null }
                                    )
                                )

                                selectedLedgerId = ""
                                amountText = ""
                                billReferenceType = ""
                                billReference = ""
                                costCentre = ""
                                message = "Balance added."
                                isError = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Add Balance")
                }
            }
        }

        Text(
            text = "Opening Balance Entries (${rows.size})",
            style = MaterialTheme.typography.titleMedium
        )

        if (rows.isEmpty()) {
            Text("No opening balances added yet. Ledgers with previously posted opening balances are excluded from this list.")
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = rows.toList(),
                    key = { it.ledgerId }
                ) { row ->
                    Card(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                row.ledgerName,
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                "${if (row.isDebitBalance) "Debit" else "Credit"}: " +
                                    "₹${BigDecimal.valueOf(row.amountPaise, 2)}"
                            )

                            TextButton(
                                onClick = {
                                    rows.removeAll { it.ledgerId == row.ledgerId }
                                }
                            ) {
                                Text("Remove")
                            }
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                Text(
                    text = "Balancing Equity Ledger",
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    text = "Select an existing Equity ledger to balance " +
                        "the opening entries."
                )

                OutlinedButton(
                    onClick = {
                        equityMenu = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        equityLedgers.firstOrNull {
                            it.ledgerId == selectedEquityId
                        }?.ledgerName ?: "Select Equity Ledger"
                    )
                }

                DropdownMenu(
                    expanded = equityMenu,
                    onDismissRequest = {
                        equityMenu = false
                    }
                ) {
                    equityLedgers.forEach { ledger ->
                        DropdownMenuItem(
                            text = {
                                Text(ledger.ledgerName)
                            },
                            onClick = {
                                selectedEquityId = ledger.ledgerId
                                equityMenu = false
                            }
                        )
                    }
                }
            }
        }

        if (message != null) {
            Text(
                text = message.orEmpty(),
                color = if (isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }

        Button(
            onClick = {

                if (rows.isEmpty()) {
                    message = "Add at least one opening balance."
                    isError = true
                    return@Button
                }

                if (selectedEquityId.isBlank()) {
                    message = "Select a balancing Equity ledger."
                    isError = true
                    return@Button
                }

                if (rows.any { it.ledgerId == selectedEquityId }) {
                    message =
                        "The balancing Equity ledger cannot also be a normal entry."
                    isError = true
                    return@Button
                }

                isPosting = true
                message = null

                scope.launch {
                    try {

                        val inputs = rows.map {
                            OpeningBalanceInput(
                                ledgerId = it.ledgerId,
                                amountPaise = it.amountPaise,
                                isDebitBalance = it.isDebitBalance,
                                billReferenceType = it.billReferenceType,
                                billReference = it.billReference,
                                costCentre = it.costCentre
                            )
                        }

                        val localOpeningDate = Instant
                            .ofEpochMilli(openingDate)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .atStartOfDay(IndianDateTime.zone)
                            .toInstant()
                            .toEpochMilli()
                        val voucherId = UUID.randomUUID().toString()
                        val entryId = UUID.randomUUID().toString()
                        val journalLines = OpeningBalanceJournalBuilder.build(
                            entryId = entryId,
                            balances = inputs,
                            openingBalanceEquityLedgerId = selectedEquityId
                        )
                        val voucher = VoucherEntity(
                            voucherId = voucherId,
                            voucherNumber = "",
                            voucherType = "OPENING_BALANCE",
                            voucherDate = localOpeningDate,
                            narration = openingNarration.trim().ifBlank { "Opening balances" },
                            externalReference = bankReference.trim().ifBlank { null },
                            referenceNumber = referenceNo.trim().ifBlank { null },
                            voucherMode = "ACCOUNTING_DOUBLE",
                        )
                        val entry = JournalEntryEntity(
                            entryId = entryId,
                            voucherId = voucherId,
                            postingDate = localOpeningDate,
                            sourceType = "OPENING_BALANCE"
                        )
                        pendingBalancingLineId = journalLines.firstOrNull {
                            it.ledgerId == selectedEquityId
                        }?.lineId
                        pendingCommonVoucher = Triple(voucher, entry, journalLines)

                    } catch (exception: Exception) {
                        message = exception.message
                            ?: "Unable to post opening balances."
                        isError = true
                    } finally {
                        isPosting = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isPosting
        ) {
            Text(
                if (isPosting) "Posting..." else "Post Opening Balances"
            )
        }

        OutlinedButton(
            onClick = {
                refreshKey++
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Refresh Ledgers")
        }

    }

    pendingCommonVoucher?.let { draft ->
        CommonVoucherFormDialog(
            voucher = draft.first,
            entry = draft.second,
            journalLines = draft.third,
            ledgers = ledgers.filter {
                it.isActive && it.ledgerId !in parentLedgerIds &&
                    it.accountType.trim().uppercase() in setOf("ASSET", "LIABILITY", "EQUITY")
            },
            title = "Review Opening Balance Voucher",
            confirmLabel = "Validate and Post Opening Balances",
            onDismiss = { if (!isPosting) { pendingCommonVoucher = null; pendingBalancingLineId = null } },
            onSave = { updatedVoucher, _, updatedLines ->
                if (!isPosting) {
                    isPosting = true
                    scope.launch {
                        try {
                            val balancingLineId = pendingBalancingLineId
                            val updatedEquityLedgerId = balancingLineId
                                ?.let { id -> updatedLines.firstOrNull { it.lineId == id }?.ledgerId }
                                ?: selectedEquityId
                            val updatedInputs = updatedLines
                                .filterNot { it.lineId == balancingLineId }
                                .map { line ->
                                    require(line.debitAmountPaise == 0L || line.creditAmountPaise == 0L) {
                                        "Each opening balance line must be either Debit or Credit."
                                    }
                                    OpeningBalanceInput(
                                        ledgerId = line.ledgerId,
                                        amountPaise = maxOf(line.debitAmountPaise, line.creditAmountPaise),
                                        isDebitBalance = line.debitAmountPaise > 0L,
                                        billReferenceType = line.billReferenceType,
                                        billReference = line.billReference,
                                        costCentre = line.costCentre
                                    )
                                }
                            val result = withContext(Dispatchers.IO) {
                                service.postOpeningBalances(
                                    context = context,
                                    balances = updatedInputs,
                                    openingBalanceEquityLedgerId = updatedEquityLedgerId,
                                    openingDate = updatedVoucher.voucherDate,
                                    narration = updatedVoucher.narration,
                                    externalReference = updatedVoucher.externalReference,
                                    referenceNumber = updatedVoucher.referenceNumber,
                                    referenceDate = updatedVoucher.referenceDate,
                                    bookName = updatedVoucher.bookName,
                                    preparedBy = updatedVoucher.preparedBy,
                                    approvedBy = updatedVoucher.approvedBy,
                                    voucherNumber = updatedVoucher.voucherNumber
                                )
                            }
                            message = result.message
                            isError = !result.success
                            if (result.success) {
                                pendingCommonVoucher = null
                                pendingBalancingLineId = null
                                rows.clear()
                                selectedLedgerId = ""
                                selectedEquityId = ""
                                amountText = ""
                                refreshKey++
                            }
                        } catch (exception: Exception) {
                            message = exception.message ?: "Unable to post opening balances."
                            isError = true
                        } finally {
                            isPosting = false
                        }
                    }
                }
            }
        )
    }
}
