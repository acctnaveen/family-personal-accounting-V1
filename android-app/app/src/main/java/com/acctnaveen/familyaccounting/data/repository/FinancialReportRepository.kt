
package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import com.acctnaveen.familyaccounting.domain.accounting.BankLedgerSelector
import com.acctnaveen.familyaccounting.domain.accounting.CashFlowCalculator
import com.acctnaveen.familyaccounting.domain.accounting.CashFlowReport
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReportCalculator
import com.acctnaveen.familyaccounting.domain.accounting.FinancialReports
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import com.acctnaveen.familyaccounting.domain.accounting.ReportIntegrityIssue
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

    private val integrityValidator = GeneralLedgerIntegrityValidator()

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
            // Trial Balance and Balance Sheet need all valid history through
            // the selected end date; do not load future journal history.
            val projectedLines = database.generalLedgerDao().getPostedLines(
                fromDateInclusive = null,
                toDateInclusive = toDateInclusive
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                fromDateInclusive = null,
                toDateInclusive = toDateInclusive
            )
            val integrity = integrityValidator.validate(projectedLines, entriesWithoutLines)
            val validEntryIds = integrity.validLines.map { it.entryId }.toSet()
            val entries = database.journalEntryDao().getByPostingDateRange(
                toDateInclusive = toDateInclusive
            ).filter { it.entryId in validEntryIds }
            val voucherIds = entries.map { it.voucherId }.distinct()
            val vouchers = if (voucherIds.isEmpty()) emptyList() else
                database.voucherDao().getByIds(voucherIds)
            val lines = integrity.validLines.map { line ->
                JournalLineEntity(
                    lineId = line.lineId,
                    entryId = line.entryId,
                    ledgerId = line.ledgerId,
                    debitAmountPaise = line.debitAmountPaise,
                    creditAmountPaise = line.creditAmountPaise
                )
            }

            val reports = calculator.calculate(
                ledgers = ledgers,
                vouchers = vouchers,
                entries = entries,
                lines = lines,
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val quarantineIssues = integrity.issues.map { issue ->
                ReportIntegrityIssue(
                    code = issue.code,
                    message = "${issue.message} Entry: ${issue.entryId}"
                )
            }
            reports.copy(
                integrityIssues = (reports.integrityIssues + quarantineIssues)
                    .distinctBy { it.code + it.message }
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
            val linkedBankLedgerIds = database.bankAccountDao().getAllForLookup()
                .filter { it.isActive }
                .mapNotNull { it.ledgerId }
                .toSet()
            val verifiedLinkedBankLedgerIds = BankLedgerSelector.select(
                ledgers,
                linkedBankLedgerIds
            ).map { it.ledgerId }.toSet()
            val projectedLines = database.generalLedgerDao().getPostedLines(
                fromDateInclusive = null,
                toDateInclusive = toDateInclusive
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                fromDateInclusive = null,
                toDateInclusive = toDateInclusive
            )
            val integrity = integrityValidator.validate(projectedLines, entriesWithoutLines)
            val validEntryIds = integrity.validLines.map { it.entryId }.toSet()
            val entries = database.journalEntryDao().getByPostingDateRange(
                toDateInclusive = toDateInclusive
            ).filter { it.entryId in validEntryIds }
            val voucherIds = entries.map { it.voucherId }.distinct()
            val vouchers = if (voucherIds.isEmpty()) emptyList() else
                database.voucherDao().getByIds(voucherIds)
            val lines = integrity.validLines.map { line ->
                JournalLineEntity(
                    lineId = line.lineId,
                    entryId = line.entryId,
                    ledgerId = line.ledgerId,
                    debitAmountPaise = line.debitAmountPaise,
                    creditAmountPaise = line.creditAmountPaise
                )
            }

            val report = cashFlowCalculator.calculate(
                ledgers = ledgers,
                entries = entries,
                lines = lines,
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive,
                cashLedgerIds = cashLedgerIds,
                voucherTypesById = vouchers.associate { it.voucherId to it.voucherType },
                linkedBankLedgerIds = verifiedLinkedBankLedgerIds
            )
            report.copy(
                integrityIssues = integrity.issues.map { issue ->
                    ReportIntegrityIssue(
                        code = issue.code,
                        message = "${issue.message} Entry: ${issue.entryId}"
                    )
                }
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
