
package com.acctnaveen.familyaccounting.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.acctnaveen.familyaccounting.domain.accounting.SmsInboxImportService
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object SmsImportPreferences {
    const val PREFS_NAME = "sms_import_settings"
    const val KEY_ENABLED = "sms_import_enabled"
    const val KEY_DISCLOSURE_ACCEPTED = "sms_import_disclosure_accepted"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsImportSettingsCard(onOpenReview: () -> Unit = {}) {

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val preferences = remember(context) {
        context.getSharedPreferences(
            SmsImportPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
    }

    var receivePermissionGranted by remember(context) {
        mutableStateOf(
            context.checkSelfPermission(
                Manifest.permission.RECEIVE_SMS
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var readPermissionGranted by remember(context) {
        mutableStateOf(
            context.checkSelfPermission(
                Manifest.permission.READ_SMS
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var importEnabled by remember(context) {
        mutableStateOf(
            receivePermissionGranted &&
                preferences.getBoolean(SmsImportPreferences.KEY_ENABLED, false) &&
                preferences.getBoolean(SmsImportPreferences.KEY_DISCLOSURE_ACCEPTED, false)
        )
    }

    var isImporting by remember {
        mutableStateOf(false)
    }

    var permissionMessage by remember {
        mutableStateOf("")
    }

    var importSummary by remember {
        mutableStateOf("")
    }

    var importProgress by remember {
        mutableStateOf("")
    }
    var selectedStartDate by remember { mutableStateOf<Long?>(null) }
    var selectedEndDate by remember { mutableStateOf<Long?>(null) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var dateRangeError by remember { mutableStateOf("") }
    var showSmsDisclosure by remember { mutableStateOf(false) }
    var disclosureChecked by remember { mutableStateOf(false) }
    var pendingPermissionAction by remember { mutableStateOf("") }
    var showPermissionHelpDialog by remember { mutableStateOf(false) }
    var showResetSmsDialog by remember { mutableStateOf(false) }

    fun runInboxImport() {
        if (isImporting) return

        scope.launch {
            isImporting = true
            importSummary = ""
            importProgress = "Preparing SMS inbox..."
            permissionMessage = ""

            try {
                val result = SmsInboxImportService()
                    .importInbox(
                        context = context,
                        startDateMillis = selectedStartDate?.let(::startOfSelectedSmsDay),
                        endDateMillis = selectedEndDate?.let(::endOfSelectedSmsDay)
                    ) { scanned ->
                        importProgress = "Scanned $scanned messages. Checking transaction details..."
                    }

                importSummary = buildString {
                    appendLine(result.message)
                    appendLine("Messages scanned: ${result.scanned}")
                    appendLine("Drafts imported: ${result.imported}")
                    appendLine("Duplicates skipped: ${result.duplicates}")
                    appendLine("Bank balance alerts updated: ${result.balanceUpdates}")
                    appendLine("Non-transaction notifications ignored: ${result.skipped}")
                    append("Failed: ${result.failed}")
                }

            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                importSummary = exception.message
                    ?: "Unable to import SMS inbox."
            } finally {
                importProgress = ""
                isImporting = false
            }
        }
    }

    val receivePermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->

            receivePermissionGranted = granted

            if (granted) {
                importEnabled = true

                preferences.edit()
                    .putBoolean(
                        SmsImportPreferences.KEY_ENABLED,
                        true
                    )
                    .apply()

                permissionMessage =
                    "Automatic bank SMS import is enabled."
            } else {
                importEnabled = false

                preferences.edit()
                    .putBoolean(
                        SmsImportPreferences.KEY_ENABLED,
                        false
                    )
                    .apply()

                permissionMessage =
                    "SMS receiving permission denied."
            }
        }

    val readPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->

            readPermissionGranted = granted

            if (granted) {
                permissionMessage =
                    "Inbox permission granted. Starting import."
                runInboxImport()
            } else {
                permissionMessage =
                    "Inbox permission denied. Existing SMS cannot be imported."
            }
        }

    val smsPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        receivePermissionGranted = results[Manifest.permission.RECEIVE_SMS]
            ?: (context.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED)
        readPermissionGranted = results[Manifest.permission.READ_SMS]
            ?: (context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED)

        val receiveGranted = receivePermissionGranted
        val readGranted = readPermissionGranted
        importEnabled = receiveGranted &&
            preferences.getBoolean(SmsImportPreferences.KEY_DISCLOSURE_ACCEPTED, false)
        preferences.edit()
            .putBoolean(SmsImportPreferences.KEY_ENABLED, importEnabled)
            .apply()

        permissionMessage = buildString {
            append("SMS permissions: ")
            append(if (readGranted) "Inbox access allowed" else "Inbox access not allowed")
            append("; ")
            append(if (receiveGranted) "automatic SMS access allowed." else "automatic SMS access not allowed.")
            if (!readGranted || !receiveGranted) {
                append(" Open Android App info to review the permission settings.")
                showPermissionHelpDialog = true
            }
        }
    }

    fun openAppPermissionSettings() {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (exception: Exception) {
            Log.e("SmsImportSettings", "Unable to open app settings", exception)
            permissionMessage = "Could not open Android App info. Open Settings > Apps > Family Personal Accounting manually."
        }
    }

    // Activity Result launch can fail if Settings is leaving the foreground or the
    // ActivityResultRegistry is not in a launchable lifecycle state. Keep that
    // failure inside this optional feature instead of crashing the whole app.
    fun launchPermissionSafely(
        launcher: ActivityResultLauncher<String>,
        permission: String
    ) {
        try {
            launcher.launch(permission)
        } catch (exception: RuntimeException) {
            Log.e("SmsImportSettings", "Unable to launch SMS permission request", exception)
            permissionMessage = "Unable to open the Android SMS permission prompt. Please reopen Settings and try again."
        }
    }

    fun requestSmsPermissionAfterDisclosure(action: String) {
        if (preferences.getBoolean(SmsImportPreferences.KEY_DISCLOSURE_ACCEPTED, false)) {
            when (action) {
                "SETUP_BOTH" -> {
                    try {
                        smsPermissionsLauncher.launch(
                            arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
                        )
                    } catch (exception: RuntimeException) {
                        Log.e("SmsImportSettings", "Unable to launch SMS permission request", exception)
                        permissionMessage = "Android could not show the permission prompt. Open App permission settings below."
                        showPermissionHelpDialog = true
                    }
                }
                "READ_SMS" -> {
                    if (readPermissionGranted) runInboxImport()
                    else launchPermissionSafely(readPermissionLauncher, Manifest.permission.READ_SMS)
                }
                "RECEIVE_SMS" -> {
                    if (receivePermissionGranted) {
                        importEnabled = true
                        preferences.edit().putBoolean(SmsImportPreferences.KEY_ENABLED, true).apply()
                        permissionMessage = "Automatic SMS import enabled."
                    } else {
                        launchPermissionSafely(receivePermissionLauncher, Manifest.permission.RECEIVE_SMS)
                    }
                }
            }
        } else {
            pendingPermissionAction = action
            disclosureChecked = false
            showSmsDisclosure = true
        }
    }

    DisposableEffect(lifecycleOwner, context, preferences) {

        val observer = LifecycleEventObserver { _, event ->

            if (event == Lifecycle.Event.ON_RESUME) {

                val receiveGranted =
                    context.checkSelfPermission(
                        Manifest.permission.RECEIVE_SMS
                    ) == PackageManager.PERMISSION_GRANTED

                val readGranted =
                    context.checkSelfPermission(
                        Manifest.permission.READ_SMS
                    ) == PackageManager.PERMISSION_GRANTED

                receivePermissionGranted = receiveGranted
                readPermissionGranted = readGranted

                if (!receiveGranted) {
                    preferences.edit()
                        .putBoolean(
                            SmsImportPreferences.KEY_ENABLED,
                            false
                        )
                        .apply()

                    importEnabled = false
                } else {
                    importEnabled =
                        preferences.getBoolean(SmsImportPreferences.KEY_ENABLED, false) &&
                        preferences.getBoolean(SmsImportPreferences.KEY_DISCLOSURE_ACCEPTED, false)
                }
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (showSmsDisclosure) {
        AlertDialog(
            onDismissRequest = { showSmsDisclosure = false; pendingPermissionAction = "" },
            title = { Text("How Family Accounting uses SMS") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "If you allow access, the app reads SMS messages to identify bank and UPI transaction notifications for your personal and family accounts."
                    )
                    Text(
                        "Relevant financial messages (including completed transactions, amount-bearing reminders and failed-payment alerts) and extracted transaction details are stored locally on this device for your review. OTPs, promotional messages and unrelated notifications are filtered out. SMS content is not sent to a server by this app.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "SMS import is optional. You can turn off automatic import in Settings or use manual entry and bank statement import instead.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = disclosureChecked,
                            onCheckedChange = { disclosureChecked = it }
                        )
                        Text(
                            "I have read and agree to this SMS access disclosure.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = disclosureChecked,
                    onClick = {
                        preferences.edit()
                            .putBoolean(SmsImportPreferences.KEY_DISCLOSURE_ACCEPTED, true)
                            .apply()
                        val action = pendingPermissionAction
                        pendingPermissionAction = ""
                        showSmsDisclosure = false
                        when (action) {
                            "SETUP_BOTH" -> {
                                try {
                                    smsPermissionsLauncher.launch(
                                        arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
                                    )
                                } catch (exception: RuntimeException) {
                                    Log.e("SmsImportSettings", "Unable to launch SMS permission request", exception)
                                    permissionMessage = "Android could not show the permission prompt. Open App permission settings below."
                                    showPermissionHelpDialog = true
                                }
                            }
                            "READ_SMS" -> {
                                if (readPermissionGranted) runInboxImport()
                                else launchPermissionSafely(readPermissionLauncher, Manifest.permission.READ_SMS)
                            }
                            "RECEIVE_SMS" -> {
                                if (receivePermissionGranted) {
                                    importEnabled = true
                                    preferences.edit().putBoolean(SmsImportPreferences.KEY_ENABLED, true).apply()
                                    permissionMessage = "Automatic SMS import enabled."
                                } else {
                                    launchPermissionSafely(receivePermissionLauncher, Manifest.permission.RECEIVE_SMS)
                                }
                            }
                        }
                    }
                ) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSmsDisclosure = false
                    pendingPermissionAction = ""
                }) { Text("Not now") }
            }
        )
    }

    if (showResetSmsDialog) {
        AlertDialog(
            onDismissRequest = { if (!isImporting) showResetSmsDialog = false },
            title = { Text("Reset imported SMS drafts?") },
            text = {
                Text(
                    "This rebuilds only the unposted SMS review queue for the selected inbox date range. Posted vouchers are always preserved. Pending SMS outside the selected range are left untouched; legacy drafts without an inbox timestamp are preserved when a date range is selected. SMS messages remain in your Android inbox."
                )
            },
            confirmButton = {
                Button(
                    enabled = !isImporting,
                    onClick = {
                        showResetSmsDialog = false
                        scope.launch {
                            isImporting = true
                            importSummary = ""
                            importProgress = "Removing unposted SMS drafts..."
                            val database = DatabaseProvider.getDatabase(context.applicationContext)
                            val draftDao = database.draftTransactionDao()
                            val resetStartDateMillis = selectedStartDate?.let(::startOfSelectedSmsDay)
                            val resetEndDateMillis = selectedEndDate?.let(::endOfSelectedSmsDay)
                            fun isInsideResetRange(row: DraftTransactionEntity): Boolean {
                                val inboxReceivedAt = row.sourceInboxReceivedAtMillis
                                if (inboxReceivedAt == null) {
                                    // Older drafts have no provider identity. Preserve them for
                                    // a date-scoped reset rather than guessing from an editable date.
                                    return resetStartDateMillis == null && resetEndDateMillis == null
                                }
                                return (resetStartDateMillis == null || inboxReceivedAt >= resetStartDateMillis) &&
                                    (resetEndDateMillis == null || inboxReceivedAt <= resetEndDateMillis)
                            }
                            var previousPendingSms: List<DraftTransactionEntity> = emptyList()
                            var resetStarted = false
                            suspend fun restorePreviousQueue() {
                                if (!resetStarted || previousPendingSms.isEmpty()) return
                                // Restore only rows that collided with the previous queue. Newly
                                // received, unrelated SMS drafts are retained if inbox scanning
                                // partially succeeds before an error or cancellation.
                                withContext(NonCancellable + Dispatchers.IO) {
                                    val previousKeys = previousPendingSms.map(::smsDraftRecoveryKey).toSet()
                                    val currentRows = draftDao.getAll().first()
                                    currentRows
                                        .filter { row ->
                                            row.sourceType.equals("SMS", ignoreCase = true) &&
                                                row.status != "POSTED" &&
                                                row.postedVoucherId.isNullOrBlank() &&
                                                previousPendingSms.none { it.draftId == row.draftId } &&
                                                smsDraftRecoveryKey(row) in previousKeys
                                        }
                                        .forEach { draftDao.deleteById(it.draftId) }
                                    draftDao.insertAll(previousPendingSms)
                                }
                            }
                            try {
                                previousPendingSms = withContext(Dispatchers.IO) {
                                    draftDao.getAll().first().filter { row ->
                                        row.sourceType.equals("SMS", ignoreCase = true) &&
                                            row.status != "POSTED" &&
                                            row.postedVoucherId.isNullOrBlank() &&
                                            isInsideResetRange(row)
                                    }
                                }
                                // Mark recovery as active before the destructive operation:
                                // cancellation immediately after DELETE must still restore the snapshot.
                                resetStarted = true
                                val deleted = withContext(Dispatchers.IO) {
                                    draftDao.deleteUnpostedSmsDrafts(
                                        startDateMillis = resetStartDateMillis,
                                        endDateMillis = resetEndDateMillis
                                    )
                                }
                                importProgress = "Scanning inbox and rebuilding SMS review..."
                                val result = SmsInboxImportService().importInbox(
                                    context = context,
                                    startDateMillis = resetStartDateMillis,
                                    endDateMillis = resetEndDateMillis
                                ) { scanned ->
                                    importProgress = "Scanned $scanned messages. Rebuilding SMS review..."
                                }
                                val importFailed = result.failed > 0 ||
                                    result.message.contains("permission is not granted", ignoreCase = true)
                                if (importFailed) {
                                    restorePreviousQueue()
                                    importSummary = buildString {
                                        appendLine("SMS reset was not completed. Previous unposted SMS review rows were restored.")
                                        appendLine(result.message)
                                        appendLine("Messages scanned: ${result.scanned}")
                                        appendLine("New drafts imported: ${result.imported}")
                                        appendLine("Failed: ${result.failed}")
                                        append("Please check SMS access/inbox availability and retry. Posted vouchers were preserved.")
                                    }
                                } else {
                                    importSummary = buildString {
                                        appendLine("Reset complete: $deleted previous unposted SMS draft(s) in the selected inbox date range removed.")
                                        appendLine(result.message)
                                        appendLine("Messages scanned: ${result.scanned}")
                                        appendLine("Drafts imported: ${result.imported}")
                                        appendLine("Duplicates skipped: ${result.duplicates}")
                                        appendLine("Failed: ${result.failed}")
                                        append("Posted vouchers were preserved.")
                                    }
                                }
                            } catch (exception: CancellationException) {
                                restorePreviousQueue()
                                throw exception
                            } catch (exception: Exception) {
                                restorePreviousQueue()
                                importSummary = "SMS reset failed. Previous unposted SMS review rows were restored. " +
                                    (exception.message ?: "Unable to reset and re-import SMS drafts.")
                            } finally {
                                importProgress = ""
                                isImporting = false
                            }
                        }
                    }
                ) { Text("Reset & Fetch Again") }
            },
            dismissButton = {
                TextButton(enabled = !isImporting, onClick = { showResetSmsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPermissionHelpDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionHelpDialog = false },
            title = { Text("Android is blocking SMS access") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("If Android blocks SMS access after an APK installation, follow these steps:")
                    Text("1. Tap Open App Info below, or go to Settings > Apps > Family Personal Accounting.")
                    Text("2. On Android 13+, tap the three-dot menu (⋮) in the top-right corner. If Allow restricted settings appears, tap it and confirm with your phone PIN, pattern or fingerprint.")
                    Text("3. Return to App info > Permissions > SMS. Allow SMS access if Android makes the Allow option available.")
                    Text("4. Return to this screen and tap Set Up SMS Permissions again. The app refreshes permission status when you return.")
                    Text("Important: Android may not show Allow restricted settings on every device. READ_SMS and RECEIVE_SMS are hard-restricted permissions and also need installer allow-listing. The restricted-settings switch cannot override a missing installer allow-list. If Android still blocks SMS, an approved Play Store installation with an approved SMS declaration may be required.")
                    Text("Do not uninstall the app or clear its storage to troubleshoot; that may delete local accounting data. SMS is optional: manual vouchers, reports and bank-statement imports remain available.")
                }
            },
            confirmButton = {
                Button(onClick = {
                    showPermissionHelpDialog = false
                    openAppPermissionSettings()
                }) { Text("Open App Info") }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionHelpDialog = false }) { Text("Close") }
            }
        )
    }

    if (showStartDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedStartDate)
        DatePickerDialog(onDismissRequest = { showStartDatePicker = false }, confirmButton = { TextButton(onClick = { selectedStartDate = pickerState.selectedDateMillis; showStartDatePicker = false; dateRangeError = "" }) { Text("Select") } }, dismissButton = { TextButton(onClick = { showStartDatePicker = false }) { Text("Cancel") } }) { DatePicker(state = pickerState) }
    }
    if (showEndDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedEndDate)
        DatePickerDialog(onDismissRequest = { showEndDatePicker = false }, confirmButton = { TextButton(onClick = { selectedEndDate = pickerState.selectedDateMillis; showEndDatePicker = false; dateRangeError = "" }) { Text("Select") } }, dismissButton = { TextButton(onClick = { showEndDatePicker = false }) { Text("Cancel") } }) { DatePicker(state = pickerState) }
    }
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Text(
                text = "Bank SMS Import",
                style = MaterialTheme.typography.titleLarge
            )

            Text(
                text = "Set up both SMS permissions together. You can still use the app without SMS access; manual entry and bank statement import remain available.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = { requestSmsPermissionAfterDisclosure("SETUP_BOTH") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isImporting
            ) {
                Text("Set Up SMS Permissions")
            }
            OutlinedButton(
                onClick = { showPermissionHelpDialog = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isImporting
            ) {
                Text("How to enable restricted settings")
            }
            OutlinedButton(
                onClick = { openAppPermissionSettings() },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isImporting
            ) {
                Text("Open Android App Permission Settings")
            }

            Text(
                text = "Import recognised bank/UPI transaction SMS as drafts. Amount-bearing upcoming EMI/bill reminders and failed-payment alerts are retained as non-postable review items. OTPs, offers and unrelated notifications are ignored. Explicit bank balance-only SMS can update a saved bank account balance but never create a voucher."
            )

            Text(
                text = "Android inbox access is streamed one message at a time. The app classifies each message locally, keeps relevant financial evidence for review and filters unrelated notifications; it does not upload raw SMS to a server. New incoming messages are handled separately when automatic import is enabled.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "1. Automatic New SMS Import",
                style = MaterialTheme.typography.titleMedium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (importEnabled) {
                            "Automatic import enabled"
                        } else {
                            "Automatic import disabled"
                        }
                    )

                    Text(
                        text = if (receivePermissionGranted) {
                            "SMS receiving permission granted."
                        } else {
                            "SMS receiving permission required."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Switch(
                    checked = importEnabled,
                    onCheckedChange = { enabled ->

                        if (!enabled) {
                            importEnabled = false

                            preferences.edit()
                                .putBoolean(
                                    SmsImportPreferences.KEY_ENABLED,
                                    false
                                )
                                .apply()

                            permissionMessage =
                                "Automatic SMS import turned off."

                        } else {
                            requestSmsPermissionAfterDisclosure("RECEIVE_SMS")
                        }
                    }
                )
            }

            Text("Choose SMS date range", style = MaterialTheme.typography.titleMedium)
            Text("Only messages received within these dates will be scanned. Leave both blank to scan all available messages.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showStartDatePicker = true }, modifier = Modifier.weight(1f), enabled = !isImporting) { Text("From: " + (selectedStartDate?.let(::formatSmsDate) ?: "Any date")) }
                Button(onClick = { showEndDatePicker = true }, modifier = Modifier.weight(1f), enabled = !isImporting) { Text("To: " + (selectedEndDate?.let(::formatSmsDate) ?: "Any date")) }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { selectedStartDate = null; selectedEndDate = null; dateRangeError = "" }, enabled = !isImporting) { Text("Clear dates") }
            }
            if (dateRangeError.isNotBlank()) Text(dateRangeError, color = MaterialTheme.colorScheme.error)

            Text(
                text = "2. Import Existing SMS",
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = if (readPermissionGranted) {
                    "Inbox reading permission granted."
                } else {
                    "Permission is required to scan older messages."
                },
                style = MaterialTheme.typography.bodySmall
            )

            Button(
                onClick = {
                    if (selectedStartDate != null && selectedEndDate != null && selectedStartDate!! > selectedEndDate!!) {
                        dateRangeError = "Start date cannot be after end date."
                    } else {
                        dateRangeError = ""
                        requestSmsPermissionAfterDisclosure("READ_SMS")
                    }
                },
                enabled = !isImporting,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isImporting) {
                        "Importing SMS..."
                    } else if (readPermissionGranted) {
                        "Import Existing SMS"
                    } else {
                        "Allow Permission & Import SMS"
                    }
                )
            }

            OutlinedButton(
                onClick = {
                    if (selectedStartDate != null && selectedEndDate != null && selectedStartDate!! > selectedEndDate!!) {
                        dateRangeError = "Start date cannot be after end date."
                    } else {
                        dateRangeError = ""
                        showResetSmsDialog = true
                    }
                },
                enabled = !isImporting && readPermissionGranted,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reset Unposted SMS & Fetch Again")
            }
            Text(
                "Removes only unposted SMS review drafts before scanning the selected inbox date range. Posted vouchers and journal history are preserved.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isImporting) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = importProgress.ifBlank { "Scanning your SMS inbox..." },
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }

            if (permissionMessage.isNotBlank()) {
                Text(
                    text = permissionMessage,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (importSummary.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = importSummary,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Button(
                onClick = onOpenReview,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open SMS Draft Review")
            }

            Text(
                text = "Privacy: Matching messages are saved as drafts " +
                    "for your review. The app does not automatically " +
                    "post accounting entries. Duplicate transactions " +
                    "are skipped.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

private fun startOfSelectedSmsDay(value: Long): Long =
    java.time.Instant.ofEpochMilli(value).atZone(ZoneOffset.UTC).toLocalDate()
        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun endOfSelectedSmsDay(value: Long): Long =
    java.time.Instant.ofEpochMilli(value).atZone(ZoneOffset.UTC).toLocalDate().plusDays(1)
        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L

private fun formatSmsDate(value: Long): String =
    java.time.Instant.ofEpochMilli(value).atZone(ZoneOffset.UTC).toLocalDate()
        .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))


/** Stable identity used only to recover pre-reset SMS review rows after a failed scan. */
private fun smsDraftRecoveryKey(draft: DraftTransactionEntity): String =
    draft.sourceFingerprint?.takeIf { it.isNotBlank() }?.let { "FP:$it" }
        ?: listOf(
            draft.originalMessage.orEmpty(),
            draft.senderAddress.orEmpty(),
            draft.transactionDate.toString(),
            draft.amountPaise.toString(),
            draft.direction
        ).joinToString("|")
