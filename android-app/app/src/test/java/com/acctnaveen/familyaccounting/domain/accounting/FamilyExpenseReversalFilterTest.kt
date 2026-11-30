package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class FamilyExpenseReversalFilterTest {
    @Test fun findsOnlyOriginalVouchersWithRecordedReversal() {
        val vouchers = listOf(
            VoucherEntity("original-1", "PAY-001", "PAYMENT", 1L, "Rent"),
            VoucherEntity("original-2", "PAY-002", "PAYMENT", 2L, "Groceries"),
            VoucherEntity("reverse-1", "REV-001", "REVERSAL", 3L, "Reversal of PAY-001 | Rent")
        )
        assertEquals(setOf("original-1"), FamilyExpenseReversalFilter.reversedOriginalVoucherIds(vouchers))
    }
}
