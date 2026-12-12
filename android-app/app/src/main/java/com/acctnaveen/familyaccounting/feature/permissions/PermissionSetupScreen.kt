package com.acctnaveen.familyaccounting.feature.permissions

import com.acctnaveen.familyaccounting.core.ui.components.FinanceScreenHero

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
        FinanceScreenHero(
            eyebrow = "SECURE FIRST-TIME SETUP",
            title = "Set Up App Permissions",
            description = "SMS access is optional and is used only for personal and family bank/UPI transaction import. Permission never posts a voucher by itself."
        )
        Spacer(Modifier.height(16.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Why SMS access is requested", style = MaterialTheme.typography.titleMedium)
                Text("• Read SMS: scans older bank and UPI messages when you choose Import Existing SMS.")
                Text("• Receive SMS: detects new incoming bank transaction messages when automatic import is enabled.")
                Text("Relevant messages are processed on this device and saved for your review. The app does not automatically post accounting vouchers from a permission grant.")
                Text("SMS access is not required for manual vouchers, reports, or bank statement file imports.")
                TextButton(
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://acctnaveen.github.io/family-personal-accounting-V1/privacy-policy/")
                                )
                            )
                        } catch (_: Exception) {
                            permissionMessage = "Privacy policy: https://acctnaveen.github.io/family-personal-accounting-V1/privacy-policy/"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Read Privacy Policy")
                }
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
        OutlinedButton(onClick = { showRestrictedHelp = true }, modifier = Modifier.fillMaxWidth()) {
            Text("How to enable restricted settings")
        }
        Spacer(Modifier.height(8.dp))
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
                    Text("Try these steps on Android 13 and newer if SMS permission is blocked after installing an APK:")
                    Text("1. Open Settings > Apps > Family Personal Accounting > App info. If needed, tap See all apps first.")
                    Text("2. Tap the three-dot menu (⋮) in the top-right corner. If you see Allow restricted settings, tap it.")
                    Text("3. Confirm with your phone PIN, pattern or fingerprint. Then return to App info > Permissions > SMS and try Allow.")
                    Text("4. Return to this app and tap Allow SMS Permissions again. The app refreshes permission status when you return.")
                    Text("Important: Android may not show Allow restricted settings on every phone. READ_SMS and RECEIVE_SMS are hard-restricted permissions; Android also requires the installer to allow-list them. A Settings toggle cannot override a missing installer allow-list. In that case, install from an approved Play Store release after the SMS permission declaration is approved.")
                    Text("Never uninstall the app or clear its storage to troubleshoot. Your accounting data stays on this phone. Manual vouchers, reports and bank-statement imports remain available without SMS access.")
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
