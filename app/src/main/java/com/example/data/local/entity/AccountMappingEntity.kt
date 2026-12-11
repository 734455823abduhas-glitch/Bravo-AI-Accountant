package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.core.security.SecurityUtils
import com.example.data.local.enums.LinkEntityType
import com.example.data.local.enums.LinkRole
import com.example.data.local.enums.SyncStatus

@Entity(
    tableName = "account_mappings",
    foreignKeys = [
        ForeignKey(
            entity = CompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = BranchEntity::class,
            parentColumns = ["id"],
            childColumns = ["branchId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["companyId", "entityType", "referenceCode", "linkRole"], unique = true),
        Index(value = ["branchId"]),
        Index(value = ["accountId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class AccountMappingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val branchId: Long? = null,
    val entityType: LinkEntityType,
    val linkRole: LinkRole = LinkRole.PRIMARY_CONTROL,
    val referenceCode: String,
    val referenceNameAr: String,
    val accountId: Long,
    val currencyCode: String? = null,
    val isDefault: Boolean = true,
    val isActive: Boolean = true,
    val notes: String? = null,
    val syncUuid: String = SecurityUtils.newUuid(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)
