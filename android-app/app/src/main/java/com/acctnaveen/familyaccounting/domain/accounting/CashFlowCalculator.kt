package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.domain.accounting.AccountSubType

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
    val cashLedgerCount: Int,
    val entryIdsByCategory: Map<CashFlowCategory, Set<String>> = emptyMap(),
    val inflowEntryIds: Set<String> = emptySet(),
    val outflowEntryIds: Set<String> = emptySet(),
    val openingBalanceEntryIds: Set<String> = emptySet(),
    val closingBalanceEntryIds: Set<String> = emptySet(),
    val integrityIssues: List<ReportIntegrityIssue> = emptyList()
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
        voucherTypesById: Map<String, String> = emptyMap(),
        linkedBankLedgerIds: Set<String> = emptySet()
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

        // Include explicitly linked custom-named bank ledgers; name/subtype
        // detection remains a compatibility fallback for older books.
        val detectedCashLedgerIds = cashLedgerIds ?: (
            ledgers.filter { isCashOrBankLedger(it) }.map { it.ledgerId } +
                linkedBankLedgerIds
            ).toSet()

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

        // Opening-balance and year-end-close journals establish or adjust
        // the balance-sheet baseline; they are never period cash receipts/payments.
        // Include them in the baseline even when their effective date equals (or
        // falls inside) the selected report window, so the cash reconciliation
        // remains independent of the period's genuine operating/investing flows.
        val baselineEntryIds = entries.asSequence()
            .filter { entry ->
                (toDateInclusive == null || entry.postingDate <= toDateInclusive) &&
                    isBaselineEntry(entry, voucherTypesById[entry.voucherId])
            }
            .map { it.entryId }
            .toSet()

        val openingEntries = entries.filter { entry ->
            (fromDateInclusive != null && entry.postingDate < fromDateInclusive) ||
                entry.entryId in baselineEntryIds
        }

        val periodEntries = entries.filter { entry ->
            entry.entryId !in baselineEntryIds &&
                (fromDateInclusive == null || entry.postingDate >= fromDateInclusive) &&
                (toDateInclusive == null || entry.postingDate <= toDateInclusive)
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
        val entryIdsByCategory = CashFlowCategory.values().associateWith { mutableSetOf<String>() }
        val inflowEntryIds = mutableSetOf<String>()
        val outflowEntryIds = mutableSetOf<String>()
        val openingBalanceEntryIds = openingEntries
            .filter { entry -> linesByEntry[entry.entryId].orEmpty().any { it.ledgerId in detectedCashLedgerIds } }
            .map { it.entryId }
            .toSet()
        val closingBalanceEntryIds = entries
            .filter { toDateInclusive == null || it.postingDate <= toDateInclusive }
            .filter { entry -> linesByEntry[entry.entryId].orEmpty().any { it.ledgerId in detectedCashLedgerIds } }
            .map { it.entryId }
            .toSet()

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

            val counterpartLines = entryLines.filter {
                it.ledgerId !in detectedCashLedgerIds
            }

            // A transfer between cash/bank ledgers has no non-cash
            // counterpart, so it is excluded. Do not skip a zero-net
            // compound entry: it may contain equal gross inflows/outflows.
            if (counterpartLines.isEmpty()) {
                continue
            }

            var counterpartNetMovement = 0L

            counterpartLines.forEach { line ->
                val ledger = ledgerMap[line.ledgerId]
                val category = ledger?.let { classifyLedger(it, ledgerMap) }
                    ?: CashFlowCategory.UNCLASSIFIED
                val flow = when (category) {
                    CashFlowCategory.OPERATING -> operating
                    CashFlowCategory.INVESTING -> investing
                    CashFlowCategory.FINANCING -> financing
                    CashFlowCategory.UNCLASSIFIED -> unclassified
                }

                // In a balanced journal, a credit to the non-cash
                // counterpart represents a cash inflow; a debit represents
                // a cash outflow. Use the actual line amount rather than
                // spreading the net cash movement proportionally across
                // unrelated ledgers.
                if (line.creditAmountPaise > 0L) {
                    val amount = line.creditAmountPaise
                    totalInflow = Math.addExact(totalInflow, amount)
                    counterpartNetMovement = Math.addExact(counterpartNetMovement, amount)
                    inflowEntryIds.add(entry.entryId)
                    addMovement(flow, amount)
                    entryIdsByCategory.getValue(category).add(entry.entryId)
                } else {
                    val amount = line.debitAmountPaise
                    totalOutflow = Math.addExact(totalOutflow, amount)
                    counterpartNetMovement = Math.subtractExact(counterpartNetMovement, amount)
                    outflowEntryIds.add(entry.entryId)
                    addMovement(flow, Math.negateExact(amount))
                    entryIdsByCategory.getValue(category).add(entry.entryId)
                }
            }

            require(counterpartNetMovement == cashMovement) {
                "Cash and non-cash journal movements do not reconcile for entry ${entry.entryId}."
            }
        }

        val netMovement = Math.subtractExact(
            totalInflow,
            totalOutflow
        )

        // Reconcile against an independent General Ledger balance, not the
        // same opening-plus-movement calculation used to derive the cash flow.
        val closingEntries = entries.filter { toDateInclusive == null || it.postingDate <= toDateInclusive }
        val closingBalance = calculateCashBalance(
            entries = closingEntries,
            linesByEntry = linesByEntry,
            cashLedgerIds = detectedCashLedgerIds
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

        val expectedClosingBalance = Math.addExact(openingBalance, netMovement)
        val isReconciled = categorizedNet == netMovement &&
            expectedClosingBalance == closingBalance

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
            cashLedgerCount = detectedCashLedgerIds.size,
            entryIdsByCategory = entryIdsByCategory.mapValues { it.value.toSet() },
            inflowEntryIds = inflowEntryIds,
            outflowEntryIds = outflowEntryIds,
            openingBalanceEntryIds = openingBalanceEntryIds,
            closingBalanceEntryIds = closingBalanceEntryIds
        )
    }

    private fun isBaselineEntry(
        entry: JournalEntryEntity,
        legacyVoucherType: String?
    ): Boolean {
        // Persisted origin is authoritative. A user-editable voucher label
        // must never hide an ordinary posted receipt/payment from cash flow.
        val source = entry.sourceType.trim().uppercase()
            .replace(Regex("[^A-Z0-9]"), "")
        if (source.isNotEmpty()) {
            return source in setOf("OPENINGBALANCE", "YEARENDCLOSE")
        }
        return isBaselineVoucher(legacyVoucherType)
    }

    private fun isBaselineVoucher(voucherType: String?): Boolean {
        val normalized = voucherType.orEmpty()
            .trim()
            .uppercase()
            .replace(Regex("[^A-Z0-9]"), "")
        return normalized in setOf("OPENINGBALANCE", "YEARENDCLOSE")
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

    /**
     * Cash and bank ledgers are identified by their name. The keyword list
     * covers the seeded chart ("Cash in Hand", "Savings Bank Accounts",
     * "Current Bank Accounts", "UPI and Wallet Balances") and common bank
     * ledger names. A ledger is only cash when it is an ASSET.
     */
    private fun isCashOrBankLedger(
        ledger: LedgerEntity
    ): Boolean {
        if (ledger.accountType.trim().uppercase() !in setOf("ASSET", "ASSETS")) return false
        // Prefer explicit COA typing so custom names work reliably.
        val subtype = AccountingRules.subTypeOf(ledger)
        if (subtype in setOf(AccountSubType.CASH, AccountSubType.BANK, AccountSubType.WALLET)) return true

        // Preserve legacy ledgers that predate explicit subtypes. Do not let
        // an explicitly typed non-cash asset become a cash equivalent by name.
        val explicitSubtype = ledger.accountSubType.trim().uppercase()
        if (explicitSubtype.isNotEmpty() && explicitSubtype != AccountSubType.GENERAL.name) return false

        val name = ledger.ledgerName.trim().uppercase()
        return listOf(
            "CASH", "BANK", "CURRENT ACCOUNT", "SAVINGS ACCOUNT",
            "PETTY CASH", "UPI", "WALLET", "CASH IN HAND", "CASH AT BANK"
        ).any(name::contains)
    }

    /**
     * Classify non-cash counterpart movements from the COA hierarchy rather
     * than guessing from free-text ledger names. Order matters: specific
     * investing and financing groups are checked before the broader
     * working-capital groups.
     */
    private fun classifyLedger(
        ledger: LedgerEntity,
        ledgerMap: Map<String, LedgerEntity>
    ): CashFlowCategory {
        // Explicit ledger configuration always wins. AUTO preserves legacy
        // hierarchy-based behaviour until the user reviews a custom ledger.
        when (ledger.cashFlowCategory.trim().uppercase()) {
            "OPERATING" -> return CashFlowCategory.OPERATING
            "INVESTING" -> return CashFlowCategory.INVESTING
            "FINANCING" -> return CashFlowCategory.FINANCING
            "UNCLASSIFIED" -> return CashFlowCategory.UNCLASSIFIED
            "AUTO", "" -> Unit
            else -> return CashFlowCategory.UNCLASSIFIED
        }

        val type = ledger.accountType.trim().uppercase()
        if (type in setOf("INCOME", "REVENUE", "SALES", "EXPENSE", "EXPENSES", "COST")) {
            return CashFlowCategory.OPERATING
        }
        if (type in setOf("EQUITY", "CAPITAL", "OWNER'S EQUITY", "OWNERS EQUITY")) {
            return CashFlowCategory.FINANCING
        }

        val ancestors = generateSequence(ledger.parentLedgerId) { parentId ->
            ledgerMap[parentId]?.parentLedgerId
        }.mapNotNull { parentId -> ledgerMap[parentId]?.ledgerName?.trim()?.uppercase() }
            .toList()
        val hierarchy = (ancestors + ledger.ledgerName.trim().uppercase()).joinToString(" ")

        return when {
            // Long-term assets and investments (cash put into or taken out of these is investing).
            hierarchy.contains("INVESTMENTS AND DEPOSITS") ||
                hierarchy.contains("PROPERTY AND PERSONAL ASSETS") ||
                hierarchy.contains("MONEY RECEIVABLE") ||
                hierarchy.contains("SECURITY DEPOSITS") ||
                hierarchy.contains("FIXED DEPOSIT") ||
                hierarchy.contains("MUTUAL FUND") ||
                hierarchy.contains("SHARES AND SECURITIES") ||
                hierarchy.contains("GOLD AND JEWELLERY") ||
                hierarchy.contains("LAND AND PROPERTY") ||
                hierarchy.contains("VEHICLES") -> CashFlowCategory.INVESTING

            // Borrowing and owner funding.
            hierarchy.contains("LONG-TERM LOANS") ||
                hierarchy.contains("MONEY BORROWED") ||
                hierarchy.contains("PERSONAL CAPITAL") ||
                hierarchy.contains("EQUITY AND CAPITAL") -> CashFlowCategory.FINANCING

            // Working capital: card bills, utility payables, other current
            // liabilities and current assets. These are day-to-day flows, so
            // they belong to operating activity rather than "unclassified".
            hierarchy.contains("CURRENT LIABILITIES") ||
                hierarchy.contains("CURRENT AND LIQUID ASSETS") -> CashFlowCategory.OPERATING

            else -> CashFlowCategory.UNCLASSIFIED
        }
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
