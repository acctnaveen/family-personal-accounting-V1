
package com.acctnaveen.familyaccounting.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class StatementEntry(
    val voucherNumber: String,
    val voucherType: String,
    val date: Long,
    val narration: String,
    val debit: Long,
    val credit: Long,
    val runningBalance: Long
)

@Composable
fun LedgerStatementScreen() {

    val context = LocalContext.current

    var ledgers by remember {
        mutableStateOf<List<LedgerEntity>>(emptyList())
    }

    var selectedLedgerId by remember {
        mutableStateOf("")
    }

    var statementEntries by remember {
        mutableStateOf<List<StatementEntry>>(emptyList())
    }

    var openingBalance by remember {
        mutableStateOf(0L)
    }

    var closingBalance by remember {
        mutableStateOf(0L)
    }

    var loading by remember {
        mutableStateOf(true)
    }

    var errorMessage by remember {
        mutableStateOf("")
    }

    var expanded by remember {
        mutableStateOf(false)
    }

    var refreshKey by remember {
        mutableIntStateOf(0)
    }

    LaunchedEffect(refreshKey) {

        loading = true
        errorMessage = ""

        try {

            val database = DatabaseProvider.getDatabase(
                context.applicationContext
            )

            ledgers = database.ledgerDao()
                .getAll()
                .sortedBy { it.ledgerName.lowercase() }

            if (
                selectedLedgerId.isNotBlank() &&
                ledgers.none { it.ledgerId == selectedLedgerId }
            ) {
                selectedLedgerId = ""
            }

        } catch (exception: Exception) {

            errorMessage = exception.message
                ?: "Unable to load ledgers."

        } finally {

            loading = false
        }
    }

    LaunchedEffect(selectedLedgerId, refreshKey) {

        if (selectedLedgerId.isBlank()) {
            statementEntries = emptyList()
            openingBalance = 0L
            closingBalance = 0L
            return@LaunchedEffect
        }

        loading = true
        errorMessage = ""

        try {

            val calculated = withContext(Dispatchers.Default) {
    
                val database = DatabaseProvider.getDatabase(
                    context.applicationContext
                )
    
                val ledger = ledgers.firstOrNull {
                    it.ledgerId == selectedLedgerId
                } ?: throw IllegalArgumentException("Selected ledger not found.")
    
                val vouchers = database.voucherDao().getAll()
                val journalEntries = database.journalEntryDao().getAll()
                val journalLines = database.journalLineDao().getAll()
    
                val voucherMap = vouchers.associateBy {
                    it.voucherId
                }
    
                val entryMap = journalEntries.associateBy {
                    it.entryId
                }
    
                val ledgerLines = journalLines.filter {
                    it.ledgerId == selectedLedgerId
                }
    
                val openingLines = ledgerLines.filter { line ->
    
                    val entry = entryMap[line.entryId]
                    val voucher = entry?.let {
                        voucherMap[it.voucherId]
                    }
    
                    voucher?.voucherType == "OPENING_BALANCE"
                }
    
                val normalLines = ledgerLines.filterNot { line ->
    
                    val entry = entryMap[line.entryId]
                    val voucher = entry?.let {
                        voucherMap[it.voucherId]
                    }
    
                    voucher?.voucherType == "OPENING_BALANCE"
                }
    
                val isDebitNormal = ledger.accountType.equals(
                    "ASSET",
                    ignoreCase = true
                ) || ledger.accountType.equals(
                    "EXPENSE",
                    ignoreCase = true
                )
    
                fun signedAmount(line: JournalLineEntity): Long {
                    return if (isDebitNormal) {
                        Math.subtractExact(
                            line.debitAmountPaise,
                            line.creditAmountPaise
                        )
                    } else {
                        Math.subtractExact(
                            line.creditAmountPaise,
                            line.debitAmountPaise
                        )
                    }
                }
    
                var running = 0L
    
                openingLines.forEach { line ->
                    running = Math.addExact(
                        running,
                        signedAmount(line)
                    )
                }
    
                val opening = running
    
                val groupedEntries = normalLines
                    .groupBy { it.entryId }
                    .mapNotNull { (entryId, lines) ->
    
                        val entry = entryMap[entryId]
                            ?: return@mapNotNull null
    
                        val voucher = voucherMap[entry.voucherId]
                            ?: return@mapNotNull null
    
                        val debit = lines.fold(0L) { total, line ->
                            Math.addExact(total, line.debitAmountPaise)
                        }
    
                        val credit = lines.fold(0L) { total, line ->
                            Math.addExact(total, line.creditAmountPaise)
                        }
    
                        Triple(
                            voucher,
                            Pair(debit, credit),
                            entry.postingDate
                        )
                    }
                    .sortedWith(
                        compareBy<Triple<VoucherEntity, Pair<Long, Long>, Long>> {
                            it.third
                        }.thenBy {
                            it.first.voucherDate
                        }.thenBy {
                            it.first.voucherNumber
                        }
                    )
    
                val result = mutableListOf<StatementEntry>()
    
                groupedEntries.forEach { item ->
    
                    val voucher = item.first
                    val debit = item.second.first
                    val credit = item.second.second
    
                    val debitEffect = if (isDebitNormal) {
                        debit
                    } else {
                        credit
                    }
    
                    val creditEffect = if (isDebitNormal) {
                        credit
                    } else {
                        debit
                    }
    
                    running = Math.addExact(
                        running,
                        Math.subtractExact(debitEffect, creditEffect)
                    )
    
                    result.add(
                        StatementEntry(
                            voucherNumber = voucher.voucherNumber,
                            voucherType = voucher.voucherType,
                            date = voucher.voucherDate,
                            narration = voucher.narration,
                            debit = debit,
                            credit = credit,
                            runningBalance = running
                        )
                    )
                }
    
                openingBalance = opening
                closingBalance = running
                statementEntries = result
    
    
                Triple(opening, running, result)
            }
            openingBalance = calculated.first
            closingBalance = calculated.second
            statementEntries = calculated.third

        } catch (exception: Exception) {

            statementEntries = emptyList()
            openingBalance = 0L
            closingBalance = 0L

            errorMessage = exception.message
                ?: "Unable to calculate ledger statement."

        } finally {

            loading = false
        }
    }

    val selectedLedger = ledgers.firstOrNull {
        it.ledgerId == selectedLedgerId
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Text(
            text = "Ledger Statement",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "View account-wise transactions and running balances.",
            style = MaterialTheme.typography.bodyMedium
        )

        OutlinedButton(
            onClick = {
                expanded = true
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !loading && ledgers.isNotEmpty()
        ) {
            Text(
                selectedLedger?.let {
                    "${it.ledgerName} (${it.accountType})"
                } ?: "Select Ledger"
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
            }
        ) {
            ledgers.forEach { ledger ->

                DropdownMenuItem(
                    text = {
                        Text(
                            "${ledger.ledgerName} (${ledger.accountType})"
                        )
                    },
                    onClick = {
                        selectedLedgerId = ledger.ledgerId
                        expanded = false
                    }
                )
            }
        }

        OutlinedButton(
            onClick = {
                refreshKey++
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !loading
        ) {
            Text("Refresh Statement")
        }

        if (loading) {
            CircularProgressIndicator()
            Text("Loading ledger statement...")
        }

        if (errorMessage.isNotBlank()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (!loading && ledgers.isEmpty() && errorMessage.isBlank()) {
            Text("Create a ledger first in Accounts.")
        }

        if (selectedLedger != null && !loading && errorMessage.isBlank()) {

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {

                    Text(
                        text = selectedLedger.ledgerName,
                        style = MaterialTheme.typography.titleLarge
                    )

                    Text("Ledger Code: ${selectedLedger.ledgerCode}")
                    Text("Account Type: ${selectedLedger.accountType}")

                    Text(
                        text = "Opening Balance: ${formatBalance(openingBalance, selectedLedger.accountType)}",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Text(
                        text = "Closing Balance: ${formatBalance(closingBalance, selectedLedger.accountType)}",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            Text(
                text = "Transactions (${statementEntries.size})",
                style = MaterialTheme.typography.titleLarge
            )

            if (statementEntries.isEmpty()) {

                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No transactions found for this ledger.",
                        modifier = Modifier.padding(16.dp)
                    )
                }

            } else {

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(statementEntries, key = { it.voucherNumber }) { item ->

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {

                            Text(
                                text = item.voucherNumber,
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                text = item.voucherType,
                                style = MaterialTheme.typography.labelMedium
                            )

                            Text("Date: ${formatDate(item.date)}")

                            Text(
                                text = item.narration,
                                style = MaterialTheme.typography.bodyMedium
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Debit")
                                Text(formatMoney(item.debit))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Credit")
                                Text(formatMoney(item.credit))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Running Balance",
                                    style = MaterialTheme.typography.titleSmall
                                )

                                Text(
                                    text = formatBalance(
                                        item.runningBalance,
                                        selectedLedger.accountType
                                    ),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }
                    }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    Text(
                        text = "Closing Summary",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        "Opening Balance: ${
                            formatBalance(
                                openingBalance,
                                selectedLedger.accountType
                            )
                        }"
                    )

                    Text(
                        "Transactions: ${statementEntries.size}"
                    )

                    Text(
                        "Closing Balance: ${
                            formatBalance(
                                closingBalance,
                                selectedLedger.accountType
                            )
                        }",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

private fun formatMoney(amountPaise: Long): String {
    return NumberFormat.getCurrencyInstance(
        Locale("en", "IN")
    ).format(
        BigDecimal.valueOf(amountPaise, 2)
    )
}

private fun formatBalance(
    balancePaise: Long,
    accountType: String
): String {

    val debitNormal = accountType.equals(
        "ASSET",
        ignoreCase = true
    ) || accountType.equals(
        "EXPENSE",
        ignoreCase = true
    )

    val side = when {
        balancePaise == 0L -> "Nil"
        balancePaise > 0L && debitNormal -> "Dr"
        balancePaise > 0L && !debitNormal -> "Cr"
        balancePaise < 0L && debitNormal -> "Cr"
        else -> "Dr"
    }

    if (balancePaise == 0L) {
        return "₹0.00"
    }

    return formatMoney(
        if (balancePaise == Long.MIN_VALUE) {
            throw ArithmeticException("Balance amount is too large.")
        } else {
            kotlin.math.abs(balancePaise)
        }
    ) + " $side"
}

private fun formatDate(value: Long): String {
    return try {
        Instant.ofEpochMilli(value)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .toString()
    } catch (_: Exception) {
        "Invalid date"
    }
}
