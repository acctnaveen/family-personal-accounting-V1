package com.acctnaveen.familyaccounting.core.security

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppLockScreen(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    val lockout = AppLockStore.lockoutRemainingMillis(context)
    val biometricEnabled = AppLockStore.isBiometricEnabled(context)
    val biometricAvailable = remember(context) {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Family & Personal Accounting", style = MaterialTheme.typography.headlineSmall)
                Text("Enter your app PIN to continue.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { value -> if (value.length <= 12 && value.all(Char::isDigit)) pin = value },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("6 to 12 digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true
                )
                if (biometricEnabled) {
                    Button(
                        onClick = {
                            val activity = context.findFragmentActivity()
                            if (activity == null) {
                                message = "Biometric unlock is unavailable here. Enter your app PIN."
                            } else if (!biometricAvailable) {
                                message = "Biometric unlock is unavailable. Enter your app PIN."
                            } else {
                                val prompt = BiometricPrompt(
                                    activity,
                                    ContextCompat.getMainExecutor(activity),
                                    object : BiometricPrompt.AuthenticationCallback() {
                                        override fun onAuthenticationSucceeded(
                                            result: BiometricPrompt.AuthenticationResult
                                        ) {
                                            pin = ""
                                            onUnlocked()
                                        }

                                        override fun onAuthenticationError(
                                            errorCode: Int,
                                            errString: CharSequence
                                        ) {
                                            message = if (
                                                errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                                                errorCode == BiometricPrompt.ERROR_USER_CANCELED
                                            ) {
                                                "Enter your app PIN to continue."
                                            } else {
                                                errString.toString()
                                            }
                                        }

                                        override fun onAuthenticationFailed() {
                                            message = "Biometric not recognised. Try again or use your app PIN."
                                        }
                                    }
                                )
                                val promptInfo = BiometricPrompt.PromptInfo.Builder()
                                    .setTitle("Unlock Family & Personal Accounting")
                                    .setSubtitle("Verify your fingerprint or face")
                                    .setAllowedAuthenticators(
                                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                                    )
                                    .setNegativeButtonText("Use app PIN")
                                    .build()
                                prompt.authenticate(promptInfo)
                            }
                        },
                        enabled = !checking && biometricAvailable,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Unlock with fingerprint or face")
                    }
                    if (!biometricAvailable) {
                        Text(
                            "Biometric authentication is unavailable on this device. Use your app PIN.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
                Button(
                    onClick = {
                        checking = true
                        message = ""
                        scope.launch {
                            val accepted = withContext(Dispatchers.Default) {
                                AppLockStore.verifyPin(context, pin.toCharArray())
                            }
                            checking = false
                            pin = ""
                            if (accepted) onUnlocked()
                            else {
                                val remaining = AppLockStore.lockoutRemainingMillis(context)
                                message = if (remaining > 0L) "Too many incorrect attempts. Try again in 30 seconds." else "Incorrect PIN. Please try again."
                            }
                        }
                    },
                    enabled = !checking && pin.length in 6..12,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (checking) "Checking..." else "Unlock") }
                if (lockout > 0L) Text("Temporarily locked after repeated incorrect attempts. Please wait before trying again.", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current != null) {
        if (current is FragmentActivity) return current
        current = (current as? ContextWrapper)?.baseContext
    }
    return null
}
