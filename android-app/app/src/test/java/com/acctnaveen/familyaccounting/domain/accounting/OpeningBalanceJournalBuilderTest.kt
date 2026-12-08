package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OpeningBalanceJournalBuilderTest {
    private fun ids(): () -> String {
        var next = 0
        return { "line-${++next}" }
    }

    @Test fun debitBalancesCreateCreditOpeningEquityDifference() {
        val lines = OpeningBalanceJournalBuilder.build(
            entryId = "entry",
            balances = listOf(
                OpeningBalanceInput("CASH", 100_000L, true, "NEW_REF", "INV-OP-001", "Home"),
                OpeningBalanceInput("HOME_LOAN", 30_000L, false)
            ),
            openingBalanceEquityLedgerId = "OPENING_EQUITY",
            newLineId = ids()
        )
        assertEquals(3, lines.size)
        assertEquals(100_000L, lines.sumOf { it.debitAmountPaise })
        assertEquals(100_000L, lines.sumOf { it.creditAmountPaise })
        val cash = lines.single { it.ledgerId == "CASH" }
        assertEquals("NEW_REF", cash.billReferenceType)
        assertEquals("INV-OP-001", cash.billReference)
        assertEquals("Home", cash.costCentre)
        val equity = lines.single { it.ledgerId == "OPENING_EQUITY" }
        assertEquals(70_000L, equity.creditAmountPaise)
        assertEquals(0L, equity.debitAmountPaise)
    }

    @Test fun creditBalancesCreateDebitOpeningEquityDifference() {
        val lines = OpeningBalanceJournalBuilder.build(
            entryId = "entry",
            balances = listOf(
                OpeningBalanceInput("BANK", 20_000L, true),
                OpeningBalanceInput("LOAN", 80_000L, false)
            ),
            openingBalanceEquityLedgerId = "OPENING_EQUITY",
            newLineId = ids()
        )
        assertEquals(80_000L, lines.sumOf { it.debitAmountPaise })
        assertEquals(80_000L, lines.sumOf { it.creditAmountPaise })
        val equity = lines.single { it.ledgerId == "OPENING_EQUITY" }
        assertEquals(60_000L, equity.debitAmountPaise)
        assertEquals(0L, equity.creditAmountPaise)
    }

    @Test fun alreadyBalancedOpeningBalancesNeedNoEquityDifferenceLine() {
        val lines = OpeningBalanceJournalBuilder.build(
            entryId = "entry",
            balances = listOf(
                OpeningBalanceInput("ASSET", 50_000L, true),
                OpeningBalanceInput("LIABILITY", 50_000L, false)
            ),
            openingBalanceEquityLedgerId = "OPENING_EQUITY",
            newLineId = ids()
        )
        assertEquals(2, lines.size)
        assertEquals(50_000L, lines.sumOf { it.debitAmountPaise })
        assertEquals(50_000L, lines.sumOf { it.creditAmountPaise })
    }

    @Test fun rejectsDuplicateLedgersInvalidAmountsAndEquityAsNormalLine() {
        assertThrows(IllegalArgumentException::class.java) {
            OpeningBalanceJournalBuilder.build(
                "entry", listOf(OpeningBalanceInput("A", 1L, true), OpeningBalanceInput("A", 2L, true)),
                "OPENING_EQUITY", ids()
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            OpeningBalanceJournalBuilder.build("entry", listOf(OpeningBalanceInput("A", 0L, true)), "OPENING_EQUITY", ids())
        }
        assertThrows(IllegalArgumentException::class.java) {
            OpeningBalanceJournalBuilder.build("entry", listOf(OpeningBalanceInput("OPENING_EQUITY", 1L, true)), "OPENING_EQUITY", ids())
        }
    }

    @Test fun rejectsArithmeticOverflowAndDuplicateGeneratedLineIds() {
        assertThrows(ArithmeticException::class.java) {
            OpeningBalanceJournalBuilder.build(
                "entry",
                listOf(OpeningBalanceInput("A", Long.MAX_VALUE, true), OpeningBalanceInput("B", 1L, true)),
                "OPENING_EQUITY",
                ids()
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            OpeningBalanceJournalBuilder.build(
                "entry", listOf(OpeningBalanceInput("A", 1L, true)), "OPENING_EQUITY"
            ) { "same-id" }
        }
        assertThrows(IllegalArgumentException::class.java) {
            OpeningBalanceJournalBuilder.build(
                "entry", listOf(OpeningBalanceInput("A", 1L, true)), "OPENING_EQUITY"
            ) { "" }
        }
    }
}
