package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class IndianDateTimeTest {
    @Test
    fun datePickerDateIncludesTheEntireIndianLocalDay() {
        val selectedDate = LocalDate.of(2026, 12, 5)
        val pickerMillis = selectedDate.atStartOfDay(ZoneOffset.UTC)
            .toInstant().toEpochMilli()

        val cutoff = IndianDateTime.datePickerMillisToEndOfDay(pickerMillis)

        assertEquals(
            selectedDate,
            Instant.ofEpochMilli(cutoff).atZone(IndianDateTime.zone).toLocalDate()
        )
        assertEquals(23, Instant.ofEpochMilli(cutoff).atZone(IndianDateTime.zone).hour)
        assertEquals(59, Instant.ofEpochMilli(cutoff).atZone(IndianDateTime.zone).minute)
        assertEquals(59, Instant.ofEpochMilli(cutoff).atZone(IndianDateTime.zone).second)
    }

    @Test
    fun datePickerRoundTripUsesIndianCalendarDate() {
        val selectedDate = LocalDate.of(2026, 4, 1)
        val pickerMillis = selectedDate.atStartOfDay(ZoneOffset.UTC)
            .toInstant().toEpochMilli()
        val endOfDay = IndianDateTime.datePickerMillisToEndOfDay(pickerMillis)

        assertEquals(
            pickerMillis,
            IndianDateTime.epochMillisToDatePickerMillis(endOfDay)
        )
    }

    @Test
    fun todayCutoffUsesIndianDateNearUtcMidnight() {
        val now = Instant.parse("2026-12-04T20:00:00Z").toEpochMilli()
        val cutoff = IndianDateTime.todayEndOfDay(now)

        assertEquals(
            LocalDate.of(2026, 12, 5),
            Instant.ofEpochMilli(cutoff).atZone(IndianDateTime.zone).toLocalDate()
        )
    }
}
