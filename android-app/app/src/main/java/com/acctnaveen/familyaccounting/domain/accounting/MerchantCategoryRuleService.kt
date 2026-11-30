package com.acctnaveen.familyaccounting.domain.accounting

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
        categoryLedgerId: String
    ): MerchantRuleResult {
        val merchantKey = normalizeMerchant(merchantName)
        val normalizedDirection = direction.trim().uppercase(Locale.ROOT)
        if (merchantKey.isBlank()) return MerchantRuleResult(false, "Merchant name is required.")
        if (normalizedDirection !in setOf("DEBIT", "CREDIT")) {
            return MerchantRuleResult(false, "Only expense and income category rules can be saved.")
        }
        if (categoryLedgerId.isBlank()) return MerchantRuleResult(false, "Select a category ledger.")

        return try {
            database.withTransaction {
                val ledger = database.ledgerDao().getById(categoryLedgerId)
                    ?: return@withTransaction MerchantRuleResult(false, "Selected category was not found.")
                val expectedType = if (normalizedDirection == "DEBIT") "EXPENSE" else "INCOME"
                val allLedgers = database.ledgerDao().getAll()
                val parentIds = allLedgers.mapNotNull { it.parentLedgerId }.toSet()
                if (!ledger.isActive || ledger.ledgerId in parentIds ||
                    !ledger.accountType.equals(expectedType, ignoreCase = true)
                ) {
                    return@withTransaction MerchantRuleResult(
                        false,
                        "Selected category must be an active $expectedType ledger."
                    )
                }

                val dao = database.merchantCategoryRuleDao()
                val existing = dao.findRule(merchantKey, normalizedDirection)
                val rule = MerchantCategoryRuleEntity(
                    ruleId = existing?.ruleId ?: UUID.randomUUID().toString(),
                    merchantKey = merchantKey,
                    merchantDisplayName = merchantName.trim(),
                    direction = normalizedDirection,
                    categoryLedgerId = categoryLedgerId,
                    isEnabled = true,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
                dao.insert(rule)
                MerchantRuleResult(true, "Automation rule saved for $merchantName.", rule)
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            MerchantRuleResult(false, exception.message ?: "Unable to save merchant rule.")
        }
    }

    suspend fun applyEnabledRule(
        database: AppDatabase,
        merchantName: String?,
        direction: String
    ): String? {
        val key = merchantName?.let(::normalizeMerchant).orEmpty()
        val normalizedDirection = direction.trim().uppercase(Locale.ROOT)
        if (key.isBlank() || normalizedDirection !in setOf("DEBIT", "CREDIT")) return null
        val rule = database.merchantCategoryRuleDao().findRule(key, normalizedDirection)
            ?.takeIf { it.isEnabled } ?: return null
        val ledger = database.ledgerDao().getById(rule.categoryLedgerId) ?: return null
        val expectedType = if (normalizedDirection == "DEBIT") "EXPENSE" else "INCOME"
        if (!ledger.isActive || !ledger.accountType.equals(expectedType, ignoreCase = true)) return null
        val allLedgers = database.ledgerDao().getAll()
        if (ledger.ledgerId in allLedgers.mapNotNull { it.parentLedgerId }.toSet()) return null
        return ledger.ledgerId
    }
}
