package com.acctnaveen.familyaccounting.domain.accounting

import org.junit.Assert.*
import org.junit.Test

class SmsFinancialEventClassifierTest {
    @Test fun p2pDebitNeedsPurposeConfirmation() {
        val r = SmsFinancialEventClassifier.classify("Rs 5,000 debited to RAHUL@OKHDFC by UPI")
        assertEquals(SmsEventKind.ACTUAL_DEBIT, r.eventKind)
        assertEquals(SmsFinancialPurpose.UNKNOWN, r.suggestedPurpose)
        assertTrue(r.requiresPurposeConfirmation)
        assertFalse(r.mayCreateVoucher)
    }

    @Test fun completedUpiMandateDebitIsClassifiedAsActualMoneyMovement() {
        val r = SmsFinancialEventClassifier.classify(
            "UPI mandate payment of Rs 1,250.00 has been debited from A/c XX1234."
        )
        assertEquals(SmsEventKind.ACTUAL_DEBIT, r.eventKind)
        assertEquals(SmsMoneyDirection.DEBIT, r.direction)
        assertFalse(r.eventKind == SmsEventKind.MANDATE_INFORMATION)
    }

    @Test fun completedStandingInstructionDebitIsNotMistakenForMandateRegistration() {
        val r = SmsFinancialEventClassifier.classify(
            "Standing instruction: INR 500 debited from A/c XX1234 on 05-12-2026."
        )
        assertEquals(SmsEventKind.ACTUAL_DEBIT, r.eventKind)
        assertEquals(SmsMoneyDirection.DEBIT, r.direction)
    }

    @Test fun futureMandateDebitRemainsANonPostableReminder() {
        val r = SmsFinancialEventClassifier.classify(
            "Your UPI mandate payment of Rs 500 will be automatically debited tomorrow."
        )
        assertEquals(SmsEventKind.UPCOMING_REMINDER, r.eventKind)
        assertEquals(SmsMoneyDirection.NONE, r.direction)
        assertFalse(r.mayCreateVoucher)
    }

    @Test fun p2pCreditIsNotAutomaticallyLoan() {
        val r = SmsFinancialEventClassifier.classify("Rs 10,000 credited from AMIT@OKAXIS by UPI")
        assertEquals(SmsEventKind.ACTUAL_CREDIT, r.eventKind)
        assertEquals(SmsFinancialPurpose.UNKNOWN, r.suggestedPurpose)
        assertTrue(r.requiresPurposeConfirmation)
    }

    @Test fun explicitLoanDisbursementIsRecognised() {
        val r = SmsFinancialEventClassifier.classify("Loan amount Rs 1,00,000 credited. Loan disbursed.")
        assertEquals(SmsFinancialPurpose.LOAN_RECEIVED, r.suggestedPurpose)
    }

    @Test fun explicitLoanRepaymentIsRecognised() {
        val r = SmsFinancialEventClassifier.classify("Rs 8,000 debited towards loan repayment.")
        assertEquals(SmsFinancialPurpose.LOAN_REPAYMENT, r.suggestedPurpose)
        assertTrue(r.requiresPurposeConfirmation)
        assertFalse(r.mayCreateVoucher)
    }

    @Test fun upcomingEmiIsOnlyReminder() {
        val r = SmsFinancialEventClassifier.classify("Your EMI of Rs 12,000 is due on 05-12-2026 and will be debited.")
        assertEquals(SmsEventKind.UPCOMING_REMINDER, r.eventKind)
        assertFalse(r.mayCreateVoucher)
    }

    @Test fun futureAutoDebitWordingIsNotCompletedDebitEvidence() {
        val messages = listOf(
            "Dear customer, your KreditBee EMI of Rs. 8223 due on 2026-12-02 will be automatically debited from your registered bank account.",
            "Reminder: Your loan EMI of Rs. 8,223 will be due on 05-Dec-2026 and will be automatically debited from your account."
        )
        messages.forEach { message ->
            val result = SmsFinancialEventClassifier.classify(message)
            assertEquals(SmsEventKind.UPCOMING_REMINDER, result.eventKind)
            assertEquals(SmsMoneyDirection.NONE, result.direction)
            assertFalse(result.mayCreateVoucher)
        }
    }

    @Test fun completedEmiDebitIsTransaction() {
        val r = SmsFinancialEventClassifier.classify("EMI payment of Rs 12,000 debited from A/c XX1234.")
        assertEquals(SmsFinancialPurpose.EMI_PAYMENT, r.suggestedPurpose)
        assertTrue(r.requiresPurposeConfirmation)
        assertFalse(r.mayCreateVoucher)
    }

