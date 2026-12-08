
package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity

data class LedgerReportRow(
    val ledgerId: String,
    val ledgerName: String,
    val accountType: String,
    val totalDebitPaise: Long,
    val totalCreditPaise: Long,
    val closingDebitPaise: Long,
    val closingCreditPaise: Long,
    val ledgerCode: String = "",
    val normalBalance: String = "UNKNOWN"
)

data class TrialBalanceReport(
    val rows: List<LedgerReportRow>,
    val totalDebitPaise: Long,
    val totalCreditPaise: Long,
    val isBalanced: Boolean
)

data class DayBookRow(
    val entryId: String,
    val voucherNumber: String,
    val voucherType: String,
    val postingDate: Long,
    val narration: String,
    val ledgerId: String,
    val ledgerName: String,
    val particulars: String,
    val debitAmountPaise: Long,
    val creditAmountPaise: Long,
    val lineId: String = "",
    val openingBalancePaise: Long = 0L,
    val runningBalancePaise: Long = 0L,
    val postingSequence: Long? = null
)

data class ProfitLossReport(
    val totalIncomePaise: Long,
    val totalExpensePaise: Long,
    val netProfitPaise: Long
)

data class BalanceSheetReport(
    val totalAssetsPaise: Long,
    val totalLiabilitiesPaise: Long,
    val totalEquityPaise: Long,
    val accumulatedProfitPaise: Long,
    val totalLiabilitiesAndEquityPaise: Long,
    val isBalanced: Boolean
)

data class ReportIntegrityIssue(
    val code: String,
    val message: String
)

data class FinancialReports(
    val dayBook: List<DayBookRow>,
    val ledgerRows: List<LedgerReportRow>,
    val trialBalance: TrialBalanceReport,
    val profitLoss: ProfitLossReport,
    val balanceSheet: BalanceSheetReport,
    val integrityIssues: List<ReportIntegrityIssue> = emptyList(),
    /** Period-only nominal ledger balances used by P&L drill-downs. */
    val profitLossLedgerRows: List<LedgerReportRow> = emptyList()
)

class FinancialReportCalculator {

