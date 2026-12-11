package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.projection.PostedGlLine
import kotlinx.coroutines.flow.Flow

@Dao
interface GeneralLedgerDao {
    /**
     * One row per persisted journal line. LEFT JOINs are deliberate: missing
     * voucher/ledger/entry relationships must remain visible for diagnostics.
     * Legacy rows with a NULL FY can be included in a selected FY only when
     * the caller supplies the exact date boundaries for that FY.
     */
    @Query(
        """
        SELECT
            jl.lineId AS lineId,
            jl.entryId AS entryId,
            jl.ledgerId AS ledgerId,
            jl.debitAmountPaise AS debitAmountPaise,
            jl.creditAmountPaise AS creditAmountPaise,
            je.postingDate AS postingDate,
            je.postingSequence AS postingSequence,
            je.voucherId AS voucherId,
            je.reversalOfVoucherId AS reversalOfVoucherId,
            je.correctsVoucherId AS correctsVoucherId,
            je.sourceType AS sourceType,
            je.financialYearId AS financialYearId,
            v.voucherNumber AS voucherNumber,
            v.voucherType AS voucherType,
            v.narration AS voucherNarration,
            l.ledgerName AS ledgerName,
            l.accountType AS accountType,
            l.isActive AS ledgerIsActive
        FROM journal_lines AS jl
        LEFT JOIN journal_entries AS je ON je.entryId = jl.entryId
        LEFT JOIN vouchers AS v ON v.voucherId = je.voucherId
        LEFT JOIN ledgers AS l ON l.ledgerId = jl.ledgerId
        WHERE (je.entryId IS NULL OR :fromDateInclusive IS NULL OR je.postingDate >= :fromDateInclusive)
          AND (je.entryId IS NULL OR :toDateInclusive IS NULL OR je.postingDate <= :toDateInclusive)
          AND (
              je.entryId IS NULL
              OR :financialYearId IS NULL
              OR je.financialYearId = :financialYearId
              OR (
                  je.financialYearId IS NULL
                  AND :fromDateInclusive IS NOT NULL
                  AND :toDateInclusive IS NOT NULL
                  AND je.postingDate BETWEEN :fromDateInclusive AND :toDateInclusive
              )
          )
        ORDER BY je.postingDate ASC, COALESCE(je.postingSequence, 0) ASC, je.entryId ASC, jl.lineId ASC
        """
    )
    suspend fun getPostedLines(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null,
        financialYearId: String? = null
    ): List<PostedGlLine>

    @Query(
        """
        SELECT
            jl.lineId AS lineId,
            jl.entryId AS entryId,
            jl.ledgerId AS ledgerId,
            jl.debitAmountPaise AS debitAmountPaise,
            jl.creditAmountPaise AS creditAmountPaise,
            je.postingDate AS postingDate,
            je.postingSequence AS postingSequence,
            je.voucherId AS voucherId,
            je.reversalOfVoucherId AS reversalOfVoucherId,
            je.correctsVoucherId AS correctsVoucherId,
            je.sourceType AS sourceType,
            je.financialYearId AS financialYearId,
            v.voucherNumber AS voucherNumber,
            v.voucherType AS voucherType,
            v.narration AS voucherNarration,
            l.ledgerName AS ledgerName,
            l.accountType AS accountType,
            l.isActive AS ledgerIsActive
        FROM journal_lines AS jl
        LEFT JOIN journal_entries AS je ON je.entryId = jl.entryId
        LEFT JOIN vouchers AS v ON v.voucherId = je.voucherId
        LEFT JOIN ledgers AS l ON l.ledgerId = jl.ledgerId
        ORDER BY je.postingDate ASC, COALESCE(je.postingSequence, 0) ASC, je.entryId ASC, jl.lineId ASC
        """
    )
    fun observePostedLines(): Flow<List<PostedGlLine>>

    @Query(
        """
        SELECT je.entryId
        FROM journal_entries AS je
        LEFT JOIN journal_lines AS jl ON jl.entryId = je.entryId
        WHERE jl.lineId IS NULL
        ORDER BY je.postingDate, je.entryId
        """
    )
    fun observeEntriesWithoutLines(): Flow<List<String>>

    /**
     * Small, date-ordered slice for dashboard recent activity. This query is
     * intentionally separate from the full validated ledger snapshot used for
     * balances and reports: a recent-activity card must never force the UI to
     * group and sort every historical journal line.
     */
    @Query(
        """
        SELECT
            jl.lineId AS lineId,
            jl.entryId AS entryId,
            jl.ledgerId AS ledgerId,
            jl.debitAmountPaise AS debitAmountPaise,
            jl.creditAmountPaise AS creditAmountPaise,
            je.postingDate AS postingDate,
            je.postingSequence AS postingSequence,
            je.voucherId AS voucherId,
            je.reversalOfVoucherId AS reversalOfVoucherId,
            je.correctsVoucherId AS correctsVoucherId,
            je.sourceType AS sourceType,
            je.financialYearId AS financialYearId,
            v.voucherNumber AS voucherNumber,
            v.voucherType AS voucherType,
            v.narration AS voucherNarration,
            l.ledgerName AS ledgerName,
            l.accountType AS accountType,
            l.isActive AS ledgerIsActive
        FROM journal_lines AS jl
        INNER JOIN journal_entries AS je ON je.entryId = jl.entryId
        LEFT JOIN vouchers AS v ON v.voucherId = je.voucherId
        LEFT JOIN ledgers AS l ON l.ledgerId = jl.ledgerId
        WHERE je.entryId IN (
            SELECT entryId
            FROM journal_entries
            ORDER BY postingDate DESC, COALESCE(postingSequence, 0) DESC, entryId DESC
            LIMIT :limitEntries
        )
        ORDER BY je.postingDate DESC, COALESCE(je.postingSequence, 0) DESC, je.entryId DESC, jl.lineId ASC
        """
    )
    suspend fun getRecentPostedLines(
        limitEntries: Int
    ): List<PostedGlLine>

    @Query(
        """
        SELECT je.entryId
        FROM journal_entries AS je
        LEFT JOIN journal_lines AS jl ON jl.entryId = je.entryId
        WHERE jl.lineId IS NULL
          AND je.entryId IN (
              SELECT entryId
              FROM journal_entries
              ORDER BY postingDate DESC, COALESCE(postingSequence, 0) DESC, entryId DESC
              LIMIT :limitEntries
          )
        ORDER BY je.postingDate DESC, COALESCE(je.postingSequence, 0) DESC, je.entryId DESC
        """
    )
    suspend fun getRecentEntriesWithoutLines(
        limitEntries: Int
    ): List<String>

    @Query(
        """
        SELECT je.entryId
        FROM journal_entries AS je
        LEFT JOIN journal_lines AS jl ON jl.entryId = je.entryId
        WHERE jl.lineId IS NULL
          AND (:fromDateInclusive IS NULL OR je.postingDate >= :fromDateInclusive)
          AND (:toDateInclusive IS NULL OR je.postingDate <= :toDateInclusive)
          AND (
              :financialYearId IS NULL
              OR je.financialYearId = :financialYearId
              OR (
                  je.financialYearId IS NULL
                  AND :fromDateInclusive IS NOT NULL
                  AND :toDateInclusive IS NOT NULL
                  AND je.postingDate BETWEEN :fromDateInclusive AND :toDateInclusive
              )
          )
        ORDER BY je.postingDate, je.entryId
        """
    )
    suspend fun getEntriesWithoutLines(
        fromDateInclusive: Long? = null,
        toDateInclusive: Long? = null,
        financialYearId: String? = null
    ): List<String>
}
