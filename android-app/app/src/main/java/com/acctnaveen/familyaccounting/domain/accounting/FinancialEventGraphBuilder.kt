package com.acctnaveen.familyaccounting.domain.accounting

import java.security.MessageDigest
import java.util.Locale

enum class FinancialEvidenceSource {
    BANK_SMS,
    UPI_SMS,
    BANK_STATEMENT,
    CARD_STATEMENT,
    MANUAL_VOUCHER,
    POSTED_VOUCHER
}

enum class FinancialMoneyDirection { DEBIT, CREDIT }

data class FinancialEventEvidence(
    val evidenceId: String,
    val source: FinancialEvidenceSource,
    val fingerprint: String?,
    val transactionReference: String?,
    val amountPaise: Long,
    val direction: FinancialMoneyDirection,
    val occurredAt: Long,
    val accountKey: String? = null,
    val postedVoucherId: String? = null
)

data class FinancialEvent(
    val eventId: String,
    val amountPaise: Long,
    val direction: FinancialMoneyDirection,
    val occurredAt: Long,
    val normalizedReference: String?,
    val evidence: List<FinancialEventEvidence>,
    val postedVoucherIds: Set<String>,
    val matchConfidence: Int,
    val needsReview: Boolean
) {
    val sourceCount: Int get() = evidence.map { it.source }.distinct().size
    val hasMultipleSources: Boolean get() = sourceCount > 1
}

data class FinancialEventGraphResult(
    val events: List<FinancialEvent>,
    val ambiguousEvidenceIds: Set<String>,
    val unlinkedEvidenceIds: Set<String>
)

/**
 * Builds a deterministic view of one real-world money movement from existing
 * SMS, statement and voucher evidence. It does not mutate or post accounting
 * data. Only a unique, reference-backed, amount/direction/date-compatible
 * cross-source match is joined automatically.
 */
