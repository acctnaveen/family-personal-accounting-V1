package com.acctnaveen.familyaccounting.domain.accounting

/**
 * Identifies system-generated year-end P&L transfers. Legacy versions stored
 * these as JOURNAL vouchers with a stable narration prefix; new versions use
 * the dedicated YEAR_END_CLOSE type.
 */
object AccountingVoucherClassification {
    fun isYearEndClosingVoucher(
        voucherType: String?,
        narration: String?
    ): Boolean {
        if (voucherType.equals(VoucherType.YEAR_END_CLOSE.name, ignoreCase = true)) {
            return true
        }
        return voucherType.equals(VoucherType.JOURNAL.name, ignoreCase = true) &&
            narration?.startsWith("Year-end P&L closing for", ignoreCase = true) == true
    }
}
