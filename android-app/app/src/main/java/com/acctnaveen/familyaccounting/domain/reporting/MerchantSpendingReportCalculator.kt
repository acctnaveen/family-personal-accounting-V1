package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine

data class MerchantSpendingRow(
    val merchant: String,
    val totalExpensePaise: Long,
    val transactionCount: Int
)

data class MerchantSpendingCalculation(
    val rows: List<MerchantSpendingRow>,
    val totalExpensePaise: Long
)

/**
 * Attributes posted expense movements to a confirmed SMS payee only when the
 * corresponding voucher is present in the integrity-validated GL snapshot.
 * Reversals and corrected replacements inherit the original voucher's payee.
 */
class MerchantSpendingReportCalculator {

    fun calculate(
        validatedLines: List<PostedGlLine>,
        postedSmsDrafts: List<DraftTransactionEntity>
    ): MerchantSpendingCalculation {
        val draftsByVoucher = postedSmsDrafts
            .asSequence()
            .filter(::isEligibleDraft)
            .distinctBy { it.postedVoucherId }
            .associateBy { it.postedVoucherId!! }

        val movements = validatedLines
            .filter { it.voucherId != null && it.postingDate != null }
            .groupBy { it.voucherId!! }
            .mapNotNull { (voucherId, voucherLines) ->
                val ownerVoucherId = voucherLines.firstNotNullOfOrNull {
                    it.reversalOfVoucherId ?: it.correctsVoucherId
                } ?: voucherId
                val draft = draftsByVoucher[ownerVoucherId] ?: return@mapNotNull null
                val expenseLines = voucherLines.filter {
                    it.accountType.equals("EXPENSE", true) ||
                        it.accountType.equals("EXPENSES", true) ||
                        it.accountType.equals("COST", true)
                }
                if (expenseLines.isEmpty()) return@mapNotNull null

                val debit = expenseLines.fold(0L) { total, line ->
                    Math.addExact(total, line.debitAmountPaise)
                }
                val credit = expenseLines.fold(0L) { total, line ->
                    Math.addExact(total, line.creditAmountPaise)
                }
                val netExpense = Math.subtractExact(debit, credit)
                if (netExpense == 0L) return@mapNotNull null

                val absoluteMovement = if (netExpense < 0L) {
                    Math.negateExact(netExpense)
                } else {
                    netExpense
                }
                val attributable = minOf(absoluteMovement, draft.amountPaise)
                if (attributable <= 0L) return@mapNotNull null

                draft.merchantOrParty!!.trim().let { merchant ->
                    merchant to if (netExpense < 0L) Math.negateExact(attributable) else attributable
                }
            }

        val grouped = movements
            .groupBy { it.first.lowercase() }
            .map { (_, items) ->
                val total = items.fold(0L) { sum, item ->
                    Math.addExact(sum, item.second)
                }
                MerchantSpendingRow(
                    merchant = items.first().first,
                    totalExpensePaise = total,
                    transactionCount = items.size
                )
            }
            .filter { it.totalExpensePaise != 0L }
            .sortedByDescending { it.totalExpensePaise }

        val grandTotal = grouped.fold(0L) { total, row ->
            Math.addExact(total, row.totalExpensePaise)
        }
        return MerchantSpendingCalculation(grouped, grandTotal)
    }

    private fun isEligibleDraft(draft: DraftTransactionEntity): Boolean {
        if (!draft.status.equals("POSTED", true)) return false
        if (!draft.sourceType.equals("SMS", true)) return false
        if (draft.postedVoucherId.isNullOrBlank()) return false
        if (draft.merchantOrParty.isNullOrBlank()) return false
        if (!draft.direction.equals("DEBIT", true)) return false
        if (draft.amountPaise <= 0L) return false
        val excludedPurposes = setOf(
            "LOAN_GIVEN", "LOAN_RECEIVED", "LOAN_REPAYMENT", "LOAN_RECOVERY",
            "OWN_ACCOUNT_TRANSFER", "CASH_WITHDRAWAL", "CASH_DEPOSIT",
            "CARD_BILL_SETTLEMENT", "REFUND", "EMI_PAYMENT", "CARD_PURCHASE"
        )
        return draft.confirmedPurpose.orEmpty().uppercase() !in excludedPurposes
    }
}
