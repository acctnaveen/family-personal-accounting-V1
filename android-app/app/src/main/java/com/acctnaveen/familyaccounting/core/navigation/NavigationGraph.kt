
package com.acctnaveen.familyaccounting.core.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.acctnaveen.familyaccounting.feature.accounts.AccountsScreen
import com.acctnaveen.familyaccounting.feature.dashboard.DashboardScreen
import com.acctnaveen.familyaccounting.feature.reports.ReportsScreen
import com.acctnaveen.familyaccounting.feature.settings.SettingsScreen
import com.acctnaveen.familyaccounting.feature.transactions.TransactionsScreen

@Composable
fun NavigationGraph() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = NavRoute.Dashboard.route
    ) {
        composable(NavRoute.Dashboard.route) {
            DashboardScreen()
        }

        composable(NavRoute.Transactions.route) {
            TransactionsScreen()
        }

        composable(NavRoute.Accounts.route) {
            AccountsScreen()
        }

        composable(NavRoute.Reports.route) {
            ReportsScreen()
        }

        composable(NavRoute.Settings.route) {
            SettingsScreen()
        }
    }
}
