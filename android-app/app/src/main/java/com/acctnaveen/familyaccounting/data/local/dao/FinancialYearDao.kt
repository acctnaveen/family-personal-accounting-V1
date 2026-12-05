package com.acctnaveen.familyaccounting.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.acctnaveen.familyaccounting.data.local.entity.FinancialYearEntity

@Dao
interface FinancialYearDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(year: FinancialYearEntity): Long

    @Insert
    suspend fun insert(year: FinancialYearEntity)

    @Query("SELECT * FROM financial_years ORDER BY startDate")
    suspend fun getAll(): List<FinancialYearEntity>

    @Query("SELECT * FROM financial_years WHERE financialYearId = :id LIMIT 1")
    suspend fun getById(id: String): FinancialYearEntity?

    @Query("SELECT * FROM financial_years WHERE :dateMillis BETWEEN startDate AND endDate LIMIT 1")
    suspend fun findContaining(dateMillis: Long): FinancialYearEntity?

    @Query("SELECT * FROM financial_years WHERE status = 'OPEN' ORDER BY startDate DESC LIMIT 1")
    suspend fun getCurrentOpen(): FinancialYearEntity?

    @Query("UPDATE financial_years SET status = 'CLOSED', closingEntryId = :closingEntryId, closedAt = :closedAt WHERE financialYearId = :id AND status = 'OPEN'")
    suspend fun markClosed(id: String, closingEntryId: String?, closedAt: Long): Int

    @Query("UPDATE financial_years SET previousFinancialYearId = :previousFinancialYearId, openingEntryId = :openingEntryId WHERE financialYearId = :id AND status = 'OPEN' AND previousFinancialYearId IS NULL")
    suspend fun linkNextYear(
        id: String,
        previousFinancialYearId: String,
        openingEntryId: String? = null
    ): Int

    @Query("UPDATE financial_years SET openingEntryId = :openingEntryId WHERE financialYearId = :id")
    suspend fun setOpeningEntryId(id: String, openingEntryId: String): Int
}
