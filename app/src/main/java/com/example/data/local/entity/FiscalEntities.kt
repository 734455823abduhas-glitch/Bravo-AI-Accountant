package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.core.security.SecurityUtils
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.SyncStatus

@Entity(
    tableName = "fiscal_years",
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
data class FiscalYearEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val code: String,
    val nameAr: String,
    val startDate: Long,
    val endDate: Long,
    val status: FiscalStatus = FiscalStatus.OPEN,
    val closedAt: Long? = null,
    val closedByUserId: Long? = null,
    val syncUuid: String = SecurityUtils.newUuid(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "fiscal_periods",
    foreignKeys = [
        ForeignKey(
            entity = FiscalYearEntity::class,
            parentColumns = ["id"],
            childColumns = ["fiscalYearId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["fiscalYearId", "periodNumber"], unique = true),
        Index(value = ["companyId", "startDate", "endDate"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class FiscalPeriodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fiscalYearId: Long,
    val companyId: Long,
    val periodNumber: Int,
    val nameAr: String,
    val startDate: Long,
    val endDate: Long,
    val status: FiscalStatus = FiscalStatus.OPEN,
    val closedAt: Long? = null,
    val closedByUserId: Long? = null,
    val syncUuid: String = SecurityUtils.newUuid(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)
