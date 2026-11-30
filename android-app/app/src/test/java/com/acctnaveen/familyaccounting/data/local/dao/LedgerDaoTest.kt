package com.acctnaveen.familyaccounting.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LedgerDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: LedgerDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = database.ledgerDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun getActivePostableLedgerIds_returnsOnlyActiveLeafLedgersFromRequestedIds() = runBlocking {
        dao.insert(ledger("group", "1000", "Assets", "ASSET"))
        dao.insert(ledger("bank", "1010", "Bank", "ASSET", parentId = "group"))
        dao.insert(ledger("inactive", "1020", "Old Bank", "ASSET", active = false))
        dao.insert(ledger("expense", "5000", "Office Expense", "EXPENSE"))

        val result = dao.getActivePostableLedgerIds(
            listOf("group", "bank", "inactive", "expense", "missing")
        )

        assertEquals(setOf("bank", "expense"), result.toSet())
    }

    private fun ledger(
        id: String,
        code: String,
        name: String,
        accountType: String,
        parentId: String? = null,
        active: Boolean = true
    ) = LedgerEntity(
        ledgerId = id,
        ledgerCode = code,
        ledgerName = name,
        accountType = accountType,
        parentLedgerId = parentId,
        isActive = active
    )
}
