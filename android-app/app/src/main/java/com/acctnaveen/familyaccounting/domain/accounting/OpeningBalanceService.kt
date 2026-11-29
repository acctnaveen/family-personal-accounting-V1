package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity

class OpeningBalanceService {

    fun createOpeningBalanceEntry(
        assetLedgerId: String,
        equityLedgerId: String,
        amountPaise: Long
    ): List<JournalLineEntity> {

        return listOf(

            JournalLineEntity(
                lineId = "DR_OPEN",
                entryId = "OPENING",
                ledgerId = assetLedgerId,
                debitAmountPaise = amountPaise,
                creditAmountPaise = 0
            ),

            JournalLineEntity(
                lineId = "CR_OPEN",
                entryId = "OPENING",
                ledgerId = equityLedgerId,
                debitAmountPaise = 0,
                creditAmountPaise = amountPaise
            )
        )
    }
}
