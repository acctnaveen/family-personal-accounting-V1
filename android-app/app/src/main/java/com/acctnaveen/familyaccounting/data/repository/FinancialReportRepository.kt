
package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.CashFlowCalculator
import com.acctnaveen.familyaccounting.domain.accounting.CashFlowReport
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReportCalculator
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReports
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FinancialReportRepository(
    context: Context
) {

    private val database = DatabaseProvider.getDatabase(
        context.applicationContext
    )

    private val calculator = FinancialReportCalculator()

    private val cashFlowCalculator = CashFlowCalculator()

    suspend fun getReportsForFinancialYear(
        financialYearId: String
    ): FinancialReports {
        val year = database.financialYearDao().getById(financialYearId)
            ?: throw IllegalArgumentException("Financial year was not found.")
        return getReports(year.startDate, year.endDate)
    }

    suspend fun getCashFlowReportForFinancialYear(
        financialYearId: String,
        cashLedgerIds: Set<String>? = null
    ): CashFlowReport {
        val year = database.financialYearDao().getById(financialYearId)
            ?: throw IllegalArgumentException("Financial year was not found.")
        return getCashFlowReport(year.startDate, year.endDate, cashLedgerIds)
    }

    suspend fun getReports(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null
    ): FinancialReports = withContext(Dispatchers.IO) {

        validateDateRange(
            fromDateInclusive,
            toDateInclusive
        )

        // Read all report inputs from one SQLite snapshot. This prevents a
        // voucher posted between DAO calls from producing a mixed report.
        database.withTransaction {
            val ledgers = database.ledgerDao().getAll()
            val vouchers = database.voucherDao().getAll()
            val entries = database.journalEntryDao().getAll()
            val lines = database.journalLineDao().getAll()

            calculator.calculate(
                ledgers = ledgers,
                vouchers = vouchers,
                entries = entries,
                lines = lines,
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
        }
    }

    suspend fun getCashFlowReport(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null,
        cashLedgerIds: Set<String>? = null
    ): CashFlowReport = withContext(Dispatchers.IO) {

        validateDateRange(
            fromDateInclusive,
            toDateInclusive
        )

        // Cash-flow inputs must come from the same committed database view.
        database.withTransaction {
            val ledgers = database.ledgerDao().getAll()
            val entries = database.journalEntryDao().getAll()
            val lines = database.journalLineDao().getAll()

            cashFlowCalculator.calculate(
                ledgers = ledgers,
                entries = entries,
                lines = lines,
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive,
                cashLedgerIds = cashLedgerIds
            )
        }
    }

    private fun validateDateRange(
        fromDateInclusive: Long?,
        toDateInclusive: Long?
    ) {
        require(
            fromDateInclusive == null ||
                toDateInclusive == null ||
                fromDateInclusive <= toDateInclusive
        ) {
            "Start date cannot be after end date."
        }
    }
}
