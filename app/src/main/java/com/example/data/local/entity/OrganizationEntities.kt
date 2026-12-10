package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.core.security.SecurityUtils
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.SyncStatus

@Entity(
    tableName = "companies",
    indices = [
        Index(value = ["code"], unique = true),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class CompanyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val taxNumber: String? = null,
    val commercialReg: String? = null,
    val activityType: ActivityType = ActivityType.COMMERCIAL,
    val baseCurrencyCode: String,
    val isActive: Boolean = true,
    val syncUuid: String = SecurityUtils.newUuid(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "branches",
    foreignKeys = [
        ForeignKey(
            entity = CompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["companyId", "code"], unique = true),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class BranchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val address: String? = null,
    val phone: String? = null,
    val isMain: Boolean = false,
    val isActive: Boolean = true,
    val syncUuid: String = SecurityUtils.newUuid(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "cost_centers",
    foreignKeys = [
        ForeignKey(
            entity = CompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CostCenterEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["companyId", "code"], unique = true),
        Index(value = ["parentId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class CostCenterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val parentId: Long? = null,
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val level: Int = 1,
    val isActive: Boolean = true,
    val syncUuid: String = SecurityUtils.newUuid(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)
