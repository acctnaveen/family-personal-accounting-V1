package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerHierarchyValidatorTest {
    private fun ledger(id: String, type: String = "ASSET", parent: String? = null) =
        LedgerEntity(id, id, id, type, parent, true)

    @Test fun allowsNestedGroupsAndPostingLedger() {
        val existing = listOf(ledger("root"), ledger("group", parent = "root"), ledger("category", parent = "group"))
        assertTrue(LedgerHierarchyValidator.validate(ledger("bank", parent = "category"), existing).valid)
    }

    @Test fun rejectsParentOfDifferentAccountType() {
        val existing = listOf(ledger("root", "ASSET"))
        val result = LedgerHierarchyValidator.validate(ledger("expense", "EXPENSE", "root"), existing)
        assertFalse(result.valid)
    }

    @Test fun rejectsCircularHierarchy() {
        val existing = listOf(ledger("root", parent = "child"), ledger("child", parent = "root"))
        assertFalse(LedgerHierarchyValidator.validate(ledger("root", parent = "child"), existing).valid)
    }

    @Test fun movingGroupCannotPushExistingDescendantsBeyondFourLevels() {
        val existing = listOf(
            ledger("root-a"),
            ledger("root-b"),
            ledger("parent-1", parent = "root-b"),
            ledger("parent-2", parent = "parent-1"),
            ledger("moving-group", parent = "root-a"),
            ledger("subgroup", parent = "moving-group"),
            ledger("category", parent = "subgroup")
        )

        val result = LedgerHierarchyValidator.validate(
            ledger("moving-group", parent = "parent-2"),
            existing
        )

        assertFalse(result.valid)
    }

    @Test fun groupCannotBeDeactivatedWhenAnActiveGrandchildRemains() {
        val existing = listOf(
            ledger("group"),
            ledger("inactive-child", parent = "group").copy(isActive = false),
            ledger("active-posting-ledger", parent = "inactive-child")
        )

        val result = LedgerHierarchyValidator.validate(
            ledger("group").copy(isActive = false),
            existing
        )

        assertFalse(result.valid)
    }

    @Test fun rejectsHierarchyDeeperThanFourLevels() {
        val existing = listOf(
            ledger("1"), ledger("2", parent = "1"),
            ledger("3", parent = "2"), ledger("4", parent = "3")
        )
        assertFalse(LedgerHierarchyValidator.validate(ledger("5", parent = "4"), existing).valid)
    }
}
