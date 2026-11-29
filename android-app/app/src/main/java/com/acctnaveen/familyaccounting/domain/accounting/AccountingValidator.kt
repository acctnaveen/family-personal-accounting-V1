package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity

class AccountingValidator {

    fun validate(
        lines: List<JournalLineEntity>
    ): Boolean {

        val totalDebit = lines.sumOf {
            it.debitAmountPaise
        }

        val totalCredit = lines.sumOf {
            it.creditAmountPaise
        }

        return totalDebit == totalCredit
    }
}
