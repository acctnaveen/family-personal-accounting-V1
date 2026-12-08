package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import com.acctnaveen.familyaccounting.domain.reporting.FamilySpendingCalculation
import com.acctnaveen.familyaccounting.domain.reporting.FamilySpendingReportCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class FamilySpendingReportSnapshot(
    val calculation: FamilySpendingCalculation,
    val quarantinedEntryCount: Int
)

/** Loads allocations and their posted expense basis from one validated Room snapshot. */
class FamilySpendingReportRepository(context: Context) {
    private val database = DatabaseProvider.getDatabase(context.applicationContext)
    private val calculator = FamilySpendingReportCalculator()
    private val integrityValidator = GeneralLedgerIntegrityValidator()

    suspend fun load(
        fromDateInclusive: Long,
        toDateInclusive: Long
    ): FamilySpendingReportSnapshot = withContext(Dispatchers.IO) {
        require(fromDateInclusive <= toDateInclusive) {
            "Start date cannot be after end date."
        }
        database.withTransaction {
            val members = database.familyMemberDao().getAll()
            val allocations = database.expenseAllocationDao().getAllActive()
            val postedLines = database.generalLedgerDao().getPostedLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val integrity = integrityValidator.validate(postedLines, entriesWithoutLines)
            FamilySpendingReportSnapshot(
                calculation = calculator.calculate(members, allocations, integrity.validLines),
                quarantinedEntryCount = integrity.quarantinedEntryIds.size
            )
        }
    }
}
