package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class VoucherNumberGeneratorTest {

    private val voucherDate = LocalDate.of(2026, 11, 30)
        .atStartOfDay(ZoneId.of("Asia/Kolkata"))
        .toInstant()
        .toEpochMilli()

    @Test
    fun openingBalanceUsesDedicatedSequentialVoucherNumberPrefix() {
        assertEquals("OB-2026-", VoucherNumberGenerator.numberStem("OPENING_BALANCE", voucherDate))
        assertEquals(
            "OB-2026-00001",
            VoucherNumberGenerator.nextNumber("OPENING_BALANCE", voucherDate, emptyList())
        )
        assertEquals(
            "OB-2026-00005",
            VoucherNumberGenerator.nextNumber(
                "OPENING_BALANCE",
                voucherDate,
                listOf(voucher("OB-2026-00004", "OPENING_BALANCE"))
            )
        )
    }

    @Test
    fun voucherYearUsesIndianCalendarEvenWhenDeviceTimezoneIsUtc() {
        // 31 Dec 2026, 19:00 UTC is already 1 Jan 2027 in India.
        val instant = Instant.parse("2026-12-31T19:00:00Z").toEpochMilli()
        assertEquals("PV-2027-", VoucherNumberGenerator.numberStem("PAYMENT", instant))
    }

    @Test
    fun yearEndCloseUsesDedicatedVoucherNumberPrefix() {
        val stem = VoucherNumberGenerator.numberStem("YEAR_END_CLOSE", 1_800_000_000_000L)
        assertTrue(stem.startsWith("YC-"))
    }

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
        assertEquals("SV-2026-00001", VoucherNumberGenerator.nextNumber("SALES", voucherDate, emptyList()))
        assertEquals("PU-2026-00001", VoucherNumberGenerator.nextNumber("PURCHASE", voucherDate, emptyList()))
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


    @Test
    fun ignoresMalformedAndOtherYearVoucherNumbers() {
        val existing = listOf(
            voucher(" PV-2026-00004 ", "PAYMENT"),
            voucher("pv-2026-00008", "PAYMENT"),
            voucher("PV-2026-00009X", "PAYMENT"),
            voucher("PV-2025-99999", "PAYMENT"),
            voucher("RV-2026-00099", "RECEIPT")
        )

        assertEquals(
            "PV-2026-00009",
            VoucherNumberGenerator.nextNumber("PAYMENT", voucherDate, existing)
        )
    }

    @Test
    fun throwsWhenVoucherSequenceIsExhausted() {
        val existing = listOf(
            voucher("PV-2026-${Long.MAX_VALUE}", "PAYMENT")
        )

        try {
            VoucherNumberGenerator.nextNumber("PAYMENT", voucherDate, existing)
            throw AssertionError("Expected exhausted sequence to be rejected")
        } catch (expected: IllegalStateException) {
            assertEquals(
                "Voucher number sequence is exhausted for PV-2026-",
                expected.message
            )
        }
    }

    @Test
    fun usesSafeFallbackForUnknownVoucherType() {
        assertEquals(
            "VCH-2026-00001",
            VoucherNumberGenerator.nextNumber(" !!! ", voucherDate, emptyList())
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
