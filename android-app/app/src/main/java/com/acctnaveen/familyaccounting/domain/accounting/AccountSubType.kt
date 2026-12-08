package com.acctnaveen.familyaccounting.domain.accounting

/**
 * Stable accounting semantics stored on LedgerEntity.accountSubType.
 * Values are persisted as strings for Room/backup compatibility.
 */
object AccountSubType {
    const val GENERAL = "GENERAL"
    const val UNCLASSIFIED = "UNCLASSIFIED"
    const val CASH_EQUIVALENT = "CASH_EQUIVALENT"
    const val INVESTMENT = "INVESTMENT"
    const val FINANCING_RECEIVABLE = "FINANCING_RECEIVABLE"
    const val BORROWING = "BORROWING"
    const val OPERATING_PAYABLE = "OPERATING_PAYABLE"
    const val CAPITAL = "CAPITAL"
    const val OPERATING = "OPERATING"

    fun optionsFor(accountType: String): List<String> = when (accountType.trim().uppercase()) {
        "ASSET" -> listOf(CASH_EQUIVALENT, INVESTMENT, FINANCING_RECEIVABLE, UNCLASSIFIED, GENERAL)
        "LIABILITY" -> listOf(BORROWING, OPERATING_PAYABLE, UNCLASSIFIED, GENERAL)
        "EQUITY" -> listOf(CAPITAL, UNCLASSIFIED, GENERAL)
        "INCOME", "EXPENSE" -> listOf(OPERATING, UNCLASSIFIED, GENERAL)
        else -> listOf(GENERAL, UNCLASSIFIED)
    }

    fun label(value: String): String = when (value) {
        CASH_EQUIVALENT -> "Cash & cash equivalents"
        INVESTMENT -> "Investment / fixed asset"
        FINANCING_RECEIVABLE -> "Loan given / financing receivable"
        BORROWING -> "Borrowing / loan taken"
        OPERATING_PAYABLE -> "Operating payable"
        CAPITAL -> "Capital / equity financing"
        OPERATING -> "Operating activity"
        UNCLASSIFIED -> "Unclassified (review required)"
        else -> "Inherit from parent / general"
    }
}
