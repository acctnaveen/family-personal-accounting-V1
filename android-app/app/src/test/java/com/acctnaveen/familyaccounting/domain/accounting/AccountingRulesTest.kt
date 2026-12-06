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

    @Test fun loanGivenAndRecoveryRequireReceivableOrIndividualGeneralAsset() {
        assertNull(
            AccountingRules.validateDraftPurpose(
                "DEBIT", "LOAN_GIVEN",
                ledger("SONAM", "ASSET", "Sonam", "AST1121", "GENERAL")
            )
        )
        assertNull(
            AccountingRules.validateDraftPurpose(
                "CREDIT", "LOAN_RECOVERY",
                ledger("SONAM", "ASSET", "Sonam", "AST1121", "RECEIVABLE")
            )
        )
        assertNotNull(
            AccountingRules.validateDraftPurpose(
                "DEBIT", "LOAN_GIVEN",
                ledger("BANK", "ASSET", "HDFC Bank", "1020", "BANK")
            )
        )
    }

    @Test fun cashWithdrawalAndDepositRequireCashOnHandLedger() {
        assertNull(
            AccountingRules.validateDraftPurpose(
                "DEBIT", "CASH_WITHDRAWAL",
                ledger("CASH", "ASSET", "Cash in Hand", "1010", "CASH")
            )
        )
        assertNotNull(
            AccountingRules.validateDraftPurpose(
                "DEBIT", "CASH_WITHDRAWAL",
                ledger("BANK", "ASSET", "HDFC Bank", "1020", "BANK")
            )
        )
    }

    @Test fun wrongSideIncomeIsRejected() {
        assertNotNull(AccountingRules.validateDraftPurpose("DEBIT", "SALARY_OR_INCOME", ledger("S", "INCOME", "Salary", "4010", "INCOME")))
    }
}
