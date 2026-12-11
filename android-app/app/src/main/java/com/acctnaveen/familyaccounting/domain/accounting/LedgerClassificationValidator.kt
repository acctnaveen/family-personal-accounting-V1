package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity

/**
 * Validates persisted COA metadata at the posting boundary.
 *
 * GENERAL and AUTO remain supported intentionally for existing user-created
 * ledgers. They are not silently rewritten here; legacy classification is
 * handled by the existing compatibility path until a user-ledger audit can
 * safely identify records that need explicit review.
 */
object LedgerClassificationValidator {

    fun validate(
        ledger: LedgerEntity,
        allLedgers: List<LedgerEntity>
    ): List<String> {
        val issues = mutableListOf<String>()
        val group = AccountingRules.groupOf(ledger)
        val subtype = runCatching {
            AccountSubType.valueOf(ledger.accountSubType.trim().uppercase())
        }.getOrNull()

        if (group == AccountGroup.UNKNOWN) {
            issues += "Ledger ${ledger.ledgerName} has an unsupported account group."
        }

        if (subtype == null) {
            issues += "Ledger ${ledger.ledgerName} has an unsupported account subtype."
        } else if (!isSubtypeAllowed(group, subtype)) {
            issues += "Ledger ${ledger.ledgerName}: subtype ${subtype.name} is not valid for ${group.name}."
        }

        val normalBalance = ledger.normalBalance.trim().uppercase()
        if (normalBalance.isNotEmpty() && normalBalance !in setOf("DEBIT", "CREDIT")) {
            issues += "Ledger ${ledger.ledgerName} has an invalid normal balance."
        }

        val cashFlowCategory = ledger.cashFlowCategory.trim().uppercase()
        if (cashFlowCategory !in setOf("AUTO", "OPERATING", "INVESTING", "FINANCING", "UNCLASSIFIED")) {
            issues += "Ledger ${ledger.ledgerName} has an invalid cash-flow classification."
        }

        val ledgerMap = allLedgers.associateBy { it.ledgerId }
        val visited = mutableSetOf(ledger.ledgerId)
        var parentId = ledger.parentLedgerId
        while (parentId != null) {
            if (!visited.add(parentId)) {
                issues += "Ledger ${ledger.ledgerName} belongs to a circular account hierarchy."
                break
            }
            val parent = ledgerMap[parentId]
            if (parent == null) {
                issues += "Ledger ${ledger.ledgerName} references a missing parent account."
                break
            }
            if (!parent.isActive) {
                issues += "Ledger ${ledger.ledgerName} has an inactive parent account."
            }
            if (AccountingRules.groupOf(parent) != group) {
                issues += "Ledger ${ledger.ledgerName} and its parent must belong to the same account group."
            }
            parentId = parent.parentLedgerId
        }

        return issues.distinct()
    }

    private fun isSubtypeAllowed(
        group: AccountGroup,
        subtype: AccountSubType
    ): Boolean = when (group) {
        AccountGroup.ASSET -> subtype in setOf(
            AccountSubType.CASH, AccountSubType.BANK, AccountSubType.WALLET,
            AccountSubType.RECEIVABLE, AccountSubType.INVESTMENT,
            AccountSubType.FIXED_ASSET, AccountSubType.GENERAL
        )
        AccountGroup.LIABILITY -> subtype in setOf(
            AccountSubType.LOAN, AccountSubType.CREDIT_CARD,
            AccountSubType.PAYABLE, AccountSubType.GENERAL
        )
        AccountGroup.EQUITY -> subtype in setOf(AccountSubType.CAPITAL, AccountSubType.GENERAL)
        AccountGroup.INCOME -> subtype in setOf(AccountSubType.INCOME, AccountSubType.GENERAL)
        AccountGroup.EXPENSE -> subtype in setOf(AccountSubType.EXPENSE, AccountSubType.GENERAL)
        AccountGroup.UNKNOWN -> false
    }
}
