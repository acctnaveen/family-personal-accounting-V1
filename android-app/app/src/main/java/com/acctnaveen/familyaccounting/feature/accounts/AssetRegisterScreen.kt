package com.acctnaveen.familyaccounting.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.AssetEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.ChartOfAccountsSeeder
import com.acctnaveen.familyaccounting.domain.accounting.IndianDateTime
import com.acctnaveen.familyaccounting.feature.reports.ReportTableExcelExportActions
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.UUID

private val assetCategories = listOf(
    "Property",
    "Land",
    "Vehicle",
    "Gold and Jewellery",
    "Fixed Deposit",
    "Mutual Fund",
    "Shares and Securities",
    "Electronics",
    "Furniture and Appliances",
    "Other"
)

@Composable
fun AssetRegisterScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember(context) {
        DatabaseProvider.getDatabase(context.applicationContext)
    }

    var assets by remember { mutableStateOf<List<AssetEntity>>(emptyList()) }
    var assetLedgers by remember { mutableStateOf<List<LedgerEntity>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(assetCategories.first()) }
    var purchaseDate by remember { mutableStateOf(LocalDate.now(IndianDateTime.zone).toString()) }
    var purchaseCost by remember { mutableStateOf("") }
    var currentValue by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var linkedLedgerId by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var ledgerExpanded by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(refreshKey) {
        try {
            ChartOfAccountsSeeder.ensureSeeded(database.ledgerDao())
            assets = database.assetDao().getAll()
            val allLedgers = database.ledgerDao().getAll().filter { it.isActive }
            val groupIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
            assetLedgers = allLedgers.filter {
                it.accountType == "ASSET" && it.ledgerId !in groupIds
            }.sortedBy { it.ledgerName.lowercase() }
        } catch (exception: Exception) {
            message = exception.message ?: "Unable to load asset register."
            isError = true
        }
    }

    fun resetForm() {
        name = ""
        category = assetCategories.first()
        purchaseDate = LocalDate.now().toString()
        purchaseCost = ""
        currentValue = ""
        notes = ""
        linkedLedgerId = ""
        editingId = null
    }

    val activeAssets = assets.filter { it.isActive }
    val totalCurrentValue = activeAssets.fold(0L) { total, asset ->
        Math.addExact(total, asset.currentValuePaise)
    }
    val totalPurchaseCost = activeAssets.fold(0L) { total, asset ->
        Math.addExact(total, asset.purchaseCostPaise)
    }
    val unrealisedChange = Math.subtractExact(totalCurrentValue, totalPurchaseCost)
    val unrealisedPercent = if (totalPurchaseCost > 0L) {
        BigDecimal.valueOf(unrealisedChange)
            .multiply(BigDecimal("100"))
            .divide(BigDecimal.valueOf(totalPurchaseCost), 2, RoundingMode.HALF_UP)
    } else {
        BigDecimal.ZERO
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Personal Asset Register", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Current recorded value: ₹${BigDecimal.valueOf(totalCurrentValue, 2).toPlainString()}",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    "${activeAssets.size} active assets • Track purchase cost and estimated current value",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Purchase cost: ₹" + BigDecimal.valueOf(totalPurchaseCost, 2).toPlainString(),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    (if (unrealisedChange >= 0L) "Estimated gain: +₹" else "Estimated loss: -₹") +
                        BigDecimal.valueOf(unrealisedChange, 2).abs().toPlainString() +
                        " (" + unrealisedPercent.toPlainString() + "%)",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (unrealisedChange >= 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                Text(
                    "Estimated valuation change only; this is not realised income or profit.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Text(
            if (editingId == null) "Add an asset" else "Update asset",
            style = MaterialTheme.typography.titleMedium
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; message = "" },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Asset name") },
            placeholder = { Text("e.g. Family car or house") },
            singleLine = true
        )

        OutlinedButton(
            onClick = { categoryExpanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(category)
        }
        DropdownMenu(
            expanded = categoryExpanded,
            onDismissRequest = { categoryExpanded = false }
        ) {
            assetCategories.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = { category = option; categoryExpanded = false }
                )
            }
        }

        OutlinedTextField(
            value = purchaseDate,
            onValueChange = { purchaseDate = it; message = "" },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Purchase date (YYYY-MM-DD)") },
            singleLine = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = purchaseCost,
                onValueChange = { purchaseCost = it; message = "" },
                modifier = Modifier.weight(1f),
                label = { Text("Purchase cost (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true
            )
            OutlinedTextField(
                value = currentValue,
                onValueChange = { currentValue = it; message = "" },
                modifier = Modifier.weight(1f),
                label = { Text("Current value (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true
            )
        }

        OutlinedButton(
            onClick = { ledgerExpanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                assetLedgers.firstOrNull { it.ledgerId == linkedLedgerId }?.ledgerName
                    ?: "Link an asset ledger (optional)"
            )
        }
        DropdownMenu(
            expanded = ledgerExpanded,
            onDismissRequest = { ledgerExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("No linked ledger") },
                onClick = { linkedLedgerId = ""; ledgerExpanded = false }
            )
            assetLedgers.forEach { ledger ->
                DropdownMenuItem(
                    text = { Text(ledger.ledgerName) },
                    onClick = { linkedLedgerId = ledger.ledgerId; ledgerExpanded = false }
                )
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it; message = "" },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Notes (optional)") },
            minLines = 2
        )

        Text(
            "This register tracks asset details separately. To include an asset in your balance sheet, record its purchase or opening value through a balanced accounting voucher.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (message.isNotBlank()) {
            Text(
                message,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }

        Button(
            onClick = {
                if (isSaving) return@Button
                isSaving = true
                message = ""
                scope.launch {
                    try {
                        val cleanName = name.trim()
                        require(cleanName.isNotBlank()) { "Enter an asset name." }
                        val date = LocalDate.parse(purchaseDate)
                        val costPaise = parseAssetAmount(purchaseCost)
                        val valuePaise = parseAssetAmount(currentValue)
                        require(costPaise >= 0L && valuePaise >= 0L) { "Asset values cannot be negative." }
                        require(costPaise > 0L || valuePaise > 0L) { "Enter purchase cost or current value." }
                        val existing = editingId?.let { database.assetDao().getById(it) }
                        val now = System.currentTimeMillis()
                        val asset = AssetEntity(
                            assetId = editingId ?: UUID.randomUUID().toString(),
                            assetName = cleanName,
                            assetCategory = category,
                            linkedLedgerId = linkedLedgerId.takeIf { it.isNotBlank() },
                            purchaseDate = IndianDateTime.startOfDay(date),
                            purchaseCostPaise = costPaise,
                            currentValuePaise = valuePaise,
                            notes = notes.trim().ifBlank { null },
                            isActive = existing?.isActive ?: true,
                            createdAt = existing?.createdAt ?: now,
                            updatedAt = now
                        )
                        if (existing == null) database.assetDao().insert(asset)
                        else database.assetDao().update(asset)
                        message = if (existing == null) "Asset added successfully." else "Asset updated successfully."
                        isError = false
                        resetForm()
                        refreshKey++
                    } catch (exception: Exception) {
                        message = exception.message ?: "Unable to save asset."
                        isError = true
                    } finally {
                        isSaving = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isSaving
        ) {
            Text(if (isSaving) "Saving..." else if (editingId == null) "Save Asset" else "Update Asset")
        }
        if (editingId != null) {
            TextButton(onClick = { resetForm(); message = "" }) {
                Text("Cancel edit")
            }
        }

        Text("Saved assets (${assets.size})", style = MaterialTheme.typography.titleMedium)
        ReportTableExcelExportActions(
            reportTitle = "Asset Register",
            headers = listOf("Asset", "Category", "Purchase Date", "Purchase Cost", "Current Value", "Linked Ledger", "Status", "Notes"),
            rows = assets.map { asset ->
                listOf(
                    asset.assetName,
                    asset.assetCategory,
                    java.time.Instant.ofEpochMilli(asset.purchaseDate).atZone(IndianDateTime.zone).toLocalDate().toString(),
                    BigDecimal.valueOf(asset.purchaseCostPaise, 2).toPlainString(),
                    BigDecimal.valueOf(asset.currentValuePaise, 2).toPlainString(),
                    assetLedgers.firstOrNull { it.ledgerId == asset.linkedLedgerId }?.ledgerName.orEmpty(),
                    if (asset.isActive) "Active" else "Inactive",
                    asset.notes.orEmpty()
                )
            },
            currencyColumns = setOf(3, 4)
        )
        if (assets.isEmpty()) {
            Text("No assets recorded yet.")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = assets, key = { it.assetId }) { asset ->
                    val assetChange = Math.subtractExact(asset.currentValuePaise, asset.purchaseCostPaise)
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(asset.assetName, style = MaterialTheme.typography.titleMedium)
                            Text(asset.assetCategory, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Purchase cost: ₹${BigDecimal.valueOf(asset.purchaseCostPaise, 2).toPlainString()}")
                            Text("Current value: ₹${BigDecimal.valueOf(asset.currentValuePaise, 2).toPlainString()}")
                            Text(
                                (if (assetChange >= 0L) "Estimated gain: +₹" else "Estimated loss: -₹") +
                                    BigDecimal.valueOf(assetChange, 2).abs().toPlainString(),
                                color = if (assetChange >= 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                            Text(if (asset.isActive) "Active" else "Inactive")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    name = asset.assetName
                                    category = asset.assetCategory
                                    purchaseDate = LocalDate.ofInstant(
                                        java.time.Instant.ofEpochMilli(asset.purchaseDate),
                                        IndianDateTime.zone
                                    ).toString()
                                    purchaseCost = BigDecimal.valueOf(asset.purchaseCostPaise, 2).toPlainString()
                                    currentValue = BigDecimal.valueOf(asset.currentValuePaise, 2).toPlainString()
                                    notes = asset.notes.orEmpty()
                                    linkedLedgerId = asset.linkedLedgerId.orEmpty()
                                    editingId = asset.assetId
                                    message = ""
                                }) {
                                    Text("Edit")
                                }
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        try {
                                            database.assetDao().update(
                                                asset.copy(isActive = !asset.isActive, updatedAt = System.currentTimeMillis())
                                            )
                                            refreshKey++
                                        } catch (exception: Exception) {
                                            message = exception.message ?: "Unable to update asset."
                                            isError = true
                                        }
                                    }
                                }) {
                                    Text(if (asset.isActive) "Archive" else "Restore")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseAssetAmount(value: String): Long {
    if (value.isBlank()) return 0L
    return BigDecimal(value.trim())
        .setScale(2, RoundingMode.UNNECESSARY)
        .movePointRight(2)
        .longValueExact()
}
