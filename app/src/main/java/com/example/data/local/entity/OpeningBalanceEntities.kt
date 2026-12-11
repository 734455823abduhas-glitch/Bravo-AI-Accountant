package com.example.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.core.decimal.DecimalMath
import com.example.core.security.SecurityUtils
import com.example.data.local.enums.OpeningBalanceStatus
import com.example.data.local.enums.SyncStatus
import java.math.BigDecimal

@Entity(
    tableName = "opening_balance_batches",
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
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = FiscalYearEntity::class,
            parentColumns = ["id"],
            childColumns = ["fiscalYearId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = JournalEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["linkedJournalEntryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["companyId", "batchNumber"], unique = true),
        Index(value = ["branchId"]),
        Index(value = ["fiscalYearId"]),
        Index(value = ["linkedJournalEntryId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class OpeningBalanceBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val branchId: Long,
    val fiscalYearId: Long,
    val batchNumber: String,
    val asOfDate: Long,
    val description: String,
    val totalDebitBase: BigDecimal = DecimalMath.ZERO,
    val totalCreditBase: BigDecimal = DecimalMath.ZERO,
    val status: OpeningBalanceStatus = OpeningBalanceStatus.DRAFT,
    val linkedJournalEntryId: Long? = null,
    val linkedEntryNumber: String? = null,
    val createdByUserId: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val approvedByUserId: Long? = null,
    val approvedAt: Long? = null,
    val syncUuid: String = SecurityUtils.newUuid(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "opening_balance_lines",
    foreignKeys = [
        ForeignKey(
            entity = OpeningBalanceBatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["batchId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CurrencyEntity::class,
            parentColumns = ["code"],
            childColumns = ["currencyCode"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["batchId"]),
        Index(value = ["accountId"]),
        Index(value = ["currencyCode"])
    ]
)
data class OpeningBalanceLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: Long,
    val lineOrder: Int,
    val accountId: Long,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val debitForeign: BigDecimal,
    val creditForeign: BigDecimal,
    val debitBase: BigDecimal,
    val creditBase: BigDecimal,
    val notes: String = ""
)

data class OpeningBalanceBatchWithLines(
    @Embedded val batch: OpeningBalanceBatchEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "batchId"
    )
    val lines: List<OpeningBalanceLineEntity>
)
