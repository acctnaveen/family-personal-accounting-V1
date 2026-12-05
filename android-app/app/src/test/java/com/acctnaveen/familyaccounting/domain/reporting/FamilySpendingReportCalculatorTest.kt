package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.FamilyMemberEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import org.junit.Assert.assertEquals
import org.junit.Test

class FamilySpendingReportCalculatorTest {

    private val members = listOf(
        FamilyMemberEntity("m1", "Naveen", "SELF"),
        FamilyMemberEntity("m2", "Family", "HOUSEHOLD")
    )

    private fun line(
        id: String,
        voucherId: String,
        accountType: String = "EXPENSE",
        debit: Long = 0L,
        credit: Long = 0L
    ) = PostedGlLine(
        lineId = id,
        entryId = "entry-$id",
        ledgerId = if (accountType == "EXPENSE") "groceries" else "salary",
        debitAmountPaise = debit,
        creditAmountPaise = credit,
        postingDate = 100L,
        postingSequence = id.hashCode().toLong(),
        voucherId = voucherId,
        financialYearId = "FY-2026",
        voucherNumber = "PV-$id",
        voucherType = "PAYMENT",
        voucherNarration = "Family spending test",
        ledgerName = if (accountType == "EXPENSE") "Groceries" else "Salary",
        accountType = accountType,
        ledgerIsActive = true
    )

    private fun allocation(id: String, voucher: String, member: String, amount: Long) =
        ExpenseAllocationEntity(
            allocationId = id,
            voucherId = voucher,
            memberId = member,
            allocatedAmountPaise = amount
        )

    @Test
    fun groupsOnlyValidAllocationsAndReducesExpenseByRefunds() {
        val result = FamilySpendingReportCalculator().calculate(
            members = members,
            allocations = listOf(
                allocation("a1", "v1", "m1", 5_000L),
                allocation("a2", "v1", "m2", 3_000L),
                allocation("a3", "v2", "m1", 6_000L),
                allocation("a4", "v3", "m2", 1_000L)
            ),
            validatedPeriodLines = listOf(
                line("purchase", "v1", debit = 10_000L),
                line("refund", "v1", debit = 0L, credit = 2_000L),
                line("small-expense", "v2", debit = 5_000L),
                line("income", "v3", accountType = "INCOME", credit = 10_000L)
            )
        )

        assertEquals(8_000L, result.totalAllocatedPaise)
        assertEquals(2, result.invalidAllocationVoucherCount)
        assertEquals(listOf("Naveen", "Family"), result.rows.map { it.memberName })
        assertEquals(listOf(5_000L, 3_000L), result.rows.map { it.totalAllocatedPaise })
    }

    @Test
    fun rejectsNegativeAllocationAndPreservesUnknownMemberLabel() {
        val result = FamilySpendingReportCalculator().calculate(
            members = members,
            allocations = listOf(
                allocation("negative", "v1", "m1", -1L),
                allocation("unknown", "v2", "missing-member", 1_000L)
            ),
            validatedPeriodLines = listOf(
                line("expense", "v1", debit = 5_000L),
                line("expense2", "v2", debit = 5_000L)
            )
        )

        assertEquals(1, result.invalidAllocationVoucherCount)
        assertEquals(1_000L, result.totalAllocatedPaise)
        assertEquals("Unknown family member", result.rows.single().memberName)
    }

    @Test
    fun ignoresAllocationsForVouchersOutsideValidatedPeriod() {
        val result = FamilySpendingReportCalculator().calculate(
            members = members,
            allocations = listOf(allocation("a1", "outside", "m1", 1_000L)),
            validatedPeriodLines = emptyList()
        )

        assertEquals(0L, result.totalAllocatedPaise)
        assertEquals(0, result.invalidAllocationVoucherCount)
        assertEquals(0, result.rows.size)
    }
}
