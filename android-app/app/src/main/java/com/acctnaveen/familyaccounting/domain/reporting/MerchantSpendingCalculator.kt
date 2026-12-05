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
 * the linked voucher has validated posted expense-ledger movements.
 * Refund credits reduce merchant spending rather than disappearing.
 */
class MerchantSpendingCalculator {

    fun calculate(
        validatedLines: List<PostedGlLine>,
        postedSmsDrafts: List<DraftTransactionEntity>,
        quarantinedEntryCount: Int = 0
    ): MerchantSpendingReport {
        val expenseByVoucher = validatedLines
            .filter { isExpenseAccount(it.accountType) && it.voucherId != null }
            .groupBy { it.voucherId!! }
            .mapValues { (_, lines) ->
                lines.fold(0L) { total, line ->
                    Math.addExact(
                        total,
                        Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                    )
                }
            }

        val attributable = postedSmsDrafts
            .asSequence()
            .filter { it.status.equals("POSTED", true) }
            .filter { it.sourceType.equals("SMS", true) }
            .filter { !it.postedVoucherId.isNullOrBlank() }
            .filter { !it.merchantOrParty.isNullOrBlank() }
            .distinctBy { it.postedVoucherId }
            .mapNotNull { draft ->
                val voucherId = draft.postedVoucherId ?: return@mapNotNull null
                val netExpense = expenseByVoucher[voucherId] ?: return@mapNotNull null
                val purpose = draft.confirmedPurpose.orEmpty().trim().uppercase(Locale.ROOT)
                val direction = draft.direction.trim().uppercase(Locale.ROOT)
                val attributableAmount = when {
                    direction == "DEBIT" && purpose !in NON_EXPENSE_PURPOSES && netExpense > 0L ->
                        minOf(netExpense, draft.amountPaise)
                    direction == "CREDIT" && purpose == "REFUND" && netExpense < 0L ->
                        Math.negateExact(minOf(Math.negateExact(netExpense), draft.amountPaise))
                    else -> return@mapNotNull null
                }
                if (draft.amountPaise <= 0L || attributableAmount == 0L) {
                    null
                } else {
                    draft.merchantOrParty!!.trim() to attributableAmount
                }
            }
            .toList()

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
