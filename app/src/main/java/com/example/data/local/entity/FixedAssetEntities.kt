package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.DepreciationMethod
import com.example.data.local.enums.FixedAssetStatus
import com.example.data.local.enums.SyncStatus
import java.math.BigDecimal
import java.util.UUID

@Entity(
    tableName = "fixed_assets",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(BranchEntity::class, ["id"], ["branchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(CostCenterEntity::class, ["id"], ["costCenterId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(AccountEntity::class, ["id"], ["assetAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["accumDepAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["depExpenseAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(JournalEntryEntity::class, ["id"], ["disposalJournalEntryId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index(value = ["companyId", "assetCode"], unique = true),
        Index(value = ["branchId"]),
        Index(value = ["costCenterId"]),
        Index(value = ["assetAccountId"]),
        Index(value = ["accumDepAccountId"]),
        Index(value = ["depExpenseAccountId"]),
        Index(value = ["disposalJournalEntryId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class FixedAssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long? = null,
    val assetCode: String,
    val nameAr: String,
    val categoryNameAr: String,
    val acquisitionDate: Long,
    val costBase: BigDecimal,
    val salvageValueBase: BigDecimal,
    val usefulLifeMonths: Int,
    val depreciationMethod: DepreciationMethod,
    val annualDecliningRatePercent: BigDecimal = DecimalMath.parseStrict("20.00"),
    val accumulatedDepreciationBase: BigDecimal = DecimalMath.ZERO,
    val assetAccountId: Long,
    val accumDepAccountId: Long,
    val depExpenseAccountId: Long,
    val status: FixedAssetStatus = FixedAssetStatus.ACTIVE,
    val disposalDate: Long? = null,
    val disposalProceedsBase: BigDecimal? = null,
    val disposalJournalEntryId: Long? = null,
    val notes: String? = null,
    val syncUuid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "asset_depreciation_runs",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(FixedAssetEntity::class, ["id"], ["assetId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(JournalEntryEntity::class, ["id"], ["journalEntryId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index(value = ["assetId", "periodKey"], unique = true),
        Index(value = ["companyId"]),
        Index(value = ["journalEntryId"])
    ]
)
data class AssetDepreciationRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val assetId: Long,
    val periodKey: String,
    val runDate: Long,
    val depreciationAmountBase: BigDecimal,
    val accumulatedAfterBase: BigDecimal,
    val journalEntryId: Long? = null,
    val createdByUserId: Long,
    val createdAt: Long = System.currentTimeMillis()
)
