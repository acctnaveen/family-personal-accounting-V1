package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.BankAccountEntity
import com.acctnaveen.familyaccounting.data.local.entity.DraftTransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BankAccountBalanceCalculatorTest {
    @Test
    fun calculatesSmsEstimateForCanonicalBankAliasesAndSelectedDate() {
        val account = BankAccountEntity(
            accountId = "hdfc-1234",
            bankName = "HDFC Bank",
            accountLast4 = "1234",
            openingBalancePaise = 100_000L,
            openingBalanceDate = 1_000L
        )
        val transactions = listOf(
            DraftTransactionEntity(
                draftId = "debit",
                sourceType = "SMS",
                bankName = "HDFC",
                accountLast4 = "1234",
                transactionDate = 2_000L,
                amountPaise = 10_000L,
                direction = "DEBIT",
                narration = "Debit"
            ),
            DraftTransactionEntity(
                draftId = "credit",
                sourceType = "SMS",
                bankName = "HDFC Bank",
                accountLast4 = "1234",
                transactionDate = 3_000L,
                amountPaise = 5_000L,
                direction = "CREDIT",
                narration = "Credit"
            ),
            DraftTransactionEntity(
                draftId = "future",
                sourceType = "SMS",
                bankName = "HDFC Bank",
                accountLast4 = "1234",
                transactionDate = 5_000L,
                amountPaise = 90_000L,
                direction = "DEBIT",
                narration = "Future"
            ),
            DraftTransactionEntity(
                draftId = "ignored",
                sourceType = "SMS",
                bankName = "HDFC Bank",
                accountLast4 = "1234",
                transactionDate = 3_500L,
                amountPaise = 99_000L,
                direction = "DEBIT",
                status = "IGNORED",
                narration = "Ignored"
            )
        )

        val result = BankAccountBalanceCalculator.calculate(account, transactions, 4_000L)

        assertEquals(95_000L, result.calculatedBalancePaise)
        assertEquals(2, result.includedTransactionCount)
    }

    @Test
    fun latestSnapshotCanBeUsedAsEstimateBaseInsteadOfOldOpeningBalance() {
        val account = BankAccountEntity(
            accountId = "hdfc-1234",
            bankName = "HDFC Bank",
            accountLast4 = "1234",
            openingBalancePaise = 500_000L,
            openingBalanceDate = 1_000L
        ).copy(
            openingBalancePaise = 450_000L,
            openingBalanceDate = 3_000L
        )
        val transactions = listOf(
            DraftTransactionEntity(
                draftId = "before-snapshot",
                sourceType = "SMS",
                bankName = "HDFC Bank",
                accountLast4 = "1234",
                transactionDate = 2_500L,
                amountPaise = 10_000L,
                direction = "DEBIT",
                narration = "Already included in snapshot"
            ),
            DraftTransactionEntity(
                draftId = "after-snapshot",
                sourceType = "SMS",
                bankName = "HDFC Bank",
                accountLast4 = "1234",
                transactionDate = 3_500L,
                amountPaise = 5_000L,
                direction = "DEBIT",
                narration = "After snapshot"
            )
        )

        val result = BankAccountBalanceCalculator.calculate(account, transactions, 4_000L)

        assertEquals(445_000L, result.calculatedBalancePaise)
    }

    @Test
    fun newerOpeningBalanceTakesPrecedenceOverOlderSmsSnapshot() {
        val account = BankAccountEntity(
            accountId = "hdfc-1234",
            bankName = "HDFC Bank",
            accountLast4 = "1234",
            openingBalancePaise = 500_000L,
            openingBalanceDate = 4_000L,
            lastSmsBalancePaise = 450_000L,
            lastSmsBalanceDate = 3_000L
        )
        val transactions = listOf(
            DraftTransactionEntity(
                draftId = "after-opening",
                sourceType = "SMS",
                bankName = "HDFC Bank",
                accountLast4 = "1234",
                transactionDate = 4_500L,
                amountPaise = 10_000L,
                direction = "DEBIT",
                narration = "After opening balance"
            )
        )

        val base = BankAccountBalanceCalculator.latestAvailableBase(account, 5_000L)
        val result = BankAccountBalanceCalculator.calculate(base, transactions, 5_000L)

        assertEquals(4_000L, base.openingBalanceDate)
        assertEquals(490_000L, result.calculatedBalancePaise)
    }

    @Test
    fun newerSmsSnapshotTakesPrecedenceOverOlderOpeningBalance() {
        val account = BankAccountEntity(
            accountId = "hdfc-1234",
            bankName = "HDFC Bank",
            accountLast4 = "1234",
            openingBalancePaise = 500_000L,
            openingBalanceDate = 2_000L,
            lastSmsBalancePaise = 450_000L,
            lastSmsBalanceDate = 4_000L
        )
        val transactions = listOf(
            DraftTransactionEntity(
                draftId = "after-snapshot",
                sourceType = "SMS",
                bankName = "HDFC Bank",
                accountLast4 = "1234",
                transactionDate = 4_500L,
                amountPaise = 10_000L,
                direction = "DEBIT",
                narration = "After SMS snapshot"
            )
        )

        val base = BankAccountBalanceCalculator.latestAvailableBase(account, 5_000L)
        val result = BankAccountBalanceCalculator.calculate(base, transactions, 5_000L)

        assertEquals(4_000L, base.openingBalanceDate)
        assertEquals(440_000L, result.calculatedBalancePaise)
    }

    @Test
    fun doesNotAssumeZeroWhenNoOpeningOrSnapshotBalanceExists() {
        val account = BankAccountEntity(
            accountId = "hdfc-1234",
            bankName = "HDFC Bank",
            accountLast4 = "1234"
        )

        val result = BankAccountBalanceCalculator.calculate(account, emptyList())

        assertNull(result.calculatedBalancePaise)
    }
}