    /**
     * Date values must be epoch milliseconds.
     *
     * Profit and Loss:
     * Uses entries within the selected date range.
     *
     * Trial Balance and Balance Sheet:
     * Use cumulative entries up to the selected end date.
     *
     * All monetary values are stored in paise.
     */
    fun calculate(
        ledgers: List<LedgerEntity>,
        vouchers: List<VoucherEntity>,
        entries: List<JournalEntryEntity>,
        lines: List<JournalLineEntity>,
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null
    ): FinancialReports {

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

        val voucherMap = vouchers.associateBy {
            it.voucherId
        }

        // Reports must never silently hide malformed source records. Keep
        // the calculated totals available, but surface integrity issues.
        val integrityIssues = mutableListOf<ReportIntegrityIssue>()
        val knownLedgerIds = ledgerMap.keys
        val knownEntryIds = entries.map { it.entryId }.toSet()
        val knownVoucherIds = voucherMap.keys

        if (ledgers.map { it.ledgerId }.distinct().size != ledgers.size) {
            integrityIssues += ReportIntegrityIssue(
                "DUPLICATE_LEDGER_ID",
                "Duplicate ledger identifiers were found. Verify the Chart of Accounts."
            )
        }
        if (entries.map { it.entryId }.distinct().size != entries.size) {
            integrityIssues += ReportIntegrityIssue(
                "DUPLICATE_ENTRY_ID",
                "Duplicate journal entry identifiers were found."
            )
        }
        if (vouchers.map { it.voucherId }.distinct().size != vouchers.size) {
            integrityIssues += ReportIntegrityIssue(
                "DUPLICATE_VOUCHER_ID",
                "Duplicate voucher identifiers were found."
            )
        }

        lines.forEach { line ->
            if (line.entryId !in knownEntryIds) {
                integrityIssues += ReportIntegrityIssue(
                    "ORPHAN_JOURNAL_LINE_ENTRY",
                    "A journal line refers to a missing journal entry."
                )
            }
            if (line.ledgerId !in knownLedgerIds) {
                integrityIssues += ReportIntegrityIssue(
                    "ORPHAN_JOURNAL_LINE_LEDGER",
                    "A journal line refers to a ledger that does not exist."
                )
            }
            if (
                line.debitAmountPaise < 0L ||
                line.creditAmountPaise < 0L ||
                ((line.debitAmountPaise > 0L) == (line.creditAmountPaise > 0L))
            ) {
                integrityIssues += ReportIntegrityIssue(
                    "INVALID_JOURNAL_LINE",
                    "A journal line has a negative amount or an invalid debit/credit combination."
                )
            }
        }

        entries.filter { it.voucherId !in knownVoucherIds }.forEach {
            integrityIssues += ReportIntegrityIssue(
                "MISSING_VOUCHER",
                "A journal entry is not linked to an existing voucher."
            )
        }

        if (lines.map { it.lineId }.distinct().size != lines.size) {
            integrityIssues += ReportIntegrityIssue(
                "DUPLICATE_JOURNAL_LINE_ID",
                "Duplicate journal line identifiers were found."
            )
        }

        // Balance each journal entry independently. A balanced grand total
        // must never conceal one debit/credit mismatch offset by another entry.
        val linesByEntryId = lines.groupBy { it.entryId }
        entries.forEach { entry ->
            val entryLines = linesByEntryId[entry.entryId].orEmpty()
            if (entryLines.isEmpty()) {
                integrityIssues += ReportIntegrityIssue(
                    "EMPTY_JOURNAL_ENTRY",
                    "Journal entry '${entry.entryId}' has no journal lines."
                )
                return@forEach
            }

            try {
                val debitTotal = entryLines.fold(0L) { total, line ->
                    Math.addExact(total, line.debitAmountPaise)
                }
                val creditTotal = entryLines.fold(0L) { total, line ->
                    Math.addExact(total, line.creditAmountPaise)
                }
                if (debitTotal != creditTotal) {
                    integrityIssues += ReportIntegrityIssue(
                        "UNBALANCED_JOURNAL_ENTRY",
                        "Journal entry '${entry.entryId}' is unbalanced: debit and credit totals differ."
                    )
                }
            } catch (_: ArithmeticException) {
                integrityIssues += ReportIntegrityIssue(
                    "JOURNAL_ENTRY_AMOUNT_OVERFLOW",
                    "Journal entry '${entry.entryId}' exceeds the supported monetary calculation range."
                )
            }
        }

        val usedLedgerIds = lines.map { it.ledgerId }.toSet()
        ledgers.filter {
            it.ledgerId in usedLedgerIds &&
                normalAccountType(it.accountType) == AccountType.UNKNOWN
        }.forEach { ledger ->
            integrityIssues += ReportIntegrityIssue(
                "UNKNOWN_ACCOUNT_TYPE",
                "Ledger '${ledger.ledgerName}' has an unrecognised account type '${ledger.accountType}'. Its balance cannot be classified safely."
            )
        }

        // A posting ledger must be an active leaf and its classification
        // must agree with its parent COA group. Do not silently infer or
        // rewrite account types from ledger names.
        val ledgerIdsWithChildren = ledgers.mapNotNull { it.parentLedgerId }.toSet()
        lines.map { it.ledgerId }.distinct().forEach { ledgerId ->
            val ledger = ledgerMap[ledgerId] ?: return@forEach
            // Current active status controls whether a ledger may receive new
            // postings. It does not retroactively invalidate journal lines
            // that were valid when originally posted. Historical deactivation
            // must not make the Trial Balance / Balance Sheet appear corrupt.
            if (ledgerId in ledgerIdsWithChildren) {
                integrityIssues += ReportIntegrityIssue(
                    "POSTING_TO_GROUP_LEDGER",
                    "Posted journal lines use group ledger '${ledger.ledgerName}'. Post transactions to an active child ledger instead."
                )
            }
            val parent = ledger.parentLedgerId?.let { ledgerMap[it] }
            if (
                parent != null &&
                normalAccountType(ledger.accountType) != AccountType.UNKNOWN &&
                normalAccountType(parent.accountType) != AccountType.UNKNOWN &&
                normalAccountType(ledger.accountType) != normalAccountType(parent.accountType)
            ) {
                integrityIssues += ReportIntegrityIssue(
                    "ACCOUNT_TYPE_PARENT_MISMATCH",
                    "Ledger '${ledger.ledgerName}' is classified as ${ledger.accountType}, but its parent '${parent.ledgerName}' is ${parent.accountType}. Correct the Chart of Accounts classification; report totals follow the ledger's account type."
                )
            }
        }

        // Entries within the selected reporting period.
        val periodEntries = entries.filter { entry ->

            (fromDateInclusive == null ||
                entry.postingDate >= fromDateInclusive) &&

                (toDateInclusive == null ||
                    entry.postingDate <= toDateInclusive)
        }

        // Entries from the beginning up to the selected
        // closing date. Used for balance sheet and trial balance.
        val cumulativeEntries = entries.filter { entry ->

            toDateInclusive == null ||
                entry.postingDate <= toDateInclusive
        }

        val periodEntryIds = periodEntries
            .map { it.entryId }
            .toSet()

        val cumulativeEntryIds = cumulativeEntries
            .map { it.entryId }
            .toSet()

        val periodLines = lines.filter {
            it.entryId in periodEntryIds
        }

        val cumulativeLines = lines.filter {
            it.entryId in cumulativeEntryIds
        }

        // A year-end P&L closing journal is a technical transfer from
        // nominal ledgers to retained earnings, not a new period income or
        // expense. Keep it in Day Book, Trial Balance and Balance Sheet, but
        // exclude it from the Profit & Loss calculation. Recognise the old
        // JOURNAL + narration form so historical closes remain correct.
        val profitLossEntryIds = periodEntries
            .filterNot { entry ->
                val voucher = voucherMap[entry.voucherId]
                AccountingVoucherClassification.isYearEndClosingVoucher(
                    voucher?.voucherType,
                    voucher?.narration
                )
            }
            .map { it.entryId }
            .toSet()
        val profitLossLines = periodLines.filter { it.entryId in profitLossEntryIds }

        val periodLedgerRows = buildLedgerRows(
            ledgers = ledgers,
            lines = profitLossLines
        )

        val profitLoss = calculateProfitLoss(
            periodLedgerRows
        )

        // Cumulative balances for Trial Balance and Balance Sheet.
        val cumulativeLedgerRows = buildLedgerRows(
            ledgers = ledgers,
            lines = cumulativeLines
        )

        val trialBalance = calculateTrialBalance(
            cumulativeLedgerRows
        )

        val balanceSheet = calculateBalanceSheet(
            cumulativeLedgerRows
        )

        // Opening balances for a filtered Day Book are the posted movements
        // strictly before the selected start date. Balances are ledger-specific:
        // adding unrelated ledgers into one running total would be misleading.
        val entriesBeforePeriod = if (fromDateInclusive == null) {
            emptySet()
        } else {
            entries.filter { it.postingDate < fromDateInclusive }
                .map { it.entryId }
                .toSet()
        }
        val openingBalancesByLedger = lines.asSequence()
            .filter { it.entryId in entriesBeforePeriod }
            .groupBy { it.ledgerId }
            .mapValues { (_, ledgerLines) ->
                ledgerLines.fold(0L) { total, line ->
                    Math.addExact(
                        total,
                        Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                    )
                }
            }
        val runningBalancesByLedger = openingBalancesByLedger.toMutableMap()

        val periodLinesByEntry = periodLines.groupBy { it.entryId }
        val orderedDayBookRows = periodEntries
            .flatMap { entry ->
                val entryLines = periodLinesByEntry[entry.entryId].orEmpty()
                val voucher = voucherMap[entry.voucherId]
                entryLines.map { line ->
                    val otherLedgers = entryLines
                        .filterNot { it.lineId == line.lineId }
                        .mapNotNull { ledgerMap[it.ledgerId]?.ledgerName }
                        .distinct()
                    DayBookRow(
                        entryId = entry.entryId,
                        voucherNumber = voucher?.voucherNumber ?: entry.entryId,
                        voucherType = voucher?.voucherType ?: "UNKNOWN",
                        postingDate = entry.postingDate,
                        narration = voucher?.narration.orEmpty(),
                        ledgerId = line.ledgerId,
                        ledgerName = ledgerMap[line.ledgerId]?.ledgerName ?: "Unknown ledger",
                        particulars = listOf(
                            ledgerMap[line.ledgerId]?.ledgerName ?: "Unknown ledger",
                            otherLedgers.joinToString(", ")
                        ).filter { it.isNotBlank() }.joinToString(" • "),
                        debitAmountPaise = line.debitAmountPaise,
                        creditAmountPaise = line.creditAmountPaise,
                        lineId = line.lineId,
                        postingSequence = entry.postingSequence
                    )
                }
            }
            // Use stable database identifiers after the posting date so two
            // same-day transactions always produce the same running balance.
            .sortedWith(
                compareBy<DayBookRow> { it.postingDate }
                    .thenBy { it.postingSequence ?: Long.MAX_VALUE }
                    .thenBy { it.entryId }
                    .thenBy { it.lineId }
            )

        val dayBook = orderedDayBookRows.map { row ->
            val opening = openingBalancesByLedger.getOrDefault(row.ledgerId, 0L)
            val previous = runningBalancesByLedger.getOrDefault(row.ledgerId, opening)
            val running = Math.addExact(
                previous,
                Math.subtractExact(row.debitAmountPaise, row.creditAmountPaise)
            )
            runningBalancesByLedger[row.ledgerId] = running
            row.copy(
                openingBalancePaise = opening,
                runningBalancePaise = running
            )
        }

        return FinancialReports(
            dayBook = dayBook,
            ledgerRows = cumulativeLedgerRows,
            trialBalance = trialBalance,
            profitLoss = profitLoss,
            balanceSheet = balanceSheet,
            integrityIssues = integrityIssues.distinctBy { it.code + it.message },
            profitLossLedgerRows = periodLedgerRows
        )
    }

