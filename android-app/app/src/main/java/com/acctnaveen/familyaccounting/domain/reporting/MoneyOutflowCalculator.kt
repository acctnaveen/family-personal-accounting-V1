package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import com.acctnaveen.familyaccounting.domain.accounting.AccountGroup
import com.acctnaveen.familyaccounting.domain.accounting.AccountSubType
import com.acctnaveen.familyaccounting.domain.accounting.AccountingRules

enum class MoneyOutflowCategory(val title: String) {
    EXPENSES("Personal & Household Expenses"),
    ASSET_PURCHASES("Asset Purchases"),
    LOANS_GIVEN("Loans Given"),
    LOAN_REPAYMENT("Loan Principal Repayment"),
    INVESTMENTS("Savings & Investments"),
    CARD_SETTLEMENT("Credit Card Settlement"),
    PAYABLE_SETTLEMENT("Other Payables & Liabilities"),
    UNCLASSIFIED("Unclassified Outflow")
}

data class MoneyOutflowTransaction(
    val entryId: String,
    val voucherNumber: String,
    val narration: String,
    val postingDate: Long,
    val category: MoneyOutflowCategory,
    val ledgerName: String,
    val amountPaise: Long
)

data class MoneyOutflowCategoryTotal(
    val category: MoneyOutflowCategory,
    val amountPaise: Long,
    val transactionCount: Int
)

data class MoneyOutflowReport(
    val totalOutflowPaise: Long,
    val expenseOutflowPaise: Long,
    val nonExpenseOutflowPaise: Long,
    val unclassifiedOutflowPaise: Long,
    val categories: List<MoneyOutflowCategoryTotal>,
    val transactions: List<MoneyOutflowTransaction>,
    val isReconciled: Boolean
)

/**
 * Calculates actual external cash/bank outflow from integrity-validated posted GL lines.
 *
 * A debit to a non-cash ledger paired with a credit to cash/bank is an outflow.
 * Transfers between cash, bank and wallet ledgers are excluded. Credit-card
 * settlements, loan principal and asset purchases remain outflows, but are not
 * misreported as expenses. Draft SMS rows are deliberately never read here.
 */
class MoneyOutflowCalculator {

