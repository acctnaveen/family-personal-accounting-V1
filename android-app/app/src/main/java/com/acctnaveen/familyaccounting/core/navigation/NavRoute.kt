package com.acctnaveen.familyaccounting.core.navigation

sealed class NavRoute(
    val route: String
) {
    object Dashboard : NavRoute("dashboard")
    object Transactions : NavRoute("transactions")
    object Accounts : NavRoute("accounts")
    object Reports : NavRoute("reports")
    object MoneyOutflow : NavRoute("money_outflow")
    object Settings : NavRoute("settings")
    object ContactUs : NavRoute("contact_us")
}
