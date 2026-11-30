package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity

/**
 * Resolves original vouchers reversed by the app's immutable reversal vouchers.
 * Reversal links are encoded in the reversal narration for legacy compatibility.
 */
object FamilyExpenseReversalFilter {
    fun reversedOriginalVoucherIds(vouchers: List<VoucherEntity>): Set<String> =
        vouchers.asSequence()
            .filter { it.voucherType == "REVERSAL" }
            .mapNotNull { reversal ->
                vouchers.firstOrNull { original ->
                    original.voucherId != reversal.voucherId &&
                        reversal.narration.startsWith("Reversal of ${original.voucherNumber} |")
                }?.voucherId
            }
            .toSet()
}
