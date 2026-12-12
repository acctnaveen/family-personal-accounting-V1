package com.acctnaveen.familyaccounting.domain.accounting

/**
 * Builds a deterministic, explainable suggestion from user-approved merchant
 * history. This service never creates or posts a voucher.
 */
data class TransactionSuggestionRequest(
    val merchantName: String?,
    val direction: String,
    val amountPaise: Long,
    val sourceFingerprint: String?,
    val knownPostedFingerprints: Set<String>,
    val eventKind: String,
    val purposeConfirmed: Boolean,
    val candidateLedgerId: String?,
    val approvedPostingCount: Int,
    val historicalAmountsPaise: List<Long>,
    val conflictingCorrectionCount: Int = 0
)

class TransactionSuggestionService {

    fun evaluate(request: TransactionSuggestionRequest): TransactionIntelligenceResult {
        val direction = when (request.direction.trim().uppercase()) {
            "DEBIT" -> IntelligenceDirection.DEBIT
            "CREDIT" -> IntelligenceDirection.CREDIT
            else -> IntelligenceDirection.UNKNOWN
        }

        val nonPostableEvent = request.eventKind.trim().uppercase() in setOf(
            "UPCOMING_REMINDER",
            "FAILED_TRANSACTION",
            "BALANCE_INFORMATION",
            "MANDATE_INFORMATION",
            "NON_FINANCIAL",
            "REFUND",
            "REVERSAL"
        )

        val merchantKey = TransactionIntelligenceEngine.normalizeMerchant(
            request.merchantName
        )
        val merchantRule = request.candidateLedgerId
            ?.takeIf { it.isNotBlank() && merchantKey.isNotBlank() }
            ?.let { ledgerId ->
                ApprovedMerchantRule(
                    merchantKey = merchantKey,
                    direction = direction,
                    ledgerId = ledgerId,
                    // An explicitly saved rule is itself one user approval.
                    approvedPostingCount = request.approvedPostingCount.coerceAtLeast(1),
                    conflictingCorrectionCount = request.conflictingCorrectionCount
                )
            }

        return TransactionIntelligenceEngine.evaluate(
            TransactionIntelligenceInput(
                merchant = request.merchantName,
                direction = direction,
                amountPaise = request.amountPaise,
                sourceFingerprint = request.sourceFingerprint,
                knownPostedFingerprints = request.knownPostedFingerprints,
                isReminderOrNonFinancial = nonPostableEvent,
                purposeConfirmed = request.purposeConfirmed,
                merchantRule = merchantRule,
                historicalAmountsPaise = request.historicalAmountsPaise
            )
        )
    }
}
