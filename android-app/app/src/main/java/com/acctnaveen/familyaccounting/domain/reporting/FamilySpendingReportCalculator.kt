package com.acctnaveen.familyaccounting.domain.reporting

import com.acctnaveen.familyaccounting.data.local.entity.ExpenseAllocationEntity
import com.acctnaveen.familyaccounting.data.local.entity.FamilyMemberEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine

data class FamilyMemberSpendingResult(
    val memberName: String,
    val totalAllocatedPaise: Long,
    val allocationCount: Int
)

data class FamilySpendingCalculation(
    val rows: List<FamilyMemberSpendingResult>,
    val totalAllocatedPaise: Long,
    val invalidAllocationVoucherCount: Int
)

/** Calculates member allocations against validated posted expense amounts. */
class FamilySpendingReportCalculator {
    fun calculate(
        members: List<FamilyMemberEntity>,
        allocations: List<ExpenseAllocationEntity>,
        validatedPeriodLines: List<PostedGlLine>
    ): FamilySpendingCalculation {
        val expenseByVoucher = validatedPeriodLines.asSequence()
            .filter { line ->
                line.voucherId != null &&
                    line.accountType?.uppercase()?.let { it in setOf("EXPENSE", "EXPENSES", "COST") } == true
            }
            .groupBy { it.voucherId!! }
            .mapValues { (_, lines) ->
                lines.fold(0L) { total, line ->
                    Math.addExact(
                        total,
                        Math.subtractExact(line.debitAmountPaise, line.creditAmountPaise)
                    )
                }.coerceAtLeast(0L)
            }
        val periodVoucherIds = validatedPeriodLines.mapNotNull { it.voucherId }.toSet()
        val periodAllocations = allocations.filter { it.voucherId in periodVoucherIds }
        val allocationsByVoucher = periodAllocations.groupBy { it.voucherId }
        val invalidVoucherIds = allocationsByVoucher.filter { (voucherId, voucherAllocations) ->
            val allocated = voucherAllocations.fold(0L) { total, item ->
                Math.addExact(total, item.allocatedAmountPaise)
            }
            allocated < 0L ||
                voucherAllocations.any { it.allocatedAmountPaise < 0L } ||
                allocated > (expenseByVoucher[voucherId] ?: 0L)
        }.keys
        val validAllocations = periodAllocations.filter { it.voucherId !in invalidVoucherIds }
        val memberNames = members.associate { it.memberId to it.displayName }
        val rows = validAllocations.groupBy { it.memberId }.map { (memberId, memberAllocations) ->
            FamilyMemberSpendingResult(
                memberName = memberNames[memberId] ?: "Unknown family member",
                totalAllocatedPaise = memberAllocations.fold(0L) { total, item ->
                    Math.addExact(total, item.allocatedAmountPaise)
                },
                allocationCount = memberAllocations.size
            )
        }.sortedByDescending { it.totalAllocatedPaise }

        return FamilySpendingCalculation(
            rows = rows,
            totalAllocatedPaise = validAllocations.fold(0L) { total, item ->
                Math.addExact(total, item.allocatedAmountPaise)
            },
            invalidAllocationVoucherCount = invalidVoucherIds.size
        )
    }
}
