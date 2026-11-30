package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class VoucherNumberGeneratorTest {

    private val voucherDate = LocalDate.of(2026, 11, 30)
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    @Test
    fun generatesFirstNumberForEachVoucherType() {
        assertEquals(
            "RV-2026-00001",
            VoucherNumberGenerator.nextNumber("RECEIPT", voucherDate, emptyList())
        )
        assertEquals(
            "PV-2026-00001",
            VoucherNumberGenerator.nextNumber("PAYMENT", voucherDate, emptyList())
        )
        assertEquals(
            "CV-2026-00001",
            VoucherNumberGenerator.nextNumber("CONTRA", voucherDate, emptyList())
        )
        assertEquals(
            "JV-2026-00001",
            VoucherNumberGenerator.nextNumber("JOURNAL", voucherDate, emptyList())
        )
    }

    @Test
    fun incrementsFromHighestExistingSequenceForSameTypeAndYear() {
        val existing = listOf(
            voucher("PV-2026-00002", "PAYMENT"),
            voucher("PV-2026-00009", "PAYMENT"),
            voucher("RV-2026-00015", "RECEIPT"),
            voucher("PV-2025-00099", "PAYMENT"),
            voucher("CUSTOM-001", "PAYMENT")
        )

        assertEquals(
            "PV-2026-00010",
            VoucherNumberGenerator.nextNumber("PAYMENT", voucherDate, existing)
        )
    }


    @Test
    fun supportsVoucherSequencesLargerThanIntegerRange() {
        val existing = listOf(
            voucher("PV-2026-2147483648", "PAYMENT")
        )

        assertEquals(
            "PV-2026-2147483649",
            VoucherNumberGenerator.nextNumber("PAYMENT", voucherDate, existing)
        )
    }

    private fun voucher(number: String, type: String) = VoucherEntity(
        voucherId = number,
        voucherNumber = number,
        voucherType = type,
        voucherDate = voucherDate,
        narration = "Test"
    )
}
