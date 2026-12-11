package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.ItemType
import com.example.data.local.enums.StockMovementType
import com.example.data.local.enums.SyncStatus
import java.math.BigDecimal
import java.util.UUID

@Entity(
    tableName = "company_settings",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.CASCADE)
    ]
)
data class CompanySettingEntity(
    @PrimaryKey val companyId: Long,
    val allowNegativeStock: Boolean = false,
    val enforceCreditLimit: Boolean = true,
    val defaultVatPercent: BigDecimal = DecimalMath.parseStrict("15.00"),
    val aiCloudEndpointHint: String = "يدعم الربط المستقبلي مع Firebase AI Logic أو Gemini API عبر Secrets مع اتصال إنترنت.",
    val aiCloudEnabled: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "warehouses",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(BranchEntity::class, ["id"], ["branchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["inventoryAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["cogsAccountId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["companyId", "code"], unique = true),
        Index(value = ["branchId"]),
        Index(value = ["inventoryAccountId"]),
        Index(value = ["cogsAccountId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class WarehouseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val branchId: Long,
    val code: String,
    val nameAr: String,
    val inventoryAccountId: Long,
    val cogsAccountId: Long,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val syncUuid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "inventory_items",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["companyId", "sku"], unique = true),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class InventoryItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val sku: String,
    val nameAr: String,
    val nameEn: String,
    val itemType: ItemType,
    val baseUnit: String,
    val altUnit: String? = null,
    val altUnitFactor: BigDecimal = DecimalMath.scaleAmount(BigDecimal.ONE),
    val salePriceBase: BigDecimal = DecimalMath.ZERO,
    val standardCostBase: BigDecimal = DecimalMath.ZERO,
    val reorderLevel: BigDecimal = DecimalMath.ZERO,
    val defaultTaxId: Long? = null,
    val isActive: Boolean = true,
    val syncUuid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "warehouse_stocks",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(WarehouseEntity::class, ["id"], ["warehouseId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(InventoryItemEntity::class, ["id"], ["itemId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["warehouseId", "itemId"], unique = true),
        Index(value = ["companyId"]),
        Index(value = ["itemId"])
    ]
)
data class WarehouseStockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val warehouseId: Long,
    val itemId: Long,
    val quantityOnHand: BigDecimal = DecimalMath.ZERO,
    val weightedAvgCostBase: BigDecimal = DecimalMath.ZERO,
    val totalValueBase: BigDecimal = DecimalMath.ZERO,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "stock_movements",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(BranchEntity::class, ["id"], ["branchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(WarehouseEntity::class, ["id"], ["warehouseId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(InventoryItemEntity::class, ["id"], ["itemId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(JournalEntryEntity::class, ["id"], ["journalEntryId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index(value = ["companyId", "movementDate"]),
        Index(value = ["branchId"]),
        Index(value = ["warehouseId"]),
        Index(value = ["itemId"]),
        Index(value = ["journalEntryId"])
    ]
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val branchId: Long,
    val warehouseId: Long,
    val itemId: Long,
    val movementType: StockMovementType,
    val movementDate: Long,
    val referenceType: String,
    val referenceNumber: String,
    val referenceId: Long? = null,
    val quantityDelta: BigDecimal,
    val unitCostBase: BigDecimal,
    val totalCostBase: BigDecimal,
    val balanceAfterQty: BigDecimal,
    val journalEntryId: Long? = null,
    val notes: String = "",
    val createdByUserId: Long,
    val createdAt: Long = System.currentTimeMillis()
)
