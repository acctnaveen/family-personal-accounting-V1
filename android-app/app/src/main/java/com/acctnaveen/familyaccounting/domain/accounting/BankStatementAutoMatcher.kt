package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.database.AppDatabase
import com.acctnaveen.familyaccounting.data.local.entity.JournalLineEntity
import java.util.Locale

/**
 * Links an imported statement row to an already-posted voucher only when
 * the external reference, bank ledger, amount, direction and date all agree.
 * It never creates or changes accounting entries.
 */
object BankStatementAutoMatcher {
    private const val DATE_TOLERANCE_MILLIS = 48L * 60L * 60L * 1000L

    suspend fun linkForVoucher(
        database: AppDatabase,
        externalReference: String?,
        postingDate: Long,
        journalEntryId: String,
        journalLines: List<JournalLineEntity>
    ) {
        val reference = externalReference
            ?.trim()
            ?.replace(" ", "")
            ?.uppercase(Locale.ROOT)
            ?.takeIf { it.length >= 6 }
            ?: return

        val rows = database.bankStatementTransactionDao().getUnmatchedByNormalizedReference(
            normalizedReference = reference,
            transactionDate = postingDate,
            fromDateInclusive = (postingDate - DATE_TOLERANCE_MILLIS).coerceAtLeast(0L),
            toDateInclusive = postingDate + DATE_TOLERANCE_MILLIS
        )
        val dao = database.bankStatementTransactionDao()

        rows.forEach { row ->
            val bankLedgerId = row.bankLedgerId ?: return@forEach
            val direction = row.direction.trim().uppercase(Locale.ROOT)
            val matchingLine = journalLines.any { line ->
                line.ledgerId == bankLedgerId && when (direction) {
                    "DEBIT" -> line.debitAmountPaise == 0L &&
                        line.creditAmountPaise == row.amountPaise
                    "CREDIT" -> line.debitAmountPaise == row.amountPaise &&
                        line.creditAmountPaise == 0L
                    else -> false
                }
            }
            if (matchingLine) {
                dao.markMatchedIfUnmatched(
                    rowId = row.statementRowId,
                    bankLedgerId = bankLedgerId,
                    journalEntryId = journalEntryId
                )
            }
        }
    }
}