    fun calculate(
        postedLines: List<PostedGlLine>,
        ledgers: List<LedgerEntity>,
        fromDateInclusive: Long,
        toDateInclusive: Long,
        linkedBankLedgerIds: Set<String> = emptySet()
    ): MoneyOutflowReport {
        require(fromDateInclusive <= toDateInclusive) {
            "Start date cannot be after end date."
        }

        val ledgerMap = ledgers.associateBy { it.ledgerId }
        val cashEquivalentIds = ledgers.filter { ledger ->
            AccountingRules.groupOf(ledger) == AccountGroup.ASSET &&
                (ledger.ledgerId in linkedBankLedgerIds || AccountingRules.subTypeOf(ledger) in setOf(
                    AccountSubType.CASH,
                    AccountSubType.BANK,
                    AccountSubType.WALLET
                ))
        }.map { it.ledgerId }.toSet()

        // Resolve baseline origins once from the complete GL snapshot. Older
        // correction reversals may have sourceType=VOUCHER because the original
        // opening-balance row was created before source metadata was introduced.
        // Their stable reversal/correction link still identifies the baseline.
        val baselineVoucherIds = postedLines.asSequence()
            .filter { line -> isNonCashBaselineVoucher(line.sourceType, line.voucherType) }
            .mapNotNull { it.voucherId }
            .toSet()

        val transactions = mutableListOf<MoneyOutflowTransaction>()
        val totals = MoneyOutflowCategory.values().associateWith { 0L }.toMutableMap()
        var totalOutflow = 0L

        postedLines.asSequence()
            .filter { line ->
                val date = line.postingDate
                date != null && date in fromDateInclusive..toDateInclusive
            }
            .groupBy { it.entryId }
            .values
            .forEach entryLoop@ { entryLines ->
                // Opening positions and year-end closing journals change the
                // balance-sheet starting point; they are never cash utilisation.
                // Inspect the whole entry before any cash-flow classification so
                // a missing/odd first line cannot leak an opening balance into
                // Unclassified Outflow.
                if (entryLines.any { line ->
                        isNonCashBaselineVoucher(line.sourceType, line.voucherType) ||
                            line.reversalOfVoucherId?.let { it in baselineVoucherIds } == true ||
                            line.correctsVoucherId?.let { it in baselineVoucherIds } == true
                    }
                ) return@entryLoop

                val cashLines = entryLines.filter { it.ledgerId in cashEquivalentIds }
                if (cashLines.isEmpty()) return@entryLoop

                // All-cash-equivalent entries are internal transfers (bank-to-bank,
                // bank-to-cash or wallet movement), not external money utilisation.
                val counterpartLines = entryLines.filterNot { it.ledgerId in cashEquivalentIds }
                if (counterpartLines.isEmpty()) return@entryLoop

                val cashDebit = cashLines.fold(0L) { sum, line ->
                    Math.addExact(sum, line.debitAmountPaise)
                }
                val cashCredit = cashLines.fold(0L) { sum, line ->
                    Math.addExact(sum, line.creditAmountPaise)
                }
                val cashOutflow = Math.subtractExact(cashCredit, cashDebit)
                if (cashOutflow <= 0L) return@entryLoop

                val counterpartDebit = counterpartLines.fold(0L) { sum, line ->
                    Math.addExact(sum, line.debitAmountPaise)
                }
                val counterpartCredit = counterpartLines.fold(0L) { sum, line ->
                    Math.addExact(sum, line.creditAmountPaise)
                }

                val first = entryLines.first()
                val date = first.postingDate ?: return@entryLoop
                val voucherNumber = first.voucherNumber.orEmpty()
                val narration = first.voucherNarration.orEmpty()
                totalOutflow = Math.addExact(totalOutflow, cashOutflow)

                // Compound entries with offsetting credits or an unexplained
                // cash/counterpart mismatch are kept visible as unclassified.
                // Never invent a category or silently drop the difference.
                if (counterpartCredit != 0L ||
                    counterpartDebit != cashOutflow ||
                    entryLines.any { it.debitAmountPaise < 0L || it.creditAmountPaise < 0L }
                ) {
                    totals[MoneyOutflowCategory.UNCLASSIFIED] = Math.addExact(
                        totals.getValue(MoneyOutflowCategory.UNCLASSIFIED), cashOutflow
                    )
                    transactions += MoneyOutflowTransaction(
                        first.entryId, voucherNumber, narration, date,
                        MoneyOutflowCategory.UNCLASSIFIED, "Needs accounting review", cashOutflow
                    )
                    return@entryLoop
                }

                counterpartLines.forEach counterpartLoop@ { line ->
                    if (line.debitAmountPaise <= 0L) return@counterpartLoop
                    val ledger = ledgerMap[line.ledgerId]
                    val category = ledger?.let { classify(it, ledgerMap) }
                        ?: MoneyOutflowCategory.UNCLASSIFIED
                    totals[category] = Math.addExact(totals.getValue(category), line.debitAmountPaise)
                    transactions += MoneyOutflowTransaction(
                        entryId = line.entryId,
                        voucherNumber = line.voucherNumber.orEmpty(),
                        narration = line.voucherNarration.orEmpty(),
                        postingDate = line.postingDate ?: date,
                        category = category,
                        ledgerName = ledger?.ledgerName ?: line.ledgerName.orEmpty().ifBlank { "Unknown ledger" },
                        amountPaise = line.debitAmountPaise
                    )
                }
            }

        val categoryRows = MoneyOutflowCategory.values().mapNotNull { category ->
            val amount = totals.getValue(category)
            if (amount <= 0L) null else MoneyOutflowCategoryTotal(
                category = category,
                amountPaise = amount,
                transactionCount = transactions.filter { it.category == category }.map { it.entryId }.distinct().size
            )
        }.sortedByDescending { it.amountPaise }

        val allocated = totals.values.fold(0L) { sum, amount -> Math.addExact(sum, amount) }
        val expenses = totals.getValue(MoneyOutflowCategory.EXPENSES)
        val unclassified = totals.getValue(MoneyOutflowCategory.UNCLASSIFIED)
        return MoneyOutflowReport(
            totalOutflowPaise = totalOutflow,
            expenseOutflowPaise = expenses,
            nonExpenseOutflowPaise = Math.subtractExact(totalOutflow, expenses),
            unclassifiedOutflowPaise = unclassified,
            categories = categoryRows,
            transactions = transactions.sortedWith(
                compareByDescending<MoneyOutflowTransaction> { it.postingDate }
                    .thenByDescending { it.voucherNumber }
            ),
            isReconciled = allocated == totalOutflow
        )
    }

