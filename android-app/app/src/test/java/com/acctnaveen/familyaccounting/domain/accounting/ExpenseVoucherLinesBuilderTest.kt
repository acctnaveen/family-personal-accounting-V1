package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ExpenseVoucherLinesBuilderTest {
    @Test fun expenseWithVendorTracksExpenseAndImmediateVendorSettlement() {
        val lines = ExpenseVoucherLinesBuilder.build(
            entryId = "e1",
            amountPaise = 50_000L,
            expenseLedgerId = "office-expense",
            fundingLedgerId = "bank",
            partyLedgerId = "sonam"
        )
        assertEquals(4, lines.size)
        assertEquals(100_000L, lines.sumOf { it.debitAmountPaise })
        assertEquals(100_000L, lines.sumOf { it.creditAmountPaise })
        assertEquals(50_000L, lines.filter { it.ledgerId == "office-expense" }.sumOf { it.debitAmountPaise })
        assertEquals(50_000L, lines.filter { it.ledgerId == "sonam" }.sumOf { it.debitAmountPaise })
        assertEquals(50_000L, lines.filter { it.ledgerId == "sonam" }.sumOf { it.creditAmountPaise })
    }

    @Test fun settlementOfExistingPayableDoesNotDebitExpenseAgain() {
        val lines = ExpenseVoucherLinesBuilder.build(
            entryId = "e2",
            amountPaise = 50_000L,
            expenseLedgerId = null,
            fundingLedgerId = "bank",
            partyLedgerId = "sonam",
            settleExistingPayable = true
        )
        assertEquals(2, lines.size)
        assertEquals(50_000L, lines.first { it.ledgerId == "sonam" }.debitAmountPaise)
        assertEquals(0L, lines.filter { it.ledgerId == "expense" }.sumOf { it.debitAmountPaise })
        assertEquals(lines.sumOf { it.debitAmountPaise }, lines.sumOf { it.creditAmountPaise })
    }

    @Test fun ordinaryExpenseRemainsTwoLineVoucher() {
        val lines = ExpenseVoucherLinesBuilder.build("e3", 12_500L, "travel", "cash")
        assertEquals(2, lines.size)
        assertEquals(lines.sumOf { it.debitAmountPaise }, lines.sumOf { it.creditAmountPaise })
    }

    @Test fun payableSettlementRequiresPartyLedger() {
        assertThrows(IllegalArgumentException::class.java) {
            ExpenseVoucherLinesBuilder.build("e4", 1L, null, "bank", settleExistingPayable = true)
        }
    }
}
