package com.acctnaveen.familyaccounting.data.local.projection

/**
 * Read-only projection of a posted journal line. Amounts are always paise.
 * Nullable joined fields intentionally expose broken legacy relationships
 * to the integrity checker instead of silently hiding those records.
 */
data class PostedGlLine(
    val lineId: String,
    val entryId: String,
    val ledgerId: String,
    val debitAmountPaise: Long,
    val creditAmountPaise: Long,
    val postingDate: Long?,
    val postingSequence: Long?,
    val voucherId: String?,
    val financialYearId: String?,
    val voucherNumber: String?,
    val voucherType: String?,
    val voucherNarration: String?,
    val ledgerName: String?,
    val accountType: String?,
    val ledgerIsActive: Boolean?,
    val reversalOfVoucherId: String? = null,
    val correctsVoucherId: String? = null,
    val sourceType: String? = null
)
