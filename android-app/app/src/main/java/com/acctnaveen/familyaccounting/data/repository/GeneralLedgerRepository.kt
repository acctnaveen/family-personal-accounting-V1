package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityResult
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

/**
 * Canonical read gateway for posted GL lines. Financial reports should
 * migrate to this projection rather than using voucher or SMS draft text
 * as an accounting source.
 */
class GeneralLedgerRepository(context: Context) {
    private val database = DatabaseProvider.getDatabase(context.applicationContext)
    private val integrityValidator = GeneralLedgerIntegrityValidator()

    suspend fun getPostedLines(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null
    ): List<PostedGlLine> = withContext(Dispatchers.IO) {
        require(
            fromDateInclusive == null ||
                toDateInclusive == null ||
                fromDateInclusive <= toDateInclusive
        ) { "Start date cannot be after end date." }

        database.withTransaction {
            database.generalLedgerDao().getPostedLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
        }
    }

    suspend fun getPostedLinesForFinancialYear(
        financialYearId: String
    ): List<PostedGlLine> = withContext(Dispatchers.IO) {
        database.withTransaction {
            val year = database.financialYearDao().getById(financialYearId)
                ?: throw IllegalArgumentException("Financial year was not found.")
            database.generalLedgerDao().getPostedLines(
                fromDateInclusive = year.startDate,
                toDateInclusive = year.endDate,
                financialYearId = financialYearId
            )
        }
    }

    /**
     * Live validated GL snapshot. Room invalidates this flow when journal lines,
     * entries, vouchers or ledgers in the joined projection change.
     */
    fun observeValidatedPostedLines(): Flow<GeneralLedgerIntegrityResult> =
        combine(
            database.generalLedgerDao().observePostedLines(),
            database.generalLedgerDao().observeEntriesWithoutLines()
        ) { lines, entriesWithoutLines ->
            integrityValidator.validate(lines, entriesWithoutLines)
        }

    suspend fun getValidatedPostedLines(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null
    ): GeneralLedgerIntegrityResult = withContext(Dispatchers.IO) {
        require(
            fromDateInclusive == null ||
                toDateInclusive == null ||
                fromDateInclusive <= toDateInclusive
        ) { "Start date cannot be after end date." }

        database.withTransaction {
            val lines = database.generalLedgerDao().getPostedLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            integrityValidator.validate(lines, entriesWithoutLines)
        }
    }

    suspend fun getValidatedPostedLinesForFinancialYear(
        financialYearId: String
    ): GeneralLedgerIntegrityResult = withContext(Dispatchers.IO) {
        database.withTransaction {
            val year = database.financialYearDao().getById(financialYearId)
                ?: throw IllegalArgumentException("Financial year was not found.")
            val lines = database.generalLedgerDao().getPostedLines(
                fromDateInclusive = year.startDate,
                toDateInclusive = year.endDate,
                financialYearId = financialYearId
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                fromDateInclusive = year.startDate,
                toDateInclusive = year.endDate,
                financialYearId = financialYearId
            )
            integrityValidator.validate(lines, entriesWithoutLines)
        }
    }

    /**
     * Validates only the newest journal-entry groups for dashboard activity.
     * Lifetime balances must continue to use the full validated snapshot;
     * this bounded API is only for the five-or-fewer recent activity cards.
     */
    suspend fun getValidatedRecentPostedLines(
        limitEntries: Int = 5
    ): GeneralLedgerIntegrityResult = withContext(Dispatchers.IO) {
        require(limitEntries in 1..50) { "Recent activity limit must be between 1 and 50." }
        database.withTransaction {
            val lines = database.generalLedgerDao().getRecentPostedLines(limitEntries)
            val entriesWithoutLines = database.generalLedgerDao()
                .getRecentEntriesWithoutLines(limitEntries)
            integrityValidator.validate(lines, entriesWithoutLines)
        }
    }

    suspend fun getEntriesWithoutLines(): List<String> = withContext(Dispatchers.IO) {
        database.generalLedgerDao().getEntriesWithoutLines()
    }
}
