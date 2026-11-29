package com.acctnaveen.familyaccounting.domain.accounting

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
