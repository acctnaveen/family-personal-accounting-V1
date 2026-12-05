package com.acctnaveen.familyaccounting.feature.permissions

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private const val SMS_PREFS = "sms_import_settings"
private const val SMS_DISCLOSURE_ACCEPTED = "sms_import_disclosure_accepted"

@Composable
fun PermissionSetupScreen(onContinue: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var readSmsGranted by remember { mutableStateOf(false) }
    var receiveSmsGranted by remember { mutableStateOf(false) }
    var disclosureAccepted by remember { mutableStateOf(false) }
    var showRestrictedHelp by remember { mutableStateOf(false) }
    var permissionMessage by remember { mutableStateOf("") }

    fun refreshPermissionStatus() {
        readSmsGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
        receiveSmsGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    DisposableEffect(lifecycleOwner) {
        refreshPermissionStatus()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshPermissionStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        readSmsGranted = results[Manifest.permission.READ_SMS]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED)
        receiveSmsGranted = results[Manifest.permission.RECEIVE_SMS]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED)
        permissionMessage = when {
            readSmsGranted && receiveSmsGranted -> "Both SMS permissions are enabled."
            readSmsGranted -> "Inbox reading is enabled. Automatic new-SMS detection still needs permission."
            receiveSmsGranted -> "Automatic SMS detection is enabled. Reading older inbox messages still needs permission."
            else -> "Android did not grant SMS access. You can review App permissions in Android Settings."
        }
        if (!readSmsGranted || !receiveSmsGranted) showRestrictedHelp = true
    }

    fun openAppSettings() {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
            )
        } catch (_: Exception) {
            permissionMessage = "Open Android Settings > Apps > Family Personal Accounting > Permissions."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.Start
    ) {
        Text("Set up app permissions", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "SMS access is optional. It is used only for your personal and family bank/UPI transaction import.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Why SMS access is requested", style = MaterialTheme.typography.titleMedium)
                Text("• Read SMS: scans older bank and UPI messages when you choose Import Existing SMS.")
                Text("• Receive SMS: detects new incoming bank transaction messages when automatic import is enabled.")
                Text("Relevant messages are processed on this device and saved for your review. The app does not automatically post accounting vouchers from a permission grant.")
                Text("SMS access is not required for manual vouchers, reports, or bank statement file imports.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = disclosureAccepted,
                        onCheckedChange = { disclosureAccepted = it }
                    )
                    Text(
                        "I have read and agree to this SMS access explanation.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Button(
                    onClick = {
                        context.getSharedPreferences(SMS_PREFS, android.content.Context.MODE_PRIVATE)
                            .edit().putBoolean(SMS_DISCLOSURE_ACCEPTED, true).apply()
                        try {
                            smsPermissionLauncher.launch(
                                arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
                            )
                        } catch (_: RuntimeException) {
                            permissionMessage = "Android could not show the SMS permission prompt. Open App permission settings below."
                            showRestrictedHelp = true
                        }
                    },
                    enabled = disclosureAccepted && (!readSmsGranted || !receiveSmsGranted),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Allow SMS Permissions")
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        PermissionStatusCard("Read SMS inbox", "Needed only to import existing bank/UPI messages.", readSmsGranted)
        Spacer(Modifier.height(10.dp))
        PermissionStatusCard("Receive new SMS", "Needed only for automatic detection of new bank transaction messages.", receiveSmsGranted)

        if (permissionMessage.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(permissionMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { openAppSettings() }, modifier = Modifier.fillMaxWidth()) {
            Text("Open Android App Permission Settings")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Android controls these permissions. The app cannot force-enable a permission that Android or the installer has blocked. If SMS is unavailable, you can still use the rest of the accounting app.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
            Text("Continue to app")
        }
    }

    if (showRestrictedHelp) {
        AlertDialog(
            onDismissRequest = { showRestrictedHelp = false },
            title = { Text("Android is restricting SMS access") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Read SMS and Receive SMS are restricted Android permissions. On some installation methods Android requires the installer to explicitly allow-list them.")
                    Text("If the permission is missing or disabled in App info, the app cannot bypass that restriction or switch it on itself. The 'Allow restricted settings' option is not a universal switch for SMS permissions.")
                    Text("Use an approved Play Store installation only after the app's SMS permission declaration has been accepted by Google Play. Do not uninstall this app or clear its storage to troubleshoot; that can put local accounting data at risk.")
                    Text("Until SMS access is available, manual vouchers and bank statement imports continue to work.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showRestrictedHelp = false
                    openAppSettings()
                }) { Text("Open App Info") }
            },
            dismissButton = {
                TextButton(onClick = { showRestrictedHelp = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PermissionStatusCard(title: String, description: String, granted: Boolean) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (granted) "Allowed" else "Not allowed",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
