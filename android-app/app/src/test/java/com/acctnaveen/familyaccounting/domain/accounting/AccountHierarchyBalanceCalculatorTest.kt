package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountHierarchyBalanceCalculatorTest {
    private val assets = LedgerEntity("assets", "1000", "Assets", "ASSET")
    private val bankGroup = LedgerEntity("banks", "1020", "Bank Accounts", "ASSET", "assets")
    private val pnb = LedgerEntity("pnb", "102001", "PNB", "ASSET", "banks")
    private val hdfc = LedgerEntity("hdfc", "102002", "HDFC", "ASSET", "banks")
    private val ledgers = listOf(assets, bankGroup, pnb, hdfc)

    @Test
    fun calculatesLeafBalancesAndRollsThemUpOnceToAncestors() {
        val result = AccountHierarchyBalanceCalculator.calculate(
            ledgers,
            listOf(
                line("pnb-dr", "pnb", debit = 100_000L),
                line("pnb-cr", "pnb", credit = 25_000L),
                line("hdfc-dr", "hdfc", debit = 40_000L)
            )
        )
        assertEquals(75_000L, result["pnb"])
        assertEquals(40_000L, result["hdfc"])
        assertEquals(115_000L, result["banks"])
        assertEquals(115_000L, result["assets"])
    }

    @Test
    fun usesCreditNormalBalanceForLiabilityLedgers() {
        val group = LedgerEntity("liabilities", "2000", "Liabilities", "LIABILITY")
        val loan = LedgerEntity("loan", "202001", "Personal Loan", "LIABILITY", "liabilities")
        val result = AccountHierarchyBalanceCalculator.calculate(
            listOf(group, loan),
            listOf(line("loan-cr", "loan", credit = 250_000L), line("loan-dr", "loan", debit = 50_000L))
        )
        assertEquals(200_000L, result["loan"])
        assertEquals(200_000L, result["liabilities"])
    }

    @Test
    fun doesNotDoubleCountParentAndChildBalances() {
        val result = AccountHierarchyBalanceCalculator.calculate(
            ledgers,
            listOf(line("pnb", "pnb", debit = 10_000L), line("hdfc", "hdfc", debit = 20_000L))
        )
        assertEquals(30_000L, result["assets"])
        assertEquals(30_000L, result["banks"])
    }


    @Test
    fun appliesParentNormalSideAfterRollingUpContraBalanceLedgers() {
        val contraAsset = LedgerEntity(
            "contra", "102003", "Contra Asset", "ASSET", "banks",
            normalBalance = "CREDIT"
        )
        val result = AccountHierarchyBalanceCalculator.calculate(
            ledgers + contraAsset,
            listOf(
                line("pnb", "pnb", debit = 20_000L),
                line("contra", "contra", debit = 10_000L)
            )
        )
        assertEquals(-10_000L, result["contra"])
        assertEquals(30_000L, result["banks"])
        assertEquals(30_000L, result["assets"])
    }

    @Test
    fun returnsNullForUnknownNormalSideOrOverflow() {
        val unknown = LedgerEntity("unknown", "9000", "Unknown", "OTHER")
        val result = AccountHierarchyBalanceCalculator.calculate(
            listOf(pnb, unknown),
            listOf(
                line("max", "pnb", debit = Long.MAX_VALUE),
                line("overflow", "pnb", debit = 1L)
            )
        )
        assertNull(result["pnb"])
        assertNull(result["unknown"])
    }

    private fun line(id: String, ledgerId: String, debit: Long = 0L, credit: Long = 0L) =
        JournalLineEntity(
            lineId = id,
            entryId = "entry-$id",
            ledgerId = ledgerId,
            debitAmountPaise = debit,
            creditAmountPaise = credit
        )
}
