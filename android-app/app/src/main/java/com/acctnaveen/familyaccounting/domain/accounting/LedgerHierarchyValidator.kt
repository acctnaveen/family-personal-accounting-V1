package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity

data class LedgerHierarchyValidation(
    val valid: Boolean,
    val message: String = ""
)

/**
 * Shared Chart of Accounts rules used by ledger creation and edits.
 * The seeded chart uses four levels: root, group, subgroup/category, posting ledger.
 */
object LedgerHierarchyValidator {
    const val MAX_DEPTH = 4

    fun validate(
        candidate: LedgerEntity,
        existingLedgers: List<LedgerEntity>
    ): LedgerHierarchyValidation {
        if (candidate.ledgerId.isBlank() || candidate.ledgerCode.isBlank() || candidate.ledgerName.isBlank()) {
            return invalid("Ledger ID, code and name are required.")
        }
        if (candidate.accountType.trim().uppercase() !in setOf("ASSET", "LIABILITY", "EQUITY", "INCOME", "EXPENSE")) {
            return invalid("Select a valid account type.")
        }
        if (existingLedgers.any { it.ledgerId != candidate.ledgerId && it.ledgerCode.equals(candidate.ledgerCode, true) }) {
            return invalid("Ledger code already exists.")
        }
        if (existingLedgers.any { it.ledgerId != candidate.ledgerId && it.ledgerName.equals(candidate.ledgerName, true) }) {
            return invalid("Ledger name already exists.")
        }

        val existingChildren = existingLedgers.filter { it.parentLedgerId == candidate.ledgerId }
        if (existingChildren.any { it.accountType.trim().uppercase() != candidate.accountType.trim().uppercase() }) {
            return invalid("Account type cannot be changed while child ledgers use the current classification.")
        }
        if (!candidate.isActive && existingChildren.any { it.isActive }) {
            return invalid("A group with active child ledgers cannot be deactivated. Deactivate or move its children first.")
        }

        val byId = existingLedgers.associateBy { it.ledgerId }.toMutableMap()
        byId[candidate.ledgerId] = candidate
        val parentId = candidate.parentLedgerId ?: return LedgerHierarchyValidation(true)
        if (parentId == candidate.ledgerId) return invalid("A ledger cannot be its own parent.")
        val parent = byId[parentId] ?: return invalid("Selected parent group does not exist.")
        if (!parent.isActive) return invalid("An inactive ledger cannot be selected as a parent.")
        if (parent.accountType.trim().uppercase() != candidate.accountType.trim().uppercase()) {
            return invalid("Parent and child must belong to the same account type.")
        }

        val seen = mutableSetOf(candidate.ledgerId)
        var cursor: LedgerEntity? = parent
        var depth = 1
        while (cursor != null) {
            if (!seen.add(cursor.ledgerId)) return invalid("Circular Chart of Accounts hierarchy detected.")
            depth++
            if (depth > MAX_DEPTH) return invalid("Chart of Accounts supports up to $MAX_DEPTH levels.")
            val nextId = cursor.parentLedgerId ?: break
            cursor = byId[nextId] ?: return invalid("A parent ledger is missing. Repair the hierarchy before saving.")
        }
        return LedgerHierarchyValidation(true)
    }

    fun isPostingLedger(ledger: LedgerEntity, ledgers: List<LedgerEntity>): Boolean =
        ledger.isActive && ledgers.none { it.parentLedgerId == ledger.ledgerId }

    private fun invalid(message: String) = LedgerHierarchyValidation(false, message)
}
