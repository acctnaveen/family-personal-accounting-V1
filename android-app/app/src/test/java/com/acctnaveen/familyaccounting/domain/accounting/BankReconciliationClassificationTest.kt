package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Test

class BankReconciliationClassificationTest {

    @Test(expected = IllegalArgumentException::class)
    fun nonBankAssetWithBankLikeNameCannotBeReconciledAsBank() {
        val investment = LedgerEntity(
            ledgerId = "investment",
            ledgerCode = "1060",
            ledgerName = "Bank Property Investment",
            accountType = "ASSET",
            accountSubType = "FIXED_ASSET"
        )
        BankReconciliationCalculator().calculate(
            ledger = investment,
            vouchers = emptyList(),
            entries = emptyList(),
            lines = emptyList(),
            statementDate = 100L,
            statementBalancePaise = 0L
        )
    }
}
