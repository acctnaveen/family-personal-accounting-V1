package com.acctnaveen.familyaccounting.domain.accounting
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import org.junit.Assert.*
import org.junit.Test
class AccountingRulesTest {
 private fun l(id:String,type:String,name:String=id,code:String=id,sub:String="GENERAL")=LedgerEntity(id,code,name,type,accountSubType=sub)
 @Test fun goldenRulesNormalBalances(){ assertEquals(NormalBalance.DEBIT,AccountingRules.normalBalanceOf(l("B","ASSET"))); assertEquals(NormalBalance.DEBIT,AccountingRules.normalBalanceOf(l("E","EXPENSE"))); assertEquals(NormalBalance.CREDIT,AccountingRules.normalBalanceOf(l("L","LIABILITY"))); assertEquals(NormalBalance.CREDIT,AccountingRules.normalBalanceOf(l("I","INCOME"))); assertEquals(NormalBalance.CREDIT,AccountingRules.normalBalanceOf(l("C","EQUITY"))) }
 @Test fun salaryReceivedIsBankDebitSalaryIncomeCredit(){ val e=AccountingRules.suggestBankEntry("CREDIT","INCOME",l("B","ASSET","HDFC Bank","1020","BANK"),l("S","INCOME","Salary","4010","INCOME"),50000)!!; assertEquals("B",e.debitLedgerId); assertEquals("S",e.creditLedgerId) }
 @Test fun salaryPaidIsSalaryExpenseDebitBankCredit(){ val e=AccountingRules.suggestBankEntry("DEBIT","EXPENSE",l("B","ASSET","Bank","1020","BANK"),l("SE","EXPENSE","Salary Expense","5011","EXPENSE"),50000)!!; assertEquals("SE",e.debitLedgerId); assertEquals("B",e.creditLedgerId) }
 @Test fun loanRepaymentDebitsLiability(){ val e=AccountingRules.suggestBankEntry("DEBIT","LOAN_REPAYMENT",l("B","ASSET","Bank","1020","BANK"),l("L","LIABILITY","Home Loan","2020","LOAN"),50000)!!; assertEquals("L",e.debitLedgerId); assertEquals("B",e.creditLedgerId) }
 @Test fun cardSettlementDebitsCardLiability(){ val e=AccountingRules.suggestBankEntry("DEBIT","CREDIT_CARD_PAYMENT",l("B","ASSET","Bank","1020","BANK"),l("C","LIABILITY","Credit Card","2010","CREDIT_CARD"),50000)!!; assertEquals("C",e.debitLedgerId); assertEquals("B",e.creditLedgerId) }
 @Test fun wrongSideIncomePurposeIsRejected(){ assertNotNull(AccountingRules.validateDraftPurpose("DEBIT","INCOME",l("S","INCOME","Salary","4010","INCOME"))) }
 @Test fun normalBalanceDoesNotBlockValidLiabilityRepayment(){ val loan=l("L","LIABILITY","Home Loan","2020","LOAN"); assertEquals(NormalBalance.CREDIT,AccountingRules.normalBalanceOf(loan)); assertNull(AccountingRules.validateDraftPurpose("DEBIT","LOAN_REPAYMENT",loan)) }
}