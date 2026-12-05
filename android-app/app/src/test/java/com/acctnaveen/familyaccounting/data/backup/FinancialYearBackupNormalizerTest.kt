package com.acctnaveen.familyaccounting.data.backup

import com.acctnaveen.familyaccounting.data.local.entity.FinancialYearEntity
import com.acctnaveen.familyaccounting.data.local.entity.JournalEntryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FinancialYearBackupNormalizerTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    private fun at(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun entry(
        id: String,
        date: LocalDate,
        financialYearId: String? = null,
        sequence: Long? = null
    ) = JournalEntryEntity(
        entryId = id,
        voucherId = "V-$id",
        postingDate = at(date),
        financialYearId = financialYearId,
        postingSequence = sequence
    )

    @Test
    fun legacyBackup_derivesFinancialYearsFromPostingDates() {
        val source = BackupFileModel(
            exportedAt = at(LocalDate.of(2026, 12, 4)),
            journalEntries = listOf(
                entry("APR", LocalDate.of(2024, 4, 1)),
                entry("MAR", LocalDate.of(2025, 3, 31)),
                entry("NEXT", LocalDate.of(2025, 4, 1))
            )
        )

        val restored = FinancialYearBackupNormalizer.normalize(source)

        assertEquals(listOf("FY-2024", "FY-2025"), restored.financialYears.map { it.financialYearId })
        assertEquals(listOf("FY-2024", "FY-2024", "FY-2025"), restored.journalEntries.map { it.financialYearId })
        assertEquals(source.journalEntries.map { it.entryId }, restored.journalEntries.map { it.entryId })
    }

    @Test
    fun mixedLegacyAndAssignedEntries_canShareANewlyDerivedFinancialYear() {
        val source = BackupFileModel(
            journalEntries = listOf(
                entry("LEGACY", LocalDate.of(2024, 8, 1)),
                entry("PARTIAL", LocalDate.of(2024, 9, 1), "FY-2024", 2L)
            )
        )

        val restored = FinancialYearBackupNormalizer.normalize(source)

        assertEquals(listOf("FY-2024"), restored.financialYears.map { it.financialYearId })
        assertEquals(listOf("FY-2024", "FY-2024"), restored.journalEntries.map { it.financialYearId })
        assertEquals(2L, restored.journalEntries[1].postingSequence)
    }

    @Test
    fun existingFinancialYearAndPostingSequence_arePreserved() {
        val year = FinancialYearEntity(
            financialYearId = "FY-2024",
            label = "FY 2024-25",
            startDate = at(LocalDate.of(2024, 4, 1)),
            endDate = at(LocalDate.of(2025, 3, 31)).let { it + 86_399_999L },
            status = "CLOSED",
            closingEntryId = "CLOSE-1",
            openingEntryId = "OPEN-1",
            createdAt = 1L,
            closedAt = 2L
        )
        val sourceEntry = entry("E1", LocalDate.of(2024, 4, 1), "FY-2024", 91L)
        val source = BackupFileModel(financialYears = listOf(year), journalEntries = listOf(sourceEntry))

        val restored = FinancialYearBackupNormalizer.normalize(source)

        assertEquals(listOf(year), restored.financialYears)
        assertEquals(sourceEntry, restored.journalEntries.single())
    }

    @Test
    fun missingLegacyYearIsAddedWithoutChangingExistingYear() {
        val year = FinancialYearEntity(
            financialYearId = "FY-2024",
            label = "FY 2024-25",
            startDate = at(LocalDate.of(2024, 4, 1)),
            endDate = at(LocalDate.of(2025, 3, 31)) + 86_399_999L,
            createdAt = 1L
        )
        val source = BackupFileModel(
            financialYears = listOf(year),
            journalEntries = listOf(entry("E1", LocalDate.of(2025, 4, 1)))
        )

        val restored = FinancialYearBackupNormalizer.normalize(source)

        assertEquals(year, restored.financialYears.first())
        assertEquals("FY-2025", restored.journalEntries.single().financialYearId)
        assertEquals(2, restored.financialYears.size)
    }

    @Test
    fun derivedYearIdCollisionWithDifferentDateRangeIsRejected() {
        val conflictingYear = FinancialYearEntity(
            financialYearId = "FY-2024",
            label = "Incorrect FY 2025-26",
            startDate = at(LocalDate.of(2025, 4, 1)),
            endDate = at(LocalDate.of(2026, 3, 31)) + 86_399_999L,
            createdAt = 1L
        )
        val source = BackupFileModel(
            financialYears = listOf(conflictingYear),
            journalEntries = listOf(entry("LEGACY", LocalDate.of(2024, 8, 1)))
        )

        assertThrows(IllegalArgumentException::class.java) {
            FinancialYearBackupNormalizer.normalize(source)
        }
    }

    @Test
    fun mismatchedExistingFinancialYearLinkIsRejected() {
        val wrongYear = FinancialYearEntity(
            financialYearId = "FY-2023",
            label = "FY 2023-24",
            startDate = at(LocalDate.of(2023, 4, 1)),
            endDate = at(LocalDate.of(2024, 3, 31)) + 86_399_999L,
            createdAt = 1L
        )
        val source = BackupFileModel(
            financialYears = listOf(wrongYear),
            journalEntries = listOf(entry("E1", LocalDate.of(2024, 4, 1), "FY-2023"))
        )

        assertThrows(IllegalArgumentException::class.java) {
            FinancialYearBackupNormalizer.normalize(source)
        }
    }

    @Test
    fun overlappingFinancialYearsAreRejected() {
        val first = FinancialYearEntity(
            financialYearId = "FY-A",
            label = "FY A",
            startDate = 100L,
            endDate = 300L,
            createdAt = 1L
        )
        val second = FinancialYearEntity(
            financialYearId = "FY-B",
            label = "FY B",
            startDate = 250L,
            endDate = 400L,
            createdAt = 1L
        )

        assertThrows(IllegalArgumentException::class.java) {
            FinancialYearBackupNormalizer.normalize(
                BackupFileModel(financialYears = listOf(first, second))
            )
        }
    }
}
