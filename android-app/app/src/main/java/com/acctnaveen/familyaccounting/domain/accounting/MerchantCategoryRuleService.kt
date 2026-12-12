package com.acctnaveen.familyaccounting.domain.accounting

import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.MerchantCategoryRuleEntity
import com.acctnaveen.familyaccounting.data.local.entity.TransactionLearningFeedbackEntity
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
        TransactionIntelligenceEngine.normalizeMerchant(value)

    suspend fun saveRule(
        database: AppDatabase,
        merchantName: String,
        direction: String,
        categoryLedgerId: String,
        purpose: String = "",
        draftId: String? = null,
        voucherId: String? = null,
        originalSuggestedLedgerId: String? = null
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
                // Only an explicit user save is learning feedback. Unreviewed suggestions,
                // background parsing and merely posting an old draft are not training signals.
                database.transactionLearningFeedbackDao().insert(
                    TransactionLearningFeedbackEntity(
                        feedbackId = UUID.randomUUID().toString(),
                        draftId = draftId,
                        voucherId = voucherId,
                        merchantKey = merchantKey,
                        merchantDisplayName = merchantName.trim(),
                        direction = normalizedDirection,
                        purpose = normalizedPurpose,
                        originalSuggestedLedgerId = originalSuggestedLedgerId ?: existing?.categoryLedgerId,
                        selectedLedgerId = categoryLedgerId,
                        outcome = if (existing != null && existing.categoryLedgerId != categoryLedgerId) "CORRECTED" else "CONFIRMED",
                        sourceType = if (draftId != null) "SMS_REVIEW" else "EXPLICIT_RULE_SAVE"
                    )
                )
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
        val requestedPurpose = purpose?.trim()?.uppercase(Locale.ROOT).orEmpty()
        val enabledRules = database.merchantCategoryRuleDao().getEnabledRulesOnce()
            .filter { it.isEnabled && it.direction.equals(normalizedDirection, ignoreCase = true) }
            .filter { requestedPurpose.isBlank() || requestedPurpose == "UNKNOWN" || it.purpose.equals(requestedPurpose, ignoreCase = true) }
        val exact = enabledRules.filter { it.merchantKey == key }
        val rule = when {
            exact.size == 1 -> exact.single()
            exact.size > 1 -> return null
            else -> {
                // Bank/UPI narration may append terminal, city or channel text.
                // Strong multi-token similarity is review-only; ambiguous matches stay manual.
                val candidates = enabledRules.map { it to TransactionIntelligenceEngine.merchantSimilarity(key, it.merchantKey) }
                    .filter { it.second >= 0.78 }
                    .sortedByDescending { it.second }
                val best = candidates.firstOrNull() ?: return null
                val runnerUp = candidates.getOrNull(1)
                // A narrow score gap is still ambiguous even when the scores are not identical.
                if (runnerUp != null && best.second - runnerUp.second < 0.08) return null
                best.first
            }
        }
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
