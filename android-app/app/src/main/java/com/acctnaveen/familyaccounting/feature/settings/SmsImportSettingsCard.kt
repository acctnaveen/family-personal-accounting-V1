
package com.acctnaveen.familyaccounting.feature.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal object SmsImportPreferences {
    const val PREFS_NAME = "sms_import_settings"
    const val KEY_ENABLED = "sms_import_enabled"
}

@Composable
fun SmsImportSettingsCard() {

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val preferences = remember(context) {
        context.getSharedPreferences(
            SmsImportPreferences.PREFS_NAME,
            Context.MODE_PRIVATE
        )
    }

    var permissionGranted by remember(context) {
        mutableStateOf(
            context.checkSelfPermission(
                Manifest.permission.RECEIVE_SMS
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var importEnabled by remember(context) {
        mutableStateOf(
            permissionGranted &&
                preferences.getBoolean(
                    SmsImportPreferences.KEY_ENABLED,
                    false
                )
        )
    }

    var permissionMessage by remember {
        mutableStateOf("")
    }

    DisposableEffect(lifecycleOwner, context, preferences) {

        val observer = LifecycleEventObserver { _, event ->

            if (event == Lifecycle.Event.ON_RESUME) {

                val granted =
                    context.checkSelfPermission(
                        Manifest.permission.RECEIVE_SMS
                    ) == PackageManager.PERMISSION_GRANTED

                permissionGranted = granted

                if (!granted) {
                    // Revoking Android permission also clears user opt-in.
                    preferences.edit()
                        .putBoolean(
                            SmsImportPreferences.KEY_ENABLED,
                            false
                        )
                        .apply()

                    importEnabled = false

                    permissionMessage =
                        "SMS permission is not available. Import is disabled."

                } else {
                    // Restore only the user's previously saved preference.
                    importEnabled = preferences.getBoolean(
                        SmsImportPreferences.KEY_ENABLED,
                        false
                    )
                }
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->

        permissionGranted = granted

        if (granted) {
            importEnabled = true

            preferences.edit()
                .putBoolean(
                    SmsImportPreferences.KEY_ENABLED,
                    true
                )
                .apply()

            permissionMessage =
                "SMS permission granted. Transaction SMS import is enabled."
        } else {
            importEnabled = false

            preferences.edit()
                .putBoolean(
                    SmsImportPreferences.KEY_ENABLED,
                    false
                )
                .apply()

            permissionMessage =
                "SMS permission denied. Automatic SMS import is disabled."
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            Text(
                text = "Automatic Bank SMS Import",
                style = MaterialTheme.typography.titleLarge
            )

            Text(
                text = "Allow the app to detect supported bank and UPI " +
                    "transaction messages and create draft transactions."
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
                            "SMS Import Enabled"
                        } else {
                            "SMS Import Disabled"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        text = if (permissionGranted) {
                            "SMS permission is granted."
                        } else {
                            "Android SMS permission is required."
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
                                "Automatic SMS import has been turned off."

                        } else if (permissionGranted) {
                            importEnabled = true

                            preferences.edit()
                                .putBoolean(
                                    SmsImportPreferences.KEY_ENABLED,
                                    true
                                )
                                .apply()

                            permissionMessage =
                                "Automatic SMS import is enabled."

                        } else {
                            permissionLauncher.launch(
                                Manifest.permission.RECEIVE_SMS
                            )
                        }
                    }
                )
            }

            Text(
                text = "Privacy: Incoming messages are checked for supported " +
                    "transaction details. Matching transactions are saved as " +
                    "drafts for your review. The app will not automatically " +
                    "post accounting entries.",
                style = MaterialTheme.typography.bodySmall
            )

            if (permissionMessage.isNotBlank()) {
                Text(
                    text = permissionMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
