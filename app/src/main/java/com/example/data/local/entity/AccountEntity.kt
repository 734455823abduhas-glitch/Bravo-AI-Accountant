package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.core.security.SecurityUtils
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.NormalBalance
import com.example.data.local.enums.SyncStatus

@Entity(
    tableName = "accounts",
    foreignKeys = [
        ForeignKey(
            entity = CompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["companyId", "code"], unique = true),
        Index(value = ["companyId", "path"]),
        Index(value = ["parentId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val parentId: Long? = null,
    val code: String,
    val path: String,
    val level: Int,
    val nameAr: String,
    val nameEn: String,
    val accountType: AccountType,
    val classification: AccountClassification = AccountClassification.GENERAL,
    val normalBalance: NormalBalance,
    val isPostable: Boolean,
    val currencyCode: String? = null,
    val requireCostCenter: Boolean = false,
    val isSystemAccount: Boolean = false,
    val isActive: Boolean = true,
    val notes: String? = null,
    val syncUuid: String = SecurityUtils.newUuid(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)
