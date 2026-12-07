package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.entity.FinancialScheduleEntity
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

data class FinancialScheduleMatch(
    val schedule: FinancialScheduleEntity,
    val confidencePercent: Int,
    val matchReason: String
)

/**
 * Suggests a saved personal-finance schedule for a completed SMS transaction.
 * Suggestions never post or alter a voucher; the user must apply the match.
 */
object FinancialScheduleMatcher {
    private val ignoredTokens = setOf(
        "PAYMENT", "TRANSFER", "DEBIT", "CREDIT", "TRANSACTION", "MONTHLY",
        "WEEKLY", "QUARTERLY", "YEARLY", "RECURRING", "REMINDER", "DUE",
        "BANK", "CARD", "BILL", "EMI", "LOAN", "LTD", "LIMITED", "PVT",
        "PRIVATE", "FINANCE", "SERVICES", "INDIA", "THE", "AND", "FOR"
    )

    fun suggest(
        draft: DraftTransactionEntity,
        schedules: List<FinancialScheduleEntity>
    ): List<FinancialScheduleMatch> {
        if (draft.status !in setOf("PENDING_REVIEW", "READY") ||
            !draft.postedVoucherId.isNullOrBlank() ||
            draft.amountPaise <= 0L ||
            !draft.currencyCode.equals("INR", ignoreCase = true) ||
            draft.eventKind !in setOf("ACTUAL_DEBIT", "ACTUAL_CREDIT") ||
            draft.direction.uppercase(Locale.ROOT) !in setOf("DEBIT", "CREDIT")
        ) return emptyList()

        val observedTokens = tokens(
            listOfNotNull(draft.merchantOrParty, draft.narration).joinToString(" ")
        )
        if (observedTokens.isEmpty()) return emptyList()

        val transactionDate = runCatching {
            Instant.ofEpochMilli(draft.transactionDate).atZone(IndianDateTime.zone).toLocalDate()
        }.getOrNull() ?: return emptyList()

        return schedules.asSequence()
            .filter { it.isActive && it.amountPaise > 0L }
            .mapNotNull { schedule ->
                val expectedDirection = when (schedule.scheduleType.uppercase(Locale.ROOT)) {
                    "EMI", "CREDIT_CARD" -> "DEBIT"
                    else -> when (schedule.direction.uppercase(Locale.ROOT)) {
                        "EXPENSE", "PAYMENT" -> "DEBIT"
                        "INCOME" -> "CREDIT"
                        else -> ""
                    }
                }
                if (expectedDirection != draft.direction.uppercase(Locale.ROOT)) {
                    return@mapNotNull null
                }

                val scheduleTokens = tokens(listOfNotNull(schedule.title, schedule.notes).joinToString(" "))
                val sharedTokens = observedTokens.intersect(scheduleTokens)
                if (sharedTokens.isEmpty()) return@mapNotNull null

                val dueDate = runCatching {
                    Instant.ofEpochMilli(schedule.nextDueDate).atZone(IndianDateTime.zone).toLocalDate()
                }.getOrNull() ?: return@mapNotNull null
                val daysFromDue = abs(ChronoUnit.DAYS.between(dueDate, transactionDate))
                val dateWindow = if (schedule.scheduleType.equals("CREDIT_CARD", true)) 21L else 10L
                if (daysFromDue > dateWindow) return@mapNotNull null

                val amountDifference = abs(draft.amountPaise - schedule.amountPaise)
                val amountReason: String
                val amountScore = when {
                    draft.amountPaise == schedule.amountPaise -> {
                        amountReason = "amount exact"
                        35
                    }
                    schedule.scheduleType.equals("CREDIT_CARD", true) &&
                        schedule.minimumDuePaise != null &&
                        draft.amountPaise in schedule.minimumDuePaise..schedule.amountPaise -> {
                        amountReason = "amount is between minimum and total card due"
                        30
                    }
                    schedule.scheduleType.equals("EMI", true) &&
                        amountDifference <= maxOf(100L, schedule.amountPaise / 100L) -> {
                        amountReason = "amount is within 1% of expected EMI"
                        20
                    }
                    schedule.scheduleType.equals("RECURRING", true) &&
                        amountDifference <= maxOf(100L, schedule.amountPaise / 20L) -> {
                        amountReason = "amount is within 5% of expected recurring amount"
                        20
                    }
                    else -> return@mapNotNull null
                }

                val dateScore = when {
                    daysFromDue <= 2L -> 20
                    daysFromDue <= 5L -> 15
                    daysFromDue <= 10L -> 10
                    else -> 5
                }
                val nameScore = minOf(45, 25 + sharedTokens.size * 10)
                val confidence = minOf(100, nameScore + amountScore + dateScore)
                if (confidence < 65) return@mapNotNull null

                val dateReason = if (daysFromDue == 0L) {
                    "due date matches"
                } else {
                    "$daysFromDue day(s) from due date"
                }
                FinancialScheduleMatch(
                    schedule = schedule,
                    confidencePercent = confidence,
                    matchReason = "Name match: ${sharedTokens.sorted().joinToString(", ")} • $amountReason • $dateReason"
                )
            }
            .sortedWith(
                compareByDescending<FinancialScheduleMatch> { it.confidencePercent }
                    .thenBy { it.schedule.nextDueDate }
                    .thenBy { it.schedule.title.lowercase(Locale.ROOT) }
            )
            .take(3)
            .toList()
    }

    private fun tokens(value: String): Set<String> = value
        .uppercase(Locale.ROOT)
        .replace(Regex("[^A-Z0-9]+"), " ")
        .split(Regex("\\s+"))
        .filter { it.length >= 3 && it !in ignoredTokens }
        .toSet()
}
