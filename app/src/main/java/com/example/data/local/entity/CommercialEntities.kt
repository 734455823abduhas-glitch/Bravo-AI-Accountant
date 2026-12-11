package com.example.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.DocumentStatus
import com.example.data.local.enums.InvoiceType
import com.example.data.local.enums.PaymentMethod
import com.example.data.local.enums.SyncStatus
import java.math.BigDecimal
import java.util.UUID

@Entity(
    tableName = "taxes",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["outputAccountId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(AccountEntity::class, ["id"], ["inputAccountId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index(value = ["companyId", "code"], unique = true),
        Index(value = ["outputAccountId"]),
        Index(value = ["inputAccountId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class TaxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val code: String,
    val nameAr: String,
    val ratePercent: BigDecimal,
    val outputAccountId: Long? = null,
    val inputAccountId: Long? = null,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val syncUuid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "invoices",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(BranchEntity::class, ["id"], ["branchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(CostCenterEntity::class, ["id"], ["costCenterId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(PartyEntity::class, ["id"], ["partyId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(WarehouseEntity::class, ["id"], ["warehouseId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(TreasuryAccountEntity::class, ["id"], ["treasuryAccountId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(CurrencyEntity::class, ["code"], ["currencyCode"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(JournalEntryEntity::class, ["id"], ["journalEntryId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index(value = ["companyId", "invoiceNumber"], unique = true),
        Index(value = ["branchId"]),
        Index(value = ["costCenterId"]),
        Index(value = ["partyId"]),
        Index(value = ["warehouseId"]),
        Index(value = ["treasuryAccountId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["journalEntryId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class InvoiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long? = null,
    val invoiceType: InvoiceType,
    val paymentMethod: PaymentMethod,
    val invoiceNumber: String,
    val invoiceDate: Long,
    val dueDate: Long,
    val partyId: Long? = null,
    val warehouseId: Long,
    val treasuryAccountId: Long? = null,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val subtotalForeign: BigDecimal,
    val discountForeign: BigDecimal,
    val taxForeign: BigDecimal,
    val totalForeign: BigDecimal,
    val totalBase: BigDecimal,
    val totalCostBase: BigDecimal = DecimalMath.ZERO,
    val paidAmountBase: BigDecimal = DecimalMath.ZERO,
    val status: DocumentStatus = DocumentStatus.POSTED,
    val journalEntryId: Long? = null,
    val originalInvoiceId: Long? = null,
    val notes: String = "",
    val createdByUserId: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val syncUuid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "invoice_lines",
    foreignKeys = [
        ForeignKey(InvoiceEntity::class, ["id"], ["invoiceId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(InventoryItemEntity::class, ["id"], ["itemId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["invoiceId"]),
        Index(value = ["itemId"])
    ]
)
data class InvoiceLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceId: Long,
    val lineOrder: Int,
    val itemId: Long,
    val unitName: String,
    val unitFactor: BigDecimal,
    val quantity: BigDecimal,
    val baseQuantity: BigDecimal,
    val unitPriceForeign: BigDecimal,
    val discountPercent: BigDecimal,
    val taxId: Long? = null,
    val taxRatePercent: BigDecimal,
    val lineSubtotalForeign: BigDecimal,
    val lineDiscountForeign: BigDecimal,
    val lineTaxForeign: BigDecimal,
    val lineTotalForeign: BigDecimal,
    val unitCostBase: BigDecimal = DecimalMath.ZERO,
    val lineCostBase: BigDecimal = DecimalMath.ZERO
)

data class InvoiceWithLines(
    @Embedded val invoice: InvoiceEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "invoiceId"
    )
    val lines: List<InvoiceLineEntity>
)
