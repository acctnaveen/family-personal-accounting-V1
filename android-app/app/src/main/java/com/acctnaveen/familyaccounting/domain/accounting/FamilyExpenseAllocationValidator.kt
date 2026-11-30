package com.acctnaveen.familyaccounting.domain.accounting

data class FamilyExpenseShare(
    val memberId: String,
    val amountPaise: Long
)

object FamilyExpenseAllocationValidator {
    fun validate(expenseAmountPaise: Long, shares: List<FamilyExpenseShare>) {
        require(expenseAmountPaise > 0L) {
            "Expense amount must be greater than zero."
        }
        require(shares.isNotEmpty()) {
            "At least one family member allocation is required."
        }
        require(shares.all { it.memberId.isNotBlank() }) {
            "Every allocation must identify a family member."
        }
        require(shares.map { it.memberId }.distinct().size == shares.size) {
            "A family member can appear only once in an allocation."
        }
        require(shares.all { it.amountPaise > 0L }) {
            "Every family allocation must be greater than zero."
        }

        val totalAllocated = shares.fold(0L) { total, share ->
            Math.addExact(total, share.amountPaise)
        }
        require(totalAllocated == expenseAmountPaise) {
            "Member allocations must equal the full expense amount."
        }
    }
}
