package com.acctnaveen.familyaccounting.domain.accounting

import java.util.Locale

/**
 * Canonical bank labels used only for matching bank identity.
 * Sender IDs and display labels are aliases, not separate bank accounts.
 */
object BankIdentityNormalizer {
    fun canonicalize(value: String): String {
        val compact = value.uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")
        return when {
            compact.contains("HDFC") -> "HDFC Bank"
            compact.contains("STATEBANK") || compact == "SBI" || compact.startsWith("SBIN") -> "State Bank of India"
            compact.contains("PUNJABNATIONAL") || compact == "PNB" || compact.startsWith("PNB") -> "Punjab National Bank"
            compact.contains("ICICI") -> "ICICI Bank"
            compact.contains("AXIS") -> "Axis Bank"
            compact.contains("KOTAK") -> "Kotak Mahindra Bank"
            compact.contains("BANKOFBARODA") || compact == "BOB" -> "Bank of Baroda"
            compact.contains("CANARA") -> "Canara Bank"
            compact.contains("UNIONBANK") -> "Union Bank of India"
            compact.contains("IDFC") -> "IDFC FIRST Bank"
            compact.contains("INDUSIND") -> "IndusInd Bank"
            compact.contains("YESBANK") -> "YES Bank"
            compact.contains("FEDERAL") -> "Federal Bank"
            compact.contains("IDBI") -> "IDBI Bank"
            compact.contains("BANDHAN") -> "Bandhan Bank"
            compact.contains("AUSMALL") || compact == "AUBANK" -> "AU Small Finance Bank"
            compact.contains("PAYTM") -> "Paytm Payments Bank"
            compact.contains("AIRTEL") -> "Airtel Payments Bank"
            else -> value.trim().replace(Regex("\\s+"), " ")
        }
    }
}
