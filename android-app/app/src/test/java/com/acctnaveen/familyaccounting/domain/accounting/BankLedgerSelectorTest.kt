package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class BankLedgerSelectorTest {
    private fun ledger(
        id: String,
        code: String,
        name: String,
        parent: String? = null,
        type: String = "ASSET",
        active: Boolean = true
    ) = LedgerEntity(
        ledgerId = id,
        ledgerCode = code,
        ledgerName = name,
        accountType = type,
        parentLedgerId = parent,
        isActive = active
    )

    @Test
    fun selectsOnlyActiveLeafLedgersUnderSavingsAndCurrentBankGroups() {
        val ledgers = listOf(
            ledger("assets", "1000", "Assets"),
            ledger("savings", "1020", "Savings Bank Accounts", "assets"),
            ledger("current", "1030", "Current Bank Accounts", "assets"),
            ledger("cash", "1010", "Cash in Hand", "assets"),
            ledger("fd", "1050", "Fixed Deposits", "assets"),
            ledger("pnb", "102001", "PNB Savings", "savings"),
            ledger("hdfc", "103001", "HDFC Current", "current"),
            ledger("inactive", "102002", "Closed Account", "savings", active = false)
        )

        val result = BankLedgerSelector.select(ledgers)

        assertEquals(listOf("hdfc", "pnb"), result.map { it.ledgerId })
    }

    @Test
    fun includesExplicitlyLinkedCustomBankLedgerButNeverGroupsOrInactiveLedgers() {
        val ledgers = listOf(
            ledger("assets", "1000", "Assets"),
            ledger("custom-group", "1099", "Other Assets", "assets"),
            ledger("custom-bank", "9001", "My Bank Account", "custom-group"),
            ledger("inactive-bank", "9002", "Closed Bank Account", "custom-group", active = false),
            ledger("cash", "1010", "Cash in Hand", "assets")
        )

        val result = BankLedgerSelector.select(
            ledgers = ledgers,
            linkedBankLedgerIds = setOf("custom-bank", "inactive-bank", "custom-group")
        )

        assertEquals(listOf("custom-bank"), result.map { it.ledgerId })
    }

    @Test
    fun excludesExplicitNonBankSubtypeEvenWhenNestedUnderBankGroup() {
        val ledgers = listOf(
            ledger("assets", "1000", "Assets"),
            ledger("savings", "1020", "Savings Bank Accounts", "assets"),
            ledger("real-estate", "102099", "Bank Property", "savings").copy(accountSubType = "FIXED_ASSET"),
            ledger("pnb", "102001", "PNB Savings", "savings"),
            ledger("custom-bank", "9001", "My Account").copy(accountSubType = "BANK")
        )

        assertEquals(listOf("custom-bank", "pnb"),
            BankLedgerSelector.select(ledgers).map { it.ledgerId })
    }

    @Test
    fun doesNotSelectLiabilityOrIncomeLedgersEvenIfTheyHaveBankGroupCode() {
        val ledgers = listOf(
            ledger("liability", "1020", "Wrong Type", type = "LIABILITY"),
            ledger("bank", "102001", "Bank", "liability", type = "ASSET")
        )

        assertEquals(emptyList<LedgerEntity>(), BankLedgerSelector.select(ledgers))
    }
}
