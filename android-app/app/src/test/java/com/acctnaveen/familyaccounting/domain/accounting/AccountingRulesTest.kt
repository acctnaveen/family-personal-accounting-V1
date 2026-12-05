package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AccountingRulesTest {
    private fun ledger(
        id: String,
        type: String,
        name: String = id,
        code: String = id,
        subtype: String = "GENERAL"
    ) = LedgerEntity(id, code, name, type, accountSubType = subtype)

    @Test fun derivesGoldenRuleNormalBalances() {
        assertEquals(NormalBalance.DEBIT, AccountingRules.normalBalanceOf(ledger("B", "ASSET")))
        assertEquals(NormalBalance.DEBIT, AccountingRules.normalBalanceOf(ledger("E", "EXPENSE")))
        assertEquals(NormalBalance.CREDIT, AccountingRules.normalBalanceOf(ledger("L", "LIABILITY")))
        assertEquals(NormalBalance.CREDIT, AccountingRules.normalBalanceOf(ledger("I", "INCOME")))
        assertEquals(NormalBalance.CREDIT, AccountingRules.normalBalanceOf(ledger("C", "EQUITY")))
    }

    @Test fun explicitNormalBalanceOverridesDerivedGroup() {
        val contraAsset = ledger("A", "ASSET").copy(normalBalance = "CREDIT")
        assertEquals(NormalBalance.CREDIT, AccountingRules.normalBalanceOf(contraAsset))
    }

    @Test fun salaryReceiptSuggestsBankDebitAndIncomeCredit() {
        val result = AccountingRules.suggestBankEntry(
            "CREDIT", "SALARY_OR_INCOME",
            ledger("B", "ASSET", "HDFC Bank", "1020", "BANK"),
            ledger("S", "INCOME", "Salary", "4010", "INCOME"),
            50000L
        )!!
        assertEquals("B", result.debitLedgerId)
        assertEquals("S", result.creditLedgerId)
    }

    @Test fun loanRepaymentDebitsLoanLiability() {
        val loan = ledger("L", "LIABILITY", "Home Loan", "2020", "LOAN")
        assertEquals(NormalBalance.CREDIT, AccountingRules.normalBalanceOf(loan))
        assertNull(AccountingRules.validateDraftPurpose("DEBIT", "LOAN_REPAYMENT", loan))
    }

    @Test fun cardSettlementRequiresCardLiability() {
        val card = ledger("C", "LIABILITY", "Credit Card", "2010", "CREDIT_CARD")
        assertNull(AccountingRules.validateDraftPurpose("DEBIT", "CARD_BILL_SETTLEMENT", card))
        assertNotNull(AccountingRules.validateDraftPurpose("DEBIT", "CARD_BILL_SETTLEMENT", ledger("L", "LIABILITY", "Home Loan", "2020", "LOAN")))
    }

    @Test fun wrongSideIncomeIsRejected() {
        assertNotNull(AccountingRules.validateDraftPurpose("DEBIT", "SALARY_OR_INCOME", ledger("S", "INCOME", "Salary", "4010", "INCOME")))
    }
}