    private fun buildLedgerRows(
        ledgers: List<LedgerEntity>,
        lines: List<JournalLineEntity>
    ): List<LedgerReportRow> {

        val ledgerMap = ledgers.associateBy {
            it.ledgerId
        }

        val linesByLedger = lines.groupBy {
            it.ledgerId
        }

        val allLedgerIds = (
            ledgers.map { it.ledgerId } +
                lines.map { it.ledgerId }
            ).distinct()

        return allLedgerIds.map { ledgerId ->

            val ledger = ledgerMap[ledgerId]
            val ledgerLines = linesByLedger[ledgerId]
                .orEmpty()

            var debit = 0L
            var credit = 0L

            for (line in ledgerLines) {

                require(
                    line.debitAmountPaise >= 0L &&
                        line.creditAmountPaise >= 0L
                ) {
                    "Negative journal amounts are not allowed."
                }

                debit = Math.addExact(
                    debit,
                    line.debitAmountPaise
                )

                credit = Math.addExact(
                    credit,
                    line.creditAmountPaise
                )
            }

            val net = Math.subtractExact(
                debit,
                credit
            )

            LedgerReportRow(
                ledgerId = ledgerId,
                ledgerName = ledger?.ledgerName
                    ?: "Unknown ledger",
                accountType = ledger?.accountType
                    ?: "UNKNOWN",
                ledgerCode = ledger?.ledgerCode.orEmpty(),
                normalBalance = ledger?.let { AccountingRules.normalBalanceOf(it).name } ?: NormalBalance.UNKNOWN.name,
                totalDebitPaise = debit,
                totalCreditPaise = credit,
                closingDebitPaise = if (net > 0L) {
                    net
                } else {
                    0L
                },
                closingCreditPaise = if (net < 0L) {
                    Math.negateExact(net)
                } else {
                    0L
                }
            )

        }.sortedBy {
            it.ledgerName.lowercase()
        }
    }

