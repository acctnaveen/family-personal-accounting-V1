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
        val saved = service.saveRule(database, "  Bisendre   Singh ", "DEBIT", "food")
        assertTrue(saved.message, saved.success)

        val suggestion = service.applyEnabledRule(database, "bisendre singh", "debit")
        assertEquals("food", suggestion)
    }

    @Test
    fun savingSameMerchantAndDirection_updatesExistingRuleInsteadOfDuplicating() = runBlocking {
        service.saveRule(database, "Tea Stall", "DEBIT", "food")
        val updated = service.saveRule(database, "tea stall", "DEBIT", "travel")

        assertTrue(updated.success)
        assertEquals(1, database.merchantCategoryRuleDao().getEnabledRulesOnce().size)
        assertEquals("travel", service.applyEnabledRule(database, "TEA STALL", "DEBIT"))
    }

    @Test
    fun debitRuleCannotUseIncomeLedger_andCreditRuleCannotUseExpenseLedger() = runBlocking {
        val debitResult = service.saveRule(database, "Merchant", "DEBIT", "salary")
        val creditResult = service.saveRule(database, "Employer", "CREDIT", "food")

        assertFalse(debitResult.success)
        assertFalse(creditResult.success)
        assertTrue(database.merchantCategoryRuleDao().getEnabledRulesOnce().isEmpty())
    }

    @Test
    fun inactiveCategoryRuleIsNotApplied() = runBlocking {
        val result = service.saveRule(database, "Merchant", "DEBIT", "food")
        assertTrue(result.success)
        database.ledgerDao().update(
            database.ledgerDao().getById("food")!!.copy(isActive = false)
        )

        assertNull(service.applyEnabledRule(database, "Merchant", "DEBIT"))
    }

    @Test
    fun unsupportedDirectionAndBlankMerchantAreRejected() = runBlocking {
        assertFalse(service.saveRule(database, "Merchant", "TRANSFER", "food").success)
        assertFalse(service.saveRule(database, "  ", "DEBIT", "food").success)
    }
}
