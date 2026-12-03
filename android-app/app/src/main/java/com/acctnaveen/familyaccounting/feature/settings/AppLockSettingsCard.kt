package com.acctnaveen.familyaccounting.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.acctnaveen.familyaccounting.core.security.AppLockStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppLockSettingsCard(onAppLockChanged: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(AppLockStore.isEnabled(context)) }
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
            Button(onClick = { message = ""; showPinDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (enabled) "Change App PIN" else "Set App PIN")
            }
            if (enabled) {
                OutlinedButton(
                    onClick = {
                        message = ""
                        currentPin = ""
                        showPinDialog = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Manage PIN / Disable Lock") }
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
