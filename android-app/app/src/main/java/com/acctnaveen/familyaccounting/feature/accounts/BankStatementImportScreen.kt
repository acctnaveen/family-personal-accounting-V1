package com.acctnaveen.familyaccounting.feature.accounts

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerSelector
import com.acctnaveen.familyaccounting.domain.accounting.BankStatementImportService
import com.acctnaveen.familyaccounting.domain.accounting.BankStatementColumnMapping
import com.acctnaveen.familyaccounting.domain.accounting.BankStatementCsv
import com.acctnaveen.familyaccounting.domain.accounting.BankStatementCsvParser
import com.acctnaveen.familyaccounting.domain.accounting.BankStatementMapper
import com.acctnaveen.familyaccounting.domain.accounting.BankStatementPreview
import com.acctnaveen.familyaccounting.domain.accounting.BankStatementPreviewRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
fun BankStatementImportScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val parser = remember { BankStatementCsvParser() }
    val mapper = remember { BankStatementMapper() }
    val importService = remember { BankStatementImportService() }
    val database = remember(context) { DatabaseProvider.getDatabase(context.applicationContext) }

    var csv by remember {
        mutableStateOf<BankStatementCsv?>(null)
    }

    var preview by remember {
        mutableStateOf<BankStatementPreview?>(null)
    }

    var mapping by remember {
        mutableStateOf(
            BankStatementColumnMapping(
                dateColumn = 0,
                narrationColumn = 1
            )
        )
    }

    var fileName by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var previewLoading by remember { mutableStateOf(false) }
    var bankLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var selectedBankLedgerId by remember { mutableStateOf("") }
    var bankLedgerMenuExpanded by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importMessage by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        try {
            bankLedgers = withContext(Dispatchers.IO) {
                val all = database.ledgerDao().getAll()
                val linkedBankLedgerIds = database.bankAccountDao().getAllForLookup()
                    .filter { it.isActive }
                    .mapNotNull { it.ledgerId }
                    .toSet()
                BankLedgerSelector.select(all, linkedBankLedgerIds)
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            errorMessage = exception.message ?: "Unable to load bank ledgers."
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->

        if (uri != null) {

            loading = true
            errorMessage = ""
            preview = null
            csv = null
            fileName = uri.lastPathSegment ?: "Selected CSV file"

            scope.launch {

                try {
                    val content = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use {
                            val bytes = it.readBytes()

                            require(bytes.size <= 5 * 1024 * 1024) {
                                "File is larger than the 5 MB import limit."
                            }

                            String(bytes, Charsets.UTF_8)
                        } ?: throw IllegalArgumentException(
                            "Unable to open the selected file."
                        )
                    }

                    val parsed = withContext(Dispatchers.Default) {
                        parser.parse(content)
                    }

                    csv = parsed
                    mapping = suggestMapping(parsed.headers)
                    fileName = uri.lastPathSegment ?: "Bank statement"

                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    errorMessage = exception.message
                        ?: "Unable to read bank statement."
                } finally {
                    loading = false
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        FinanceScreenHero(
            eyebrow = "BANKING • STATEMENT IMPORT",
            title = "Import Bank Statement",
            description = "Select a CSV statement, map its columns and validate every transaction before matching or posting."
        )

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                Text(
                    text = "Select Statement File",
                    style = MaterialTheme.typography.titleMedium
                )

                Button(
                    onClick = {
                        filePicker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "*/*"))
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Choose Bank Statement CSV")
                }

                if (fileName.isNotBlank()) {
                    Text(
                        text = "Selected: $fileName",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Text(
                    text = "CSV files up to 5 MB are supported. " +
                        "The original file is not modified.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (loading) {
            CircularProgressIndicator()
            Text("Reading and validating statement...")
        }

        if (errorMessage.isNotBlank()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error
            )
        }

        csv?.let { statement ->

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    Text(
                        text = "Statement Information",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text("Columns detected: ${statement.headers.size}")
                    Text("Transactions found: ${statement.rows.size}")

                    Text(
                        "Delimiter: ${
                            when (statement.delimiter) {
                                '\t' -> "Tab"
                                ';' -> "Semicolon"
                                else -> "Comma"
                            }
                        }"
                    )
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
                        text = "Map CSV Columns",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        text = "Check the automatic selections. " +
                            "Choose the correct column for every field.",
                        style = MaterialTheme.typography.bodySmall
                    )

                    StatementColumnSelector(
                        label = "Transaction Date",
                        headers = statement.headers,
                        selectedIndex = mapping.dateColumn,
                        allowNone = false,
                        onSelected = {
                            mapping = mapping.copy(dateColumn = it!!)
                            preview = null
                        }
                    )

                    StatementColumnSelector(
                        label = "Narration / Description",
                        headers = statement.headers,
                        selectedIndex = mapping.narrationColumn,
                        allowNone = false,
                        onSelected = {
                            mapping = mapping.copy(narrationColumn = it!!)
                            preview = null
                        }
                    )

                    StatementColumnSelector(
                        label = "Debit",
                        headers = statement.headers,
                        selectedIndex = mapping.debitColumn,
                        allowNone = true,
                        onSelected = {
                            mapping = mapping.copy(
                                debitColumn = it,
                                creditColumn = if (it == null) null else mapping.creditColumn,
                                amountColumn = null,
                                directionColumn = null
                            )
                            preview = null
                        }
                    )

                    StatementColumnSelector(
                        label = "Credit",
                        headers = statement.headers,
                        selectedIndex = mapping.creditColumn,
                        allowNone = true,
                        onSelected = {
                            mapping = mapping.copy(
                                creditColumn = it,
                                debitColumn = if (it == null) null else mapping.debitColumn,
                                amountColumn = null,
                                directionColumn = null
                            )
                            preview = null
                        }
                    )

                    StatementColumnSelector(
                        label = "Amount (alternative format)",
                        headers = statement.headers,
                        selectedIndex = mapping.amountColumn,
                        allowNone = true,
                        onSelected = {
                            mapping = mapping.copy(
                                amountColumn = it,
                                directionColumn = if (it == null) null else mapping.directionColumn,
                                debitColumn = null,
                                creditColumn = null
                            )
                            preview = null
                        }
                    )

                    StatementColumnSelector(
                        label = "Transaction Type / Direction",
                        headers = statement.headers,
                        selectedIndex = mapping.directionColumn,
                        allowNone = true,
                        onSelected = {
                            mapping = mapping.copy(
                                directionColumn = it,
                                amountColumn = if (it == null) null else mapping.amountColumn,
                                debitColumn = null,
                                creditColumn = null
                            )
                            preview = null
                        }
                    )

                    StatementColumnSelector(
                        label = "Reference / UTR (optional)",
                        headers = statement.headers,
                        selectedIndex = mapping.referenceColumn,
                        allowNone = true,
                        onSelected = {
                            mapping = mapping.copy(referenceColumn = it)
                            preview = null
                        }
                    )

                    StatementColumnSelector(
                        label = "Running Balance (optional)",
                        headers = statement.headers,
                        selectedIndex = mapping.balanceColumn,
                        allowNone = true,
                        onSelected = {
                            mapping = mapping.copy(balanceColumn = it)
                            preview = null
                        }
                    )

                    Button(
                        onClick = {
                            val selectedMapping = mapping
                            previewLoading = true
                            preview = null
                            errorMessage = ""
                            scope.launch {
                                try {
                                    val validatedPreview = withContext(Dispatchers.Default) {
                                        mapper.createPreview(
                                            csv = statement,
                                            mapping = selectedMapping
                                        )
                                    }
                                    preview = validatedPreview
                                } catch (exception: CancellationException) {
                                    throw exception
                                } catch (exception: Exception) {
                                    preview = null
                                    errorMessage = exception.message
                                        ?: "Unable to create transaction preview."
                                } finally {
                                    previewLoading = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !previewLoading && !loading
                    ) {
                        Text(
                            if (previewLoading) {
                                "Validating transactions..."
                            } else {
                                "Validate and Preview Transactions"
                            }
                        )
                    }

                    if (previewLoading) {
                        CircularProgressIndicator()
                    }
                }
            }

            preview?.let { result ->

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Save validated transactions", style = MaterialTheme.typography.titleMedium)
                        Text("Choose the bank ledger that this statement belongs to.")
                        OutlinedButton(
                            onClick = { bankLedgerMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !importing
                        ) {
                            Text(bankLedgers.firstOrNull { it.ledgerId == selectedBankLedgerId }?.ledgerName ?: "Select Bank Ledger")
                        }
                        DropdownMenu(
                            expanded = bankLedgerMenuExpanded,
                            onDismissRequest = { bankLedgerMenuExpanded = false }
                        ) {
                            bankLedgers.forEach { ledger ->
                                DropdownMenuItem(
                                    text = { Text(ledger.ledgerName) },
                                    onClick = {
                                        selectedBankLedgerId = ledger.ledgerId
                                        bankLedgerMenuExpanded = false
                                    }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                importing = true
                                importMessage = ""
                                scope.launch {
                                    try {
                                        val imported = withContext(Dispatchers.IO) {
                                            importService.importPreview(
                                                database = database,
                                                fileName = fileName.ifBlank { "Bank statement" },
                                                bankLedgerId = selectedBankLedgerId,
                                                preview = result
                                            )
                                        }
                                        importMessage = "Imported ${imported.importedCount} rows. Possible duplicates: ${imported.possibleDuplicateCount}. Batch: ${imported.batchId.take(8)}"
                                    } catch (exception: CancellationException) {
                                        throw exception
                                    } catch (exception: Exception) {
                                        importMessage = exception.message ?: "Unable to import statement."
                                    } finally {
                                        importing = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !importing && !previewLoading && result.invalidRows == 0 && selectedBankLedgerId.isNotBlank()
                        ) {
                            Text(if (importing) "Importing..." else "Import Transactions")
                        }
                        if (importing) CircularProgressIndicator()
                        if (importMessage.isNotBlank()) {
                            Text(importMessage, color = MaterialTheme.colorScheme.primary)
                        }
                        if (result.invalidRows > 0) {
                            Text("Fix all invalid rows before importing.", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {

                        Text(
                            text = "Import Preview Summary",
                            style = MaterialTheme.typography.titleMedium
                        )

                        PreviewSummaryRow("Total rows", result.totalRows.toString())
                        PreviewSummaryRow("Valid rows", result.validRows.toString())
                        PreviewSummaryRow("Invalid rows", result.invalidRows.toString())

                        PreviewSummaryRow(
                            "Total debit",
                            formatImportMoney(result.totalDebitPaise)
                        )

                        PreviewSummaryRow(
                            "Total credit",
                            formatImportMoney(result.totalCreditPaise)
                        )

                        if (result.invalidRows > 0) {
                            Text(
                                text = "Correct the invalid rows before any import.",
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text(
                                text = "All preview rows passed validation.",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Text(
                    text = "Transaction Preview",
                    style = MaterialTheme.typography.titleMedium
                )

                result.rows.take(100).forEach { row ->
                    StatementPreviewCard(row)
                }

                if (result.rows.size > 100) {
                    Text(
                        text = "Showing first 100 of ${result.rows.size} rows.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Text(
                    text = "Import saves statement rows for matching. It does not create vouchers or change ledger balances.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun StatementColumnSelector(
    label: String,
    headers: List<String>,
    selectedIndex: Int?,
    allowNone: Boolean,
    onSelected: (Int?) -> Unit
) {

    var expanded by remember { mutableStateOf(false) }

    val selectedText = selectedIndex?.let {
        headers.getOrNull(it)?.let { header ->
            "${it + 1}. $header"
        }
    } ?: if (allowNone) {
        "Not selected"
    } else {
        "Select column"
    }

    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium
        )

        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(selectedText)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {

            if (allowNone) {
                DropdownMenuItem(
                    text = { Text("Not selected") },
                    onClick = {
                        onSelected(null)
                        expanded = false
                    }
                )
            }

            headers.forEachIndexed { index, header ->
                DropdownMenuItem(
                    text = { Text("${index + 1}. $header") },
                    onClick = {
                        onSelected(index)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun PreviewSummaryRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label)
        Text(value)
    }
}

@Composable
private fun StatementPreviewCard(
    row: BankStatementPreviewRow
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {

            Text(
                text = "CSV Row ${row.sourceRowNumber}",
                style = MaterialTheme.typography.titleSmall
            )

            Text(row.narration)

            row.transactionDate?.let {
                Text("Date: ${formatImportDate(it)}")
            }

            row.direction?.let {
                Text("Type: ${it.name}")
            }

            row.amountPaise?.let {
                Text("Amount: ${formatImportMoney(it)}")
            }

            row.reference?.let {
                Text("Reference: $it")
            }

            row.balancePaise?.let {
                Text("Running Balance: ${formatImportMoney(it)}")
            }

            if (row.error != null) {
                Text(
                    text = "ERROR: ${row.error}",
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Text(
                    text = "Valid",
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private fun suggestMapping(
    headers: List<String>
): BankStatementColumnMapping {

    fun findColumn(vararg keywords: String): Int? {
        return headers.indexOfFirst { header ->
            val normalized = header
                .lowercase()
                .replace("_", " ")
                .trim()

            keywords.any { keyword ->
                normalized == keyword || normalized.contains(keyword)
            }
        }.takeIf { it >= 0 }
    }

    val date = findColumn(
        "transaction date",
        "txn date",
        "value date",
        "date"
    ) ?: 0

    val narration = findColumn(
        "narration",
        "description",
        "particulars",
        "transaction details",
        "remarks",
        "details"
    ) ?: if (headers.size > 1) 1 else 0

    val debit = findColumn("debit", "withdrawal", "withdraw")
    val credit = findColumn("credit", "deposit")

    val amount = findColumn("amount", "transaction amount")

    val direction = findColumn(
        "dr/cr",
        "type",
        "transaction type",
        "direction"
    )

    val useDebitCredit = debit != null && credit != null

    return BankStatementColumnMapping(
        dateColumn = date,
        narrationColumn = narration,
        debitColumn = if (useDebitCredit) debit else null,
        creditColumn = if (useDebitCredit) credit else null,
        amountColumn = if (!useDebitCredit) amount else null,
        directionColumn = if (!useDebitCredit) direction else null,
        referenceColumn = findColumn(
            "reference",
            "utr",
            "ref no",
            "transaction id"
        ),
        balanceColumn = findColumn(
            "balance",
            "closing balance",
            "running balance"
        )
    )
}

private fun formatImportMoney(amountPaise: Long): String {
    return "₹" + BigDecimal.valueOf(amountPaise, 2).toPlainString()
}

private fun formatImportDate(timestamp: Long): String {
    return Instant.ofEpochMilli(timestamp)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .format(DateTimeFormatter.ISO_LOCAL_DATE)
}
