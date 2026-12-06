package com.acctnaveen.familyaccounting.domain.accounting

/**
 * Interprets the financial meaning of a message before any voucher is built.
 *
 * This classifier is deliberately conservative:
 * - reminders and informational alerts are never transactions;
 * - person-to-person UPI transfers never imply a loan by themselves;
 * - loan intent is recognised only from explicit wording or user confirmation;
 * - this class is pure domain logic; it does not access storage or post accounting entries.
 */
enum class SmsEventKind {
    ACTUAL_DEBIT,
    ACTUAL_CREDIT,
    UPCOMING_REMINDER,
    FAILED_TRANSACTION,
    REVERSAL,
    REFUND,
    BALANCE_INFORMATION,
    MANDATE_INFORMATION,
    NON_FINANCIAL,
    UNKNOWN
}

enum class SmsMoneyDirection { DEBIT, CREDIT, NONE, UNKNOWN }

enum class SmsFinancialPurpose {
    PERSONAL_EXPENSE,
    PURCHASE,
    SHARED_EXPENSE,
    FAMILY_TRANSFER,
    GIFT_OR_SUPPORT,
    LOAN_GIVEN,
    LOAN_RECEIVED,
    LOAN_REPAYMENT,
    LOAN_RECOVERY,
    EMI_PAYMENT,
    CARD_PURCHASE,
    CARD_BILL_SETTLEMENT,
    BILL_PAYMENT,
    BANK_CHARGES,
    OWN_ACCOUNT_TRANSFER,
    CASH_WITHDRAWAL,
    CASH_DEPOSIT,
    REFUND,
    SALARY_OR_INCOME,
    INTEREST_INCOME,
    UNKNOWN
}

enum class SmsCounterpartyType { MERCHANT, PERSON, BANK_OR_LENDER, UNKNOWN }

data class SmsFinancialEventClassification(
    val eventKind: SmsEventKind,
    val direction: SmsMoneyDirection,
    val suggestedPurpose: SmsFinancialPurpose,
    val counterpartyType: SmsCounterpartyType,
    val requiresPurposeConfirmation: Boolean,
    val mayCreateVoucher: Boolean,
    val reason: String
)

object SmsFinancialEventClassifier {
    private val reminderTerms = listOf(
        "will be debited", "will be automatically debited", "will be automatically credited",
        "automatically debited", "automatically credited", "will debit", "to be debited", "scheduled debit",
        "upcoming emi", "emi due", "installment due", "payment due",
        "due on", "due by", " is due", " due today", " due tomorrow",
        "will be charged", "will be deducted", "auto debit is scheduled",
        "auto-debit", "autodebit", "scheduled for debit", "emi scheduled",
        "installment scheduled", "payment scheduled",
        "mandate will be executed", "standing instruction"
    )

    private val failedTerms = listOf(
        "failed", "declined", "unsuccessful", "not successful",
        "could not be processed", "transaction was not completed"
    )

    private val reversalTerms = listOf(
        "reversed", "reversal", "transaction reversed", "txn reversed"
    )

    private val balanceTerms = listOf(
        "available balance", "account balance", "avl bal", "bal:",
        "balance is", "ledger balance"
    )

    private val nonFinancialTerms = listOf(
        "otp", "one time password", "do not share", "congratulations",
        "special offer", "limited period offer", "win a", "cashback offer"
    )

