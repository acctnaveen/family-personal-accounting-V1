package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import com.acctnaveen.familyaccounting.domain.reporting.MerchantSpendingCalculator
import com.acctnaveen.familyaccounting.domain.reporting.MerchantSpendingReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Single-snapshot read boundary for merchant spending. Draft metadata is used
 * only to identify a confirmed payee; all amounts come from validated posted GL.
 */
class MerchantSpendingReportRepository(context: Context) {
    private val database = DatabaseProvider.getDatabase(context.applicationContext)
    private val validator = GeneralLedgerIntegrityValidator()
    private val calculator = MerchantSpendingCalculator()

    suspend fun getReport(
        fromDateInclusive: Long,
        toDateInclusive: Long
    ): MerchantSpendingReport = withContext(Dispatchers.IO) {
        require(fromDateInclusive <= toDateInclusive) {
            "Start date cannot be after end date."
        }

        database.withTransaction {
            val lines = database.generalLedgerDao().getPostedLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val integrity = validator.validate(lines, entriesWithoutLines)
            val relatedVoucherIds = integrity.validLines.flatMap { line ->
                listOfNotNull(
                    line.voucherId,
                    line.reversalOfVoucherId,
                    line.correctsVoucherId
                )
            }.distinct()
            val drafts = if (relatedVoucherIds.isEmpty()) {
                emptyList()
            } else {
                database.draftTransactionDao()
                    .getPostedForCategoryLearningByVoucherIds(relatedVoucherIds)
            }
            calculator.calculate(
                validatedLines = integrity.validLines,
                postedSmsDrafts = drafts,
                quarantinedEntryCount = integrity.quarantinedEntryIds.size
            )
        }
    }
}
