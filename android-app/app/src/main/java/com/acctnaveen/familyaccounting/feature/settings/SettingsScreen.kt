
package com.acctnaveen.familyaccounting.feature.settings

import android.net.Uri
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero
import com.acctnaveen.familyaccounting.core.diagnostics.AppCrashDiagnostics
import com.acctnaveen.familyaccounting.data.backup.BackupRepository
import com.acctnaveen.familyaccounting.data.local.database.DatabaseIntegrityReport
import com.acctnaveen.familyaccounting.data.repository.SelfAuditingAccountingReport
import com.acctnaveen.familyaccounting.data.repository.SelfAuditingAccountingRepository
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
    onOpenContactUs: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {},
    onAppLockChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val repository = remember(context) {
        BackupRepository(context)
    }

    var isWorking by remember { mutableStateOf(false) }
    var securityExpanded by rememberSaveable { mutableStateOf(false) }
    var diagnosticsExpanded by rememberSaveable { mutableStateOf(false) }
    var smsExpanded by rememberSaveable { mutableStateOf(false) }
    var backupExpanded by rememberSaveable { mutableStateOf(false) }
    var familyExpanded by rememberSaveable { mutableStateOf(false) }
    var supportExpanded by rememberSaveable { mutableStateOf(false) }
    var hasRecoverySnapshot by remember { mutableStateOf(false) }
    var isAuditing by remember { mutableStateOf(false) }
    var integrityReport by remember { mutableStateOf<DatabaseIntegrityReport?>(null) }
    var selfAuditReport by remember { mutableStateOf<SelfAuditingAccountingReport?>(null) }
    var integrityError by remember { mutableStateOf<String?>(null) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var diagnosticsText by remember { mutableStateOf<String?>(null) }

    // Keep the Settings page compact: only one long section can be expanded at a time.
    fun closeOtherSettingsSections(section: String) {
        if (section != "security") securityExpanded = false
        if (section != "diagnostics") diagnosticsExpanded = false
        if (section != "sms") smsExpanded = false
        if (section != "backup") backupExpanded = false
        if (section != "family") familyExpanded = false
        if (section != "support") supportExpanded = false
    }

    LaunchedEffect(repository) {
        hasRecoverySnapshot = runCatching { repository.hasRecoverySnapshot() }.getOrDefault(false)
    }
    var statusMessage by remember { mutableStateOf("") }
    var selectedRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var showRestoreConfirmation by remember { mutableStateOf(false) }
    var showExportPasswordDialog by remember { mutableStateOf(false) }
    var showRestorePasswordDialog by remember { mutableStateOf(false) }
    var backupPassphrase by remember { mutableStateOf("") }
    var backupPassphraseConfirm by remember { mutableStateOf("") }
    var restorePassphrase by remember { mutableStateOf("") }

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
                    val result = repository.exportToUri(uri, backupPassphrase.toCharArray())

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
                        Financial years: ${result.financialYearCount}
                        Financial schedules: ${result.financialScheduleCount}
                        Credit-card statements: ${result.creditCardStatementCount}
                        Card payment allocations: ${result.creditCardPaymentAllocationCount}
                        Learning history records: ${result.transactionLearningFeedbackCount}

                        Keep this file in a safe location.
                    """.trimIndent()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    statusMessage =
                        "Backup failed: ${exception.message ?: "Unknown error"}"
                } finally {
                    isWorking = false
                    backupPassphrase = ""
                    backupPassphraseConfirm = ""
                }
            }
        } else {
            backupPassphrase = ""
            backupPassphraseConfirm = ""
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedRestoreUri = uri
            restorePassphrase = ""
            showRestorePasswordDialog = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FinanceScreenHero(
            eyebrow = "Control • Security • Data safety",
            title = "Settings & Protection",
            description = "Manage app appearance, permissions, accounting integrity, diagnostics and encrypted backups."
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

        SettingsGroupHeading("SECURITY & APP ACCESS", securityExpanded) { val expand = !securityExpanded; closeOtherSettingsSections("security"); securityExpanded = expand }
        if (securityExpanded) {
        AppLockSettingsCard(onAppLockChanged = onAppLockChanged)

        }

        SettingsGroupHeading("ACCOUNTING HEALTH & DIAGNOSTICS", diagnosticsExpanded) { val expand = !diagnosticsExpanded; closeOtherSettingsSections("diagnostics"); diagnosticsExpanded = expand }
        if (diagnosticsExpanded) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Accounting Data Integrity", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Run a read-only check for ledger integrity, ambiguous SMS/UPI/statement links and duplicate voucher associations. This check never repairs, deletes or changes your data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        scope.launch {
                            isAuditing = true
                            integrityError = null
                            try {
                                val audit = SelfAuditingAccountingRepository(context.applicationContext).audit()
                                integrityReport = audit.databaseIntegrity
                                selfAuditReport = audit
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                integrityError = exception.message ?: "Unable to complete the integrity check."
                            } finally {
                                isAuditing = false
                            }
                        }
                    },
                    enabled = !isAuditing && !isWorking,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isAuditing) "Checking accounting data..." else "Run Read-only Data Check")
                }
                if (isAuditing) CircularProgressIndicator()
                integrityError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                integrityReport?.let { report ->
                    Text(
                        if (report.isClean) "Database structural checks passed."
                        else "${report.totalFindings} database integrity finding(s) need review.",
                        color = if (report.isClean) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text("Orphan journal entries: ${report.orphanJournalEntries}")
                    Text("Orphan journal lines: ${report.orphanJournalLines}")
                    Text("Lines with unknown ledgers: ${report.journalLinesWithUnknownLedgers}")
                    Text("Duplicate voucher-number groups: ${report.duplicateVoucherNumberGroups}")
                    Text("Invalid journal lines: ${report.invalidJournalLines}")
                    Text("Unbalanced journal entries: ${report.unbalancedJournalEntries}")
                    Text("Ambiguous cross-source matches: ${report.ambiguousFinancialEventMatches}")
                    Text("Financial events linked to multiple vouchers: ${report.financialEventsWithMultipleVouchers}")
                    Text("Vouchers linked to multiple financial events: ${report.vouchersLinkedToMultipleFinancialEvents}")
                    selfAuditReport?.let { audit ->
                        Text(
                            "Self-audit: ${audit.selfAudit.errorCount} errors • ${audit.selfAudit.warningCount} warnings",
                            color = when {
                                audit.selfAudit.errorCount > 0 -> MaterialTheme.colorScheme.error
                                audit.selfAudit.warningCount > 0 -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.primary
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text("Journal entries checked: ${audit.auditedJournalEntryCount} • Journal lines: ${audit.auditedJournalLineCount}")
                        Text("Entries quarantined from trusted GL: ${audit.quarantinedJournalEntryCount}")
                        Text("Statement rows checked: ${audit.selfAudit.checkedStatementRows} • Posted source drafts: ${audit.selfAudit.checkedPostedDrafts}")
                        Text("Opening-balance lines checked: ${audit.selfAudit.checkedOpeningBalanceLines}")
                        audit.selfAudit.findings.take(20).forEach { finding ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("${finding.severity.name}: ${finding.title}", style = MaterialTheme.typography.titleSmall)
                                    Text(finding.explanation, style = MaterialTheme.typography.bodySmall)
                                    Text("Next: ${finding.recommendedAction}", style = MaterialTheme.typography.bodySmall)
                                    if (finding.affectedIds.isNotEmpty()) {
                                        Text("References: ${finding.affectedIds.sorted().joinToString()}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        if (audit.selfAudit.findings.size > 20) {
                            Text("Showing first 20 of ${audit.selfAudit.findings.size} findings. Resolve these and run the audit again.")
                        }
                    }
                    Text(
                        "Read-only audit: no voucher, journal line, statement match, draft or opening balance is changed automatically.",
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
                Text("App Diagnostics", style = MaterialTheme.typography.titleLarge)
                Text(
                    "If the app closes unexpectedly, technical crash details are saved privately on this device. No transaction, SMS or ledger data is included.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        diagnosticsText = AppCrashDiagnostics.read(context)
                            ?: "No crash or export-launch diagnostic has been recorded yet."
                        showDiagnostics = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("View Last Crash / Export Error") }
            }
        }

        }

        SettingsGroupHeading("SMS AUTOMATION", smsExpanded) { val expand = !smsExpanded; closeOtherSettingsSections("sms"); smsExpanded = expand }
        if (smsExpanded) {
        // Automatic bank and UPI SMS import configuration.
        SmsImportSettingsCard(onOpenReview = onOpenSmsReview)
        MerchantAutomationRulesCard()

        }

        SettingsGroupHeading("BACKUP & RESTORE", backupExpanded) { val expand = !backupExpanded; closeOtherSettingsSections("backup"); backupExpanded = expand }
        if (backupExpanded) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Data Backup & Restore",
                    style = MaterialTheme.typography.titleLarge
                )

                Text("Create an encrypted backup file. Choose a strong password and keep it separately; it is required to restore this backup.")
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
                Text("• Personal loan register and outstanding balances")
                Text("• Financial years, posting order, reversal links and recurring schedules")

                Text(
                    text = "Your backup is encrypted with AES-256-GCM. The app cannot recover a forgotten backup password. Older unencrypted JSON backups can still be restored.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )

                Button(
                    onClick = { showExportPasswordDialog = true },
                    enabled = !isWorking,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Create Encrypted Backup")
                }

                Text("Before every restore, the app automatically saves an encrypted recovery snapshot in its private storage. You can use it to return to the data that existed immediately before the last restore.")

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

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isWorking = true
                            statusMessage = "Restoring the encrypted pre-restore recovery snapshot..."
                            try {
                                val result = repository.restorePreRestoreRecoverySnapshot()
                                statusMessage = "Previous data restored successfully. Ledgers: ${result.ledgerCount}; vouchers: ${result.voucherCount}; journal entries: ${result.journalEntryCount}; schedules: ${result.financialScheduleCount}; card statements: ${result.creditCardStatementCount}; card payment allocations: ${result.creditCardPaymentAllocationCount}. Please verify your reports."
                                hasRecoverySnapshot = repository.hasRecoverySnapshot()
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (exception: Exception) {
                                statusMessage = "Recovery restore failed: ${exception.message ?: "Unknown error"}"
                            } finally {
                                isWorking = false
                            }
                        }
                    },
                    enabled = hasRecoverySnapshot && !isWorking,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Restore Previous Data Snapshot")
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

        }

        SettingsGroupHeading("FAMILY & FINANCIAL YEAR", familyExpanded) { val expand = !familyExpanded; closeOtherSettingsSections("family"); familyExpanded = expand }
        if (familyExpanded) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Family management",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Family members and household expense allocations are available under Accounts > Family. " +
                        "Open that section to add or update family members and review shared expense splits."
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

        }

        SettingsGroupHeading("PRIVACY & SUPPORT", supportExpanded) { val expand = !supportExpanded; closeOtherSettingsSections("support"); supportExpanded = expand }
        if (supportExpanded) {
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

                OutlinedButton(
                    onClick = onOpenPrivacyPolicy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Read Privacy Policy")
                }
            }
        }

        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showDiagnostics) {
        AlertDialog(
            onDismissRequest = { showDiagnostics = false },
            title = { Text("Technical Diagnostics") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().height(360.dp).verticalScroll(rememberScrollState())
                ) {
                    Text(diagnosticsText.orEmpty(), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("App diagnostics", diagnosticsText.orEmpty()))
                    showDiagnostics = false
                }) { Text("Copy Details") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        AppCrashDiagnostics.clear(context)
                        diagnosticsText = "Diagnostics cleared."
                    }) { Text("Clear") }
                    TextButton(onClick = { showDiagnostics = false }) { Text("Close") }
                }
            }
        )
    }

    if (showExportPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showExportPasswordDialog = false; backupPassphrase = ""; backupPassphraseConfirm = "" },
            title = { Text("Protect your backup") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Enter a password of at least 12 characters. You will need this exact password to restore the file on any device.")
                    OutlinedTextField(value = backupPassphrase, onValueChange = { backupPassphrase = it }, label = { Text("Backup password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = backupPassphraseConfirm, onValueChange = { backupPassphraseConfirm = it }, label = { Text("Confirm password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (backupPassphrase.isNotEmpty() && backupPassphraseConfirm.isNotEmpty() && backupPassphrase != backupPassphraseConfirm) Text("Passwords do not match.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = backupPassphrase.length >= 12 && backupPassphrase == backupPassphraseConfirm && !isWorking, onClick = {
                    showExportPasswordDialog = false
                    val fileName = "FamilyAccountingBackup_" + dateFormat.format(Date()) + ".fabak"
                    exportLauncher.launch(fileName)
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { showExportPasswordDialog = false; backupPassphrase = ""; backupPassphraseConfirm = "" }) { Text("Cancel") } }
        )
    }

    if (showRestorePasswordDialog) {
        AlertDialog(
            onDismissRequest = { showRestorePasswordDialog = false; selectedRestoreUri = null; restorePassphrase = "" },
            title = { Text("Backup password") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Enter the password used when this encrypted backup was created. If you selected an older unencrypted JSON backup, leave this blank.")
                    OutlinedTextField(value = restorePassphrase, onValueChange = { restorePassphrase = it }, label = { Text("Backup password (if encrypted)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { TextButton(onClick = { showRestorePasswordDialog = false; showRestoreConfirmation = true }) { Text("Continue") } },
            dismissButton = { TextButton(onClick = { showRestorePasswordDialog = false; selectedRestoreUri = null; restorePassphrase = "" }) { Text("Cancel") } }
        )
    }

    if (showRestoreConfirmation) {
        AlertDialog(
            onDismissRequest = {
                if (!isWorking) {
                    showRestoreConfirmation = false
                    selectedRestoreUri = null
                    restorePassphrase = ""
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
                        "draft transactions, bank accounts, personal loan register, assets, budgets, family members, expense allocations, merchant rules and imported bank statement records.\n\n" +
                        "Current data will be replaced by the selected backup. Before this happens, the app will create an encrypted recovery snapshot of the current data in private app storage.\n\n" +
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
                                        repository.restoreFromUri(uri, restorePassphrase.takeIf { it.isNotEmpty() }?.toCharArray())

                                    hasRecoverySnapshot = repository.hasRecoverySnapshot()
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
                                        Financial years: ${result.financialYearCount}
                                        Financial schedules: ${result.financialScheduleCount}
                                        Credit-card statements: ${result.creditCardStatementCount}
                                        Card payment allocations: ${result.creditCardPaymentAllocationCount}
                                        Learning history records: ${result.transactionLearningFeedbackCount}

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
                                    restorePassphrase = ""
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
                        restorePassphrase = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}


@Composable
private fun SettingsGroupHeading(title: String, expanded: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(if (expanded) "Hide －" else "Show ＋", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}
