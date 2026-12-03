
package com.acctnaveen.familyaccounting

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import com.acctnaveen.familyaccounting.core.navigation.NavigationGraph
import com.acctnaveen.familyaccounting.core.ui.theme.FamilyAccountingTheme
import com.acctnaveen.familyaccounting.feature.welcome.WelcomeScreen

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val preferences = getSharedPreferences("family_accounting_preferences", MODE_PRIVATE)
        setContent {
            val systemDarkTheme = isSystemInDarkTheme()
            var darkTheme by remember {
                mutableStateOf(
                    preferences.getBoolean("dark_theme", systemDarkTheme)
                )
            }
            var showWelcome by remember {
                mutableStateOf(!preferences.getBoolean("welcome_seen", false))
            }
            FamilyAccountingTheme(darkTheme = darkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    if (showWelcome) {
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
}
