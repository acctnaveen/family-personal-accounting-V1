package com.acctnaveen.familyaccounting.feature.reports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StandardLedgerHistoryTableTest {

    @Test
    fun formatsDebitAndCreditRunningBalancesWithAccountingSides() {
        assertEquals("₹1250.00 Dr", historySignedMoney(125_000L))
        assertEquals("-₹750.00 Cr", historySignedMoney(-75_000L))
        assertEquals("₹0.00", historySignedMoney(0L))
    }

    @Test
    fun rejectsUnrepresentableAbsoluteBalance() {
        assertThrows(ArithmeticException::class.java) {
            historySignedMoney(Long.MIN_VALUE)
        }
    }

    @Test
    fun formatsHistoryDatesInIndianCalendarDate() {
        // 2026-12-05 00:00:00 UTC; rendered in Asia/Kolkata.
        assertEquals("05/12/2026", historyDate(1_796_428_800_000L))
    }
}
