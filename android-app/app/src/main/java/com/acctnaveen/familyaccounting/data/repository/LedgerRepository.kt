
package com.acctnaveen.familyaccounting.data.repository

import com.acctnaveen.familyaccounting.data.local.dao.LedgerDao
import com.acctnaveen.familyaccounting.data.local.dao.JournalLineDao
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity

class LedgerRepository(
    private val ledgerDao: LedgerDao,
    private val journalLineDao: JournalLineDao? = null
) {

    suspend fun createLedger(
        ledger: LedgerEntity
    ) {
        ledgerDao.insert(ledger)
    }

    suspend fun updateLedger(
        ledger: LedgerEntity
    ) {
        ledgerDao.update(ledger)
    }

    suspend fun getAllLedgers(): List<LedgerEntity> {
        return ledgerDao.getAll()
    }

    suspend fun getLedgerById(
        ledgerId: String
    ): LedgerEntity? {
        return ledgerDao.getById(ledgerId)
    }

    suspend fun getLedgerUsageCount(
        ledgerId: String
    ): Int {
        val dao = journalLineDao
            ?: throw IllegalStateException(
                "Journal line database access is not configured."
            )

        return dao.getUsageCount(ledgerId)
    }
}
