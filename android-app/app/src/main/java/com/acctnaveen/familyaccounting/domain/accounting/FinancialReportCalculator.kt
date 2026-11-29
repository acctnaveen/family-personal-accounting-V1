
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
    val closingCreditPaise: Long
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
    val totalDebitPaise: Long,
    val totalCreditPaise: Long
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
    val currentPeriodProfitPaise: Long,
    val totalLiabilitiesAndEquityPaise: Long,
    val isBalanced: Boolean
)

data class FinancialReports(
    val dayBook: List<DayBookRow>,
    val ledgerRows: List<LedgerReportRow>,
    val trialBalance: TrialBalanceReport,
    val profitLoss: ProfitLossReport,
    val balanceSheet: BalanceSheetReport
)

class FinancialReportCalculator {

    /**
     * Calculates reports from posted journal entries.
     *
     * Dates are epoch milliseconds.
     * Both date limits are inclusive.
     *
     * Amounts are stored and calculated in paise.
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

        val ledgerMap = ledgers.associateBy { it.ledgerId }
        val voucherMap = vouchers.associateBy { it.voucherId }

        val filteredEntries = entries.filter { entry ->
            (fromDateInclusive == null ||
                entry.postingDate >= fromDateInclusive) &&
                (toDateInclusive == null ||
                    entry.postingDate <= toDateInclusive)
        }

        val entryIds = filteredEntries
            .map { it.entryId }
            .toSet()

        val filteredLines = lines.filter {
            it.entryId in entryIds
        }

        val linesByEntry = filteredLines.groupBy {
            it.entryId
        }

        val linesByLedger = filteredLines.groupBy {
            it.ledgerId
        }

        // Include unknown ledger IDs so report totals do not
        // silently omit journal lines.
        val allLedgerIds = (
            ledgers.map { it.ledgerId } +
                filteredLines.map { it.ledgerId }
            ).distinct()

        val ledgerRows = allLedgerIds.map { ledgerId ->

            val ledger = ledgerMap[ledgerId]
            val ledgerLines = linesByLedger[ledgerId].orEmpty()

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

            val net = Math.subtractExact(debit, credit)

            LedgerReportRow(
                ledgerId = ledgerId,
                ledgerName = ledger?.ledgerName ?: "Unknown ledger",
                accountType = ledger?.accountType ?: "UNKNOWN",
                totalDebitPaise = debit,
                totalCreditPaise = credit,
                closingDebitPaise = if (net > 0L) net else 0L,
                closingCreditPaise = if (net < 0L) -net else 0L
            )
        }.sortedBy { it.ledgerName.lowercase() }

        // Trial Balance uses closing debit and credit balances.
        val trialDebit = sumAmounts(
            ledgerRows.map { it.closingDebitPaise }
        )

        val trialCredit = sumAmounts(
            ledgerRows.map { it.closingCreditPaise }
        )

        val trialBalance = TrialBalanceReport(
            rows = ledgerRows,
            totalDebitPaise = trialDebit,
            totalCreditPaise = trialCredit,
            isBalanced = trialDebit == trialCredit
        )

        // Profit and Loss: income less expenses.
        var totalIncome = 0L
        var totalExpense = 0L

        for (row in ledgerRows) {
            when (normalAccountType(row.accountType)) {
                AccountType.INCOME -> {
                    totalIncome = Math.addExact(
                        totalIncome,
                        row.closingCreditPaise - row.closingDebitPaise
                    )
                }

                AccountType.EXPENSE -> {
                    totalExpense = Math.addExact(
                        totalExpense,
                        row.closingDebitPaise - row.closingCreditPaise
                    )
                }

                else -> Unit
            }
        }

        val netProfit = Math.subtractExact(
            totalIncome,
            totalExpense
        )

        val profitLoss = ProfitLossReport(
            totalIncomePaise = totalIncome,
            totalExpensePaise = totalExpense,
            netProfitPaise = netProfit
        )

        // Balance Sheet: assets = liabilities + equity + profit.
        var totalAssets = 0L
        var totalLiabilities = 0L
        var totalEquity = 0L

        for (row in ledgerRows) {
            when (normalAccountType(row.accountType)) {
                AccountType.ASSET -> {
                    totalAssets = Math.addExact(
                        totalAssets,
                        row.closingDebitPaise - row.closingCreditPaise
                    )
                }

                AccountType.LIABILITY -> {
                    totalLiabilities = Math.addExact(
                        totalLiabilities,
                        row.closingCreditPaise - row.closingDebitPaise
                    )
                }

                AccountType.EQUITY -> {
                    totalEquity = Math.addExact(
                        totalEquity,
                        row.closingCreditPaise - row.closingDebitPaise
                    )
                }

                else -> Unit
            }
        }

        val liabilitiesAndEquity = Math.addExact(
            Math.addExact(totalLiabilities, totalEquity),
            netProfit
        )

        val balanceSheet = BalanceSheetReport(
            totalAssetsPaise = totalAssets,
            totalLiabilitiesPaise = totalLiabilities,
            totalEquityPaise = totalEquity,
            currentPeriodProfitPaise = netProfit,
            totalLiabilitiesAndEquityPaise = liabilitiesAndEquity,
            isBalanced = totalAssets == liabilitiesAndEquity
        )

        // Day Book: one row for each journal entry.
        val dayBook = filteredEntries.map { entry ->

            val entryLines = linesByEntry[entry.entryId].orEmpty()

            var debit = 0L
            var credit = 0L

            for (line in entryLines) {
                debit = Math.addExact(
                    debit,
                    line.debitAmountPaise
                )

                credit = Math.addExact(
                    credit,
                    line.creditAmountPaise
                )
            }

            val voucher = voucherMap[entry.voucherId]

            DayBookRow(
                entryId = entry.entryId,
                voucherNumber = voucher?.voucherNumber ?: entry.entryId,
                voucherType = voucher?.voucherType ?: "UNKNOWN",
                postingDate = entry.postingDate,
                narration = voucher?.narration.orEmpty(),
                totalDebitPaise = debit,
                totalCreditPaise = credit
            )
        }.sortedByDescending { it.postingDate }

        return FinancialReports(
            dayBook = dayBook,
            ledgerRows = ledgerRows,
            trialBalance = trialBalance,
            profitLoss = profitLoss,
            balanceSheet = balanceSheet
        )
    }

    private fun sumAmounts(amounts: List<Long>): Long {
        var total = 0L

        for (amount in amounts) {
            total = Math.addExact(total, amount)
        }

        return total
    }

    private fun normalAccountType(value: String): AccountType {
        return when (value.trim().uppercase()) {
            "ASSET", "ASSETS" -> AccountType.ASSET

            "LIABILITY", "LIABILITIES" -> AccountType.LIABILITY

            "EQUITY", "CAPITAL", "OWNER'S EQUITY" -> AccountType.EQUITY

            "INCOME", "REVENUE", "SALES" -> AccountType.INCOME

            "EXPENSE", "EXPENSES", "COST" -> AccountType.EXPENSE

            else -> AccountType.UNKNOWN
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