    /**
     * Opening positions and year-end closing journals are balance-sheet
     * baselines, never cash utilisation. Normalize legacy formatting variants
     * (spaces, hyphens, casing) so they cannot leak into Unclassified Outflow.
     */
    private fun isNonCashBaselineVoucher(
        sourceType: String?,
        voucherType: String?
    ): Boolean {
        fun normalize(value: String?): String = value.orEmpty()
            .trim()
            .uppercase()
            .replace(Regex("[^A-Z0-9]"), "")

        // A persisted source type is authoritative, including the ordinary
        // VOUCHER value. Only projections from pre-metadata callers may fall back
        // to voucher type; never let an editable label override persisted origin.
        val source = normalize(sourceType)
        if (source.isNotEmpty()) {
            return source in setOf("OPENINGBALANCE", "YEARENDCLOSE")
        }
        return normalize(voucherType) in setOf("OPENINGBALANCE", "YEARENDCLOSE")
    }

    private fun classify(
        ledger: LedgerEntity,
        ledgerMap: Map<String, LedgerEntity>
    ): MoneyOutflowCategory {
        return when (AccountingRules.groupOf(ledger)) {
            AccountGroup.EXPENSE -> MoneyOutflowCategory.EXPENSES
            AccountGroup.ASSET -> {
                val subtype = AccountingRules.subTypeOf(ledger)
                val hierarchy = generateSequence(ledger.ledgerId) { id ->
                    ledgerMap[id]?.parentLedgerId
                }.mapNotNull { id -> ledgerMap[id]?.ledgerName?.uppercase() }
                    .joinToString(" ")
                when {
                    subtype == AccountSubType.RECEIVABLE ||
                        hierarchy.contains("MONEY RECEIVABLE") ||
                        ledger.ledgerName.contains("loan given", true) ->
                        MoneyOutflowCategory.LOANS_GIVEN
                    subtype == AccountSubType.INVESTMENT ||
                        hierarchy.contains("INVESTMENTS AND DEPOSITS") ||
                        ledger.ledgerName.contains("mutual fund", true) ||
                        ledger.ledgerName.contains("fixed deposit", true) ->
                        MoneyOutflowCategory.INVESTMENTS
                    subtype == AccountSubType.FIXED_ASSET ||
                        hierarchy.contains("PROPERTY AND PERSONAL ASSETS") ||
                        hierarchy.contains("GOLD AND JEWELLERY") ||
                        hierarchy.contains("LAND AND PROPERTY") ||
                        hierarchy.contains("VEHICLES") ->
                        MoneyOutflowCategory.ASSET_PURCHASES
                    else -> MoneyOutflowCategory.UNCLASSIFIED
                }
            }
            AccountGroup.LIABILITY -> when (AccountingRules.subTypeOf(ledger)) {
                AccountSubType.LOAN -> MoneyOutflowCategory.LOAN_REPAYMENT
                AccountSubType.CREDIT_CARD -> MoneyOutflowCategory.CARD_SETTLEMENT
                AccountSubType.PAYABLE -> MoneyOutflowCategory.PAYABLE_SETTLEMENT
                else -> MoneyOutflowCategory.UNCLASSIFIED
            }
            else -> MoneyOutflowCategory.UNCLASSIFIED
        }
    }
}
