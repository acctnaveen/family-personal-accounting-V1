
package com.acctnaveen.familyaccounting.core.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.acctnaveen.familyaccounting.feature.accounts.AccountsScreen
import com.acctnaveen.familyaccounting.feature.dashboard.DashboardScreen
import com.acctnaveen.familyaccounting.feature.reports.ReportsHubScreen
import com.acctnaveen.familyaccounting.feature.settings.SettingsScreen
import com.acctnaveen.familyaccounting.feature.transactions.TransactionsScreen

@Composable
fun NavigationGraph(
    isDarkTheme: Boolean,
    onThemeChanged: (Boolean) -> Unit
) {

    val navController = rememberNavController()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            NavigationBar {

                BottomNavItem.items.forEach { item ->

                    NavigationBarItem(
                        selected = currentRoute == item.route,
                        onClick = {
                            navController.navigate(item.route) {
                                popUpTo(navController.graph.startDestinationId) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label
                            )
                        },
                        label = {
                            Text(item.label)
                        }
                    )
                }
            }
        }
    ) { innerPadding ->

        NavHost(
            navController = navController,
            startDestination = NavRoute.Dashboard.route,
            modifier = Modifier.padding(innerPadding)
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
                ReportsHubScreen()
            }

            composable(NavRoute.Settings.route) {
                SettingsScreen(
                    isDarkTheme = isDarkTheme,
                    onThemeChanged = onThemeChanged
                )
            }
        }
    }
}
