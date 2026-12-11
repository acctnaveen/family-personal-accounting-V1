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

    private val accountingValidator = AccountingValidator()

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
     * OPENING_BALANCE vouchers are included separately when
     * their effective posting date is on or before the statement date.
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
        statementBalancePaise: Long,
        bankClassificationValidated: Boolean = false
    ): BankReconciliationResult {

        require(statementDate >= 0L) {
            "Statement date is invalid."
        }

        require(
            ledger.accountType.equals("ASSET", ignoreCase = true) &&
                (bankClassificationValidated ||
                    AccountingRules.subTypeOf(ledger) == AccountSubType.BANK)
        ) {
            "Bank reconciliation is available only for Bank asset ledgers."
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

            // The journal's persisted origin is authoritative; voucher labels are editable.
            val persistedSource = entry.sourceType.trim().uppercase()
                .replace(Regex("[^A-Z0-9]"), "")
            val isOpeningBalance = if (persistedSource.isNotEmpty()) {
                persistedSource == "OPENINGBALANCE"
            } else {
                voucher?.voucherType.equals("OPENING_BALANCE", ignoreCase = true)
            }

            // Opening balances are effective-dated too. A statement before
            // the opening-balance date must not include that later balance.
            // Normal transactions after the statement date are also ignored.
            if (entry.postingDate > statementDate) {
                continue
            }

            require(accountingValidator.validate(entryLines)) {
                "Journal entry ${entry.entryId} is invalid or unbalanced."
            }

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
}
