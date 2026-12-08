package com.acctnaveen.familyaccounting.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Reusable ledger selector that can create a missing posting ledger without
 * leaving the voucher being entered. New ledgers are leaf ledgers and are
 * immediately returned to the caller for selection.
 */
@Composable
fun LedgerPickerWithCreate(
    ledgers: List<LedgerEntity>,
    selectedLedgerId: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    requiredAccountType: String? = null,
    allowedAccountTypes: Set<String>? = null,
    initialAccountType: String = requiredAccountType ?: "EXPENSE",
    placeholder: String = "Search and select account",
    onSelected: (String) -> Unit,
    onLedgerCreated: (LedgerEntity) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var accountType by remember { mutableStateOf(initialAccountType.uppercase()) }
    var subtype by remember { mutableStateOf(defaultSubtype(initialAccountType, "")) }
    var parentId by remember { mutableStateOf("") }
    var typeMenu by remember { mutableStateOf(false) }
    var subtypeMenu by remember { mutableStateOf(false) }
    var parentMenu by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    val parentIds = ledgers.mapNotNull { it.parentLedgerId }.toSet()
    val postingLedgers = ledgers.filter { it.ledgerId !in parentIds && it.isActive }
    val selected = postingLedgers.firstOrNull { it.ledgerId == selectedLedgerId }
    val matches = remember(ledgers, search, requiredAccountType, parentIds) {
        postingLedgers.filter { ledger ->
            (requiredAccountType == null || ledger.accountType.equals(requiredAccountType, true)) &&
                (search.isBlank() || ledger.ledgerName.contains(search, true) ||
                    ledger.ledgerCode.contains(search, true) || ledger.accountType.contains(search, true))
        }
    }
    // Any active same-type ledger can be proposed as a parent. Repository
    // validation still blocks turning a ledger with posted history into a group.
    // This also makes empty user-created groups available for nested ledgers.
    val parents = ledgers.filter {
        it.isActive && it.accountType.equals(accountType, true)
    }
    val allowedTypes = if (requiredAccountType != null) listOf(requiredAccountType.uppercase())
        else allowedAccountTypes?.map { it.uppercase() } ?: listOf("ASSET", "LIABILITY", "EQUITY", "INCOME", "EXPENSE")
    val allowedSubtypes = subtypeOptions(accountType)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(
            onClick = { search = ""; expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(selected?.let { "${it.ledgerName} (${it.accountType})" } ?: placeholder)
        }
        OutlinedButton(
            onClick = {
                name = search.trim()
                accountType = (requiredAccountType ?: initialAccountType).uppercase()
                subtype = defaultSubtype(accountType, name)
                parentId = ""
                error = ""
                expanded = false
                showCreate = true
            },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        ) { Text("＋ Create new ledger") }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false; search = "" }) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search ledgers") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            )
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                matches.forEach { ledger ->
                    DropdownMenuItem(
                        text = { Text("${ledger.ledgerName} • ${ledger.accountType}") },
                        onClick = { onSelected(ledger.ledgerId); expanded = false; search = "" }
                    )
                }
                if (matches.isEmpty()) {
                    Text("No matching ledger. Use Create new ledger.", modifier = Modifier.padding(12.dp))
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { if (!saving) showCreate = false },
            title = { Text("Create ledger") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; error = "" },
                        label = { Text("Ledger name") },
                        placeholder = { Text("Example: Muthoot Finance Gold Loan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Account group", style = MaterialTheme.typography.labelMedium)
                    OutlinedButton(
                        onClick = { typeMenu = true },
                        enabled = requiredAccountType == null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(accountType) }
                    DropdownMenu(typeMenu, onDismissRequest = { typeMenu = false }) {
                        allowedTypes.forEach { type ->
                            DropdownMenuItem(text = { Text(type) }, onClick = {
                                accountType = type
                                subtype = defaultSubtype(type, name)
                                parentId = ""
                                typeMenu = false
                            })
                        }
                    }
                    Text("Account subtype", style = MaterialTheme.typography.labelMedium)
                    OutlinedButton(onClick = { subtypeMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(subtype.replace('_', ' '))
                    }
                    DropdownMenu(subtypeMenu, onDismissRequest = { subtypeMenu = false }) {
                        allowedSubtypes.forEach { value ->
                            DropdownMenuItem(text = { Text(value.replace('_', ' ')) }, onClick = {
                                subtype = value
                                subtypeMenu = false
                            })
                        }
                    }
                    Text("Parent group (optional)", style = MaterialTheme.typography.labelMedium)
                    OutlinedButton(onClick = { parentMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(parents.firstOrNull { it.ledgerId == parentId }?.ledgerName ?: "No parent group")
                    }
                    DropdownMenu(parentMenu, onDismissRequest = { parentMenu = false }) {
                        DropdownMenuItem(text = { Text("No parent group") }, onClick = { parentId = ""; parentMenu = false })
                        parents.forEach { parent ->
                            DropdownMenuItem(text = { Text(parent.ledgerName) }, onClick = {
                                parentId = parent.ledgerId
                                parentMenu = false
                            })
                        }
                    }
                    Text("The new ledger will be available immediately in this voucher.", style = MaterialTheme.typography.bodySmall)
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Button(enabled = !saving && name.isNotBlank(), onClick = {
                    saving = true
                    error = ""
                    scope.launch {
                        try {
                            val database = DatabaseProvider.getDatabase(
                                context
                            )
                            val existing = database.ledgerDao().getAll()
                            val cleanName = name.trim()
                            require(existing.none { it.ledgerName.equals(cleanName, true) }) {
                                "A ledger with this name already exists. Select the existing ledger instead."
                            }
                            val ledger = LedgerEntity(
                                ledgerId = UUID.randomUUID().toString(),
                                ledgerCode = "USR${accountType.take(3)}${UUID.randomUUID().toString().take(8).uppercase()}",
                                ledgerName = cleanName,
                                accountType = accountType,
                                parentLedgerId = parentId.ifBlank { null },
                                isActive = true,
                                accountSubType = subtype
                            )
                            database.ledgerDao().insert(ledger)
                            onLedgerCreated(ledger)
                            onSelected(ledger.ledgerId)
                            showCreate = false
                        } catch (exception: Exception) {
                            error = exception.message ?: "Unable to create ledger."
                        } finally {
                            saving = false
                        }
                    }
                }) { Text(if (saving) "Creating..." else "Create and select") }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { showCreate = false }) { Text("Cancel") }
            }
        )
    }
}

