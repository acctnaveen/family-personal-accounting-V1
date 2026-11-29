package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.repository.LedgerRepository

class CreateLedgerUseCase(
    private val repository: LedgerRepository
) {

    suspend operator fun invoke(
        ledger: LedgerEntity
    ) {
        repository.createLedger(ledger)
    }
}
