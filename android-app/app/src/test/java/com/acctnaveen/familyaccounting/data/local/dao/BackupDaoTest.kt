package com.acctnaveen.familyaccounting.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.MerchantCategoryRuleEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupDaoTest {
    private lateinit var database: AppDatabase

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun tearDown() { database.close() }

    @Test fun merchantRuleRestoreCountReflectsPersistedRecords() = runBlocking {
        val rules = listOf(
            MerchantCategoryRuleEntity("r1", "swiggy", "Swiggy", "DEBIT", "expense"),
            MerchantCategoryRuleEntity("r2", "salary", "Salary", "CREDIT", "income")
        )
        database.backupDao().insertMerchantCategoryRules(rules)
        assertEquals(2, database.backupDao().countMerchantCategoryRules())
        database.backupDao().clearMerchantCategoryRules()
        assertEquals(0, database.backupDao().countMerchantCategoryRules())
    }
}
