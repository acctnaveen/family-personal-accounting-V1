package com.acctnaveen.familyaccounting.domain.accounting

import com.acctnaveen.familyaccounting.data.local.database.AppDatabase

/**
 * Allocates the Indian financial-year reference and deterministic posting
 * sequence for new journal entries. Call only inside the caller's Room
 * transaction so year registration and sequence allocation are atomic with
 * the voucher and journal writes.
 */
object PostingMetadataAllocator {
    data class Allocation(
        val financialYearId: String,
        val postingSequence: Long
    )

    suspend fun allocate(
        database: AppDatabase,
        postingDate: Long,
        entryCount: Int = 1
    ): List<Allocation> {
        require(postingDate >= 0L) { "Posting date must be valid." }
        require(entryCount > 0) { "At least one journal entry must be allocated." }

        val period = FinancialYearResolver.periodForEpochMillis(postingDate)
        val proposedYear = FinancialYearResolver.entityFor(period)
        database.financialYearDao().insertIfAbsent(proposedYear)

        val persistedYear = database.financialYearDao().findContaining(postingDate)
            ?: throw IllegalStateException("Financial year could not be registered.")
        require(persistedYear.status == "OPEN") {
            "This financial year is closed. Select an open financial year before posting."
        }

        val firstSequence = Math.addExact(
            database.journalEntryDao().getMaxPostingSequence() ?: 0L,
            1L
        )
        return List(entryCount) { index ->
            Allocation(
                financialYearId = persistedYear.financialYearId,
                postingSequence = Math.addExact(firstSequence, index.toLong())
            )
        }
    }
}
