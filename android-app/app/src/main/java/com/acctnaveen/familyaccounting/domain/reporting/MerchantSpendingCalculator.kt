package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import java.util.Locale

data class MerchantSpendingRow(
    val merchant: String,
    val totalExpensePaise: Long,
    val transactionCount: Int
)

data class MerchantSpendingReport(
    val rows: List<MerchantSpendingRow>,
    val totalExpensePaise: Long,
    val transactionCount: Int,
    val quarantinedEntryCount: Int = 0
)

/**
 * Attributes confirmed SMS-originated transactions to merchants only when
 * their vouchers have integrity-validated posted expense-ledger movements.
 * Refund credits reduce spend; linked reversals and corrected replacements
 * inherit the original voucher's merchant attribution.
 */
class MerchantSpendingCalculator {

    fun calculate(
        validatedLines: List<PostedGlLine>,
        postedSmsDrafts: List<DraftTransactionEntity>,
        quarantinedEntryCount: Int = 0
    ): MerchantSpendingReport {
        val draftsByVoucher = postedSmsDrafts
            .asSequence()
            .filter { it.status.equals("POSTED", true) }
            .filter { it.sourceType.equals("SMS", true) }
            .filter { !it.postedVoucherId.isNullOrBlank() }
            .filter { !it.merchantOrParty.isNullOrBlank() }
            .filter { it.amountPaise > 0L }
            .distinctBy { it.postedVoucherId }
            .associateBy { it.postedVoucherId!! }

        val attributable = validatedLines
            .filter { it.voucherId != null && it.postingDate != null }
            .groupBy { it.voucherId!! }
            .mapNotNull { (voucherId, voucherLines) ->
                val ownerVoucherId = voucherLines.firstNotNullOfOrNull {
                    it.reversalOfVoucherId ?: it.correctsVoucherId
                } ?: voucherId
                val linkedMovement = ownerVoucherId != voucherId
                val draft = draftsByVoucher[ownerVoucherId]
                    ?: draftsByVoucher[voucherId]
                    ?: return@mapNotNull null

                val expenseLines = voucherLines.filter { isExpenseAccount(it.accountType) }
                if (expenseLines.isEmpty()) return@mapNotNull null
                val netExpense = expenseLines.fold(0L) { total, line ->
                    Math.addExact(
                        total,
                        Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                    )
                }
                if (netExpense == 0L) return@mapNotNull null

                val purpose = draft.confirmedPurpose.orEmpty().trim().uppercase(Locale.ROOT)
                val direction = draft.direction.trim().uppercase(Locale.ROOT)
                val eligibleMovement = if (linkedMovement) {
                    // A correction/reversal is attributable only to an original
                    // confirmed expense SMS, never to a loan or transfer.
                    direction == "DEBIT" && purpose !in NON_EXPENSE_PURPOSES
                } else {
                    (direction == "DEBIT" && purpose !in NON_EXPENSE_PURPOSES && netExpense > 0L) ||
                        (direction == "CREDIT" && purpose == "REFUND" && netExpense < 0L)
                }
                if (!eligibleMovement) return@mapNotNull null

                val absoluteMovement = if (netExpense < 0L) {
                    Math.negateExact(netExpense)
                } else {
                    netExpense
                }
                val attributableAmount = minOf(absoluteMovement, draft.amountPaise)
                if (attributableAmount == 0L) return@mapNotNull null

                val signedAmount = if (netExpense < 0L) {
                    Math.negateExact(attributableAmount)
                } else {
                    attributableAmount
                }
                draft.merchantOrParty!!.trim() to signedAmount
            }

        val grouped = attributable
            .groupBy { it.first.lowercase(Locale.ROOT) }
            .map { (_, items) ->
                MerchantSpendingRow(
                    merchant = items.first().first,
                    totalExpensePaise = items.fold(0L) { total, item ->
                        Math.addExact(total, item.second)
                    },
                    transactionCount = items.size
                )
            }
            .filter { it.totalExpensePaise != 0L }
            .sortedWith(compareByDescending<MerchantSpendingRow> { it.totalExpensePaise }
                .thenBy { it.merchant.lowercase(Locale.ROOT) })

        return MerchantSpendingReport(
            rows = grouped,
            totalExpensePaise = grouped.fold(0L) { total, row ->
                Math.addExact(total, row.totalExpensePaise)
            },
            transactionCount = grouped.sumOf { it.transactionCount },
            quarantinedEntryCount = quarantinedEntryCount
        )
    }

    private fun isExpenseAccount(accountType: String?): Boolean =
        accountType.equals("EXPENSE", true) ||
            accountType.equals("EXPENSES", true) ||
            accountType.equals("COST", true)

    private companion object {
        val NON_EXPENSE_PURPOSES = setOf(
            "LOAN_GIVEN",
            "LOAN_RECEIVED",
            "LOAN_REPAYMENT",
            "LOAN_RECOVERY",
            "OWN_ACCOUNT_TRANSFER",
            "CASH_WITHDRAWAL",
            "CASH_DEPOSIT",
            "CARD_BILL_SETTLEMENT",
            "REFUND"
        )
    }
}
