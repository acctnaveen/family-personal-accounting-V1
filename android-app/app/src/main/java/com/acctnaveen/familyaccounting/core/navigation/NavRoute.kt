package com.acctnaveen.familyaccounting.core.navigation

sealed class NavRoute(
    val route: String
) {
    object Dashboard : NavRoute("dashboard")
    object Transactions : NavRoute("transactions")
    object QuickAdd : NavRoute("task/quick_add")
    object NewVoucher : NavRoute("task/new_voucher")
    object VoucherHistory : NavRoute("task/voucher_history")
    object SmsReview : NavRoute("task/sms_review")
    object Accounts : NavRoute("accounts")
    object Reports : NavRoute("reports")
    object MoneyOutflow : NavRoute("money_outflow")
    object Settings : NavRoute("settings")
    object ContactUs : NavRoute("contact_us")
    object PrivacyPolicy : NavRoute("privacy_policy")
}