private fun subtypeOptions(type: String): List<String> = when (type.uppercase()) {
    "ASSET" -> listOf("BANK", "CASH", "WALLET", "RECEIVABLE", "INVESTMENT", "FIXED_ASSET", "GENERAL")
    "LIABILITY" -> listOf("LOAN", "CREDIT_CARD", "PAYABLE", "GENERAL")
    "EQUITY" -> listOf("CAPITAL", "GENERAL")
    "INCOME" -> listOf("INCOME", "GENERAL")
    "EXPENSE" -> listOf("EXPENSE", "GENERAL")
    else -> listOf("GENERAL")
}

private fun defaultSubtype(type: String, name: String): String = when (type.uppercase()) {
    "ASSET" -> when {
        name.contains("bank", true) -> "BANK"
        name.contains("cash", true) -> "CASH"
        name.contains("wallet", true) || name.contains("upi", true) -> "WALLET"
        else -> "BANK"
    }
    "LIABILITY" -> when {
        name.contains("credit card", true) -> "CREDIT_CARD"
        name.contains("loan", true) -> "LOAN"
        else -> "PAYABLE"
    }
    "EQUITY" -> "CAPITAL"
    "INCOME" -> "INCOME"
    "EXPENSE" -> "EXPENSE"
    else -> "GENERAL"
}
