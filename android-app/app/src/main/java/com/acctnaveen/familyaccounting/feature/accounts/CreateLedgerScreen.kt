package com.acctnaveen.familyaccounting.feature.accounts

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.acctnaveen.familyaccounting.data.repository.LedgerRepository
import com.acctnaveen.familyaccounting.domain.accounting.ChartOfAccountsSeeder
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun CreateLedgerScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val database = remember(context) {
        DatabaseProvider.getDatabase(context.applicationContext)
    }

    val repository = remember(database) {
        LedgerRepository(
            database.ledgerDao(),
            database.journalLineDao()
        )
    }

    val accountTypes = listOf(
        "ASSET",
        "LIABILITY",
        "EQUITY",
        "INCOME",
        "EXPENSE"
    )

    var ledgerName by remember { mutableStateOf("") }
    var ledgerCode by remember { mutableStateOf("") }
    var selectedAccountType by remember { mutableStateOf("ASSET") }
    var selectedAccountSubType by remember { mutableStateOf("GENERAL") }
    var selectedParentLedgerId by remember { mutableStateOf<String?>(null) }
    var accountSubTypeDropdownExpanded by remember { mutableStateOf(false) }
    val cashFlowCategories = listOf("AUTO", "OPERATING", "INVESTING", "FINANCING", "UNCLASSIFIED")
    var selectedCashFlowCategory by remember { mutableStateOf("AUTO") }

    var dropdownExpanded by remember { mutableStateOf(false) }
    var parentDropdownExpanded by remember { mutableStateOf(false) }
    var cashFlowDropdownExpanded by remember { mutableStateOf(false) }

    var ledgers by remember {
        mutableStateOf<List<LedgerEntity>>(emptyList())
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedLedgerFilter by remember { mutableStateOf("ALL") }

    var editingLedgerId by remember { mutableStateOf<String?>(null) }
    var editingUsageCount by remember { mutableStateOf(0) }

    var isSaving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(refreshKey) {
        try {
            ChartOfAccountsSeeder.ensureSeeded(database.ledgerDao())
            ledgers = repository.getAllLedgers()
                .sortedBy { it.ledgerCode }
        } catch (exception: Exception) {
            message = exception.message ?: "Unable to load ledgers."
            isError = true
        }
    }

    fun resetForm() {
        ledgerName = ""
        ledgerCode = ""
        selectedAccountType = "ASSET"
        selectedAccountSubType = "GENERAL"
        selectedParentLedgerId = null
        selectedCashFlowCategory = "AUTO"
        editingLedgerId = null
        editingUsageCount = 0
    }

    val filteredLedgers = ledgers.filter { ledger ->
        (selectedLedgerFilter == "ALL" || ledger.accountType == selectedLedgerFilter) &&
            (searchQuery.isBlank() || ledger.ledgerName.contains(searchQuery, true) || ledger.ledgerCode.contains(searchQuery, true))
    }
    val parentLedgerIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        FinanceScreenHero(
            eyebrow = "CHART OF ACCOUNTS • PERSONAL BOOK",
            title = if (editingLedgerId == null) "Create Ledger" else "Edit Ledger",
            description = "Organize assets, liabilities, equity, income and expenses into a clear hierarchy with automatic ledger codes."
        )

        OutlinedTextField(
            value = ledgerName,
            onValueChange = {
                ledgerName = it
                message = null
            },
            label = { Text("Ledger Name") },
            placeholder = { Text("Example: HDFC Bank") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = if (editingLedgerId == null) {
                nextAutomaticLedgerCode(selectedAccountType, ledgers)
            } else {
                ledgerCode
            },
            onValueChange = {},
            readOnly = true,
            label = { Text("Automatic Ledger Code") },
            supportingText = {
                Text(
                    if (editingLedgerId == null) {
                        "Assigned automatically when saved. Existing ledger codes are never renumbered."
                    } else {
                        "Existing code is locked to preserve voucher and report references."
                    }
                )
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Column {
            Text(
                text = "Account Type",
                style = MaterialTheme.typography.labelLarge
            )

            OutlinedButton(
                onClick = { dropdownExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedAccountType)
            }

            DropdownMenu(
                expanded = dropdownExpanded,
                onDismissRequest = { dropdownExpanded = false }
            ) {
                accountTypes.forEach { type ->
                    DropdownMenuItem(
                        text = { Text(type) },
                        onClick = {
                            selectedAccountType = type
                            selectedAccountSubType = accountSubTypeOptions(type).last()
                            selectedParentLedgerId = null
                            dropdownExpanded = false
                        }
                    )
                }
            }

        Column {
            Text("Account Subtype", style = MaterialTheme.typography.labelLarge)
            OutlinedButton(
                onClick = { accountSubTypeDropdownExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedAccountSubType)
            }
            DropdownMenu(
                expanded = accountSubTypeDropdownExpanded,
                onDismissRequest = { accountSubTypeDropdownExpanded = false }
            ) {
                accountSubTypeOptions(selectedAccountType).forEach { subtype ->
                    DropdownMenuItem(
                        text = { Text(subtype) },
                        onClick = {
                            selectedAccountSubType = subtype
                            accountSubTypeDropdownExpanded = false
                        }
                    )
                }
            }
            Text(
                "Choose the actual account nature. This is used for bank, cash, loan, receivable and card accounting rules; GENERAL retains legacy inference.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column {
            Text("Cash Flow Classification", style = MaterialTheme.typography.labelLarge)
            OutlinedButton(
                onClick = { cashFlowDropdownExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedCashFlowCategory)
            }
            DropdownMenu(
                expanded = cashFlowDropdownExpanded,
                onDismissRequest = { cashFlowDropdownExpanded = false }
            ) {
                cashFlowCategories.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(category) },
                        onClick = {
                            selectedCashFlowCategory = category
                            cashFlowDropdownExpanded = false
                        }
                    )
                }
            }
            Text(
                "AUTO keeps the legacy hierarchy-based suggestion. Choose a category to override it explicitly for Cash Flow reports.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

            Text(
                text = "Parent group (optional)",
                style = MaterialTheme.typography.labelLarge
            )
            val currentDescendants = mutableSetOf<String>()
            var frontier = setOfNotNull(editingLedgerId)
            while (frontier.isNotEmpty()) {
                val children = ledgers
                    .filter { it.parentLedgerId in frontier }
                    .map { it.ledgerId }
                    .filter { it !in currentDescendants }
                currentDescendants.addAll(children)
                frontier = children.toSet()
            }
            // Allow a new ledger below any active group or subgroup, including empty categories.
            // Repository validation prevents cycles and converting ledgers with history into groups.
            val parentOptions = ledgers.filter {
                it.isActive &&
                    it.accountType.equals(selectedAccountType, ignoreCase = true) &&
                    it.ledgerId != editingLedgerId &&
                    it.ledgerId !in currentDescendants
            }.sortedBy { it.ledgerCode }
            OutlinedButton(
                onClick = { parentDropdownExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    ledgers.firstOrNull { it.ledgerId == selectedParentLedgerId }?.ledgerName
                        ?: "No parent (top level)"
                )
            }
            DropdownMenu(
                expanded = parentDropdownExpanded,
                onDismissRequest = { parentDropdownExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("No parent (top level)") },
                    onClick = {
                        selectedParentLedgerId = null
                        parentDropdownExpanded = false
                    }
                )
                parentOptions.forEach { parent ->
                    DropdownMenuItem(
                        text = { Text(parent.ledgerName) },
                        onClick = {
                            selectedParentLedgerId = parent.ledgerId
                            parentDropdownExpanded = false
                        }
                    )
                }
            }

            if (editingLedgerId != null && editingUsageCount > 0) {
                Text(
                    text = "This ledger has $editingUsageCount journal entries. Its account type cannot be changed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        Button(
            onClick = {
                val name = ledgerName.trim()
                val currentId = editingLedgerId
                val code = if (currentId == null) nextAutomaticLedgerCode(selectedAccountType, ledgers) else ledgerCode.trim()

                when {
                    name.isBlank() -> {
                        message = "Please enter ledger name."
                        isError = true
                    }

                    code.isBlank() -> {
                        message = "Please enter ledger code."
                        isError = true
                    }

                    else -> {
                        isSaving = true
                        message = null

                        scope.launch {
                            try {
                                val existingLedgers = repository.getAllLedgers()
                                val code = if (currentId == null) nextAutomaticLedgerCode(selectedAccountType, existingLedgers) else ledgerCode.trim()

                                val duplicateCode = existingLedgers.any {
                                    it.ledgerId != currentId &&
                                        it.ledgerCode.equals(code, ignoreCase = true)
                                }

                                val duplicateName = existingLedgers.any {
                                    it.ledgerId != currentId &&
                                        it.ledgerName.equals(name, ignoreCase = true)
                                }

                                when {
                                    duplicateCode -> {
                                        message = "This ledger code already exists."
                                        isError = true
                                    }

                                    duplicateName -> {
                                        message = "This ledger name already exists."
                                        isError = true
                                    }

                                    currentId == null -> {
                                        val ledger = LedgerEntity(
                                            ledgerId = UUID.randomUUID().toString(),
                                            ledgerCode = code,
                                            ledgerName = name,
                                            accountType = selectedAccountType,
                                            parentLedgerId = selectedParentLedgerId,
                                            isActive = true,
                                            accountSubType = selectedAccountSubType,
                                            cashFlowCategory = selectedCashFlowCategory
                                        )

                                        repository.createLedger(ledger)
                                        resetForm()
                                        message = "Ledger created successfully."
                                        isError = false
                                        refreshKey++
                                    }

                                    else -> {
                                        val existing = repository.getLedgerById(currentId)

                                        if (existing == null) {
                                            message = "Ledger not found. Refresh and try again."
                                            isError = true
                                        } else {
                                            val usageCount =
                                                repository.getLedgerUsageCount(currentId)

                                            val hasChildLedgers = existingLedgers.any {
                                                it.parentLedgerId == currentId
                                            }
                                            if (
                                                (usageCount > 0 || hasChildLedgers) &&
                                                selectedAccountType != existing.accountType
                                            ) {
                                                message = "Account type cannot be changed because this ledger has journal entries or child accounts."
                                                isError = true
                                            } else {
                                                repository.updateLedger(
                                                    existing.copy(
                                                        ledgerName = name,
                                                        // Preserve the original code for every existing ledger.
                                                        ledgerCode = existing.ledgerCode,
                                                        accountType = selectedAccountType,
                                                        parentLedgerId = selectedParentLedgerId,
                                                        accountSubType = selectedAccountSubType,
                                                        cashFlowCategory = selectedCashFlowCategory
                                                    )
                                                )

                                                resetForm()
                                                message = "Ledger updated successfully."
                                                isError = false
                                                refreshKey++
                                            }
                                        }
                                    }
                                }
                            } catch (exception: Exception) {
                                message = exception.message ?: "Unable to save ledger."
                                isError = true
                            } finally {
                                isSaving = false
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isSaving
        ) {
            Text(
                when {
                    isSaving -> "Saving..."
                    editingLedgerId != null -> "Update Ledger"
                    else -> "Save Ledger"
                }
            )
        }

        if (editingLedgerId != null) {
            OutlinedButton(
                onClick = {
                    resetForm()
                    message = null
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSaving
            ) {
                Text("Cancel Edit")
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

        Spacer(modifier = Modifier.padding(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Chart of Accounts (${filteredLedgers.size})",
                style = MaterialTheme.typography.titleMedium
            )

            OutlinedButton(
                onClick = { refreshKey++ }
            ) {
                Text("Refresh")
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Search account name or code") },
            singleLine = true
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("ALL", "ASSET", "LIABILITY", "EQUITY", "INCOME", "EXPENSE").forEach { type ->
                FilterChip(
                    selected = selectedLedgerFilter == type,
                    onClick = { selectedLedgerFilter = type },
                    label = { Text(if (type == "ALL") "All" else type.lowercase().replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        if (filteredLedgers.isEmpty()) {
            Text(if (ledgers.isEmpty()) "No ledgers created yet." else "No accounts match this search or filter.")
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = filteredLedgers,
                    key = { it.ledgerId }
                ) { ledger ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors()
                    ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val ancestors = mutableListOf<LedgerEntity>()
                        var ancestor = ledger
                        while (ancestor.parentLedgerId != null) {
                            val parent = ledgers.firstOrNull { it.ledgerId == ancestor.parentLedgerId } ?: break
                            ancestors.add(parent)
                            ancestor = parent
                        }
                        val depth = ancestors.size
                        Text(
                            text = (if (depth == 0) "" else "   ".repeat(depth) + "↳ ") + ledger.ledgerName,
                            style = if (ledger.ledgerId in parentLedgerIds) {
                                MaterialTheme.typography.titleMedium
                            } else {
                                MaterialTheme.typography.bodyLarge
                            },
                            color = if (ledger.ledgerId in parentLedgerIds) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        val accountGroup = ancestors.lastOrNull()?.ledgerName ?: "—"
                        val accountSubGroup = ancestors.getOrNull(ancestors.lastIndex - 1)?.ledgerName
                            ?: if (ancestors.size == 1) "—" else "—"
                        val financialStatement = when (ledger.accountType.uppercase()) {
                            "ASSET", "LIABILITY", "EQUITY" -> "Balance Sheet"
                            "INCOME", "EXPENSE" -> "Profit & Loss"
                            else -> "—"
                        }
                        val normalBalance = when (ledger.accountType.uppercase()) {
                            "ASSET", "EXPENSE" -> "Debit"
                            "LIABILITY", "EQUITY", "INCOME" -> "Credit"
                            else -> "—"
                        }
                        Text("Code: ${ledger.ledgerCode}")
                        Text("Financial Statement: ${financialStatement}")
                        Text("Group: ${accountGroup}  •  Sub-Group: ${accountSubGroup}")
                        Text("Normally: ${normalBalance}")
                        Text("Type: ${ledger.accountType}")
                        Text("Subtype: ${ledger.accountSubType}")
                        Text("Cash Flow: ${ledger.cashFlowCategory}")
                        Text(
                            if (ledger.ledgerId in parentLedgerIds) "Group • cannot be posted directly" else "Postable ledger",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (ledger.parentLedgerId != null) {
                            val parentName = ledgers.firstOrNull {
                                it.ledgerId == ledger.parentLedgerId
                            }?.ledgerName
                            Text(
                                "Under: " + (parentName ?: "Parent group"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = if (ledger.isActive) "Active" else "Inactive",
                            color = if (ledger.isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        try {
                                            val usage =
                                                repository.getLedgerUsageCount(ledger.ledgerId)

                                            ledgerName = ledger.ledgerName
                                            ledgerCode = ledger.ledgerCode
                                            selectedAccountType = ledger.accountType
                                            selectedAccountSubType = ledger.accountSubType
                                            selectedParentLedgerId = ledger.parentLedgerId
                                            selectedCashFlowCategory = ledger.cashFlowCategory
                                            editingLedgerId = ledger.ledgerId
                                            editingUsageCount = usage
                                            message = null
                                        } catch (exception: Exception) {
                                            message = exception.message
                                                ?: "Unable to open ledger."
                                            isError = true
                                        }
                                    }
                                },
                                enabled = !isSaving
                            ) {
                                Text("Edit")
                            }

                            OutlinedButton(
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        try {
                                            repository.updateLedger(
                                                ledger.copy(isActive = !ledger.isActive)
                                            )
                                            message = if (ledger.isActive) {
                                                "Ledger deactivated. Existing entries are preserved."
                                            } else {
                                                "Ledger activated successfully."
                                            }
                                            isError = false
                                            refreshKey++
                                        } catch (exception: Exception) {
                                            message = exception.message
                                                ?: "Unable to update ledger status."
                                            isError = true
                                        } finally {
                                            isSaving = false
                                        }
                                    }
                                },
                                enabled = !isSaving
                            ) {
                                Text(
                                    if (ledger.isActive) "Deactivate" else "Activate"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
}

/**
 * Generate the next unused numeric code in the personal chart's account range.
 * Seeded chart codes are preserved; custom ledgers use the next available
 * ten-step code within their account class.
 */
private fun nextAutomaticLedgerCode(
    accountType: String,
    ledgers: List<LedgerEntity>
): String {
    val root = when (accountType.uppercase()) {
        "ASSET" -> 1000
        "LIABILITY" -> 2000
        "EQUITY" -> 3000
        "INCOME" -> 4000
        "EXPENSE" -> 5000
        else -> 9000
    }
    val used = ledgers.mapNotNull { it.ledgerCode.toIntOrNull() }.toSet()
    var candidate = root + 10
    while (candidate in used && candidate < root + 1000) candidate += 10
    if (candidate >= root + 1000) {
        candidate = root + 1
        while (candidate in used && candidate < root + 1000) candidate++
    }
    require(candidate < root + 1000) { "No automatic ledger codes remain for $accountType." }
    return candidate.toString()
}

private fun accountSubTypeOptions(type: String): List<String> = when (type.uppercase()) {
    "ASSET" -> listOf("BANK", "CASH", "WALLET", "RECEIVABLE", "INVESTMENT", "FIXED_ASSET", "GENERAL")
    "LIABILITY" -> listOf("LOAN", "CREDIT_CARD", "PAYABLE", "GENERAL")
    "EQUITY" -> listOf("CAPITAL", "GENERAL")
    "INCOME" -> listOf("INCOME", "GENERAL")
    "EXPENSE" -> listOf("EXPENSE", "GENERAL")
    else -> listOf("GENERAL")
}

