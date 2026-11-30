
package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import java.math.BigDecimal
import java.math.RoundingMode

enum class CashFlowCategory {
    OPERATING,
    INVESTING,
    FINANCING,
    UNCLASSIFIED
}

data class CashFlowSection(
    val category: CashFlowCategory,
    val totalInflowPaise: Long,
    val totalOutflowPaise: Long
) {
    val netFlowPaise: Long
        get() = Math.subtractExact(
            totalInflowPaise,
            totalOutflowPaise
        )
}

data class CashFlowReport(
    val openingCashBalancePaise: Long,
    val operating: CashFlowSection,
    val investing: CashFlowSection,
    val financing: CashFlowSection,
    val unclassified: CashFlowSection,
    val totalInflowPaise: Long,
    val totalOutflowPaise: Long,
    val netCashMovementPaise: Long,
    val closingCashBalancePaise: Long,
    val isReconciled: Boolean,
    val cashLedgerCount: Int
)

class CashFlowCalculator {

    private data class MutableFlow(
        var inflow: Long = 0L,
        var outflow: Long = 0L
    )

    /**
     * All dates are epoch milliseconds.
     *
     * Cash and bank balances are calculated using debit minus credit.
     *
     * Transfers between identified cash/bank ledgers are excluded
     * from cash flow because they do not change total cash equivalents.
     *
     * Amounts are stored in paise.
     */
    fun calculate(
        ledgers: List<LedgerEntity>,
        entries: List<JournalEntryEntity>,
        lines: List<JournalLineEntity>,
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null,
        cashLedgerIds: Set<String>? = null,
        cashFlowClassifications: Map<String, CashFlowCategory> = emptyMap()
    ): CashFlowReport {

        require(
            fromDateInclusive == null ||
                toDateInclusive == null ||
                fromDateInclusive <= toDateInclusive
        ) {
            "Start date cannot be after end date."
        }

        val ledgerMap = ledgers.associateBy {
            it.ledgerId
        }

        val detectedCashLedgerIds = cashLedgerIds
            ?: ledgers
                .filter { isCashOrBankLedger(it) }
                .map { it.ledgerId }
                .toSet()

        require(detectedCashLedgerIds.isNotEmpty()) {
            "No cash or bank ledgers found. Create a ledger with a recognizable cash or bank name."
        }

        val unknownCashLedgerIds = detectedCashLedgerIds.filter {
            ledgerMap[it] == null
        }

        require(unknownCashLedgerIds.isEmpty()) {
            "Cash or bank ledger selection contains an unknown ledger."
        }

        val entriesById = entries.associateBy {
            it.entryId
        }

        val linesByEntry = lines.groupBy {
            it.entryId
        }

        val openingEntries = entries.filter { entry ->
            fromDateInclusive != null &&
                entry.postingDate < fromDateInclusive
        }

        val periodEntries = entries.filter { entry ->

            (fromDateInclusive == null ||
                entry.postingDate >= fromDateInclusive) &&

                (toDateInclusive == null ||
                    entry.postingDate <= toDateInclusive)
        }

        val openingBalance = calculateCashBalance(
            entries = openingEntries,
            linesByEntry = linesByEntry,
            cashLedgerIds = detectedCashLedgerIds
        )

        val operating = MutableFlow()
        val investing = MutableFlow()
        val financing = MutableFlow()
        val unclassified = MutableFlow()

        var totalInflow = 0L
        var totalOutflow = 0L

        for (entry in periodEntries) {

            val entryLines = linesByEntry[entry.entryId]
                .orEmpty()

            validateEntry(entryLines)

            val cashLines = entryLines.filter {
                it.ledgerId in detectedCashLedgerIds
            }

            if (cashLines.isEmpty()) {
                continue
            }

            var cashDebit = 0L
            var cashCredit = 0L

            for (line in cashLines) {

                cashDebit = Math.addExact(
                    cashDebit,
                    line.debitAmountPaise
                )

                cashCredit = Math.addExact(
                    cashCredit,
                    line.creditAmountPaise
                )
            }

            val cashMovement = Math.subtractExact(
                cashDebit,
                cashCredit
            )

            // Cash-to-bank or bank-to-cash transfers have zero
            // combined movement and are not external cash flows.
            if (cashMovement == 0L) {
                continue
            }

            val counterpartLines = entryLines.filter {
                it.ledgerId !in detectedCashLedgerIds
            }

            require(counterpartLines.isNotEmpty()) {
                "Cash movement has no corresponding non-cash ledger entry: ${entry.entryId}"
            }

            val weights = counterpartLines.map { line ->

                Math.addExact(
                    line.debitAmountPaise,
                    line.creditAmountPaise
                )
            }

            val totalWeight = weights.fold(0L) { total, amount ->
                Math.addExact(total, amount)
            }

            require(totalWeight > 0L) {
                "Unable to classify cash movement for entry ${entry.entryId}."
            }

            var allocated = 0L

            counterpartLines.forEachIndexed { index, line ->

                val allocation = if (index == counterpartLines.lastIndex) {

                    Math.subtractExact(
                        cashMovement,
                        allocated
                    )

                } else {

                    proportionalAmount(
                        totalAmount = cashMovement,
                        weight = weights[index],
                        totalWeight = totalWeight
                    )
                }

                allocated = Math.addExact(
                    allocated,
                    allocation
                )

                val ledger = ledgerMap[line.ledgerId]

                val category = if (ledger == null) {
                    CashFlowCategory.UNCLASSIFIED
                } else {
                    cashFlowClassifications[ledger.ledgerId]
                        ?: classifyLedger(ledger)
                }

                addMovement(
                    flow = when (category) {
                        CashFlowCategory.OPERATING -> operating
                        CashFlowCategory.INVESTING -> investing
                        CashFlowCategory.FINANCING -> financing
                        CashFlowCategory.UNCLASSIFIED -> unclassified
                    },
                    movement = allocation
                )
            }

            if (cashMovement > 0L) {
                totalInflow = Math.addExact(
                    totalInflow,
                    cashMovement
                )
            } else {
                totalOutflow = Math.addExact(
                    totalOutflow,
                    Math.negateExact(cashMovement)
                )
            }
        }

        val netMovement = Math.subtractExact(
            totalInflow,
            totalOutflow
        )

        val closingBalance = Math.addExact(
            openingBalance,
            netMovement
        )

        val operatingSection = operating.toSection(
            CashFlowCategory.OPERATING
        )

        val investingSection = investing.toSection(
            CashFlowCategory.INVESTING
        )

        val financingSection = financing.toSection(
            CashFlowCategory.FINANCING
        )

        val unclassifiedSection = unclassified.toSection(
            CashFlowCategory.UNCLASSIFIED
        )

        val categorizedNet = listOf(
            operatingSection.netFlowPaise,
            investingSection.netFlowPaise,
            financingSection.netFlowPaise,
            unclassifiedSection.netFlowPaise
        ).fold(0L) { total, amount ->
            Math.addExact(total, amount)
        }

        val isReconciled = categorizedNet == netMovement &&
            Math.addExact(openingBalance, netMovement) == closingBalance

        return CashFlowReport(
            openingCashBalancePaise = openingBalance,
            operating = operatingSection,
            investing = investingSection,
            financing = financingSection,
            unclassified = unclassifiedSection,
            totalInflowPaise = totalInflow,
            totalOutflowPaise = totalOutflow,
            netCashMovementPaise = netMovement,
            closingCashBalancePaise = closingBalance,
            isReconciled = isReconciled,
            cashLedgerCount = detectedCashLedgerIds.size
        )
    }

