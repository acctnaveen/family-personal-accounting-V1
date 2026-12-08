package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.repository.ChartOfAccountsSeeder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartOfAccountsSeederTest {

    @Test
    fun defaultChart_hasUniqueCodesAndNames() {
        val chart = ChartOfAccountsSeeder.defaultChart

        assertEquals(chart.size, chart.map { it.code }.toSet().size)
        assertEquals(chart.size, chart.map { it.name }.toSet().size)
    }

    @Test
    fun everyChildHasAnExistingParentOfTheSameAccountType() {
        val chart = ChartOfAccountsSeeder.defaultChart
        val byCode = chart.associateBy { it.code }

        chart.filter { it.parentCode != null }.forEach { child ->
            val parent = byCode[child.parentCode]
            assertTrue("Missing parent for ${child.code}", parent != null)
            assertEquals(parent?.type, child.type)
        }
    }

    @Test
    fun chartContainsAllFiveCoreAccountTypes() {
        val types = ChartOfAccountsSeeder.defaultChart.map { it.type }.toSet()

        assertEquals(
            setOf("ASSET", "LIABILITY", "EQUITY", "INCOME", "EXPENSE"),
            types
        )
    }

    @Test
    fun chartHasIntermediateGroupsForAssetsLiabilitiesIncomeAndExpenses() {
        val byCode = ChartOfAccountsSeeder.defaultChart.associateBy { it.code }

        assertEquals("1000", byCode["1001"]?.parentCode)
        assertEquals("1001", byCode["1020"]?.parentCode)
        assertEquals("2000", byCode["2001"]?.parentCode)
        assertEquals("2002", byCode["2020"]?.parentCode)
        assertEquals("4001", byCode["4010"]?.parentCode)
        assertEquals("5001", byCode["5010"]?.parentCode)
        assertEquals("5002", byCode["5060"]?.parentCode)
    }

    @Test
    fun defaultChartAssignsStableCashFlowSubtypesByLedgerCode() {
        val byCode = ChartOfAccountsSeeder.defaultChart.associateBy { it.code }
        assertEquals(AccountSubType.CASH, byCode["1010"]?.accountSubType)
        assertEquals(AccountSubType.BANK, byCode["1020"]?.accountSubType)
        assertEquals(AccountSubType.WALLET, byCode["1040"]?.accountSubType)
        assertEquals(AccountSubType.INVESTMENT, byCode["1050"]?.accountSubType)
        assertEquals(AccountSubType.INVESTMENT, byCode["1060"]?.accountSubType)
        assertEquals(AccountSubType.INVESTMENT, byCode["1070"]?.accountSubType)
        assertEquals(AccountSubType.INVESTMENT, byCode["1080"]?.accountSubType)
        assertEquals(AccountSubType.INVESTMENT, byCode["1090"]?.accountSubType)
        assertEquals(AccountSubType.INVESTMENT, byCode["1100"]?.accountSubType)
        assertEquals(AccountSubType.BORROWING, byCode["2060"]?.accountSubType)
        assertEquals(AccountSubType.CAPITAL, byCode["3010"]?.accountSubType)
    }

    @Test
    fun chartContainsUsefulPersonalFinanceLedgers() {
        val names = ChartOfAccountsSeeder.defaultChart.map { it.name }.toSet()

        assertTrue("Savings Bank Accounts" in names)
        assertTrue("Salary" in names)
        assertTrue("Groceries and Daily Needs" in names)
        assertTrue("Land and Property" in names)
        assertTrue("Credit Card Outstanding" in names)
        assertTrue("Home Loan" in names)
        assertTrue("Mutual Funds" in names)
    }
}
