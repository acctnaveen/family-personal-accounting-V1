package com.acctnaveen.familyaccounting.data.repository

import com.acctnaveen.familyaccounting.domain.accounting.*

import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.MerchantCategoryRuleEntity
import java.util.Locale
import kotlinx.coroutines.CancellationException
import java.util.UUID

data class MerchantRuleResult(
    val success: Boolean,
    val message: String,
    val rule: MerchantCategoryRuleEntity? = null
)

class MerchantCategoryRuleService {
    fun normalizeMerchant(value: String): String =
        value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    suspend fun saveRule(
        database: AppDatabase,
        merchantName: String,
        direction: String,
        categoryLedgerId: String,
        purpose: String = ""
    ): MerchantRuleResult {
        val merchantKey = normalizeMerchant(merchantName)
        val normalizedDirection = direction.trim().uppercase(Locale.ROOT)
        val normalizedPurpose = purpose.trim().uppercase(Locale.ROOT)
        if (merchantKey.isBlank()) return MerchantRuleResult(false, "Merchant name is required.")
        if (normalizedDirection !in setOf("DEBIT", "CREDIT")) {
            return MerchantRuleResult(false, "Only completed debit/credit transaction rules can be saved.")
        }
        if (categoryLedgerId.isBlank()) return MerchantRuleResult(false, "Select a category ledger.")
        if (normalizedPurpose.isBlank() || normalizedPurpose == "UNKNOWN") {
            return MerchantRuleResult(false, "Confirm the transaction purpose before saving its automation rule.")
        }

        return try {
            database.withTransaction {
                val ledger = database.ledgerDao().getById(categoryLedgerId)
                    ?: return@withTransaction MerchantRuleResult(false, "Selected category was not found.")
                val purposeError = AccountingRules.validateDraftPurpose(
                    direction = normalizedDirection,
                    purpose = normalizedPurpose,
                    category = ledger
                )
                val allLedgers = database.ledgerDao().getAll()
                val parentIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
                if (!ledger.isActive || ledger.ledgerId in parentIds || purposeError != null) {
                    return@withTransaction MerchantRuleResult(
                        false,
                        purposeError ?: "Select an active individual posting ledger."
                    )
                }

                val dao = database.merchantCategoryRuleDao()
                val existing = dao.findRule(merchantKey, normalizedDirection, normalizedPurpose)
                val rule = MerchantCategoryRuleEntity(
                    ruleId = existing?.ruleId ?: UUID.randomUUID().toString(),
                    merchantKey = merchantKey,
                    merchantDisplayName = merchantName.trim(),
                    direction = normalizedDirection,
                    categoryLedgerId = categoryLedgerId,
                    purpose = normalizedPurpose,
                    isEnabled = true,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
                dao.insert(rule)
                MerchantRuleResult(true, "Automation saved for " + merchantName + ": " +
                    normalizedPurpose + " and " + ledger.ledgerName + ".", rule)
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            MerchantRuleResult(false, exception.message ?: "Unable to save merchant rule.")
        }
    }

    suspend fun findEnabledRule(
        database: AppDatabase,
        merchantName: String?,
        direction: String,
        purpose: String? = null
    ): MerchantCategoryRuleEntity? {
        val key = merchantName?.let(::normalizeMerchant).orEmpty()
        val normalizedDirection = direction.trim().uppercase(Locale.ROOT)
        if (key.isBlank() || normalizedDirection !in setOf("DEBIT", "CREDIT")) return null
        val enabledRules = database.merchantCategoryRuleDao()
            .getRulesForMerchantDirection(key, normalizedDirection)
            .filter { it.isEnabled }
        val requestedPurpose = purpose?.trim()?.uppercase(Locale.ROOT).orEmpty()
        val rule = if (requestedPurpose.isNotBlank() && requestedPurpose != "UNKNOWN") {
            enabledRules.singleOrNull { it.purpose.equals(requestedPurpose, ignoreCase = true) }
        } else {
            // Never guess when the same person/merchant has multiple approved
            // purposes for the same money direction.
            enabledRules.singleOrNull()
        } ?: return null
        val ledger = database.ledgerDao().getById(rule.categoryLedgerId) ?: return null
        val allLedgers = database.ledgerDao().getAll()
        if (!ledger.isActive || ledger.ledgerId in allLedgers.mapNotNull { it.parentLedgerId }.toSet()) return null
        if (rule.purpose.isNotBlank() &&
            AccountingRules.validateDraftPurpose(normalizedDirection, rule.purpose, ledger) != null
        ) return null
        if (rule.purpose.isBlank()) {
            val expectedType = if (normalizedDirection == "DEBIT") "EXPENSE" else "INCOME"
            if (!ledger.accountType.equals(expectedType, ignoreCase = true)) return null
        }
        return rule
    }

    suspend fun applyEnabledRule(
        database: AppDatabase,
        merchantName: String?,
        direction: String,
        purpose: String? = null
    ): String? = findEnabledRule(database, merchantName, direction, purpose)?.categoryLedgerId

}