    fun classify(message: String): SmsFinancialEventClassification {
        val text = message.trim()
        val lower = text.lowercase()
        if (text.isBlank() || text.length > 5000) return result(
            SmsEventKind.UNKNOWN, SmsMoneyDirection.UNKNOWN,
            SmsFinancialPurpose.UNKNOWN, SmsCounterpartyType.UNKNOWN,
            false, false, "Empty or oversized message."
        )

        // Status and reminder checks must run before debit/credit keyword checks.
        if (containsAny(lower, failedTerms)) return result(
            SmsEventKind.FAILED_TRANSACTION, SmsMoneyDirection.NONE,
            SmsFinancialPurpose.UNKNOWN, SmsCounterpartyType.UNKNOWN,
            false, false, "A failed or declined transaction did not confirm money movement."
        )
        if (containsAny(lower, reversalTerms)) return result(
            SmsEventKind.REVERSAL, directionFromWords(lower),
            SmsFinancialPurpose.REFUND, SmsCounterpartyType.UNKNOWN,
            false, true, "A reversal must be matched to its original transaction."
        )
        val futureReminder = containsAny(lower, reminderTerms)
        val explicitFutureMovement = containsAny(lower, listOf(
            "will be debited", "will be automatically debited", "will debit",
            "to be debited", "scheduled to debit", "scheduled debit",
            "will be credited", "will be automatically credited", "to be credited",
            "mandate will be executed", "auto debit is scheduled", "scheduled for debit"
        ))
        // Banks often use short completed-transaction wording such as
        // "debited INR 500" or "standing instruction debit successful".
        // Accept those as completed movements, but never override explicit
        // future/scheduled wording.
        val completedMovementEvidence = !explicitFutureMovement &&
            directionFromWords(lower) != SmsMoneyDirection.UNKNOWN &&
            containsAny(lower, listOf(
                "debited", "credited", "deducted", "paid", "sent", "received",
                "payment successful", "transaction successful"
            ))
        if (futureReminder && !completedMovementEvidence) return result(
            SmsEventKind.UPCOMING_REMINDER, SmsMoneyDirection.NONE,
            reminderPurpose(lower), SmsCounterpartyType.BANK_OR_LENDER,
            false, false, "A future obligation is a reminder, not a completed payment."
        )
        // A mandate/AutoPay SMS can describe either registration OR an
        // actual completed debit. Do not discard a real bank movement merely
        // because the same message also mentions the mandate.
        val mandateMentioned = lower.contains("mandate") ||
            lower.contains("nach mandate") || lower.contains("e-mandate") ||
            lower.contains("standing instruction")
        val mandateHasCompletedMovement = completedMovementEvidence
        if (mandateMentioned && !mandateHasCompletedMovement) return result(
            SmsEventKind.MANDATE_INFORMATION, SmsMoneyDirection.NONE,
            SmsFinancialPurpose.UNKNOWN, SmsCounterpartyType.BANK_OR_LENDER,
            false, false, "Mandate registration/information is not proof of a completed debit."
        )
        if (containsAny(lower, balanceTerms) &&
            directionFromWords(lower) == SmsMoneyDirection.UNKNOWN
        ) return result(
            SmsEventKind.BALANCE_INFORMATION, SmsMoneyDirection.NONE,
            SmsFinancialPurpose.UNKNOWN, SmsCounterpartyType.BANK_OR_LENDER,
            false, false, "Balance information is reconciliation evidence, not income."
        )
        if (containsAny(lower, nonFinancialTerms) &&
            !lower.contains("transaction successful") &&
            !lower.contains("debited") && !lower.contains("credited")
        ) return result(
            SmsEventKind.NON_FINANCIAL, SmsMoneyDirection.NONE,
            SmsFinancialPurpose.UNKNOWN, SmsCounterpartyType.UNKNOWN,
            false, false, "OTP or promotional message."
        )

        val direction = directionFromWords(lower)
        if (direction == SmsMoneyDirection.UNKNOWN) return result(
            SmsEventKind.UNKNOWN, direction, SmsFinancialPurpose.UNKNOWN,
            SmsCounterpartyType.UNKNOWN, true, false,
            "No unambiguous completed debit or credit was identified."
        )

        val hasVpa = Regex("[a-z0-9._-]+@[a-z][a-z0-9]{1,20}").containsMatchIn(lower)
        val isUpi = lower.contains("upi") || hasVpa ||
            lower.contains("@ok") || lower.contains("@ybl") ||
            lower.contains("@paytm") || lower.contains("@oksbi") ||
            lower.contains("@okaxis")
        val explicitP2p = lower.contains("p2p") || lower.contains("person to person")
        val isMerchantRail = lower.contains("p2m") || lower.contains("p2a")
        val ambiguousUpiCounterparty = isUpi && (explicitP2p || (hasVpa && !isMerchantRail))

        if (direction == SmsMoneyDirection.DEBIT &&
            containsAny(lower, listOf("atm cash withdrawal", "atm withdrawal", "cash withdrawn", "cash withdrawal"))
        ) return result(
            SmsEventKind.ACTUAL_DEBIT, direction, SmsFinancialPurpose.CASH_WITHDRAWAL,
            SmsCounterpartyType.BANK_OR_LENDER, false, true,
            "Cash withdrawal moves value from bank to cash; it is not a household expense."
        )

        if (direction == SmsMoneyDirection.CREDIT &&
            containsAny(lower, listOf("cash deposited", "cash deposit", "cash paid into account"))
        ) return result(
            SmsEventKind.ACTUAL_CREDIT, direction, SmsFinancialPurpose.CASH_DEPOSIT,
            SmsCounterpartyType.BANK_OR_LENDER, false, true,
            "Cash deposit moves value from cash to bank; it is not income."
        )

        if (lower.contains("loan") && direction == SmsMoneyDirection.CREDIT &&
            containsAny(lower, listOf("disbursed", "loan amount credited", "loan credited"))
        ) return result(
            SmsEventKind.ACTUAL_CREDIT, direction, SmsFinancialPurpose.LOAN_RECEIVED,
            SmsCounterpartyType.BANK_OR_LENDER, false, true,
            "Explicit loan disbursement wording was found."
        )

        if (lower.contains("loan") && direction == SmsMoneyDirection.DEBIT &&
            containsAny(lower, listOf("loan repayment", "repayment of loan", "principal repayment"))
        ) return result(
            SmsEventKind.ACTUAL_DEBIT, direction, SmsFinancialPurpose.LOAN_REPAYMENT,
            SmsCounterpartyType.BANK_OR_LENDER, true, false,
            "Loan repayment wording was found. Confirm that the full amount is principal only; if it includes interest or charges, split it using the lender schedule."
        )

        if (direction == SmsMoneyDirection.DEBIT &&
            containsAny(lower, listOf("bank charges", "service charge", "sms charge", "annual fee", "processing fee"))
        ) return result(
            SmsEventKind.ACTUAL_DEBIT, direction, SmsFinancialPurpose.BANK_CHARGES,
            SmsCounterpartyType.BANK_OR_LENDER, false, true,
            "A bank fee or charge was identified; classify it as an expense, not a transfer."
        )

        if (direction == SmsMoneyDirection.CREDIT &&
            containsAny(lower, listOf("loan repayment received", "repayment received", "emi refund"))
        ) return result(
            SmsEventKind.ACTUAL_CREDIT, direction, SmsFinancialPurpose.LOAN_RECOVERY,
            SmsCounterpartyType.PERSON, true, false,
            "A loan repayment/recovery may have been received. Confirm the borrower and linked loan before posting."
        )

        if (lower.contains("emi") && direction == SmsMoneyDirection.DEBIT) return result(
            SmsEventKind.ACTUAL_DEBIT, direction, SmsFinancialPurpose.EMI_PAYMENT,
            SmsCounterpartyType.BANK_OR_LENDER, true, false,
            "An actual EMI debit was identified. Confirm principal, interest and charges from the lender schedule; the SMS total is not a principal-only amount."
        )

        if (lower.contains("refund") || lower.contains("refunded") ||
            lower.contains("cashback credited")
        ) return result(
            SmsEventKind.REFUND, direction, SmsFinancialPurpose.REFUND,
            SmsCounterpartyType.UNKNOWN, false, true,
            "Refund must be linked to the original purchase where possible."
        )

        if (lower.contains("salary") && direction == SmsMoneyDirection.CREDIT) return result(
            SmsEventKind.ACTUAL_CREDIT, direction, SmsFinancialPurpose.SALARY_OR_INCOME,
            SmsCounterpartyType.BANK_OR_LENDER, false, true,
            "Salary credit wording was identified."
        )

        if (lower.contains("interest") && direction == SmsMoneyDirection.CREDIT) return result(
            SmsEventKind.ACTUAL_CREDIT, direction, SmsFinancialPurpose.INTEREST_INCOME,
            SmsCounterpartyType.BANK_OR_LENDER, false, true,
            "Interest credit wording was identified."
        )

        if (ambiguousUpiCounterparty) return result(
            if (direction == SmsMoneyDirection.DEBIT) SmsEventKind.ACTUAL_DEBIT else SmsEventKind.ACTUAL_CREDIT,
            direction, SmsFinancialPurpose.UNKNOWN,
            if (explicitP2p) SmsCounterpartyType.PERSON else SmsCounterpartyType.UNKNOWN,
            true, false,
            "UPI confirms the money movement, not its purpose or whether the counterparty is a person or merchant. Ask or match reliable history; never presume a loan."
        )

        if (lower.contains("card") && direction == SmsMoneyDirection.DEBIT &&
            containsAny(lower, listOf("card bill", "credit card payment", "card payment", "bill payment"))
        ) return result(
            SmsEventKind.ACTUAL_DEBIT, direction, SmsFinancialPurpose.CARD_BILL_SETTLEMENT,
            SmsCounterpartyType.BANK_OR_LENDER, false, true,
            "A bank debit for card bill settlement was identified; reduce card liability, not expense."
        )

        if (lower.contains("credit card") && direction == SmsMoneyDirection.DEBIT) return result(
            SmsEventKind.ACTUAL_DEBIT, direction, SmsFinancialPurpose.CARD_PURCHASE,
            SmsCounterpartyType.MERCHANT, false, true,
            "Credit-card purchase; recognise the card liability rather than reducing the bank account."
        )

        if (lower.contains("debit card") && direction == SmsMoneyDirection.DEBIT) return result(
            SmsEventKind.ACTUAL_DEBIT, direction, SmsFinancialPurpose.PURCHASE,
            SmsCounterpartyType.MERCHANT, false, true,
            "Debit-card purchase debited the bank account and can be categorised as a normal purchase."
        )

        if (lower.contains("card") && direction == SmsMoneyDirection.CREDIT) return result(
            SmsEventKind.ACTUAL_CREDIT, direction, SmsFinancialPurpose.CARD_BILL_SETTLEMENT,
            SmsCounterpartyType.BANK_OR_LENDER, true, false,
            "Card-related credit needs context; do not assume it is income."
        )

        return result(
            if (direction == SmsMoneyDirection.DEBIT) SmsEventKind.ACTUAL_DEBIT else SmsEventKind.ACTUAL_CREDIT,
            direction, SmsFinancialPurpose.UNKNOWN, SmsCounterpartyType.UNKNOWN,
            true, false,
            "Money movement detected, but its accounting purpose is not sufficiently clear."
        )
    }

