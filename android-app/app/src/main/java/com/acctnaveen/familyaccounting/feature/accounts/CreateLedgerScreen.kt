
package com.acctnaveen.familyaccounting.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun CreateLedgerScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val repository = remember(context) {
        LedgerRepository(
            DatabaseProvider.getDatabase(
                context.applicationContext
            ).ledgerDao()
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
    var selectedAccountType by remember {
        mutableStateOf("ASSET")
    }

    var dropdownExpanded by remember {
        mutableStateOf(false)
    }

    var ledgers by remember {
        mutableStateOf<List<LedgerEntity>>(emptyList())
    }

    var isSaving by remember {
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

    LaunchedEffect(refreshKey) {
        try {
            ledgers = repository.getAllLedgers()
                .sortedBy { it.ledgerName.lowercase() }
        } catch (exception: Exception) {
            message = exception.message
                ?: "Unable to load ledgers."
            isError = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Text(
            text = "Create Ledger",
            style = MaterialTheme.typography.titleLarge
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
            value = ledgerCode,
            onValueChange = {
                ledgerCode = it.uppercase()
                message = null
            },
            label = { Text("Ledger Code") },
            placeholder = { Text("Example: BANK001") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Column {
            Text(
                text = "Account Type",
                style = MaterialTheme.typography.labelLarge
            )

            Spacer(modifier = Modifier.padding(2.dp))

            OutlinedButton(
                onClick = {
                    dropdownExpanded = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedAccountType)
            }

            DropdownMenu(
                expanded = dropdownExpanded,
                onDismissRequest = {
                    dropdownExpanded = false
                }
            ) {
                accountTypes.forEach { type ->
                    DropdownMenuItem(
                        text = { Text(type) },
                        onClick = {
                            selectedAccountType = type
                            dropdownExpanded = false
                        }
                    )
                }
            }
        }

        Button(
            onClick = {

                val name = ledgerName.trim()
                val code = ledgerCode.trim()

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

                                val existingLedgers =
                                    repository.getAllLedgers()

                                val duplicateCode =
                                    existingLedgers.any {
                                        it.ledgerCode.equals(
                                            code,
                                            ignoreCase = true
                                        )
                                    }

                                val duplicateName =
                                    existingLedgers.any {
                                        it.ledgerName.equals(
                                            name,
                                            ignoreCase = true
                                        )
                                    }

                                when {
                                    duplicateCode -> {
                                        message =
                                            "This ledger code already exists."
                                        isError = true
                                    }

                                    duplicateName -> {
                                        message =
                                            "This ledger name already exists."
                                        isError = true
                                    }

                                    else -> {

                                        val ledger = LedgerEntity(
                                            ledgerId = UUID.randomUUID()
                                                .toString(),
                                            ledgerCode = code,
                                            ledgerName = name,
                                            accountType =
                                                selectedAccountType,
                                            parentLedgerId = null,
                                            isActive = true
                                        )

                                        repository.createLedger(ledger)

                                        ledgerName = ""
                                        ledgerCode = ""

                                        message =
                                            "Ledger created successfully."
                                        isError = false

                                        refreshKey++
                                    }
                                }

                            } catch (exception: Exception) {
                                message = exception.message
                                    ?: "Unable to save ledger."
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
                if (isSaving) "Saving..." else "Save Ledger"
            )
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
                text = "Saved Ledgers (${ledgers.size})",
                style = MaterialTheme.typography.titleMedium
            )

            OutlinedButton(
                onClick = {
                    refreshKey++
                }
            ) {
                Text("Refresh")
            }
        }

        if (ledgers.isEmpty()) {

            Text(
                text = "No ledgers created yet.",
                style = MaterialTheme.typography.bodyMedium
            )

        } else {

            ledgers.forEach { ledger ->

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement =
                            Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = ledger.ledgerName,
                            style = MaterialTheme.typography.titleMedium
                        )

                        Text(
                            text = "Code: ${ledger.ledgerCode}"
                        )

                        Text(
                            text = "Type: ${ledger.accountType}"
                        )

                        Text(
                            text = if (ledger.isActive) {
                                "Active"
                            } else {
                                "Inactive"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