class FinancialEventGraphBuilder(
    private val dateToleranceMillis: Long = DEFAULT_DATE_TOLERANCE_MILLIS
) {
    init {
        require(dateToleranceMillis >= 0L)
    }

    fun build(evidence: List<FinancialEventEvidence>): FinancialEventGraphResult {
        require(evidence.all { it.evidenceId.isNotBlank() }) { "Evidence IDs must not be blank." }
        require(evidence.map { it.evidenceId }.distinct().size == evidence.size) {
            "Evidence IDs must be unique in a graph snapshot."
        }
        require(evidence.all { it.amountPaise > 0L }) { "Evidence amounts must be positive paise values." }
        require(evidence.all { it.occurredAt >= 0L }) { "Evidence dates must be valid epoch milliseconds." }

        val parent = evidence.indices.toMutableList()
        fun root(index: Int): Int {
            var current = index
            while (parent[current] != current) {
                parent[current] = parent[parent[current]]
                current = parent[current]
            }
            return current
        }
        fun union(first: Int, second: Int) {
            val a = root(first)
            val b = root(second)
            if (a != b) parent[b] = a
        }

        val candidates = mutableListOf<Pair<Int, Int>>()
        // Index by the strongest shared identity first. Sort each small bucket
        // by date and stop scanning as soon as the allowed time window is passed;
        // importing a long SMS history therefore avoids an all-records O(n²) scan.
        val candidateBuckets = evidence.indices.mapNotNull { index ->
            val item = evidence[index]
            val reference = normalizeReference(item.transactionReference) ?: return@mapNotNull null
            Triple(reference, item.amountPaise, item.direction) to index
        }.groupBy({ it.first }, { it.second })

        candidateBuckets.values.forEach { bucket ->
            val sorted = bucket.sortedBy { evidence[it].occurredAt }
            for (leftPosition in sorted.indices) {
                val left = sorted[leftPosition]
                val a = evidence[left]
                for (rightPosition in leftPosition + 1 until sorted.size) {
                    val right = sorted[rightPosition]
                    val b = evidence[right]
                    if (b.occurredAt - a.occurredAt > dateToleranceMillis) break
                    if (a.source == b.source) continue
                    if (a.accountKey != null && b.accountKey != null &&
                        normalizeAccount(a.accountKey) != normalizeAccount(b.accountKey)
                    ) continue
                    candidates += left to right
                }
            }
        }

        val candidateParent = evidence.indices.toMutableList()
        fun candidateRoot(index: Int): Int {
            var current = index
            while (candidateParent[current] != current) {
                candidateParent[current] = candidateParent[candidateParent[current]]
                current = candidateParent[current]
            }
            return current
        }
        candidates.forEach { (a, b) ->
            val rootA = candidateRoot(a)
            val rootB = candidateRoot(b)
            if (rootA != rootB) candidateParent[rootB] = rootA
        }
        val candidateComponents = candidates.flatMap { listOf(it.first, it.second) }
            .distinct().groupBy(::candidateRoot).values
        val ambiguousIndexes = linkedSetOf<Int>()
        candidateComponents.forEach { component ->
            val componentEvidence = component.map(evidence::get)
            val hasOneEvidencePerSource = componentEvidence.map { it.source }.distinct().size == componentEvidence.size
            val hasCompatibleAccounts = componentEvidence.mapNotNull { it.accountKey?.let(::normalizeAccount) }
                .distinct().size <= 1
            val earliest = componentEvidence.minOf { it.occurredAt }
            val latest = componentEvidence.maxOf { it.occurredAt }
            val withinOneEventWindow = latest - earliest <= dateToleranceMillis
            if (hasOneEvidencePerSource && hasCompatibleAccounts && withinOneEventWindow) {
                val first = component.first()
                component.drop(1).forEach { union(first, it) }
            } else {
                // A repeated source in one connected candidate set can represent
                // two same-value movements. Keep every candidate separate until
                // a person confirms the correct links.
                ambiguousIndexes += component
            }
        }

        val groupedIndexes = evidence.indices.groupBy(::root).values.toList()
        fun membersFor(indexes: List<Int>) = indexes.map(evidence::get).sortedWith(
            compareBy<FinancialEventEvidence> { it.occurredAt }
                .thenBy { it.source.name }
                .thenBy { it.evidenceId }
        )
        fun identityFor(indexes: List<Int>): String {
            val members = membersFor(indexes)
            val reference = members.mapNotNull { normalizeReference(it.transactionReference) }.distinct().singleOrNull()
            val ambiguous = indexes.any { it in ambiguousIndexes }
            return if (reference != null && !ambiguous) {
                val account = members.mapNotNull { it.accountKey?.let(::normalizeAccount) }.distinct().singleOrNull().orEmpty()
                listOf("REF", reference, members.first().amountPaise.toString(), members.first().direction.name, account)
                    .joinToString("|")
            } else {
                // Ambiguous candidates deliberately remain separate events. Include
                // evidence identity so two unresolved movements never collide.
                members.map { "${it.source.name}:${it.fingerprint.orEmpty()}:${it.evidenceId}" }
                    .sorted().joinToString("|")
            }
        }
        val identityCounts = groupedIndexes.groupingBy(::identityFor).eachCount()
        val events = groupedIndexes.map { indexes ->
            val members = membersFor(indexes)
            val reference = members.mapNotNull { normalizeReference(it.transactionReference) }.distinct().singleOrNull()
            val ambiguous = indexes.any { it in ambiguousIndexes }
            val baseIdentity = identityFor(indexes)
            // Reused references can occur in imported historical data. Preserve
            // unique event IDs instead of collapsing separate movements.
            val identity = if ((identityCounts[baseIdentity] ?: 0) > 1) {
                baseIdentity + "|" + members.map { it.evidenceId }.sorted().joinToString("|")
            } else baseIdentity
            FinancialEvent(
                eventId = stableId(identity),
                amountPaise = members.first().amountPaise,
                direction = members.first().direction,
                occurredAt = members.minOf { it.occurredAt },
                normalizedReference = reference,
                evidence = members,
                postedVoucherIds = members.mapNotNull { it.postedVoucherId?.takeIf(String::isNotBlank) }.toSet(),
                matchConfidence = when {
                    ambiguous -> 0
                    members.size > 1 && reference != null -> 100
                    else -> 0
                },
                needsReview = ambiguous || members.mapNotNull { it.postedVoucherId }.distinct().size > 1
            )
        }.sortedWith(compareBy<FinancialEvent> { it.occurredAt }.thenBy { it.eventId })

        val linkedIds = events.filter { it.hasMultipleSources }.flatMap { it.evidence }.map { it.evidenceId }.toSet()
        val ambiguousIds = ambiguousIndexes.map { evidence[it].evidenceId }.toSet()
        return FinancialEventGraphResult(
            events = events,
            ambiguousEvidenceIds = ambiguousIds,
            unlinkedEvidenceIds = evidence.map { it.evidenceId }.filterNot { it in linkedIds || it in ambiguousIds }.toSet()
        )
    }

    private fun normalizeReference(value: String?): String? =
        value.orEmpty().uppercase(Locale.ROOT).filter(Char::isLetterOrDigit)
            .takeIf { it.length >= MIN_REFERENCE_LENGTH }

    private fun normalizeAccount(value: String): String =
        value.uppercase(Locale.ROOT).filter(Char::isLetterOrDigit)

    private fun absoluteDifference(a: Long, b: Long): Long =
        if (a >= b) a - b else b - a

    private fun stableId(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val DEFAULT_DATE_TOLERANCE_MILLIS = 48L * 60L * 60L * 1000L
        private const val MIN_REFERENCE_LENGTH = 6
    }
}
