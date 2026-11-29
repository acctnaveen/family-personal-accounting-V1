package com.acctnaveen.familyaccounting

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.acctnaveen.familyaccounting.core.theme.FamilyAccountingTheme
import com.acctnaveen.familyaccounting.feature.dashboard.DashboardScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {

            FamilyAccountingTheme {

                DashboardScreen()

            }
        }
    }
}
