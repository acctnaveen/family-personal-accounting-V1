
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
        validateHierarchy(ledger, creating = true)
        ledgerDao.insert(ledger)
    }

    suspend fun updateLedger(
        ledger: LedgerEntity
    ) {
        validateHierarchy(ledger, creating = false)
        ledgerDao.update(ledger)
    }

    private suspend fun validateHierarchy(
        candidate: LedgerEntity,
        creating: Boolean
    ) {
        val existing = ledgerDao.getAll()
        val result = com.acctnaveen.familyaccounting.domain.accounting.LedgerHierarchyValidator
            .validate(candidate, existing)
        require(result.valid) { result.message }

        val old = existing.firstOrNull { it.ledgerId == candidate.ledgerId }
        if (!creating && old != null && old.parentLedgerId != candidate.parentLedgerId) {
            val usage = journalLineDao?.getUsageCount(candidate.ledgerId) ?: 0
            require(usage == 0) {
                "This ledger has historical vouchers. Its parent group cannot be changed; create a new ledger and use a controlled reclassification voucher instead."
            }
        }

        val parentId = candidate.parentLedgerId
        if (parentId != null) {
            val parent = existing.firstOrNull { it.ledgerId == parentId }
            if (parent != null) {
                val usage = journalLineDao?.getUsageCount(parentId) ?: 0
                require(usage == 0) {
                    "This parent ledger already has posted transactions and cannot be converted into a group. Select an existing group or create a new subgroup."
                }
            }
        }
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