    @Test fun vpaOnDifferentHandleIsStillTreatedAsAmbiguousUpi() {
        val r = SmsFinancialEventClassifier.classify("Rs 700 sent to RAHUL@IBL by UPI.")
        assertEquals(SmsCounterpartyType.UNKNOWN, r.counterpartyType)
        assertEquals(SmsFinancialPurpose.UNKNOWN, r.suggestedPurpose)
        assertTrue(r.requiresPurposeConfirmation)
        assertFalse(r.mayCreateVoucher)
    }

    @Test fun bankDebitForCreditCardBillIsSettlementNotNewExpense() {
        val r = SmsFinancialEventClassifier.classify(
            "Rs 5,000 debited from account towards credit card bill payment."
        )
        assertEquals(SmsFinancialPurpose.CARD_BILL_SETTLEMENT, r.suggestedPurpose)
        assertEquals(SmsMoneyDirection.DEBIT, r.direction)
    }

    @Test fun atmWithdrawalIsCashTransferNotExpense() {
        val r = SmsFinancialEventClassifier.classify(
            "ATM cash withdrawal of Rs 2,000 from A/c XX1234."
        )
        assertEquals(SmsFinancialPurpose.CASH_WITHDRAWAL, r.suggestedPurpose)
        assertEquals(SmsMoneyDirection.DEBIT, r.direction)
    }

    @Test fun cashDepositIsCashTransferNotIncome() {
        val r = SmsFinancialEventClassifier.classify(
            "Cash deposited Rs 3,000 into A/c XX1234."
        )
        assertEquals(SmsFinancialPurpose.CASH_DEPOSIT, r.suggestedPurpose)
        assertEquals(SmsMoneyDirection.CREDIT, r.direction)
    }

    @Test fun debitCardPurchaseUsesBankExpenseButCreditCardPurchaseUsesCardLiability() {
        val debitCard = SmsFinancialEventClassifier.classify(
            "Rs 1,200 debited by debit card at merchant."
        )
        val creditCard = SmsFinancialEventClassifier.classify(
            "Rs 1,200 spent on credit card at merchant."
        )
        assertEquals(SmsFinancialPurpose.PURCHASE, debitCard.suggestedPurpose)
        assertEquals(SmsFinancialPurpose.CARD_PURCHASE, creditCard.suggestedPurpose)
    }

    @Test fun failedPaymentIsNotPosted() {
        val r = SmsFinancialEventClassifier.classify("UPI payment of Rs 500 has failed.")
        assertEquals(SmsEventKind.FAILED_TRANSACTION, r.eventKind)
        assertFalse(r.mayCreateVoucher)
    }

    @Test fun balanceAlertIsNotIncome() {
        val r = SmsFinancialEventClassifier.classify("A/c XX1234 available balance is Rs 25,000.")
        assertEquals(SmsEventKind.BALANCE_INFORMATION, r.eventKind)
        assertFalse(r.mayCreateVoucher)
    }

    @Test fun creditCardPurchaseWordingWithoutDebitedKeywordIsStillDebitPurchase() {
        val result = SmsFinancialEventClassifier.classify(
            "Credit card purchase of Rs 1,200 at AMAZON."
        )
        assertEquals(SmsMoneyDirection.DEBIT, result.direction)
        assertEquals(SmsFinancialPurpose.CARD_PURCHASE, result.suggestedPurpose)
    }

    @Test fun bankServiceFeeIsClassifiedAsExpenseNotGenericTransfer() {
        val result = SmsFinancialEventClassifier.classify(
            "Rs 250 debited towards annual fee from your bank account."
        )
        assertEquals(SmsFinancialPurpose.BANK_CHARGES, result.suggestedPurpose)
        assertTrue(result.mayCreateVoucher)
    }

    @Test fun incomingLoanRecoveryRequiresBorrowerConfirmation() {
        val result = SmsFinancialEventClassifier.classify(
            "Loan repayment received Rs 2,000 from Rahul."
        )
        assertEquals(SmsFinancialPurpose.LOAN_RECOVERY, result.suggestedPurpose)
        assertTrue(result.requiresPurposeConfirmation)
        assertFalse(result.mayCreateVoucher)
    }

    @Test fun refundIsClassifiedAsReviewEventRatherThanOrdinaryIncome() {
        val result = SmsFinancialEventClassifier.classify(
            "Rs 500 refunded to your account for the earlier merchant transaction."
        )
        assertEquals(SmsEventKind.REFUND, result.eventKind)
        assertEquals(SmsMoneyDirection.CREDIT, result.direction)
        assertEquals(SmsFinancialPurpose.REFUND, result.suggestedPurpose)
        assertTrue(result.reason.contains("original purchase", ignoreCase = true))
    }


}
