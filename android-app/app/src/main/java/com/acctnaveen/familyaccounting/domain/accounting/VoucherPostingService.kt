package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity

class VoucherPostingService {

    fun validateVoucher(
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
