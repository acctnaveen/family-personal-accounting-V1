package com.acctnaveen.familyaccounting.domain.accounting

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Converts Material DatePicker's UTC-midnight date values into inclusive
 * Indian-local day cutoffs used by statements and financial reports.
 */
object IndianDateTime {
    val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    fun datePickerMillisToDate(datePickerMillis: Long): LocalDate =
        Instant.ofEpochMilli(datePickerMillis)
            .atZone(ZoneOffset.UTC)
            .toLocalDate()

    fun datePickerMillisToEndOfDay(datePickerMillis: Long): Long =
        endOfDay(datePickerMillisToDate(datePickerMillis))

    fun startOfDay(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun endOfDay(date: LocalDate): Long =
        date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

    fun epochMillisToDatePickerMillis(epochMillis: Long): Long =
        Instant.ofEpochMilli(epochMillis)
            .atZone(zone)
            .toLocalDate()
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()

    fun todayEndOfDay(nowEpochMillis: Long = System.currentTimeMillis()): Long =
        endOfDay(Instant.ofEpochMilli(nowEpochMillis).atZone(zone).toLocalDate())
}
