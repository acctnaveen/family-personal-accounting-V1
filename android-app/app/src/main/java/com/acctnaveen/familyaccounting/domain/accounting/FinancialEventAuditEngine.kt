package com.acctnaveen.familyaccounting.domain.accounting

enum class FinancialAuditSeverity { WARNING, ERROR }

data class FinancialAuditFinding(
    val code: String,
    val severity: FinancialAuditSeverity,
    val eventId: String,
    val evidenceIds: Set<String>,
    val voucherIds: Set<String>,
    val explanation: String,
    val recommendedAction: String
)

data class FinancialEventAuditReport(
    val findings: List<FinancialAuditFinding>,
    val auditedEventCount: Int,
    val auditedEvidenceCount: Int,
    val eventsWithMultipleSources: Int
) {
    val errorCount: Int get() = findings.count { it.severity == FinancialAuditSeverity.ERROR }
    val warningCount: Int get() = findings.count { it.severity == FinancialAuditSeverity.WARNING }
    val isClean: Boolean get() = findings.isEmpty()
}

/**
 * Converts graph relationships into actionable accounting-control findings.
 * It is read-only: it never merges evidence, changes a voucher or repairs GL.
 */
object FinancialEventAuditEngine {
    fun inspect(graph: FinancialEventGraphResult): FinancialEventAuditReport {
        val findings = mutableListOf<FinancialAuditFinding>()
        val voucherToEvents = graph.events
            .flatMap { event -> event.postedVoucherIds.map { it to event } }
            .groupBy({ it.first }, { it.second })

        graph.events.forEach { event ->
            if (event.needsReview && event.evidence.any { it.evidenceId in graph.ambiguousEvidenceIds }) {
                findings += FinancialAuditFinding(
                    code = "AMBIGUOUS_CROSS_SOURCE_MATCH",
                    severity = FinancialAuditSeverity.WARNING,
                    eventId = event.eventId,
                    evidenceIds = event.evidence.map { it.evidenceId }.toSet(),
                    voucherIds = event.postedVoucherIds,
                    explanation = "More than one cross-source candidate exists. Evidence was deliberately kept separate.",
                    recommendedAction = "Review the original references, bank account and transaction dates before linking."
                )
            }
            if (event.postedVoucherIds.size > 1) {
                findings += FinancialAuditFinding(
                    code = "MULTIPLE_VOUCHERS_FOR_EVENT",
                    severity = FinancialAuditSeverity.ERROR,
                    eventId = event.eventId,
                    evidenceIds = event.evidence.map { it.evidenceId }.toSet(),
                    voucherIds = event.postedVoucherIds,
                    explanation = "One financial event is associated with multiple posted vouchers.",
                    recommendedAction = "Inspect the vouchers and reverse/correct only after confirming which posting is duplicate."
                )
            }
        }

        voucherToEvents.filterValues { it.map(FinancialEvent::eventId).distinct().size > 1 }
            .forEach { (voucherId, events) ->
                findings += FinancialAuditFinding(
                    code = "VOUCHER_LINKED_TO_MULTIPLE_EVENTS",
                    severity = FinancialAuditSeverity.ERROR,
                    eventId = events.first().eventId,
                    evidenceIds = events.flatMap { it.evidence }.map { it.evidenceId }.toSet(),
                    voucherIds = setOf(voucherId),
                    explanation = "A posted voucher is linked to more than one distinct financial event.",
                    recommendedAction = "Review source references and voucher metadata; do not create another posting."
                )
            }

        return FinancialEventAuditReport(
            findings = findings.distinctBy { "${it.code}:${it.eventId}:${it.voucherIds.sorted()}" },
            auditedEventCount = graph.events.size,
            auditedEvidenceCount = graph.events.sumOf { it.evidence.size },
            eventsWithMultipleSources = graph.events.count { it.hasMultipleSources }
        )
    }
}
