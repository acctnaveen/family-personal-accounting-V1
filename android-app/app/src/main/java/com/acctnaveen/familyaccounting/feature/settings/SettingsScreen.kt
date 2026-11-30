
package com.acctnaveen.familyaccounting.feature.settings

import android.net.Uri
import android.app.KeyguardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.data.backup.BackupRepository
import com.acctnaveen.familyaccounting.domain.accounting.FinancialYearCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    isDarkTheme: Boolean,
    onThemeChanged: (Boolean) -> Unit,
    onOpenSmsReview: () -> Unit = {},
    onOpenContactUs: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember(context) { context.getSharedPreferences("family_accounting_preferences", android.content.Context.MODE_PRIVATE) }
    val keyguardManager = remember(context) { context.getSystemService(KeyguardManager::class.java) }
    var appLockEnabled by remember { mutableStateOf(preferences.getBoolean("app_lock_enabled", false)) }
    val deviceSecure = keyguardManager?.isDeviceSecure == true

    val repository = remember(context) {
        BackupRepository(context)
    }

    var isWorking by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var backupPassphrase by remember { mutableStateOf("") }
    var selectedRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var showRestoreConfirmation by remember { mutableStateOf(false) }

    val dateFormat = remember {
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
    }

    val currentFinancialYear = remember {
        FinancialYearCalculator.forDate(LocalDate.now())
    }

    val displayDateFormat = remember {
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("en", "IN"))
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isWorking = true
                statusMessage = "Creating backup..."

                try {
                    val result = repository.exportToUri(uri, backupPassphrase)

                    statusMessage = """
                        Backup created successfully.

                        Backup date: ${Date(result.exportedAt)}

                        Ledgers: ${result.ledgerCount}
                        Vouchers: ${result.voucherCount}
                        Journal entries: ${result.journalEntryCount}
                        Journal lines: ${result.journalLineCount}
                        Draft transactions: ${result.draftTransactionCount}
                        Bank statement transactions: ${result.bankStatementTransactionCount}
                        Bank accounts: ${result.bankAccountCount}
                        Asset records: ${result.assetCount}
                        Budgets: ${result.budgetCount}
                        Family members: ${result.familyMemberCount}
                        Expense allocations: ${result.expenseAllocationCount}
                        Merchant auto-categorisation rules: ${result.merchantCategoryRuleCount}
                        Recurring / EMI / card schedules: ${result.financialScheduleCount}

                        Keep this file in a safe location.
                    """.trimIndent()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    statusMessage =
                        "Backup failed: ${exception.message ?: "Unknown error"}"
                } finally {
                    isWorking = false
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedRestoreUri = uri
            showRestoreConfirmation = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (isDarkTheme) "Dark theme enabled" else "Light theme enabled",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isDarkTheme,
                    onCheckedChange = onThemeChanged
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("App lock", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (deviceSecure) "Uses your device biometrics or screen-lock PIN, pattern or password."
                        else "Set a screen lock on your phone before enabling app lock.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = appLockEnabled,
                    enabled = deviceSecure,
                    onCheckedChange = { enabled ->
                        appLockEnabled = enabled
                        preferences.edit().putBoolean("app_lock_enabled", enabled).apply()
                    }
                )
            }
        }

        // Automatic bank and UPI SMS import configuration.
        SmsImportSettingsCard(onOpenReview = onOpenSmsReview)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Data Backup & Restore",
                    style = MaterialTheme.typography.titleLarge
                )

                Text("Create a password-encrypted backup containing your accounting records:")
                Text("• Ledgers and opening balances")
                Text("• Vouchers and journal entries")
                Text("• Journal lines")
                Text("• Draft transactions")
                Text("• Imported bank statement transactions")
                Text("• Bank accounts and SMS-reported balances")
                Text("• Personal asset register")
                Text("• Category budgets and spending limits")
                Text("• Family members and expense allocations")
                Text("• Learned merchant auto-categorisation rules")

                OutlinedTextField(
                    value = backupPassphrase,
                    onValueChange = { backupPassphrase = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Backup passphrase (minimum 8 characters)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )

                Text(
                    text = "Encrypted backups can only be restored with the same passphrase. " +
                        "Keep it separate from the backup file; it cannot be recovered if lost.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )

                Text(
                    text = "Backup files contain sensitive financial information. " +
                        "Store them securely.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )

                Button(
                    onClick = {
                        val fileName = "FamilyAccountingBackup_" +
                            dateFormat.format(Date()) + ".fpa"

                        exportLauncher.launch(fileName)
                    },
                    enabled = !isWorking && backupPassphrase.length >= 8,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Create Encrypted Backup")
                }

                OutlinedButton(
                    onClick = {
                        importLauncher.launch(
                            arrayOf(
                                "application/json",
                                "text/json",
                                "text/plain",
                                "*/*"
                            )
                        )
                    },
                    enabled = !isWorking,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Restore Backup")
                }

                if (isWorking) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text("Please wait...")
                    }
                }

                if (statusMessage.isNotBlank()) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Family & Personal Profile",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Profile and family settings will be developed in a later stage."
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Financial Settings",
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    text = "Indian Financial Year: ${currentFinancialYear.label}",
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    text = "Start date: ${
                        currentFinancialYear.startDate.format(displayDateFormat)
                    }"
                )

                Text(
                    text = "End date: ${
                        currentFinancialYear.endDate.format(displayDateFormat)
                    }"
                )

                Text("Financial year follows 1 April to 31 March.")

                Text("Currency: INR (Indian Rupee)")
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Security & Privacy",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Backup files may contain personal financial information, " +
                        "bank statement details and original transaction messages. " +
                        "Do not share backup files with unauthorized persons."
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Contact & Support", style = MaterialTheme.typography.titleLarge)
                Text("Need help or want to share feedback about the app?", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = onOpenContactUs,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open Contact Us")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showRestoreConfirmation) {
        AlertDialog(
            onDismissRequest = {
                if (!isWorking) {
                    showRestoreConfirmation = false
                    selectedRestoreUri = null
                }
            },
            title = {
                Text("Confirm database restore")
            },
            text = {
                Text(
                    "Restoring this backup will replace all current accounting " +
                        "records on this device.\n\n" +
                        "This includes ledgers, vouchers, journal entries, " +
                        "draft transactions, bank accounts, assets, budgets, family members and expense allocations, and imported bank statement records.\n\n" +
                        "Current data will be deleted and replaced by the selected " +
                        "backup. This action cannot be undone from the app.\n\n" +
                        "Create a backup of your current data before continuing.\n\n" +
                        "Do you want to continue?"
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isWorking,
                    onClick = {
                        val uri = selectedRestoreUri

                        if (uri != null) {
                            showRestoreConfirmation = false

                            scope.launch {
                                isWorking = true
                                statusMessage =
                                    "Validating and restoring backup..."

                                try {
                                    val result =
                                        repository.restoreFromUri(uri, backupPassphrase.takeIf { it.isNotBlank() })

                                    statusMessage = """
                                        Backup restored successfully.

                                        Original backup date: ${Date(result.exportedAt)}

                                        Ledgers: ${result.ledgerCount}
                                        Vouchers: ${result.voucherCount}
                                        Journal entries: ${result.journalEntryCount}
                                        Journal lines: ${result.journalLineCount}
                                        Draft transactions: ${result.draftTransactionCount}
                                        Bank statement transactions: ${result.bankStatementTransactionCount}
                                    Bank accounts: ${result.bankAccountCount}
                                        Asset records: ${result.assetCount}
                                        Budgets: ${result.budgetCount}
                                        Family members: ${result.familyMemberCount}
                                        Expense allocations: ${result.expenseAllocationCount}
                                        Merchant auto-categorisation rules: ${result.merchantCategoryRuleCount}
                                        Recurring / EMI / card schedules: ${result.financialScheduleCount}

                                        Please verify your accounting records.
                                    """.trimIndent()
                                } catch (exception: CancellationException) {
                                    throw exception
                                } catch (exception: Exception) {
                                    statusMessage =
                                        "Restore failed: ${exception.message ?: "Unknown error"}"
                                } finally {
                                    isWorking = false
                                    selectedRestoreUri = null
                                }
                            }
                        }
                    }
                ) {
                    Text("Restore and Replace Data")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isWorking,
                    onClick = {
                        showRestoreConfirmation = false
                        selectedRestoreUri = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
