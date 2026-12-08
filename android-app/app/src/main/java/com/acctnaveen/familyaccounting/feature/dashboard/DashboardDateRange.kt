package com.acctnaveen.familyaccounting.feature.dashboard

import java.time.LocalDate
import java.time.ZoneId

/**
 * A dashboard period has an inclusive local-date range and matching instant bounds.
 * "UP_TO_TODAY" means the current Indian financial year through today.
 */
internal data class DashboardDateRange(
    val fromDate: LocalDate,
    val toDate: LocalDate,
    val startInclusiveMillis: Long,
    val endInclusiveMillis: Long
)

internal fun resolveDashboardDateRange(
    mode: String,
    today: LocalDate,
    fromDate: LocalDate?,
    toDate: LocalDate?,
    zone: ZoneId
): DashboardDateRange {
    val financialYearStart = if (today.monthValue >= 4) {
        LocalDate.of(today.year, 4, 1)
    } else {
        LocalDate.of(today.year - 1, 4, 1)
    }
    val start = when (mode) {
        "UP_TO_TODAY" -> financialYearStart
        "CUSTOM" -> fromDate ?: today
        else -> today
    }
    val requestedEnd = if (mode == "CUSTOM") toDate ?: start else today
    val end = if (requestedEnd.isBefore(start)) start else requestedEnd
    return DashboardDateRange(
        fromDate = start,
        toDate = end,
        startInclusiveMillis = start.atStartOfDay(zone).toInstant().toEpochMilli(),
        endInclusiveMillis = end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
    )
}
