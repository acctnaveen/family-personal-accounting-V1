
package com.acctnaveen.familyaccounting.core.navigation

data class BottomNavItem(
    val route: String,
    val label: String
) {
    companion object {
        val items = listOf(
            BottomNavItem(NavRoute.Dashboard.route, "Home"),
            BottomNavItem(NavRoute.Transactions.route, "Transactions"),
            BottomNavItem(NavRoute.Accounts.route, "Accounts"),
            BottomNavItem(NavRoute.Reports.route, "Reports"),
            BottomNavItem(NavRoute.Settings.route, "Settings")
        )
    }
}