    private fun reminderPurpose(text: String): SmsFinancialPurpose = when {
        text.contains("emi") || text.contains("installment") -> SmsFinancialPurpose.EMI_PAYMENT
        text.contains("card") -> SmsFinancialPurpose.CARD_BILL_SETTLEMENT
        text.contains("bill") -> SmsFinancialPurpose.BILL_PAYMENT
        else -> SmsFinancialPurpose.UNKNOWN
    }

    private fun directionFromWords(text: String): SmsMoneyDirection {
        val debit = Regex("\\b(debited|debit|deducted|spent|withdrawn|withdrawal|paid|sent|purchase|purchased|charged)\\b").containsMatchIn(text)
        val credit = Regex("\\b(credited|credit(?!\\s+card)|received|deposited|refunded)\\b").containsMatchIn(text)
        return when {
            debit && credit -> SmsMoneyDirection.UNKNOWN
            debit -> SmsMoneyDirection.DEBIT
            credit -> SmsMoneyDirection.CREDIT
            else -> SmsMoneyDirection.UNKNOWN
        }
    }

    private fun containsAny(text: String, terms: List<String>): Boolean =
        terms.any { text.contains(it) }

    private fun result(
        kind: SmsEventKind,
        direction: SmsMoneyDirection,
        purpose: SmsFinancialPurpose,
        counterparty: SmsCounterpartyType,
        confirmation: Boolean,
        mayPost: Boolean,
        reason: String
    ) = SmsFinancialEventClassification(
        eventKind = kind,
        direction = direction,
        suggestedPurpose = purpose,
        counterpartyType = counterparty,
        requiresPurposeConfirmation = confirmation,
        mayCreateVoucher = mayPost,
        reason = reason
    )
}
