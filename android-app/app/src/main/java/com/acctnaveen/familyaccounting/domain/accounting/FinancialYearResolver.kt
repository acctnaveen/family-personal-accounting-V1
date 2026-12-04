package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.FinancialYearEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Resolves Indian FY dates without silently creating opening vouchers or
 * changing historical journal rows. Persistence is performed separately.
 */
object FinancialYearResolver {
    fun periodForEpochMillis(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.of("Asia/Kolkata")
    ): FinancialYearPeriod {
        require(epochMillis >= 0L) { "Posting date must be a valid epoch timestamp." }
        val date = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        return FinancialYearCalculator.forDate(date)
    }

    fun entityFor(
        period: FinancialYearPeriod,
        zoneId: ZoneId = ZoneId.of("Asia/Kolkata"),
        createdAt: Long = System.currentTimeMillis()
    ): FinancialYearEntity {
        val start = period.startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endExclusive = period.endDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return FinancialYearEntity(
            financialYearId = "FY-${period.startYear}",
            label = "FY ${period.label}",
            startDate = start,
            endDate = endExclusive - 1L,
            createdAt = createdAt
        )
    }

    fun periodForDate(date: LocalDate): FinancialYearPeriod =
        FinancialYearCalculator.forDate(date)
}
