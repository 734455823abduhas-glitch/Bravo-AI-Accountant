package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.core.security.SecurityUtils
import com.example.data.local.enums.SyncStatus
import java.math.BigDecimal

@Entity(
    tableName = "currencies"
)
data class CurrencyEntity(
    @PrimaryKey val code: String,
    val nameAr: String,
    val nameEn: String,
    val symbol: String,
    val decimalPlaces: Int = 2,
    val isBase: Boolean = false,
    val isActive: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "exchange_rates",
    foreignKeys = [
        ForeignKey(
            entity = CompanyEntity::class,
            parentColumns = ["id"],
            childColumns = ["companyId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["fromCurrencyCode"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["toCurrencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["companyId", "fromCurrencyCode", "toCurrencyCode", "effectiveDate"]),
        Index(value = ["fromCurrencyCode"]),
        Index(value = ["toCurrencyCode"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class ExchangeRateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val fromCurrencyCode: String,
    val toCurrencyCode: String,
    val rate: BigDecimal,
    val effectiveDate: Long,
    val createdByUserId: Long? = null,
    val notes: String? = null,
    val syncUuid: String = SecurityUtils.newUuid(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)
