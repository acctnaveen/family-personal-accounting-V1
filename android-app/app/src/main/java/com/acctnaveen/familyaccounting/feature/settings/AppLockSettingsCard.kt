package com.acctnaveen.familyaccounting.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.acctnaveen.familyaccounting.core.security.AppLockStore
import androidx.biometric.BiometricManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppLockSettingsCard(onAppLockChanged: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(AppLockStore.isEnabled(context)) }
    var biometricEnabled by remember { mutableStateOf(AppLockStore.isBiometricEnabled(context)) }
    val biometricAvailable = remember(context) {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }
    var showPinDialog by remember { mutableStateOf(false) }
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("App Lock", style = MaterialTheme.typography.titleLarge)
            Text(
                if (enabled) "PIN protection is enabled. The app locks again when you leave it and return."
                else "Protect your personal financial records with a 6 to 12 digit app PIN.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Biometric unlock", style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            !enabled -> "Set an app PIN before enabling fingerprint or face unlock."
                            !biometricAvailable -> "No enrolled biometric is available on this device. You can continue using your app PIN."
                            biometricEnabled -> "Enabled. Your device verifies your fingerprint or face; the app does not store biometric data."
                            else -> "Optional fingerprint or face unlock. Your app PIN remains available."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = biometricEnabled,
                    enabled = enabled && (biometricAvailable || biometricEnabled),
                    onCheckedChange = { requested ->
                        if (requested && !biometricAvailable) {
                            message = "Enroll a fingerprint or face in Android settings first."
                        } else {
                            AppLockStore.setBiometricEnabled(context, requested)
                            biometricEnabled = requested
                            message = ""
                        }
                    }
                )
            }
            Button(onClick = { message = ""; showPinDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (enabled) "Change or Disable App PIN" else "Set App PIN")
            }
            if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!working) {
                    showPinDialog = false
                    currentPin = ""
                    newPin = ""
                    confirmPin = ""
                }
            },
            title = { Text(if (enabled) "Change or disable app PIN" else "Set app PIN") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (enabled) {
                        OutlinedTextField(value = currentPin, onValueChange = { if (it.length <= 12 && it.all(Char::isDigit)) currentPin = it }, label = { Text("Current PIN") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(value = newPin, onValueChange = { if (it.length <= 12 && it.all(Char::isDigit)) newPin = it }, label = { Text("New PIN (6 to 12 digits)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = confirmPin, onValueChange = { if (it.length <= 12 && it.all(Char::isDigit)) confirmPin = it }, label = { Text("Confirm new PIN") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (enabled) {
                        TextButton(
                            enabled = !working && currentPin.length in 6..12,
                            onClick = {
                                working = true
                                scope.launch {
                                    val removed = withContext(Dispatchers.Default) {
                                        AppLockStore.disablePin(context, currentPin.toCharArray())
                                    }
                                    working = false
                                    if (removed) {
                                        enabled = false
                                        biometricEnabled = false
                                        onAppLockChanged(false)
                                        showPinDialog = false
                                        currentPin = ""
                                        newPin = ""
                                        confirmPin = ""
                                    } else message = "Current PIN is incorrect or temporarily locked."
                                }
                            }
                        ) { Text("Disable App Lock") }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !working && newPin.length in 6..12 && newPin == confirmPin && (!enabled || currentPin.length in 6..12),
                    onClick = {
                        working = true
                        scope.launch {
                            val saved = withContext(Dispatchers.Default) {
                                val currentValid = !enabled || AppLockStore.verifyPin(context, currentPin.toCharArray())
                                if (currentValid) AppLockStore.setPin(context, newPin.toCharArray())
                                currentValid
                            }
                            working = false
                            if (saved) {
                                enabled = true
                                onAppLockChanged(true)
                                showPinDialog = false
                                currentPin = ""
                                newPin = ""
                                confirmPin = ""
                                message = "App PIN saved."
                            } else message = "Current PIN is incorrect or temporarily locked."
                        }
                    }
                ) { Text("Save PIN") }
            },
            dismissButton = {
                TextButton(
                    enabled = !working,
                    onClick = {
                        showPinDialog = false
                        currentPin = ""
                        newPin = ""
                        confirmPin = ""
                    }
                ) { Text("Cancel") }
            }
        )
    }
}
