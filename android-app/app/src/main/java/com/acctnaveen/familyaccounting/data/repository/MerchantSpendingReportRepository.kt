package com.acctnaveen.familyaccounting.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.acctnaveen.familyaccounting.data.local.database.DatabaseProvider
import com.acctnaveen.familyaccounting.domain.accounting.GeneralLedgerIntegrityValidator
import com.acctnaveen.familyaccounting.domain.reporting.MerchantSpendingCalculation
import com.acctnaveen.familyaccounting.domain.reporting.MerchantSpendingReportCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MerchantSpendingReportSnapshot(
    val calculation: MerchantSpendingCalculation,
    val quarantinedEntryCount: Int
)

/** Merchant attribution from a single integrity-validated posted-GL snapshot. */
class MerchantSpendingReportRepository(context: Context) {
    private val database = DatabaseProvider.getDatabase(context.applicationContext)
    private val integrityValidator = GeneralLedgerIntegrityValidator()
    private val calculator = MerchantSpendingReportCalculator()

    suspend fun load(
        fromDateInclusive: Long,
        toDateInclusive: Long
    ): MerchantSpendingReportSnapshot = withContext(Dispatchers.IO) {
        require(fromDateInclusive <= toDateInclusive) {
            "Start date cannot be after end date."
        }
        database.withTransaction {
            val projectedLines = database.generalLedgerDao().getPostedLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val entriesWithoutLines = database.generalLedgerDao().getEntriesWithoutLines(
                fromDateInclusive = fromDateInclusive,
                toDateInclusive = toDateInclusive
            )
            val integrity = integrityValidator.validate(projectedLines, entriesWithoutLines)

            // Reversal and corrected replacement vouchers inherit the merchant
            // from the original posted SMS voucher, even if it is outside the
            // selected date range.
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
            MerchantSpendingReportSnapshot(
                calculation = calculator.calculate(integrity.validLines, drafts),
                quarantinedEntryCount = integrity.quarantinedEntryIds.size
            )
        }
    }
}