    private fun calculateCashBalance(
        entries: List<JournalEntryEntity>,
        linesByEntry: Map<String, List<JournalLineEntity>>,
        cashLedgerIds: Set<String>
    ): Long {

        var balance = 0L

        for (entry in entries) {

            val entryLines = linesByEntry[entry.entryId]
                .orEmpty()

            validateEntry(entryLines)

            for (line in entryLines) {

                if (line.ledgerId !in cashLedgerIds) {
                    continue
                }

                balance = Math.addExact(
                    balance,
                    Math.subtractExact(
                        line.debitAmountPaise,
                        line.creditAmountPaise
                    )
                )
            }
        }

        return balance
    }

    private fun validateEntry(
        entryLines: List<JournalLineEntity>
    ) {

        require(entryLines.isNotEmpty()) {
            "Journal entry contains no lines."
        }

        var totalDebit = 0L
        var totalCredit = 0L

        for (line in entryLines) {

            require(
                line.debitAmountPaise >= 0L &&
                    line.creditAmountPaise >= 0L
            ) {
                "Negative journal amount found."
            }

            require(
                (line.debitAmountPaise == 0L) !=
                    (line.creditAmountPaise == 0L)
            ) {
                "Each journal line must contain exactly one positive debit or credit amount."
            }

            totalDebit = Math.addExact(
                totalDebit,
                line.debitAmountPaise
            )

            totalCredit = Math.addExact(
                totalCredit,
                line.creditAmountPaise
            )
        }

        require(totalDebit == totalCredit) {
            "Unbalanced journal entry found. Debit and credit totals do not match."
        }
    }

