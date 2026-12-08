package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.repository.*

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SmsBankAccountSetupServiceTest {

    private lateinit var database: AppDatabase
    private val service = SmsBankAccountSetupService()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun firstDetectedBank_createsSavingsLedgerAndLinksAccount() = runBlocking {
        val result = service.createOrLink(
            database,
            "Punjab National Bank",
            "1234"
        )

        assertTrue(result.createdAccount)
        assertTrue(result.createdLedger)
        assertEquals("Punjab National Bank", result.account.bankName)
        assertEquals("1234", result.account.accountLast4)
        assertEquals(result.ledger.ledgerId, result.account.ledgerId)
        assertEquals("ASSET", result.ledger.accountType)
        assertEquals("coa_1020", result.ledger.parentLedgerId)
        assertTrue(result.ledger.ledgerName.contains("XXXX1234"))
    }

    @Test
    fun repeatedSmsForSameBankAccount_reusesExistingAccountAndLedger() = runBlocking {
        val first = service.createOrLink(database, "Punjab National Bank", "1234")
        val second = service.createOrLink(database, "Punjab National Bank", "1234")

        assertTrue(first.createdAccount)
        assertTrue(first.createdLedger)
        assertFalse(second.createdAccount)
        assertFalse(second.createdLedger)
        assertEquals(first.account.accountId, second.account.accountId)
        assertEquals(first.ledger.ledgerId, second.ledger.ledgerId)
        assertEquals(1, database.bankAccountDao().getAllForLookup().size)
        assertEquals(1, database.ledgerDao().getAll().count {
            it.ledgerName == "Punjab National Bank Savings XXXX1234"
        })
    }

    @Test
    fun missingOrInvalidLastFourDigits_isRejected() = runBlocking {
        val error = runCatching {
            service.createOrLink(database, "Punjab National Bank", "12")
        }.exceptionOrNull()

        assertNotNull(error)
        assertTrue(error!!.message.orEmpty().contains("last four digits"))
        assertTrue(database.bankAccountDao().getAllForLookup().isEmpty())
    }
}