    private fun calculateTrialBalance(
        rows: List<LedgerReportRow>
    ): TrialBalanceReport {

        val totalDebit = sumAmounts(
            rows.map { it.closingDebitPaise }
        )

        val totalCredit = sumAmounts(
            rows.map { it.closingCreditPaise }
        )

        return TrialBalanceReport(
            rows = rows,
            totalDebitPaise = totalDebit,
            totalCreditPaise = totalCredit,
            isBalanced = totalDebit == totalCredit
        )
    }

    private fun calculateProfitLoss(
        rows: List<LedgerReportRow>
    ): ProfitLossReport {
        var income = 0L
        var expense = 0L

        for (row in rows) {
            when (normalAccountType(row.accountType)) {
                AccountType.INCOME -> {
                    income = Math.addExact(
                        income,
                        Math.subtractExact(row.totalCreditPaise, row.totalDebitPaise)
                    )
                }
                AccountType.EXPENSE -> {
                    // Credits/refunds reduce the same expense ledger.
                    // Preserve the signed balance; do not reclassify it
                    // as income merely because credits exceed debits.
                    expense = Math.addExact(
                        expense,
                        Math.subtractExact(row.totalDebitPaise, row.totalCreditPaise)
                    )
                }
                else -> Unit
            }
        }

        return ProfitLossReport(
            totalIncomePaise = income,
            totalExpensePaise = expense,
            netProfitPaise = Math.subtractExact(income, expense)
        )
    }