    private fun isCashOrBankLedger(
        ledger: LedgerEntity
    ): Boolean {

        if (!ledger.accountType.equals(
                "ASSET",
                ignoreCase = true
            )
        ) {
            return false
        }

        val name = ledger.ledgerName
            .trim()
            .uppercase()

        val keywords = listOf(
            "CASH",
            "BANK",
            "CURRENT ACCOUNT",
            "SAVINGS ACCOUNT",
            "PETTY CASH",
            "UPI WALLET",
            "CASH IN HAND",
            "CASH AT BANK"
        )

        return keywords.any { keyword ->
            name.contains(keyword)
        }
    }

    private fun classifyLedger(
        ledger: LedgerEntity
    ): CashFlowCategory {

        val type = ledger.accountType
            .trim()
            .uppercase()

        val name = ledger.ledgerName
            .trim()
            .uppercase()

        val financingKeywords = listOf(
            "LOAN",
            "BORROWING",
            "DEBENTURE",
            "SHARE CAPITAL",
            "OWNER CAPITAL",
            "PARTNER CAPITAL",
            "OVERDRAFT",
            "TERM FINANCE"
        )

        val investingKeywords = listOf(
            "FIXED ASSET",
            "LAND",
            "BUILDING",
            "MACHINERY",
            "PLANT",
            "EQUIPMENT",
            "VEHICLE",
            "FURNITURE",
            "INVESTMENT",
            "INTANGIBLE ASSET"
        )

        return when {

            type in listOf(
                "INCOME",
                "REVENUE",
                "SALES",
                "EXPENSE",
                "EXPENSES",
                "COST"
            ) -> CashFlowCategory.OPERATING

            financingKeywords.any { name.contains(it) } ->
                CashFlowCategory.FINANCING

            investingKeywords.any { name.contains(it) } ->
                CashFlowCategory.INVESTING

            type in listOf(
                "EQUITY",
                "CAPITAL",
                "OWNER'S EQUITY"
            ) -> CashFlowCategory.FINANCING

            // Generic assets/liabilities are not enough to determine cash-flow
            // activity reliably. Keep them visible for review instead of
            // silently misclassifying loans, deposits or working-capital items.
            type in listOf(
                "ASSET",
                "ASSETS",
                "LIABILITY",
                "LIABILITIES"
            ) -> CashFlowCategory.UNCLASSIFIED

            else -> CashFlowCategory.UNCLASSIFIED
        }
    }

    private fun proportionalAmount(
        totalAmount: Long,
        weight: Long,
        totalWeight: Long
    ): Long {

        require(totalWeight > 0L) {
            "Total allocation weight must be positive."
        }

        return BigDecimal.valueOf(totalAmount)
            .multiply(BigDecimal.valueOf(weight))
            .divide(
                BigDecimal.valueOf(totalWeight),
                0,
                RoundingMode.DOWN
            )
            .longValueExact()
    }

    private fun addMovement(
        flow: MutableFlow,
        movement: Long
    ) {

        if (movement > 0L) {

            flow.inflow = Math.addExact(
                flow.inflow,
                movement
            )

        } else if (movement < 0L) {

            flow.outflow = Math.addExact(
                flow.outflow,
                Math.negateExact(movement)
            )
        }
    }

    private fun MutableFlow.toSection(
        category: CashFlowCategory
    ): CashFlowSection {

        return CashFlowSection(
            category = category,
            totalInflowPaise = inflow,
            totalOutflowPaise = outflow
        )
    }
}
