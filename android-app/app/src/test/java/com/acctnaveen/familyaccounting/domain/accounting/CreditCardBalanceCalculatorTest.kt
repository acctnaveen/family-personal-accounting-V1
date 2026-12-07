package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CreditCardBalanceCalculatorTest {

    private fun line(
        id: String,
        ledgerId: String,
        debit: Long = 0L,
        credit: Long = 0L
    ) = PostedGlLine(
        lineId = id,
        entryId = "entry-$id",
        ledgerId = ledgerId,
        debitAmountPaise = debit,
        creditAmountPaise = credit,
        postingDate = 100L,
        postingSequence = id.hashCode().toLong(),
        voucherId = "voucher-$id",
        financialYearId = "FY-2026",
        voucherNumber = "PV-$id",
        voucherType = "PAYMENT",
        voucherNarration = "Card activity",
        ledgerName = "Credit Card",
        accountType = "LIABILITY",
        ledgerIsActive = true
    )

    @Test
    fun calculatesOutstandingFromCreditLessDebit() {
        val ledgers = listOf(
            LedgerEntity("card", "CC001", "HDFC Credit Card", "LIABILITY")
        )

        val result = CreditCardBalanceCalculator().calculate(
            ledgers,
            listOf(
                line("purchase", "card", credit = 125_000L),
                line("payment", "card", debit = 40_000L),
                line("refund", "card", debit = 5_000L)
            )
        )

        assertEquals(1, result.size)
        assertEquals(80_000L, result.single().balancePaise)
    }

    @Test
    fun includesActiveAndInactiveLiabilityLeafLedgersRecognisedAsCards() {
        val ledgers = listOf(
            LedgerEntity("card", "CC001", "HDFC", "LIABILITY"),
            LedgerEntity("named-card", "2002", "SBI Credit Card", "LIABILITY"),
            LedgerEntity("inactive", "CC002", "Inactive Card", "LIABILITY", isActive = false),
            LedgerEntity("asset", "CC003", "Card-shaped asset", "ASSET"),
            LedgerEntity("group", "CC004", "Credit Card Group", "LIABILITY"),
            LedgerEntity("child", "2003", "Other Card", "LIABILITY", parentLedgerId = "group")
        )

        val result = CreditCardBalanceCalculator().calculate(ledgers, emptyList())

        assertEquals(listOf("HDFC", "Inactive Card", "SBI Credit Card"), result.map { it.ledgerName })
    }

    @Test
    fun recognisesOrdinarilyNamedChildLedgerUnderCreditCardOutstandingGroup() {
        val ledgers = listOf(
            LedgerEntity("liabilities", "2000", "LIABILITIES", "LIABILITY"),
            LedgerEntity("current", "2001", "Current Liabilities", "LIABILITY", parentLedgerId = "liabilities"),
            LedgerEntity("card-group", "2010", "Credit Card Outstanding", "LIABILITY", parentLedgerId = "current"),
            LedgerEntity("hdfc-card", "2011", "HDFC", "LIABILITY", parentLedgerId = "card-group"),
            LedgerEntity("loan", "2041", "Personal Loan - HDFC", "LIABILITY", parentLedgerId = "current")
        )

        val result = CreditCardBalanceCalculator().calculate(
            ledgers,
            listOf(line("card-purchase", "hdfc-card", credit = 125_000L))
        )

        assertEquals(listOf("HDFC"), result.map { it.ledgerName })
        assertEquals(125_000L, result.single().balancePaise)
    }

    @Test
    fun retainsDebitBalanceAsNegativeAmountWhenCardIsOverpaid() {
        val ledgers = listOf(
            LedgerEntity("card", "CC001", "HDFC Credit Card", "LIABILITY")
        )

        val result = CreditCardBalanceCalculator().calculate(
            ledgers,
            listOf(line("overpayment", "card", debit = 20_000L))
        )

        assertEquals(-20_000L, result.single().balancePaise)
    }

    @Test
    fun usesCheckedArithmeticForCardBalance() {
        val ledgers = listOf(
            LedgerEntity("card", "CC001", "HDFC Credit Card", "LIABILITY")
        )

        try {
            CreditCardBalanceCalculator().calculate(
                ledgers,
                listOf(
                    line("one", "card", credit = Long.MAX_VALUE),
                    line("two", "card", credit = 1L)
                )
            )
            throw AssertionError("Expected overflow to be rejected")
        } catch (expected: ArithmeticException) {
            assertTrue(expected.message.orEmpty().isNotBlank() || expected.message == null)
        }
    }
}
