package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity

enum class BankReconciliationStatus {
    MATCHED,
    DIFFERENCE
}

data class BankReconciliationResult(
    val ledgerId: String,
    val ledgerName: String,
    val statementDate: Long,
    val openingBalancePaise: Long,
    val transactionMovementPaise: Long,
    val bookBalancePaise: Long,
    val statementBalancePaise: Long,
    val differencePaise: Long,
    val transactionCount: Int,
    val openingVoucherCount: Int,
    val status: BankReconciliationStatus
) {
    val isMatched: Boolean
        get() = status == BankReconciliationStatus.MATCHED
}

class BankReconciliationCalculator {

    /**
     * Calculates the bank ledger balance up to the statement date.
     *
     * All monetary values are stored in paise.
     * All dates are epoch milliseconds.
     *
     * Asset ledger balance:
     * Debit - Credit
     *
     * Difference:
     * Bank statement balance - Book balance
     *
     * A positive difference means the bank statement balance
     * is higher than the accounting book balance.
     *
     * OPENING_BALANCE vouchers are included separately,
     * irrespective of their posting date, to follow the
     * application's existing ledger statement convention.
     *
     * This calculator compares balances only. It does not
     * perform transaction matching or post adjustments.
     */
    fun calculate(
        ledger: LedgerEntity,
        vouchers: List<VoucherEntity>,
        entries: List<JournalEntryEntity>,
        lines: List<JournalLineEntity>,
        statementDate: Long,
        statementBalancePaise: Long
    ): BankReconciliationResult {

        require(statementDate >= 0L) {
            "Statement date is invalid."
        }

        require(
            ledger.accountType.equals(
                "ASSET",
                ignoreCase = true
            )
        ) {
            "Bank reconciliation is available only for Asset ledgers."
        }

        val voucherMap = vouchers.associateBy {
            it.voucherId
        }

        val linesByEntry = lines.groupBy {
            it.entryId
        }

        var openingBalance = 0L
        var transactionMovement = 0L
        var transactionCount = 0
        var openingVoucherCount = 0

        for (entry in entries) {

            val entryLines = linesByEntry[entry.entryId]
                .orEmpty()

            val selectedLedgerLines = entryLines.filter {
                it.ledgerId == ledger.ledgerId
            }

            if (selectedLedgerLines.isEmpty()) {
                continue
            }

            val voucher = voucherMap[entry.voucherId]

            val isOpeningBalance =
                voucher?.voucherType.equals(
                    "OPENING_BALANCE",
                    ignoreCase = true
                )

            // Opening balance vouchers are handled separately.
            // Normal transactions after the statement date are ignored.
            if (!isOpeningBalance && entry.postingDate > statementDate) {
                continue
            }

            validateJournalEntry(
                entryId = entry.entryId,
                entryLines = entryLines
            )

            val ledgerMovement = selectedLedgerLines.fold(0L) {
                total,
                line ->

                Math.addExact(
                    total,
                    Math.subtractExact(
                        line.debitAmountPaise,
                        line.creditAmountPaise
                    )
                )
            }

            if (isOpeningBalance) {

                openingBalance = Math.addExact(
                    openingBalance,
                    ledgerMovement
                )

                openingVoucherCount++

            } else {

                transactionMovement = Math.addExact(
                    transactionMovement,
                    ledgerMovement
                )

                transactionCount++
            }
        }

        val bookBalance = Math.addExact(
            openingBalance,
            transactionMovement
        )

        val difference = Math.subtractExact(
            statementBalancePaise,
            bookBalance
        )

        val status = if (difference == 0L) {
            BankReconciliationStatus.MATCHED
        } else {
            BankReconciliationStatus.DIFFERENCE
        }

        return BankReconciliationResult(
            ledgerId = ledger.ledgerId,
            ledgerName = ledger.ledgerName,
            statementDate = statementDate,
            openingBalancePaise = openingBalance,
            transactionMovementPaise = transactionMovement,
            bookBalancePaise = bookBalance,
            statementBalancePaise = statementBalancePaise,
            differencePaise = difference,
            transactionCount = transactionCount,
            openingVoucherCount = openingVoucherCount,
            status = status
        )
    }

    private fun validateJournalEntry(
        entryId: String,
        entryLines: List<JournalLineEntity>
    ) {

        require(entryLines.size >= 2) {
            "Journal entry $entryId must contain at least two lines."
        }

        var totalDebit = 0L
        var totalCredit = 0L

        for (line in entryLines) {

            require(
                line.debitAmountPaise >= 0L &&
                    line.creditAmountPaise >= 0L
            ) {
                "Negative amount found in journal entry $entryId."
            }

            require(
                (line.debitAmountPaise > 0L) !=
                    (line.creditAmountPaise > 0L)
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
            "Journal entry $entryId is not balanced."
        }
    }
}
