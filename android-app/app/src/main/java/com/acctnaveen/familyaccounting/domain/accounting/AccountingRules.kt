package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity

enum class NormalBalance { DEBIT, CREDIT, UNKNOWN }
enum class AccountGroup { ASSET, LIABILITY, EQUITY, INCOME, EXPENSE, UNKNOWN }
enum class AccountSubType {
    CASH, BANK, WALLET, RECEIVABLE, INVESTMENT, FIXED_ASSET,
    LOAN, CREDIT_CARD, PAYABLE, CAPITAL, INCOME, EXPENSE, GENERAL
}

data class SuggestedJournalSide(
    val debitLedgerId: String,
    val creditLedgerId: String,
    val amountPaise: Long
)

/** Normal-balance guidance and purpose-aware validation for personal accounting ledgers. */
object AccountingRules {
    fun groupOf(ledger: LedgerEntity): AccountGroup = when (ledger.accountType.trim().uppercase()) {
        "ASSET", "ASSETS" -> AccountGroup.ASSET
        "LIABILITY", "LIABILITIES" -> AccountGroup.LIABILITY
        "EQUITY", "CAPITAL", "OWNERS EQUITY", "OWNER'S EQUITY" -> AccountGroup.EQUITY
        "INCOME", "REVENUE" -> AccountGroup.INCOME
        "EXPENSE", "EXPENSES", "COST" -> AccountGroup.EXPENSE
        else -> AccountGroup.UNKNOWN
    }

    fun normalBalanceOf(ledger: LedgerEntity): NormalBalance {
        when (ledger.normalBalance.trim().uppercase()) {
            "DEBIT" -> return NormalBalance.DEBIT
            "CREDIT" -> return NormalBalance.CREDIT
        }
        return when (groupOf(ledger)) {
            AccountGroup.ASSET, AccountGroup.EXPENSE -> NormalBalance.DEBIT
            AccountGroup.LIABILITY, AccountGroup.EQUITY, AccountGroup.INCOME -> NormalBalance.CREDIT
            AccountGroup.UNKNOWN -> NormalBalance.UNKNOWN
        }
    }

    fun subTypeOf(ledger: LedgerEntity): AccountSubType {
        val explicit = runCatching {
            AccountSubType.valueOf(ledger.accountSubType.trim().uppercase())
        }.getOrNull()
        if (explicit != null && explicit != AccountSubType.GENERAL) return explicit

        val code = ledger.ledgerCode.trim().uppercase()
        val name = ledger.ledgerName.trim().lowercase()
        return when {
            groupOf(ledger) == AccountGroup.ASSET && (code == "1010" || name == "cash" || name.contains("cash in hand")) -> AccountSubType.CASH
            groupOf(ledger) == AccountGroup.ASSET && (code in setOf("1020", "1030") || name.contains("bank")) -> AccountSubType.BANK
            groupOf(ledger) == AccountGroup.ASSET && (code == "1040" || name.contains("wallet") || name.contains("upi")) -> AccountSubType.WALLET
            groupOf(ledger) == AccountGroup.ASSET && (code == "1120" || name.contains("receivable")) -> AccountSubType.RECEIVABLE
            groupOf(ledger) == AccountGroup.LIABILITY && (code == "2010" || name.contains("credit card")) -> AccountSubType.CREDIT_CARD
            groupOf(ledger) == AccountGroup.LIABILITY && (code in setOf("2020", "2030", "2040", "2050") || name.contains("loan")) -> AccountSubType.LOAN
            groupOf(ledger) == AccountGroup.LIABILITY && (code in setOf("2060", "2070", "2080") || name.contains("payable") || name.contains("borrowed")) -> AccountSubType.PAYABLE
            groupOf(ledger) == AccountGroup.EQUITY -> AccountSubType.CAPITAL
            groupOf(ledger) == AccountGroup.INCOME -> AccountSubType.INCOME
            groupOf(ledger) == AccountGroup.EXPENSE -> AccountSubType.EXPENSE
            else -> AccountSubType.GENERAL
        }
    }

    fun validateDraftPurpose(direction: String, purpose: String, category: LedgerEntity): String? {
        val dir = direction.trim().uppercase()
        val use = purpose.trim().uppercase()
        val group = groupOf(category)
        val subtype = subTypeOf(category)
        val valid = when (use) {
            "PERSONAL_EXPENSE", "PURCHASE", "SHARED_EXPENSE", "GIFT_OR_SUPPORT",
            "BILL_PAYMENT", "BANK_CHARGES", "EXPENSE" ->
                dir == "DEBIT" && group == AccountGroup.EXPENSE
            "SALARY_OR_INCOME", "INTEREST_INCOME", "REFUND", "REIMBURSEMENT", "INCOME" ->
                dir == "CREDIT" && group == AccountGroup.INCOME
            "FAMILY_TRANSFER" -> if (dir == "DEBIT") group == AccountGroup.EXPENSE else dir == "CREDIT" && group == AccountGroup.INCOME
            "LOAN_GIVEN", "LOAN_RECOVERY" ->
                group == AccountGroup.ASSET &&
                    subtype in setOf(AccountSubType.RECEIVABLE, AccountSubType.GENERAL)
            "CASH_WITHDRAWAL", "CASH_DEPOSIT" ->
                group == AccountGroup.ASSET && subtype == AccountSubType.CASH
            "LOAN_RECEIVED" ->
                dir == "CREDIT" && group == AccountGroup.LIABILITY && subtype == AccountSubType.LOAN
            "LOAN_REPAYMENT" ->
                dir == "DEBIT" && group == AccountGroup.LIABILITY && subtype == AccountSubType.LOAN
            "CARD_BILL_SETTLEMENT", "CREDIT_CARD_PAYMENT" ->
                dir == "DEBIT" && group == AccountGroup.LIABILITY && subtype == AccountSubType.CREDIT_CARD
            "OTHER_PAYABLE" ->
                dir == "DEBIT" && group == AccountGroup.LIABILITY && subtype == AccountSubType.PAYABLE
            "UNKNOWN" ->
                if (dir == "DEBIT") group == AccountGroup.EXPENSE else dir == "CREDIT" && group == AccountGroup.INCOME
            "OTHER_GL" -> dir in setOf("DEBIT", "CREDIT") && group != AccountGroup.UNKNOWN
            else -> false
        }
        return if (valid) null else "Selected ledger does not match the $use accounting rule for a $dir bank transaction."
    }

    fun suggestBankEntry(
        direction: String,
        purpose: String,
        bankLedger: LedgerEntity,
        categoryLedger: LedgerEntity,
        amountPaise: Long
    ): SuggestedJournalSide? {
        if (amountPaise <= 0L || groupOf(bankLedger) != AccountGroup.ASSET) return null
        if (subTypeOf(bankLedger) != AccountSubType.BANK) return null
        if (validateDraftPurpose(direction, purpose, categoryLedger) != null) return null
        return if (direction.equals("DEBIT", true)) {
            SuggestedJournalSide(categoryLedger.ledgerId, bankLedger.ledgerId, amountPaise)
        } else {
            SuggestedJournalSide(bankLedger.ledgerId, categoryLedger.ledgerId, amountPaise)
        }
    }
}
