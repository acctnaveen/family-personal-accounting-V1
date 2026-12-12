package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import com.acctnaveen.familyaccounting.domain.accounting.AccountGroup
import com.acctnaveen.familyaccounting.domain.accounting.AccountSubType
import com.acctnaveen.familyaccounting.domain.accounting.AccountingRules

enum class MoneyInflowCategory(val title: String) {
    INCOME("Income & Receipts"),
    LOAN_RECOVERY("Loan Recoveries"),
    LOAN_RECEIVED("Loans Received"),
    INVESTMENT_REDEMPTION("Investment Redemptions"),
    ASSET_SALE("Asset Sale Proceeds"),
    EXPENSE_REFUND("Expense Refunds & Reimbursements"),
    CAPITAL_RECEIVED("Capital & Family Funds Received"),
    LIABILITY_RECEIVED("Other Liabilities Received"),
    UNCLASSIFIED("Unclassified Inflow")
}

data class MoneyInflowTransaction(
    val entryId: String,
    val voucherNumber: String,
    val narration: String,
    val postingDate: Long,
    val category: MoneyInflowCategory,
    val ledgerName: String,
    val amountPaise: Long
)

data class MoneyInflowReport(
    val totalInflowPaise: Long,
    val unclassifiedInflowPaise: Long,
    val transactions: List<MoneyInflowTransaction>,
    val isReconciled: Boolean
)

/** External cash/bank inflow derived only from balanced, integrity-validated posted GL entries. */
class MoneyInflowCalculator {
    fun calculate(
        postedLines: List<PostedGlLine>,
        ledgers: List<LedgerEntity>,
        fromDateInclusive: Long,
        toDateInclusive: Long,
        linkedBankLedgerIds: Set<String> = emptySet()
    ): MoneyInflowReport {
        require(fromDateInclusive <= toDateInclusive) { "Start date cannot be after end date." }
        val ledgerMap = ledgers.associateBy { it.ledgerId }
        val cashIds = ledgers.filter { ledger ->
            AccountingRules.groupOf(ledger) == AccountGroup.ASSET &&
                (ledger.ledgerId in linkedBankLedgerIds || AccountingRules.subTypeOf(ledger) in
                    setOf(AccountSubType.CASH, AccountSubType.BANK, AccountSubType.WALLET))
        }.map { it.ledgerId }.toSet()

        val baselineVoucherIds = postedLines.asSequence()
            .filter { isBaseline(it.sourceType, it.voucherType) }
            .mapNotNull { it.voucherId }
            .toSet()

        val transactions = mutableListOf<MoneyInflowTransaction>()
        var total = 0L
        postedLines.asSequence()
            .filter { it.postingDate?.let { date -> date in fromDateInclusive..toDateInclusive } == true }
            .groupBy { it.entryId }
            .values
            .forEach entryLoop@ { entry ->
                if (entry.any { line ->
                        isBaseline(line.sourceType, line.voucherType) ||
                            line.reversalOfVoucherId?.let { it in baselineVoucherIds } == true ||
                            line.correctsVoucherId?.let { it in baselineVoucherIds } == true
                    }) return@entryLoop

                val cashLines = entry.filter { it.ledgerId in cashIds }
                val counterpart = entry.filterNot { it.ledgerId in cashIds }
                if (cashLines.isEmpty() || counterpart.isEmpty()) return@entryLoop
                val cashDebit = cashLines.fold(0L) { sum, line -> Math.addExact(sum, line.debitAmountPaise) }
                val cashCredit = cashLines.fold(0L) { sum, line -> Math.addExact(sum, line.creditAmountPaise) }
                val inflow = Math.subtractExact(cashDebit, cashCredit)
                if (inflow <= 0L) return@entryLoop

                val otherDebit = counterpart.fold(0L) { sum, line -> Math.addExact(sum, line.debitAmountPaise) }
                val otherCredit = counterpart.fold(0L) { sum, line -> Math.addExact(sum, line.creditAmountPaise) }
                val first = entry.first()
                val date = first.postingDate ?: return@entryLoop
                total = Math.addExact(total, inflow)

                if (otherDebit != 0L || otherCredit != inflow ||
                    entry.any { it.debitAmountPaise < 0L || it.creditAmountPaise < 0L }) {
                    transactions += MoneyInflowTransaction(
                        first.entryId, first.voucherNumber.orEmpty(), first.voucherNarration.orEmpty(),
                        date, MoneyInflowCategory.UNCLASSIFIED, "Needs accounting review", inflow
                    )
                    return@entryLoop
                }

                counterpart.forEach { line ->
                    if (line.creditAmountPaise <= 0L) return@forEach
                    val ledger = ledgerMap[line.ledgerId]
                    val category = ledger?.let { classify(it, ledgerMap) } ?: MoneyInflowCategory.UNCLASSIFIED
                    transactions += MoneyInflowTransaction(
                        entryId = line.entryId,
                        voucherNumber = line.voucherNumber.orEmpty(),
                        narration = line.voucherNarration.orEmpty(),
                        postingDate = line.postingDate ?: date,
                        category = category,
                        ledgerName = ledger?.ledgerName ?: line.ledgerName.orEmpty().ifBlank { "Unknown ledger" },
                        amountPaise = line.creditAmountPaise
                    )
                }
            }

        val allocated = transactions.fold(0L) { sum, row -> Math.addExact(sum, row.amountPaise) }
        return MoneyInflowReport(
            totalInflowPaise = total,
            unclassifiedInflowPaise = transactions.filter { it.category == MoneyInflowCategory.UNCLASSIFIED }
                .fold(0L) { sum, row -> Math.addExact(sum, row.amountPaise) },
            transactions = transactions.sortedWith(
                compareByDescending<MoneyInflowTransaction> { it.postingDate }.thenByDescending { it.voucherNumber }
            ),
            isReconciled = allocated == total
        )
    }

