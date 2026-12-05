package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import com.acctnaveen.familyaccounting.domain.reporting.ExpenseAnalysisCalculation
import com.acctnaveen.familyaccounting.domain.reporting.ExpenseAnalysisCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExpenseAnalysisSnapshot(
    val calculation: ExpenseAnalysisCalculation,
    val quarantinedEntryCount: Int
)

/** Loads expense activity from one integrity-validated posted accounting snapshot. */
class ExpenseAnalysisRepository(context: Context) {
    private val database = DatabaseProvider.getDatabase(context.applicationContext)
    private val calculator = ExpenseAnalysisCalculator()
    private val integrityValidator = GeneralLedgerIntegrityValidator()

    suspend fun load(
        fromDateInclusive: Long,
        toDateInclusive: Long
    ): ExpenseAnalysisSnapshot = withContext(Dispatchers.IO) {
        require(fromDateInclusive <= toDateInclusive) {
            "Start date cannot be after end date."
        }
        database.withTransaction {
            val ledgers = database.ledgerDao().getAll()
            val vouchers = database.voucherDao().getAll()
            val entries = database.journalEntryDao().getAll()
            val postedLines = database.generalLedgerDao().getPostedLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val integrity = integrityValidator.validate(postedLines, entriesWithoutLines)
            ExpenseAnalysisSnapshot(
                calculation = calculator.calculate(ledgers, vouchers, entries, integrity.validLines),
                quarantinedEntryCount = integrity.quarantinedEntryIds.size
            )
        }
    }
}
