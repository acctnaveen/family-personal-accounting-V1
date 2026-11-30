package com.acctnaveen.familyaccounting

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.acctnaveen.familyaccounting.core.navigation.NavigationGraph
import com.acctnaveen.familyaccounting.core.ui.theme.FamilyAccountingTheme
import com.acctnaveen.familyaccounting.feature.welcome.WelcomeScreen

class MainActivity : FragmentActivity() {

    private var unlockUi: ((Boolean) -> Unit)? = null
    private var isAuthenticating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val preferences = getSharedPreferences("family_accounting_preferences", MODE_PRIVATE)
        val lockEnabled = preferences.getBoolean("app_lock_enabled", false)
        setContent {
            val systemDarkTheme = isSystemInDarkTheme()
            var darkTheme by remember {
                mutableStateOf(preferences.getBoolean("dark_theme", systemDarkTheme))
            }
            var showWelcome by remember {
                mutableStateOf(!preferences.getBoolean("welcome_seen", false))
            }
            var unlocked by remember { mutableStateOf(!lockEnabled) }
            unlockUi = { unlocked = it }

            FamilyAccountingTheme(darkTheme = darkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    if (!unlocked) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Family Accounting is locked", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                "Unlock with your device fingerprint, face, PIN, pattern or password.",
                                modifier = Modifier.padding(vertical = 16.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(onClick = { authenticateUser() }, modifier = Modifier.fillMaxWidth()) {
                                Text("Unlock app")
                            }
                        }
                    } else if (showWelcome) {
                        WelcomeScreen(
                            onContinue = {
                                preferences.edit().putBoolean("welcome_seen", true).apply()
                                showWelcome = false
                            }
                        )
                    } else {
                        NavigationGraph(
                            isDarkTheme = darkTheme,
                            onThemeChanged = { enabled ->
                                darkTheme = enabled
                                preferences.edit().putBoolean("dark_theme", enabled).apply()
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val enabled = getSharedPreferences("family_accounting_preferences", MODE_PRIVATE)
            .getBoolean("app_lock_enabled", false)
        if (enabled) {
            val keyguard = getSystemService(android.app.KeyguardManager::class.java)
            if (keyguard?.isDeviceSecure != true) {
                // Avoid permanently locking the owner out if the device screen lock is removed.
                getSharedPreferences("family_accounting_preferences", MODE_PRIVATE)
                    .edit().putBoolean("app_lock_enabled", false).apply()
                unlockUi?.invoke(true)
                return
            }
            unlockUi?.invoke(false)
            if (!isAuthenticating) authenticateUser()
        } else {
            unlockUi?.invoke(true)
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && getSharedPreferences(
                "family_accounting_preferences", MODE_PRIVATE
            ).getBoolean("app_lock_enabled", false)
        ) {
            unlockUi?.invoke(false)
        }
    }

    private fun authenticateUser() {
        if (isAuthenticating) return
        isAuthenticating = true
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    isAuthenticating = false
                    unlockUi?.invoke(true)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    isAuthenticating = false
                }
            }
        )
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Family Accounting")
            .setSubtitle("Authenticate to access your financial records")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(
                androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }
        prompt.authenticate(builder.build())
    }
}