    private fun classify(ledger: LedgerEntity, ledgerMap: Map<String, LedgerEntity>): MoneyInflowCategory {
        return when (AccountingRules.groupOf(ledger)) {
            AccountGroup.INCOME -> MoneyInflowCategory.INCOME
            AccountGroup.EXPENSE -> MoneyInflowCategory.EXPENSE_REFUND
            AccountGroup.EQUITY -> MoneyInflowCategory.CAPITAL_RECEIVED
            AccountGroup.LIABILITY -> when (AccountingRules.subTypeOf(ledger)) {
                AccountSubType.LOAN -> MoneyInflowCategory.LOAN_RECEIVED
                else -> MoneyInflowCategory.LIABILITY_RECEIVED
            }
            AccountGroup.ASSET -> {
                val subtype = AccountingRules.subTypeOf(ledger)
                val hierarchy = generateSequence(ledger.ledgerId) { id -> ledgerMap[id]?.parentLedgerId }
                    .mapNotNull { id -> ledgerMap[id]?.ledgerName?.uppercase() }.joinToString(" ")
                when {
                    subtype == AccountSubType.RECEIVABLE || hierarchy.contains("MONEY RECEIVABLE") ||
                        ledger.ledgerName.contains("loan given", true) -> MoneyInflowCategory.LOAN_RECOVERY
                    subtype == AccountSubType.INVESTMENT || hierarchy.contains("INVESTMENTS AND DEPOSITS") ->
                        MoneyInflowCategory.INVESTMENT_REDEMPTION
                    subtype == AccountSubType.FIXED_ASSET || hierarchy.contains("PROPERTY AND PERSONAL ASSETS") ||
                        hierarchy.contains("GOLD AND JEWELLERY") || hierarchy.contains("VEHICLES") ->
                        MoneyInflowCategory.ASSET_SALE
                    else -> MoneyInflowCategory.UNCLASSIFIED
                }
            }
            else -> MoneyInflowCategory.UNCLASSIFIED
        }
    }

    private fun isBaseline(sourceType: String?, voucherType: String?): Boolean {
        fun normalize(value: String?) = value.orEmpty().trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        val source = normalize(sourceType)
        return if (source.isNotEmpty()) source in setOf("OPENINGBALANCE", "YEARENDCLOSE")
        else normalize(voucherType) in setOf("OPENINGBALANCE", "YEARENDCLOSE")
    }
}
