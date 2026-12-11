package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.core.decimal.DecimalMath
import com.example.data.local.enums.DocumentStatus
import com.example.data.local.enums.PartyType
import com.example.data.local.enums.SyncStatus
import com.example.data.local.enums.TreasuryType
import com.example.data.local.enums.VoucherType
import java.math.BigDecimal
import java.util.UUID

@Entity(
    tableName = "parties",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["receivableAccountId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(AccountEntity::class, ["id"], ["payableAccountId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index(value = ["companyId", "code"], unique = true),
        Index(value = ["receivableAccountId"]),
        Index(value = ["payableAccountId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class PartyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val partyType: PartyType,
    val phone: String? = null,
    val taxNumber: String? = null,
    val creditLimit: BigDecimal = DecimalMath.ZERO,
    val paymentTermsDays: Int = 30,
    val receivableAccountId: Long? = null,
    val payableAccountId: Long? = null,
    val isActive: Boolean = true,
    val notes: String? = null,
    val syncUuid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "treasury_accounts",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(BranchEntity::class, ["id"], ["branchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(AccountEntity::class, ["id"], ["glAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(CurrencyEntity::class, ["code"], ["currencyCode"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["companyId", "code"], unique = true),
        Index(value = ["branchId"]),
        Index(value = ["glAccountId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class TreasuryAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val branchId: Long,
    val code: String,
    val nameAr: String,
    val treasuryType: TreasuryType,
    val glAccountId: Long,
    val currencyCode: String,
    val bankAccountNo: String? = null,
    val iban: String? = null,
    val isActive: Boolean = true,
    val syncUuid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)

@Entity(
    tableName = "financial_vouchers",
    foreignKeys = [
        ForeignKey(CompanyEntity::class, ["id"], ["companyId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(BranchEntity::class, ["id"], ["branchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(CostCenterEntity::class, ["id"], ["costCenterId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(TreasuryAccountEntity::class, ["id"], ["treasuryAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(TreasuryAccountEntity::class, ["id"], ["targetTreasuryAccountId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(PartyEntity::class, ["id"], ["partyId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(AccountEntity::class, ["id"], ["counterAccountId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(CurrencyEntity::class, ["code"], ["currencyCode"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(JournalEntryEntity::class, ["id"], ["journalEntryId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index(value = ["companyId", "voucherNumber"], unique = true),
        Index(value = ["branchId"]),
        Index(value = ["costCenterId"]),
        Index(value = ["treasuryAccountId"]),
        Index(value = ["targetTreasuryAccountId"]),
        Index(value = ["partyId"]),
        Index(value = ["counterAccountId"]),
        Index(value = ["currencyCode"]),
        Index(value = ["journalEntryId"]),
        Index(value = ["syncUuid"], unique = true)
    ]
)
data class FinancialVoucherEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long? = null,
    val voucherNumber: String,
    val voucherType: VoucherType,
    val voucherDate: Long,
    val treasuryAccountId: Long,
    val targetTreasuryAccountId: Long? = null,
    val partyId: Long? = null,
    val counterAccountId: Long? = null,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val amountForeign: BigDecimal,
    val amountBase: BigDecimal,
    val description: String,
    val referenceNo: String? = null,
    val status: DocumentStatus = DocumentStatus.POSTED,
    val journalEntryId: Long? = null,
    val isBankReconciled: Boolean = false,
    val reconciledAt: Long? = null,
    val reconciledByUserId: Long? = null,
    val createdByUserId: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val syncUuid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
)
