package com.acctnaveen.familyaccounting.domain.accounting

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MerchantCategoryRuleServiceTest {
    private lateinit var database: AppDatabase
    private val service = MerchantCategoryRuleService()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        runBlocking {
            database.ledgerDao().insert(
                LedgerEntity(
                    ledgerId = "food",
                    ledgerCode = "EXP001",
                    ledgerName = "Food Expense",
                    accountType = "EXPENSE"
                )
            )
            database.ledgerDao().insert(
                LedgerEntity(
                    ledgerId = "travel",
                    ledgerCode = "EXP002",
                    ledgerName = "Travel Expense",
                    accountType = "EXPENSE"
                )
            )
            database.ledgerDao().insert(
                LedgerEntity(
                    ledgerId = "salary",
                    ledgerCode = "INC001",
                    ledgerName = "Salary",
                    accountType = "INCOME"
                )
            )
            database.ledgerDao().insert(
                LedgerEntity(
                    ledgerId = "inactive",
                    ledgerCode = "EXP003",
                    ledgerName = "Inactive Expense",
                    accountType = "EXPENSE",
                    isActive = false
                )
            )
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun savedRule_isAppliedToFutureMerchantSmsRegardlessOfCaseAndSpacing() = runBlocking {
        val saved = service.saveRule(database, "  Bisendre   Singh ", "DEBIT", "food", "PERSONAL_EXPENSE")
        assertTrue(saved.message, saved.success)

        val suggestion = service.applyEnabledRule(database, "bisendre singh", "debit")
        assertEquals("food", suggestion)
    }

    @Test
    fun savingSameMerchantAndDirection_updatesExistingRuleInsteadOfDuplicating() = runBlocking {
        service.saveRule(database, "Tea Stall", "DEBIT", "food", "PERSONAL_EXPENSE")
        val updated = service.saveRule(database, "tea stall", "DEBIT", "travel", "PERSONAL_EXPENSE")

        assertTrue(updated.success)
        assertEquals(1, database.merchantCategoryRuleDao().getEnabledRulesOnce().size)
        assertEquals("travel", service.applyEnabledRule(database, "TEA STALL", "DEBIT"))
    }

    @Test
    fun debitRuleCannotUseIncomeLedger_andCreditRuleCannotUseExpenseLedger() = runBlocking {
        val debitResult = service.saveRule(database, "Merchant", "DEBIT", "salary", "PERSONAL_EXPENSE")
        val creditResult = service.saveRule(database, "Employer", "CREDIT", "food", "SALARY_OR_INCOME")

        assertFalse(debitResult.success)
        assertFalse(creditResult.success)
        assertTrue(database.merchantCategoryRuleDao().getEnabledRulesOnce().isEmpty())
    }

    @Test
    fun purposeAwareRuleStoresAndAppliesReceivableLedgerForLoanGiven() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "sonam",
                ledgerCode = "AST1121",
                ledgerName = "Sonam - Loan Receivable",
                accountType = "ASSET",
                accountSubType = "RECEIVABLE"
            )
        )

        val saved = service.saveRule(
            database,
            "Sonam",
            "DEBIT",
            "sonam",
            "LOAN_GIVEN"
        )

        assertTrue(saved.message, saved.success)
        val applied = service.findEnabledRule(database, "SONAM", "DEBIT")
        assertEquals("LOAN_GIVEN", applied?.purpose)
        assertEquals("sonam", applied?.categoryLedgerId)
    }

    @Test
    fun samePersonCanHaveDifferentRulesForSameDirectionWithoutGuessing() = runBlocking {
        database.ledgerDao().insert(
            LedgerEntity(
                ledgerId = "sonam",
                ledgerCode = "AST1121",
                ledgerName = "Sonam Receivable",
                accountType = "ASSET",
                accountSubType = "RECEIVABLE"
            )
        )
        assertTrue(
            service.saveRule(database, "Sonam", "DEBIT", "food", "PERSONAL_EXPENSE").success
        )
        assertTrue(
            service.saveRule(database, "Sonam", "DEBIT", "sonam", "LOAN_GIVEN").success
        )

        assertEquals(2, database.merchantCategoryRuleDao()
            .getRulesForMerchantDirection("sonam", "DEBIT").size)
        assertNull(service.findEnabledRule(database, "Sonam", "DEBIT"))
        assertEquals(
            "food",
            service.findEnabledRule(database, "Sonam", "DEBIT", "PERSONAL_EXPENSE")?.categoryLedgerId
        )
        assertEquals(
            "sonam",
            service.findEnabledRule(database, "Sonam", "DEBIT", "LOAN_GIVEN")?.categoryLedgerId
        )
    }

    @Test
    fun legacyCategoryOnlyRuleDoesNotSilentlyConfirmPurpose() = runBlocking {
        database.merchantCategoryRuleDao().insert(
            com.acctnaveen.familyaccounting.data.local.entity.MerchantCategoryRuleEntity(
                ruleId = "legacy",
                merchantKey = "merchant",
                merchantDisplayName = "Merchant",
                direction = "DEBIT",
                categoryLedgerId = "food"
            )
        )

        val applied = service.findEnabledRule(database, "Merchant", "DEBIT")
        assertEquals("", applied?.purpose)
        assertEquals("food", applied?.categoryLedgerId)
    }

    @Test
    fun explicitRuleSaveCreatesAppendOnlyLearningFeedback() = runBlocking {
        val saved = service.saveRule(
            database, "Coffee Corner", "DEBIT", "food", "PERSONAL_EXPENSE",
            draftId = "SMS-DRAFT-1"
        )
        assertTrue(saved.success)
        val feedback = database.transactionLearningFeedbackDao()
            .getForMerchantDirection("coffee corner", "DEBIT")
        assertEquals(1, feedback.size)
        assertEquals("SMS-DRAFT-1", feedback.single().draftId)
        assertEquals("CONFIRMED", feedback.single().outcome)
        assertEquals("SMS_REVIEW", feedback.single().sourceType)
        assertEquals("food", feedback.single().selectedLedgerId)
    }

    @Test
    fun changingAnApprovedLedgerIsRecordedAsCorrectionNotErased() = runBlocking {
        service.saveRule(database, "Tea Stall", "DEBIT", "food", "PERSONAL_EXPENSE")
        service.saveRule(database, "Tea Stall", "DEBIT", "travel", "PERSONAL_EXPENSE")
        val feedback = database.transactionLearningFeedbackDao()
            .getForMerchantDirection("tea stall", "DEBIT")
        assertEquals(2, feedback.size)
        val correction = feedback.single { it.outcome == "CORRECTED" }
        assertEquals("food", correction.originalSuggestedLedgerId)
        assertEquals("travel", correction.selectedLedgerId)
        assertEquals(1, feedback.count { it.outcome == "CONFIRMED" })
    }

    @Test
    fun merchantNarrationVariationCanFindUniqueRuleForReview() = runBlocking {
        service.saveRule(database, "Coffee Corner", "DEBIT", "food", "PERSONAL_EXPENSE")
        val candidate = service.findEnabledRule(
            database, "Coffee Corner POS Terminal", "DEBIT", "PERSONAL_EXPENSE"
        )
        assertEquals("food", candidate?.categoryLedgerId)
    }

    @Test
    fun ambiguousSimilarMerchantsAreNotGuessed() = runBlocking {
        service.saveRule(database, "Coffee Corner", "DEBIT", "food", "PERSONAL_EXPENSE")
        service.saveRule(database, "Coffee Corner Cafe", "DEBIT", "travel", "PERSONAL_EXPENSE")
        val candidate = service.findEnabledRule(
            database, "Coffee Corner Cafe POS Terminal", "DEBIT", "PERSONAL_EXPENSE"
        )
        assertNull(candidate)
    }

    @Test
    fun inactiveCategoryRuleIsNotApplied() = runBlocking {
        val result = service.saveRule(database, "Merchant", "DEBIT", "food", "PERSONAL_EXPENSE")
        assertTrue(result.success)
        database.ledgerDao().update(
            database.ledgerDao().getById("food")!!.copy(isActive = false)
        )

        assertNull(service.applyEnabledRule(database, "Merchant", "DEBIT"))
    }

    @Test
    fun unsupportedDirectionAndBlankMerchantAreRejected() = runBlocking {
        assertFalse(service.saveRule(database, "Merchant", "TRANSFER", "food", "PERSONAL_EXPENSE").success)
        assertFalse(service.saveRule(database, "  ", "DEBIT", "food", "PERSONAL_EXPENSE").success)
    }
}
