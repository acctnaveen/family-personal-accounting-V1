package com.acctnaveen.familyaccounting.core.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

data class BottomNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    companion object {
        val items = listOf(
            BottomNavItem(NavRoute.Dashboard.route, "Home", Icons.Outlined.Dashboard),
            BottomNavItem(NavRoute.Transactions.route, "Activity", Icons.Outlined.ReceiptLong),
            BottomNavItem(NavRoute.Accounts.route, "Accounts", Icons.Outlined.AccountBalanceWallet),
            BottomNavItem(NavRoute.Reports.route, "Reports", Icons.Outlined.Assessment),
            BottomNavItem(NavRoute.Settings.route, "Settings", Icons.Outlined.Settings)
        )
    }
}
