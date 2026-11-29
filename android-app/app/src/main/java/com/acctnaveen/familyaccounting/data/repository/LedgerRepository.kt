package com.acctnaveen.familyaccounting.data.repository

import com.acctnaveen.familyaccounting.data.local.dao.LedgerDao
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity

class LedgerRepository(
    private val ledgerDao: LedgerDao
) {

    suspend fun createLedger(
        ledger: LedgerEntity
    ) {
        ledgerDao.insert(ledger)
    }

    suspend fun getAllLedgers(): List<LedgerEntity> {
        return ledgerDao.getAll()
    }
}
