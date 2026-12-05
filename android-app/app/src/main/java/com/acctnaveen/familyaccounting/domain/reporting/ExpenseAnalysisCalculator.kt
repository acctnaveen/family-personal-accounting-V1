package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import java.util.Locale

data class ExpenseAnalysisRow(
    val voucherId: String,
    val voucherNumber: String,
    val voucherType: String,
    val dateMillis: Long,
    val merchant: String,
    val category: String,
    val narration: String,
    val amountPaise: Long
)

data class ExpenseAnalysisCalculation(
    val expenseRows: List<ExpenseAnalysisRow>,
    val paymentRows: List<ExpenseAnalysisRow>
)

/** Expense and party-payment activity calculated only from validated posted lines. */
class ExpenseAnalysisCalculator {
    fun calculate(
        ledgers: List<LedgerEntity>,
        validatedLines: List<PostedGlLine>
    ): ExpenseAnalysisCalculation {
        val ledgerById = ledgers.associateBy { it.ledgerId }
        val expenseRows = mutableListOf<ExpenseAnalysisRow>()
        val paymentRows = mutableListOf<ExpenseAnalysisRow>()

        validatedLines.filter { it.voucherId != null }
            .groupBy { it.voucherId!! }
            .values
            .forEach { voucherLines ->
                val header = voucherLines.first()
                val voucherId = header.voucherId ?: return@forEach
                val expenseLines = voucherLines.filter { line ->
                    line.accountType?.uppercase(Locale.ROOT)?.let { it in EXPENSE_ACCOUNT_TYPES } == true &&
                        (line.debitAmountPaise > 0L || line.creditAmountPaise > 0L)
                }
                val netExpensePaise = expenseLines.fold(0L) { total, line ->
                    Math.addExact(total, Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise))
                }.coerceAtLeast(0L)
                val partyLines = voucherLines.filter { line ->
                    val ledger = ledgerById[line.ledgerId] ?: return@filter false
                    ledger.accountType.equals("LIABILITY", true) &&
                        !ledger.ledgerName.contains("credit card", true) &&
                        !ledger.ledgerCode.startsWith("CC", true) &&
                        (line.debitAmountPaise > 0L || line.creditAmountPaise > 0L)
                }
                val merchant = partyLines.firstNotNullOfOrNull { ledgerById[it.ledgerId]?.ledgerName }
                    ?: header.voucherNarration.takeIf { it.isNotBlank() }
                    ?: "Not specified"
                val date = voucherLines.mapNotNull { it.postingDate }.maxOrNull() ?: return@forEach
                val narration = header.voucherNarration
                val category = expenseLines.mapNotNull { ledgerById[it.ledgerId]?.ledgerName }
                    .distinct()
                    .joinToString(", ")

                if (netExpensePaise != 0L) {
                    expenseRows += ExpenseAnalysisRow(
                        voucherId = voucherId,
                        voucherNumber = header.voucherNumber,
                        voucherType = header.voucherType,
                        dateMillis = date,
                        merchant = merchant,
                        category = category,
                        narration = narration,
                        amountPaise = netExpensePaise
                    )
                }
                if (header.voucherType != "REVERSAL") {
                    partyLines.filter { it.debitAmountPaise > 0L }.forEach { partyLine ->
                    val party = ledgerById[partyLine.ledgerId] ?: return@forEach
                    paymentRows += ExpenseAnalysisRow(
                        voucherId = voucherId,
                        voucherNumber = header.voucherNumber,
                        voucherType = header.voucherType,
                        dateMillis = date,
                        merchant = party.ledgerName,
                        category = "Vendor / party ledger",
                        narration = narration,
                        amountPaise = partyLine.debitAmountPaise
                    )
                    }
                }
            }

        return ExpenseAnalysisCalculation(
            expenseRows = expenseRows.sortedByDescending { it.dateMillis },
            paymentRows = paymentRows.sortedByDescending { it.dateMillis }
        )
    }

    private companion object {
        val EXPENSE_ACCOUNT_TYPES = setOf("EXPENSE", "EXPENSES", "COST")
    }
}
