package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import java.time.Instant
import java.time.ZoneId

/**
 * Sequential voucher numbering, e.g. PV-2026-00001.
 * The caller allocates the number inside a Room transaction.
 */
object VoucherNumberGenerator {
    fun nextNumber(
        voucherType: String,
        voucherDateMillis: Long,
        existingVouchers: List<VoucherEntity>
    ): String {
        val stem = numberStem(voucherType, voucherDateMillis)
        val lastSequence = existingVouchers.asSequence()
            .map { it.voucherNumber.trim().uppercase() }
            .filter { it.startsWith(stem) }
            .mapNotNull { it.removePrefix(stem).toLongOrNull() }
            .maxOrNull() ?: 0L
        check(lastSequence < Long.MAX_VALUE) {
            "Voucher number sequence is exhausted for $stem"
        }
        return "$stem${(lastSequence + 1L).toString().padStart(5, '0')}"
    }

    fun numberStem(voucherType: String, voucherDateMillis: Long): String {
        val year = Instant.ofEpochMilli(voucherDateMillis)
            .atZone(ZoneId.of("Asia/Kolkata"))
            .year
        val prefix = when (voucherType.uppercase()) {
            "RECEIPT" -> "RV"
            "PAYMENT" -> "PV"
            "CONTRA" -> "CV"
            "JOURNAL" -> "JV"
            "SALES" -> "SV"
            "PURCHASE" -> "PU"
            "YEAR_END_CLOSE" -> "YC"
            "OPENING_BALANCE" -> "OB"
            else -> voucherType.uppercase().filter { it.isLetterOrDigit() }
                .take(3).ifBlank { "VCH" }
        }
        return "$prefix-$year-"
    }
}
