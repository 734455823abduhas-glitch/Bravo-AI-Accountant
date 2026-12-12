package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.CompanySettingEntity
import com.example.data.local.entity.InventoryItemEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.WarehouseEntity
import com.example.data.local.entity.WarehouseStockEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InventoryDao {
    // Company Settings
    @Query("SELECT * FROM company_settings WHERE companyId = :companyId LIMIT 1")
    fun observeCompanySetting(companyId: Long): Flow<CompanySettingEntity?>

    @Query("SELECT * FROM company_settings ORDER BY companyId ASC")
    suspend fun getAllCompanySettings(): List<CompanySettingEntity>

    @Query("SELECT * FROM company_settings WHERE companyId = :companyId LIMIT 1")
    suspend fun getCompanySetting(companyId: Long): CompanySettingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompanySetting(setting: CompanySettingEntity)

    // Warehouses
    @Query("SELECT * FROM warehouses WHERE companyId = :companyId ORDER BY isDefault DESC, code ASC")
    fun observeWarehouses(companyId: Long): Flow<List<WarehouseEntity>>

    @Query("SELECT * FROM warehouses ORDER BY id ASC")
    suspend fun getAllWarehouses(): List<WarehouseEntity>

    @Query("SELECT * FROM warehouses WHERE companyId = :companyId ORDER BY isDefault DESC, code ASC")
    suspend fun getWarehousesForCompany(companyId: Long): List<WarehouseEntity>

    @Query("SELECT * FROM warehouses WHERE id = :id LIMIT 1")
    suspend fun getWarehouseById(id: Long): WarehouseEntity?

    @Query("SELECT * FROM warehouses WHERE companyId = :companyId AND UPPER(code) = UPPER(:code) LIMIT 1")
    suspend fun getWarehouseByCode(companyId: Long, code: String): WarehouseEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWarehouse(warehouse: WarehouseEntity): Long

    @Update
    suspend fun updateWarehouse(warehouse: WarehouseEntity)

    // Inventory Items
    @Query("SELECT * FROM inventory_items WHERE companyId = :companyId ORDER BY sku ASC")
    fun observeItems(companyId: Long): Flow<List<InventoryItemEntity>>

    @Query("SELECT * FROM inventory_items ORDER BY id ASC")
    suspend fun getAllItems(): List<InventoryItemEntity>

    @Query("SELECT * FROM inventory_items WHERE companyId = :companyId ORDER BY sku ASC")
    suspend fun getItemsForCompany(companyId: Long): List<InventoryItemEntity>

    @Query("SELECT * FROM inventory_items WHERE id = :id LIMIT 1")
    suspend fun getItemById(id: Long): InventoryItemEntity?

    @Query("SELECT * FROM inventory_items WHERE companyId = :companyId AND UPPER(sku) = UPPER(:sku) LIMIT 1")
    suspend fun getItemBySku(companyId: Long, sku: String): InventoryItemEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertItem(item: InventoryItemEntity): Long

    @Update
    suspend fun updateItem(item: InventoryItemEntity)

    // Warehouse Stocks
    @Query("SELECT * FROM warehouse_stocks WHERE companyId = :companyId")
    fun observeStocks(companyId: Long): Flow<List<WarehouseStockEntity>>

    @Query("SELECT * FROM warehouse_stocks ORDER BY id ASC")
    suspend fun getAllStocks(): List<WarehouseStockEntity>

    @Query("SELECT * FROM warehouse_stocks WHERE companyId = :companyId")
    suspend fun getStocksForCompany(companyId: Long): List<WarehouseStockEntity>

    @Query("SELECT * FROM warehouse_stocks WHERE warehouseId = :warehouseId AND itemId = :itemId LIMIT 1")
    suspend fun getStock(warehouseId: Long, itemId: Long): WarehouseStockEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStock(stock: WarehouseStockEntity): Long

    // Stock Movements
    @Query("SELECT * FROM stock_movements WHERE companyId = :companyId ORDER BY movementDate DESC, id DESC")
    fun observeMovements(companyId: Long): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements ORDER BY id ASC")
    suspend fun getAllMovements(): List<StockMovementEntity>

    @Query("SELECT * FROM stock_movements WHERE companyId = :companyId ORDER BY movementDate ASC, id ASC")
    suspend fun getMovementsForCompany(companyId: Long): List<StockMovementEntity>

    @Query(
        """
        SELECT COUNT(*) FROM stock_movements
        WHERE companyId = :companyId
          AND referenceType = :referenceType
          AND referenceNumber = :referenceNumber
        """
    )
    suspend fun countMovementsByReference(companyId: Long, referenceType: String, referenceNumber: String): Int

    @Query("UPDATE stock_movements SET journalEntryId = :journalEntryId WHERE id = :movementId")
    suspend fun updateMovementJournalEntryId(movementId: Long, journalEntryId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMovement(movement: StockMovementEntity): Long
}
