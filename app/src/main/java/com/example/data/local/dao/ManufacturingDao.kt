package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.BomHeaderEntity
import com.example.data.local.entity.BomLineEntity
import com.example.data.local.entity.BomWithLines
import com.example.data.local.entity.ProductionOrderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ManufacturingDao {
    // BOM
    @Transaction
    @Query("SELECT * FROM bom_headers WHERE companyId = :companyId ORDER BY code ASC")
    fun observeBomsWithLines(companyId: Long): Flow<List<BomWithLines>>

    @Transaction
    @Query("SELECT * FROM bom_headers WHERE id = :bomId LIMIT 1")
    suspend fun getBomWithLines(bomId: Long): BomWithLines?

    @Query("SELECT * FROM bom_headers ORDER BY id ASC")
    suspend fun getAllBomHeaders(): List<BomHeaderEntity>

    @Query("SELECT * FROM bom_lines ORDER BY id ASC")
    suspend fun getAllBomLines(): List<BomLineEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBomHeader(header: BomHeaderEntity): Long

    @Update
    suspend fun updateBomHeader(header: BomHeaderEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBomLines(lines: List<BomLineEntity>)

    // Production Orders
    @Query("SELECT * FROM production_orders WHERE companyId = :companyId ORDER BY orderDate DESC, id DESC")
    fun observeProductionOrders(companyId: Long): Flow<List<ProductionOrderEntity>>

    @Query("SELECT * FROM production_orders ORDER BY id ASC")
    suspend fun getAllProductionOrders(): List<ProductionOrderEntity>

    @Query("SELECT * FROM production_orders WHERE companyId = :companyId ORDER BY orderDate DESC, id DESC")
    suspend fun getProductionOrdersForCompany(companyId: Long): List<ProductionOrderEntity>

    @Query("SELECT * FROM production_orders WHERE id = :id LIMIT 1")
    suspend fun getProductionOrderById(id: Long): ProductionOrderEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProductionOrder(order: ProductionOrderEntity): Long

    @Update
    suspend fun updateProductionOrder(order: ProductionOrderEntity)
}
