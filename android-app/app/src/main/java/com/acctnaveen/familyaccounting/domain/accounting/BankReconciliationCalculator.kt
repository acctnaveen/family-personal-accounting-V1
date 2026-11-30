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
     * Asset ledger balance: Debit - Credit.
     * Difference: bank statement balance - book balance.
     *
     * Opening balance vouchers are included separately irrespective of
     * posting date, following the application's ledger statement convention.
     * This calculator compares balances only; it never posts adjustments.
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
        require(ledger.accountType.equals("ASSET", ignoreCase = true)) {
            "Bank reconciliation is available only for Asset ledgers."
        }
        require(statementBalancePaise >= 0L) {
            "Statement balance cannot be negative."
        }

        val voucherMap = vouchers.associateBy { it.voucherId }
        val linesByEntry = lines.groupBy { it.entryId }

        var openingBalance = 0L
        var transactionMovement = 0L
        var transactionCount = 0
        var openingVoucherCount = 0

        for (entry in entries) {
            val entryLines = linesByEntry[entry.entryId].orEmpty()
            val selectedLedgerLines = entryLines.filter {
                it.ledgerId == ledger.ledgerId
            }
            if (selectedLedgerLines.isEmpty()) continue

            val voucher = voucherMap[entry.voucherId]
            val isOpeningBalance = voucher?.voucherType.equals(
                "OPENING_BALANCE",
                ignoreCase = true
            )

            if (!isOpeningBalance && entry.postingDate > statementDate) continue

            // Reconciliation must reject the same malformed journals as
            // voucher posting and reports. A partial or malformed entry must
            // never silently distort the bank book balance.
            require(accountingValidator.validate(entryLines)) {
                "Journal entry ${entry.entryId} is invalid or unbalanced."
            }

            val ledgerMovement = selectedLedgerLines.fold(0L) { total, line ->
                Math.addExact(
                    total,
                    Math.subtractExact(
                        line.debitAmountPaise,
                        line.creditAmountPaise
                    )
                )
            }

            if (isOpeningBalance) {
                openingBalance = Math.addExact(openingBalance, ledgerMovement)
                openingVoucherCount++
            } else {
                transactionMovement = Math.addExact(transactionMovement, ledgerMovement)
                transactionCount++
            }
        }

        val bookBalance = Math.addExact(openingBalance, transactionMovement)
        require(bookBalance >= 0L) {
            "Calculated bank book balance is negative. Check opening balance and postings."
        }
        val difference = Math.subtractExact(statementBalancePaise, bookBalance)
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