    private fun calculateBalanceSheet(
        rows: List<LedgerReportRow>
    ): BalanceSheetReport {
        var assets = 0L
        var liabilities = 0L
        var equity = 0L
        var accumulatedIncome = 0L
        var accumulatedExpense = 0L

        for (row in rows) {
            val debit = row.totalDebitPaise
            val credit = row.totalCreditPaise

            when (normalAccountType(row.accountType)) {
                AccountType.ASSET -> {
                    val netDebit = Math.subtractExact(debit, credit)
                    if (row.normalBalance.equals(NormalBalance.CREDIT.name, true)) {
                        // Explicit credit-normal contra-assets (for example,
                        // accumulated depreciation) reduce total assets.
                        assets = Math.subtractExact(assets, Math.negateExact(netDebit))
                    } else if (netDebit >= 0L) {
                        assets = Math.addExact(assets, netDebit)
                    } else {
                        // A debit-normal asset with a credit balance (for
                        // example, a bank overdraft) is presented as liability.
                        liabilities = Math.addExact(liabilities, Math.negateExact(netDebit))
                    }
                }
                AccountType.LIABILITY -> {
                    val netCredit = Math.subtractExact(credit, debit)
                    if (row.normalBalance.equals(NormalBalance.DEBIT.name, true)) {
                        // Explicit debit-normal contra-liabilities reduce liabilities.
                        liabilities = Math.subtractExact(liabilities, Math.negateExact(netCredit))
                    } else if (netCredit >= 0L) {
                        liabilities = Math.addExact(liabilities, netCredit)
                    } else {
                        // A credit-normal liability with a debit balance is
                        // presented as an asset (for example, an advance).
                        assets = Math.addExact(assets, Math.negateExact(netCredit))
                    }
                }
                AccountType.EQUITY -> {
                    equity = Math.addExact(equity, Math.subtractExact(credit, debit))
                }
                AccountType.INCOME -> {
                    accumulatedIncome = Math.addExact(
                        accumulatedIncome,
                        Math.subtractExact(credit, debit)
                    )
                }
                AccountType.EXPENSE -> {
                    accumulatedExpense = Math.addExact(
                        accumulatedExpense,
                        Math.subtractExact(debit, credit)
                    )
                }
                AccountType.UNKNOWN -> Unit
            }
        }

        val accumulatedProfit = Math.subtractExact(accumulatedIncome, accumulatedExpense)
        val liabilitiesAndEquity = Math.addExact(
            Math.addExact(liabilities, equity),
            accumulatedProfit
        )

        return BalanceSheetReport(
            totalAssetsPaise = assets,
            totalLiabilitiesPaise = liabilities,
            totalEquityPaise = equity,
            accumulatedProfitPaise = accumulatedProfit,
            totalLiabilitiesAndEquityPaise = liabilitiesAndEquity,
            isBalanced = assets == liabilitiesAndEquity
        )
    }

    private fun sumAmounts(
        amounts: List<Long>
    ): Long {

        var total = 0L

        for (amount in amounts) {
            total = Math.addExact(total, amount)
        }

        return total
    }

    private fun normalAccountType(
        value: String
    ): AccountType {

        return when (value.trim().uppercase()) {

            "ASSET", "ASSETS" ->
                AccountType.ASSET

            "LIABILITY", "LIABILITIES" ->
                AccountType.LIABILITY

            "EQUITY", "CAPITAL", "OWNER'S EQUITY" ->
                AccountType.EQUITY

            "INCOME", "REVENUE", "SALES" ->
                AccountType.INCOME

            "EXPENSE", "EXPENSES", "COST" ->
                AccountType.EXPENSE

            else ->
                AccountType.UNKNOWN
        }
    }

    private enum class AccountType {
        ASSET,
        LIABILITY,
        EQUITY,
        INCOME,
        EXPENSE,
        UNKNOWN
    }
}
