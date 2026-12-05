package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountingVoucherClassificationTest {
    @Test
    fun identifiesNewDedicatedYearEndCloseTypeCaseInsensitively() {
        assertTrue(
            AccountingVoucherClassification.isYearEndClosingVoucher(
                "year_end_close",
                "System close"
            )
        )
    }

    @Test
    fun identifiesLegacyJournalCloseByStableNarrationPrefix() {
        assertTrue(
            AccountingVoucherClassification.isYearEndClosingVoucher(
                "JOURNAL",
                "Year-end P&L closing for FY 2026-2027"
            )
        )
    }

    @Test
    fun doesNotClassifyOrdinaryJournalAsYearEndClose() {
        assertFalse(
            AccountingVoucherClassification.isYearEndClosingVoucher(
                "JOURNAL",
                "Monthly expense adjustment"
            )
        )
    }
}
