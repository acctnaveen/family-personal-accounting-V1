package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.data.local.entity.LedgerEntity
import com.acctnaveen.familyaccounting.data.local.entity.VoucherEntity
import com.acctnaveen.familyaccounting.domain.accounting.CashFlowCalculator
import com.acctnaveen.familyaccounting.domain.accounting.CashFlowReport
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReportCalculator
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReports
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads report inputs as one consistent SQLite snapshot.
 *
 * Without a Room transaction, a voucher posted between the individual DAO
 * reads could make a report combine old and new ledger/journal states.
 */
class FinancialReportRepository(
    context: Context
) {

    private val database = DatabaseProvider.getDatabase(
        context.applicationContext
    )

    private val calculator = FinancialReportCalculator()

    private val cashFlowCalculator = CashFlowCalculator()

    private data class ReportSnapshot(
        val ledgers: List<LedgerEntity>,
        val vouchers: List<VoucherEntity>,
        val entries: List<JournalEntryEntity>,
        val lines: List<JournalLineEntity>
    )

    private data class CashFlowSnapshot(
        val ledgers: List<LedgerEntity>,
        val entries: List<JournalEntryEntity>,
        val lines: List<JournalLineEntity>
    )

    suspend fun getReports(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null
    ): FinancialReports = withContext(Dispatchers.IO) {

        validateDateRange(fromDateInclusive, toDateInclusive)

        val snapshot = database.withTransaction {
            ReportSnapshot(
                ledgers = database.ledgerDao().getAll(),
                vouchers = database.voucherDao().getAll(),
                entries = database.journalEntryDao().getAll(),
                lines = database.journalLineDao().getAll()
            )
        }

        calculator.calculate(
            ledgers = snapshot.ledgers,
            vouchers = snapshot.vouchers,
            entries = snapshot.entries,
            lines = snapshot.lines,
            fromDateInclusive = fromDateInclusive,
            toDateInclusive = toDateInclusive
        )
    }

    suspend fun getCashFlowReport(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null,
        cashLedgerIds: Set<String>? = null
    ): CashFlowReport = withContext(Dispatchers.IO) {

        validateDateRange(fromDateInclusive, toDateInclusive)

        val snapshot = database.withTransaction {
            CashFlowSnapshot(
                ledgers = database.ledgerDao().getAll(),
                entries = database.journalEntryDao().getAll(),
                lines = database.journalLineDao().getAll()
            )
        }

        cashFlowCalculator.calculate(
            ledgers = snapshot.ledgers,
            entries = snapshot.entries,
            lines = snapshot.lines,
            fromDateInclusive = fromDateInclusive,
            toDateInclusive = toDateInclusive,
            cashLedgerIds = cashLedgerIds
        )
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
