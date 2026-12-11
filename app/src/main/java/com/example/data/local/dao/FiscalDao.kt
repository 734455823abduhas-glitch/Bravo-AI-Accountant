package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.FiscalPeriodEntity
import com.example.data.local.entity.FiscalYearEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FiscalDao {
    @Query("SELECT * FROM fiscal_years WHERE companyId = :companyId ORDER BY startDate DESC")
    fun observeFiscalYears(companyId: Long): Flow<List<FiscalYearEntity>>

    @Query("SELECT * FROM fiscal_years ORDER BY id ASC")
    suspend fun getAllFiscalYears(): List<FiscalYearEntity>

    @Query("SELECT * FROM fiscal_years WHERE companyId = :companyId ORDER BY startDate ASC")
    suspend fun getFiscalYearsForCompany(companyId: Long): List<FiscalYearEntity>

    @Query("SELECT * FROM fiscal_years WHERE id = :id LIMIT 1")
    suspend fun getFiscalYearById(id: Long): FiscalYearEntity?

    @Query("SELECT * FROM fiscal_years WHERE companyId = :companyId AND code = :code LIMIT 1")
    suspend fun getFiscalYearByCode(companyId: Long, code: String): FiscalYearEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFiscalYear(fiscalYear: FiscalYearEntity): Long

    @Update
    suspend fun updateFiscalYear(fiscalYear: FiscalYearEntity)

    @Query("SELECT * FROM fiscal_periods WHERE fiscalYearId = :fiscalYearId ORDER BY periodNumber ASC")
    fun observePeriodsForYear(fiscalYearId: Long): Flow<List<FiscalPeriodEntity>>

    @Query("SELECT * FROM fiscal_periods WHERE fiscalYearId = :fiscalYearId ORDER BY periodNumber ASC")
    suspend fun getPeriodsForYear(fiscalYearId: Long): List<FiscalPeriodEntity>

    @Query("SELECT * FROM fiscal_periods WHERE companyId = :companyId ORDER BY startDate ASC")
    fun observePeriodsForCompany(companyId: Long): Flow<List<FiscalPeriodEntity>>

    @Query("SELECT * FROM fiscal_periods ORDER BY id ASC")
    suspend fun getAllFiscalPeriods(): List<FiscalPeriodEntity>

    @Query("SELECT * FROM fiscal_periods WHERE id = :id LIMIT 1")
    suspend fun getPeriodById(id: Long): FiscalPeriodEntity?

    @Query(
        """
        SELECT * FROM fiscal_periods
        WHERE companyId = :companyId
          AND startDate <= :entryDate
          AND endDate >= :entryDate
        LIMIT 1
        """
    )
    suspend fun findPeriodForDate(companyId: Long, entryDate: Long): FiscalPeriodEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFiscalPeriod(period: FiscalPeriodEntity): Long

    @Update
    suspend fun updateFiscalPeriod(period: FiscalPeriodEntity)
}
