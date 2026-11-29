
package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReportCalculator
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReports
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FinancialReportRepository(
    context: Context
) {

    private val database = DatabaseProvider.getDatabase(
        context.applicationContext
    )

    private val calculator = FinancialReportCalculator()

    suspend fun getReports(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null
    ): FinancialReports = withContext(Dispatchers.IO) {

        require(
            fromDateInclusive == null ||
                toDateInclusive == null ||
                fromDateInclusive <= toDateInclusive
        ) {
            "Start date cannot be after end date."
        }

        // Read the actual accounting records from Room.
        val ledgers = database.ledgerDao().getAll()

        val vouchers = database.voucherDao().getAll()

        val entries = database.journalEntryDao().getAll()

        val lines = database.journalLineDao().getAll()

        // Calculate reports using the accounting engine.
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
