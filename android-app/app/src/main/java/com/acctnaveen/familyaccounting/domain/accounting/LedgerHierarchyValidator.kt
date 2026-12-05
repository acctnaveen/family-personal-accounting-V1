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

        val byId = existingLedgers.associateBy { it.ledgerId }.toMutableMap()
        byId[candidate.ledgerId] = candidate
        val childrenByParent = byId.values
            .filter { !it.parentLedgerId.isNullOrBlank() }
            .groupBy { it.parentLedgerId.orEmpty() }

        val parentPath = linkedSetOf(candidate.ledgerId)
        var candidateDepth = 1
        var cursor = candidate.parentLedgerId?.let { parentId ->
            byId[parentId] ?: return invalid("Selected parent group does not exist.")
        }
        if (cursor != null && !cursor.isActive) {
            return invalid("An inactive ledger cannot be selected as a parent.")
        }
        if (cursor != null && cursor.accountType.trim().uppercase() != candidate.accountType.trim().uppercase()) {
            return invalid("Parent and child must belong to the same account type.")
        }

        while (cursor != null) {
            if (!parentPath.add(cursor.ledgerId)) {
                return invalid("Circular Chart of Accounts hierarchy detected.")
            }
            candidateDepth++
            if (candidateDepth > MAX_DEPTH) {
                return invalid("Chart of Accounts supports up to $MAX_DEPTH levels.")
            }
            val nextId = cursor.parentLedgerId ?: break
            cursor = byId[nextId]
                ?: return invalid("A parent ledger is missing. Repair the hierarchy before saving.")
        }

        var hasActiveDescendant = false
        fun validateDescendants(
            parentId: String,
            depth: Int,
            path: Set<String>
        ): LedgerHierarchyValidation? {
            for (child in childrenByParent[parentId].orEmpty()) {
                if (child.ledgerId in path) {
                    return invalid("Circular Chart of Accounts hierarchy detected.")
                }
                if (child.accountType.trim().uppercase() != candidate.accountType.trim().uppercase()) {
                    return invalid("Parent and child must belong to the same account type.")
                }
                val childDepth = depth + 1
                if (childDepth > MAX_DEPTH) {
                    return invalid("Chart of Accounts supports up to $MAX_DEPTH levels.")
                }
                if (child.isActive) hasActiveDescendant = true
                val nested = validateDescendants(
                    parentId = child.ledgerId,
                    depth = childDepth,
                    path = path + child.ledgerId
                )
                if (nested != null) return nested
            }
            return null
        }

        validateDescendants(
            parentId = candidate.ledgerId,
            depth = candidateDepth,
            path = parentPath
        )?.let { return it }

        if (!candidate.isActive && hasActiveDescendant) {
            return invalid("A group with active child ledgers cannot be deactivated. Deactivate or move its children first.")
        }
        return LedgerHierarchyValidation(true)
    }

    fun isPostingLedger(ledger: LedgerEntity, ledgers: List<LedgerEntity>): Boolean =
        ledger.isActive && ledgers.none { it.parentLedgerId == ledger.ledgerId }

    private fun invalid(message: String) = LedgerHierarchyValidation(false, message)
}
