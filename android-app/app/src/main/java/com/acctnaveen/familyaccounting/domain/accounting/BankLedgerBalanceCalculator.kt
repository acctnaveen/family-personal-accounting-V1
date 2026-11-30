package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import java.math.BigInteger

/**
 * Calculates the posted accounting balance for one bank ledger.
 * Asset ledgers are debit-normal: debits increase the balance and credits reduce it.
 */
object BankLedgerBalanceCalculator {
    fun calculate(
        ledger: LedgerEntity,
        journalLines: List<JournalLineEntity>
    ): Long? {
        if (!ledger.isActive || !ledger.accountType.equals("ASSET", ignoreCase = true)) {
            return null
        }

        return try {
            val balance = journalLines.asSequence()
                .filter { it.ledgerId == ledger.ledgerId }
                .fold(BigInteger.ZERO) { total, line ->
                    total
                        .add(BigInteger.valueOf(line.debitAmountPaise))
                        .subtract(BigInteger.valueOf(line.creditAmountPaise))
                }
            balance.longValueExact()
        } catch (_: ArithmeticException) {
            null
        }
    }
}
