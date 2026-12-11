package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class LedgerClassificationValidatorTest {

    private fun ledger(
        id: String,
        type: String,
        subtype: String = "GENERAL",
        parent: String? = null,
        active: Boolean = true,
        cashFlow: String = "AUTO",
        normalBalance: String = ""
    ) = LedgerEntity(
        ledgerId = id,
        ledgerCode = id,
        ledgerName = id,
        accountType = type,
        parentLedgerId = parent,
        isActive = active,
        accountSubType = subtype,
        normalBalance = normalBalance,
        cashFlowCategory = cashFlow
    )

    @Test
    fun acceptsValidExplicitAndLegacyCompatibleConfigurations() {
        val parent = ledger("assets", "ASSET")
        val bank = ledger("bank", "ASSET", "BANK", parent = "assets", cashFlow = "OPERATING", normalBalance = "DEBIT")
        assertTrue(LedgerClassificationValidator.validate(bank, listOf(parent, bank)).isEmpty())
        val general = ledger("custom", "ASSET", "GENERAL")
        assertTrue(LedgerClassificationValidator.validate(general, listOf(general)).isEmpty())
    }

    @Test
    fun rejectsSubtypeThatConflictsWithAccountGroup() {
        val invalid = ledger("bad", "ASSET", "EXPENSE")
        assertTrue(LedgerClassificationValidator.validate(invalid, listOf(invalid)).any { it.contains("not valid") })
    }

    @Test
    fun rejectsUnknownGroupSubtypeNormalBalanceAndCashFlowCategory() {
        val invalid = ledger("bad", "MYSTERY", "NOPE", cashFlow = "SIDEWAYS", normalBalance = "BOTH")
        val issues = LedgerClassificationValidator.validate(invalid, listOf(invalid))
        assertTrue(issues.size >= 4)
    }

    @Test
    fun rejectsParentFromDifferentAccountGroup() {
        val parent = ledger("income-parent", "INCOME")
        val child = ledger("child", "ASSET", parent = parent.ledgerId)
        assertTrue(LedgerClassificationValidator.validate(child, listOf(parent, child)).any { it.contains("same account group") })
    }

    @Test
    fun rejectsMissingAndInactiveParents() {
        val missing = ledger("child", "ASSET", parent = "missing")
        assertTrue(LedgerClassificationValidator.validate(missing, listOf(missing)).any { it.contains("missing parent") })
        val inactiveParent = ledger("parent", "ASSET", active = false)
        val child = ledger("child", "ASSET", parent = "parent")
        assertTrue(LedgerClassificationValidator.validate(child, listOf(inactiveParent, child)).any { it.contains("inactive parent") })
    }

    @Test
    fun rejectsCircularParentHierarchy() {
        val a = ledger("a", "ASSET", parent = "b")
        val b = ledger("b", "ASSET", parent = "a")
        assertTrue(LedgerClassificationValidator.validate(a, listOf(a, b)).any { it.contains("circular") })
    }

    @Test
    fun allowsContraNormalBalanceButRejectsUnknownNormalBalance() {
        val contraAsset = ledger("contra", "ASSET", normalBalance = "CREDIT")
        assertTrue(LedgerClassificationValidator.validate(contraAsset, listOf(contraAsset)).isEmpty())
        val invalid = contraAsset.copy(normalBalance = "NEUTRAL")
        assertFalse(LedgerClassificationValidator.validate(invalid, listOf(invalid)).isEmpty())
    }
}
