
package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import java.math.BigInteger

data class BankAccountBalanceResult(
    val calculatedBalancePaise: Long?,
    val openingBalancePaise: Long?,
    val creditTotalPaise: Long,
    val debitTotalPaise: Long,
    val includedTransactionCount: Int,
    val excludedTransactionCount: Int,
    val message: String
)

object BankAccountBalanceCalculator {

    /**
     * Select the newest known opening point that is not later than the
     * dashboard's as-of date. A newer manual opening balance supersedes an
     * older SMS snapshot, and a newer SMS snapshot supersedes the opening.
     */
    fun latestAvailableBase(
        account: BankAccountEntity,
        asOfDateMillis: Long
    ): BankAccountEntity {
        val openingDate = account.openingBalanceDate
            ?.takeIf { account.openingBalancePaise != null && it <= asOfDateMillis }
        val smsDate = account.lastSmsBalanceDate
            ?.takeIf { account.lastSmsBalancePaise != null && it <= asOfDateMillis }
        val useSmsSnapshot = smsDate != null &&
            (openingDate == null || smsDate >= openingDate)

        return if (useSmsSnapshot) {
            account.copy(
                openingBalancePaise = account.lastSmsBalancePaise,
                openingBalanceDate = smsDate
            )
        } else {
            account.copy(
                openingBalancePaise = account.openingBalancePaise.takeIf { openingDate != null },
                openingBalanceDate = openingDate
            )
        }
    }

    fun calculate(
        account: BankAccountEntity,
        transactions: List<DraftTransactionEntity>,
        asOfDateMillis: Long? = null
    ): BankAccountBalanceResult {

        val openingBalance = account.openingBalancePaise
        val openingDate = account.openingBalanceDate

        // Never assume an unknown opening balance is zero.
        if (openingBalance == null || openingDate == null) {
            return BankAccountBalanceResult(
                calculatedBalancePaise = null,
                openingBalancePaise = openingBalance,
                creditTotalPaise = 0L,
                debitTotalPaise = 0L,
                includedTransactionCount = 0,
                excludedTransactionCount = transactions.size,
                message = "Enter an opening balance and its date to calculate the balance."
            )
        }

        var credits = BigInteger.ZERO
        var debits = BigInteger.ZERO

        var includedCount = 0
        var excludedCount = 0

        for (transaction in transactions) {

            // Only consider transactions belonging to this account.
            if (
                BankIdentityNormalizer.canonicalize(transaction.bankName.orEmpty()) !=
                    BankIdentityNormalizer.canonicalize(account.bankName) ||
                transaction.accountLast4 != account.accountLast4
            ) {
                excludedCount++
                continue
            }

            // Only transactions strictly after the opening balance date.
            if (transaction.transactionDate <= openingDate ||
                (asOfDateMillis != null && transaction.transactionDate > asOfDateMillis)
            ) {
                excludedCount++
                continue
            }

            val status = transaction.status.uppercase()

            // Ignore entries explicitly marked ignored or duplicate.
            if (status !in setOf("PENDING_REVIEW", "READY", "POSTED")) {
                excludedCount++
                continue
            }

            when (transaction.direction.uppercase()) {
                "CREDIT", "REFUND" -> {
                    credits = credits.add(BigInteger.valueOf(transaction.amountPaise))
                    includedCount++
                }

                "DEBIT" -> {
                    debits = debits.add(BigInteger.valueOf(transaction.amountPaise))
                    includedCount++
                }

                "REVERSAL" -> {
                    val originalMessage = transaction.originalMessage.orEmpty()
                    when {
                        Regex("""(?i)\bdebit(?:ed)?\b""").containsMatchIn(originalMessage) -> {
                            credits = credits.add(BigInteger.valueOf(transaction.amountPaise))
                            includedCount++
                        }
                        Regex("""(?i)\bcredit(?:ed)?\b""").containsMatchIn(originalMessage) -> {
                            debits = debits.add(BigInteger.valueOf(transaction.amountPaise))
                            includedCount++
                        }
                        else -> excludedCount++
                    }
                }

                else -> excludedCount++
            }
        }

        return try {

            val calculatedBalance = BigInteger
                .valueOf(openingBalance)
                .add(credits)
                .subtract(debits)

            BankAccountBalanceResult(
                calculatedBalancePaise = calculatedBalance.longValueExact(),
                openingBalancePaise = openingBalance,
                creditTotalPaise = credits.longValueExact(),
                debitTotalPaise = debits.longValueExact(),
                includedTransactionCount = includedCount,
                excludedTransactionCount = excludedCount,
                message = "Estimated balance calculated from the opening balance and imported transactions."
            )

        } catch (_: ArithmeticException) {

            BankAccountBalanceResult(
                calculatedBalancePaise = null,
                openingBalancePaise = openingBalance,
                creditTotalPaise = 0L,
                debitTotalPaise = 0L,
                includedTransactionCount = includedCount,
                excludedTransactionCount = excludedCount,
                message = "Balance calculation exceeded the supported amount range."
            )
        }
    }
}
