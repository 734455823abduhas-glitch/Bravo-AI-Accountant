package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.CurrencyEntity
import com.example.data.local.entity.ExchangeRateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CurrencyDao {
    @Query("SELECT * FROM currencies ORDER BY isBase DESC, code ASC")
    fun observeCurrencies(): Flow<List<CurrencyEntity>>

    @Query("SELECT * FROM currencies ORDER BY isBase DESC, code ASC")
    suspend fun getAllCurrencies(): List<CurrencyEntity>

    @Query("SELECT * FROM currencies WHERE code = :code LIMIT 1")
    suspend fun getCurrencyByCode(code: String): CurrencyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCurrency(currency: CurrencyEntity)

    @Update
    suspend fun updateCurrency(currency: CurrencyEntity)

    @Query("SELECT * FROM exchange_rates WHERE companyId = :companyId ORDER BY effectiveDate DESC, id DESC")
    fun observeExchangeRates(companyId: Long): Flow<List<ExchangeRateEntity>>

    @Query("SELECT * FROM exchange_rates ORDER BY id ASC")
    suspend fun getAllExchangeRates(): List<ExchangeRateEntity>

    @Query(
        """
        SELECT * FROM exchange_rates
        WHERE companyId = :companyId
          AND fromCurrencyCode = :fromCode
          AND toCurrencyCode = :toCode
          AND effectiveDate <= :asOfDate
        ORDER BY effectiveDate DESC, id DESC
        LIMIT 1
        """
    )
    suspend fun getHistoricalRate(
        companyId: Long,
        fromCode: String,
        toCode: String,
        asOfDate: Long
    ): ExchangeRateEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExchangeRate(rate: ExchangeRateEntity): Long
}
