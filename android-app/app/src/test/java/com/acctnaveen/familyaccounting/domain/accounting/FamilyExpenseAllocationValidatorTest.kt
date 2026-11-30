package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.assertThrows
import org.junit.Test

class FamilyExpenseAllocationValidatorTest {
    @Test
    fun acceptsExactSplitAcrossFamilyMembers() {
        FamilyExpenseAllocationValidator.validate(
            expenseAmountPaise = 10000L,
            shares = listOf(
                FamilyExpenseShare("member-1", 6000L),
                FamilyExpenseShare("member-2", 4000L)
            )
        )
    }

    @Test
    fun rejectsUnderAllocation() {
        assertThrows(IllegalArgumentException::class.java) {
            FamilyExpenseAllocationValidator.validate(
                10000L,
                listOf(FamilyExpenseShare("member-1", 9000L))
            )
        }
    }

    @Test
    fun rejectsDuplicateMemberAndNonPositiveShare() {
        assertThrows(IllegalArgumentException::class.java) {
            FamilyExpenseAllocationValidator.validate(
                10000L,
                listOf(
                    FamilyExpenseShare("member-1", 5000L),
                    FamilyExpenseShare("member-1", 5000L)
                )
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            FamilyExpenseAllocationValidator.validate(
                10000L,
                listOf(FamilyExpenseShare("member-1", 10000L), FamilyExpenseShare("member-2", 0L))
            )
        }
    }

    @Test
    fun rejectsOverflowRatherThanSilentlyWrappingTotal() {
        assertThrows(ArithmeticException::class.java) {
            FamilyExpenseAllocationValidator.validate(
                Long.MAX_VALUE,
                listOf(
                    FamilyExpenseShare("member-1", Long.MAX_VALUE),
                    FamilyExpenseShare("member-2", 1L)
                )
            )
        }
    }
}
