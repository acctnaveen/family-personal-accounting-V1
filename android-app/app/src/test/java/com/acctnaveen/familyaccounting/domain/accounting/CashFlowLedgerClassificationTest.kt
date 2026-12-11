package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class CashFlowLedgerClassificationTest {

    @Test
    fun explicitlyNonCashAssetIsNotDetectedAsBankByItsName() {
        val cash = LedgerEntity(
            ledgerId = "cash",
            ledgerCode = "1010",
            ledgerName = "Cash in Hand",
            accountType = "ASSET",
            accountSubType = "CASH"
        )
        val investment = LedgerEntity(
            ledgerId = "investment",
            ledgerCode = "1060",
            ledgerName = "Bank Property Investment",
            accountType = "ASSET",
            accountSubType = "FIXED_ASSET"
        )

        val result = CashFlowCalculator().calculate(
            ledgers = listOf(cash, investment),
            entries = emptyList(),
            lines = emptyList()
        )

        assertEquals(1, result.cashLedgerCount)
    }
}
