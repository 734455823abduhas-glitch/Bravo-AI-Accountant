package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.OpeningBalanceBatchEntity
import com.example.data.local.entity.OpeningBalanceBatchWithLines
import com.example.data.local.entity.OpeningBalanceLineEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface OpeningBalanceDao {
    @Transaction
    @Query("SELECT * FROM opening_balance_batches WHERE companyId = :companyId ORDER BY createdAt DESC, id DESC")
    fun observeBatchesWithLines(companyId: Long): Flow<List<OpeningBalanceBatchWithLines>>

    @Transaction
    @Query("SELECT * FROM opening_balance_batches WHERE id = :batchId LIMIT 1")
    suspend fun getBatchWithLines(batchId: Long): OpeningBalanceBatchWithLines?

    @Query("SELECT * FROM opening_balance_batches ORDER BY id ASC")
    suspend fun getAllBatches(): List<OpeningBalanceBatchEntity>

    @Query("SELECT * FROM opening_balance_batches WHERE companyId = :companyId ORDER BY id ASC")
    suspend fun getBatchesForCompany(companyId: Long): List<OpeningBalanceBatchEntity>

    @Query("SELECT * FROM opening_balance_batches WHERE id = :id LIMIT 1")
    suspend fun getBatchById(id: Long): OpeningBalanceBatchEntity?

    @Query("SELECT * FROM opening_balance_lines ORDER BY id ASC")
    suspend fun getAllLines(): List<OpeningBalanceLineEntity>

    @Query("SELECT * FROM opening_balance_lines WHERE batchId = :batchId ORDER BY lineOrder ASC")
    suspend fun getLinesForBatch(batchId: Long): List<OpeningBalanceLineEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBatch(batch: OpeningBalanceBatchEntity): Long

    @Update
    suspend fun updateBatch(batch: OpeningBalanceBatchEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLines(lines: List<OpeningBalanceLineEntity>)

    @Query("DELETE FROM opening_balance_lines WHERE batchId = :batchId")
    suspend fun deleteLinesForBatch(batchId: Long)

    @Query("DELETE FROM opening_balance_batches WHERE id = :batchId")
    suspend fun deleteBatchById(batchId: Long)
}
