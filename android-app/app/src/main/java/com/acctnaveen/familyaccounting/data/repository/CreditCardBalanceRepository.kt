package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.CreditCardBalanceCalculator
import com.acctnaveen.familyaccounting.domain.accounting.CreditCardLedgerBalance
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CreditCardBalancesSnapshot(
    val balances: List<CreditCardLedgerBalance>,
    val quarantinedEntryCount: Int
)

/**
 * Provides a consistent, integrity-checked snapshot for the credit-card
 * summary. Malformed journal entries are quarantined rather than counted.
 */
class CreditCardBalanceRepository(context: Context) {
    private val database = DatabaseProvider.getDatabase(context.applicationContext)
    private val calculator = CreditCardBalanceCalculator()
    private val integrityValidator = GeneralLedgerIntegrityValidator()

    suspend fun getBalances(
        toDateInclusive: Long = System.currentTimeMillis()
    ): CreditCardBalancesSnapshot = withContext(Dispatchers.IO) {
        database.withTransaction {
            val ledgers = database.ledgerDao().getAll()
            val postedLines = database.generalLedgerDao().getPostedLines(
                toDateInclusive = toDateInclusive
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                toDateInclusive = toDateInclusive
            )
            val integrity = integrityValidator.validate(postedLines, entriesWithoutLines)
            CreditCardBalancesSnapshot(
                balances = calculator.calculate(ledgers, integrity.validLines),
                quarantinedEntryCount = integrity.quarantinedEntryIds.size
            )
        }
    }
}
