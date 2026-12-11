package com.example.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.ProductionStatus
import com.example.data.local.enums.SyncStatus
import java.math.BigDecimal
import java.util.UUID

@Entity(
    tableName = "bom_headers",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(InventoryItemEntity::class, ["id"], ["finishedItemId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["companyId", "code"], unique = true),
        Index(value = ["finishedItemId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class BomHeaderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val code: String,
    val finishedItemId: Long,
    val nameAr: String,
    val standardBatchQty: BigDecimal = DecimalMath.scaleAmount(BigDecimal.ONE),
    val standardOverheadBase: BigDecimal = DecimalMath.ZERO,
    val isActive: Boolean = true,
    val notes: String? = null,
    val syncUuid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "bom_lines",
    foreignKeys = [
        ForeignKey(BomHeaderEntity::class, ["id"], ["bomId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(InventoryItemEntity::class, ["id"], ["rawItemId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["bomId"]),
        Index(value = ["rawItemId"])
    ]
)
data class BomLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bomId: Long,
    val rawItemId: Long,
    val quantityPerBatch: BigDecimal,
    val scrapAllowancePercent: BigDecimal = DecimalMath.ZERO
)

data class BomWithLines(
    @Embedded val header: BomHeaderEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "bomId"
    )
    val lines: List<BomLineEntity>
)

@Entity(
    tableName = "production_orders",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(BranchEntity::class, ["id"], ["branchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(CostCenterEntity::class, ["id"], ["costCenterId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(BomHeaderEntity::class, ["id"], ["bomId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(InventoryItemEntity::class, ["id"], ["finishedItemId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(WarehouseEntity::class, ["id"], ["rawWarehouseId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(WarehouseEntity::class, ["id"], ["finishedWarehouseId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["wipAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["overheadAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(JournalEntryEntity::class, ["id"], ["issueJournalEntryId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(JournalEntryEntity::class, ["id"], ["completionJournalEntryId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index(value = ["companyId", "orderNumber"], unique = true),
        Index(value = ["branchId"]),
        Index(value = ["costCenterId"]),
        Index(value = ["bomId"]),
        Index(value = ["finishedItemId"]),
        Index(value = ["rawWarehouseId"]),
        Index(value = ["finishedWarehouseId"]),
        Index(value = ["wipAccountId"]),
        Index(value = ["overheadAccountId"]),
        Index(value = ["issueJournalEntryId"]),
        Index(value = ["completionJournalEntryId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class ProductionOrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long? = null,
    val orderNumber: String,
    val bomId: Long,
    val finishedItemId: Long,
    val rawWarehouseId: Long,
    val finishedWarehouseId: Long,
    val wipAccountId: Long,
    val overheadAccountId: Long,
    val orderDate: Long,
    val plannedQty: BigDecimal,
    val actualGoodQty: BigDecimal = DecimalMath.ZERO,
    val scrapQty: BigDecimal = DecimalMath.ZERO,
    val materialCostBase: BigDecimal = DecimalMath.ZERO,
    val overheadCostBase: BigDecimal = DecimalMath.ZERO,
    val totalCostBase: BigDecimal = DecimalMath.ZERO,
    val unitCostBase: BigDecimal = DecimalMath.ZERO,
    val status: ProductionStatus = ProductionStatus.DRAFT,
    val issueJournalEntryId: Long? = null,
    val completionJournalEntryId: Long? = null,
    val notes: String = "",
    val createdByUserId: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val syncUuid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)
