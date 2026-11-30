package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import java.util.UUID

/**
 * Builds a balanced expense/payment voucher while keeping an optional vendor sub-ledger.
 * A new expense with a vendor records the payable and its immediate settlement in the
 * same voucher; settling an existing payable does not create a second expense.
 */
object ExpenseVoucherLinesBuilder {
    fun build(
        entryId: String,
        amountPaise: Long,
        expenseLedgerId: String?,
        fundingLedgerId: String,
        partyLedgerId: String? = null,
        settleExistingPayable: Boolean = false
    ): List<JournalLineEntity> {
        require(entryId.isNotBlank()) { "Journal entry is required." }
        require(amountPaise > 0L) { "Amount must be greater than zero." }
        require(fundingLedgerId.isNotBlank()) { "Funding account is required." }
        if (settleExistingPayable) {
            require(!partyLedgerId.isNullOrBlank()) { "Vendor ledger is required to settle a payable." }
            return listOf(
                line(entryId, partyLedgerId, amountPaise, 0L),
                line(entryId, fundingLedgerId, 0L, amountPaise)
            )
        }
        require(!expenseLedgerId.isNullOrBlank()) { "Expense category is required." }
        return if (partyLedgerId.isNullOrBlank()) {
            listOf(
                line(entryId, expenseLedgerId, amountPaise, 0L),
                line(entryId, fundingLedgerId, 0L, amountPaise)
            )
        } else {
            listOf(
                line(entryId, expenseLedgerId, amountPaise, 0L),
                line(entryId, partyLedgerId, 0L, amountPaise),
                line(entryId, partyLedgerId, amountPaise, 0L),
                line(entryId, fundingLedgerId, 0L, amountPaise)
            )
        }
    }

    private fun line(entryId: String, ledgerId: String, debit: Long, credit: Long) =
        JournalLineEntity(
            lineId = UUID.randomUUID().toString(),
            entryId = entryId,
            ledgerId = ledgerId,
            debitAmountPaise = debit,
            creditAmountPaise = credit
        )
}
