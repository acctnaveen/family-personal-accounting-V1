package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.AccountSubType
import com.acctnaveen.familyaccounting.domain.accounting.AccountingRules
import com.acctnaveen.familyaccounting.domain.accounting.AccountingVoucherClassification

data class ExpenseAnalysisRow(
    val voucherId: String,
    val voucherNumber: String,
    val voucherType: String,
    val dateMillis: Long,
    val merchant: String,
    val category: String,
    val narration: String,
    /** Positive is an expense/payment; negative is a reversal or refund. */
    val amountPaise: Long
)

data class ExpenseAnalysisResult(
    val expenseRows: List<ExpenseAnalysisRow>,
    val paymentRows: List<ExpenseAnalysisRow>
)

/**
 * Builds expense and vendor-payment analysis only from integrity-validated
 * posted GL lines. Reversal credits reduce expense/payment in the period in
 * which the reversal is posted; the original voucher is not erased.
 */
class ExpenseAnalysisCalculator {

    fun calculate(lines: List<PostedGlLine>, ledgers: List<LedgerEntity> = emptyList()): ExpenseAnalysisResult {
        val ledgersById = ledgers.associateBy { it.ledgerId }
        val expenseRows = mutableListOf<ExpenseAnalysisRow>()
        val paymentRows = mutableListOf<ExpenseAnalysisRow>()

        lines.filter { line ->
            line.voucherId != null &&
                line.postingDate != null &&
                !AccountingVoucherClassification.isYearEndClosingVoucher(
                    line.voucherType,
                    line.voucherNarration
                )
        }.groupBy { it.voucherId!! }.forEach { (voucherId, voucherLines) ->
            val first = voucherLines.first()
            val voucherNumber = first.voucherNumber ?: return@forEach
            val voucherType = first.voucherType.orEmpty()
            val date = voucherLines.maxOf { it.postingDate!! }
            val narration = first.voucherNarration.orEmpty()

            val expenseGroups = voucherLines.filter {
                it.accountType.equals("EXPENSE", true) ||
                    it.accountType.equals("EXPENSES", true) ||
                    it.accountType.equals("COST", true)
            }.groupBy { it.ledgerId }

            expenseGroups.forEach { (ledgerId, ledgerLines) ->
                val debit = ledgerLines.fold(0L) { total, line ->
                    Math.addExact(total, line.debitAmountPaise)
                }
                val credit = ledgerLines.fold(0L) { total, line ->
                    Math.addExact(total, line.creditAmountPaise)
                }
                val netExpense = Math.subtractExact(debit, credit)
                if (netExpense != 0L) {
                    val ledgerName = ledgerLines.first().ledgerName ?: "Unclassified expense"
                    val merchant = findPartyName(voucherLines, ledgersById) ?: narration.ifBlank { "Not specified" }
                    expenseRows += ExpenseAnalysisRow(
                        voucherId = voucherId,
                        voucherNumber = voucherNumber,
                        voucherType = voucherType,
                        dateMillis = date,
                        merchant = merchant,
                        category = ledgerName,
                        narration = narration,
                        amountPaise = netExpense
                    )
                }
            }

            // A debit to a personal payable ledger represents settlement.
            // Exclude loans and cards: their liability movement is not a
            // merchant payment and has dedicated accounting workflows.
            if (voucherType.equals("PAYMENT", true) || voucherType.equals("REVERSAL", true)) {
                voucherLines.filter { isVendorLiability(it, ledgersById) }
                    .groupBy { it.ledgerId }
                    .forEach { (_, ledgerLines) ->
                        val debit = ledgerLines.fold(0L) { total, line ->
                            Math.addExact(total, line.debitAmountPaise)
                        }
                        val credit = ledgerLines.fold(0L) { total, line ->
                            Math.addExact(total, line.creditAmountPaise)
                        }
                        val netPayment = Math.subtractExact(debit, credit)
                        if (netPayment != 0L) {
                            val party = ledgerLines.first().ledgerName ?: "Unspecified party"
                            paymentRows += ExpenseAnalysisRow(
                                voucherId = voucherId,
                                voucherNumber = voucherNumber,
                                voucherType = voucherType,
                                dateMillis = date,
                                merchant = party,
                                category = "Vendor / party ledger",
                                narration = narration,
                                amountPaise = netPayment
                            )
                        }
                    }
            }
        }

        val ordering = compareByDescending<ExpenseAnalysisRow> { it.dateMillis }
            .thenBy { it.voucherNumber }
            .thenBy { it.category }
        return ExpenseAnalysisResult(
            expenseRows = expenseRows.sortedWith(ordering),
            paymentRows = paymentRows.sortedWith(ordering)
        )
    }

    private fun findPartyName(
        lines: List<PostedGlLine>,
        ledgersById: Map<String, LedgerEntity>
    ): String? = lines.firstOrNull { isVendorLiability(it, ledgersById) }?.ledgerName

    private fun isVendorLiability(
        line: PostedGlLine,
        ledgersById: Map<String, LedgerEntity>
    ): Boolean {
        if (!line.accountType.equals("LIABILITY", true)) return false
        val ledger = ledgersById[line.ledgerId] ?: run {
            // Compatibility for projection-only legacy callers. The report
            // screen supplies the ledger master snapshot for authoritative typing.
            val name = line.ledgerName.orEmpty()
            return listOf("credit card", "loan", "borrow", "emi", "bank overdraft")
                .none { name.contains(it, ignoreCase = true) }
        }
        return when (AccountingRules.subTypeOf(ledger)) {
            AccountSubType.PAYABLE, AccountSubType.GENERAL -> true
            AccountSubType.LOAN, AccountSubType.CREDIT_CARD -> false
            else -> false
        }
    }
}
