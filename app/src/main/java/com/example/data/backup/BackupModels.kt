package com.example.data.backup

import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonClass
import com.squareup.moshi.ToJson
import java.math.BigDecimal

class BigDecimalJsonAdapter {
    @ToJson fun toJson(value: BigDecimal): String = value.toPlainString()
    @FromJson fun fromJson(value: String): BigDecimal = BigDecimal(value)
}

@JsonClass(generateAdapter = true)
data class BravoBackupEnvelope(
    val format: String = "BRAVO_AI_ACCOUNTANT_BACKUP",
    val schemaVersion: Int = 3,
    val exportedAt: Long,
    val checksumSha256: String,
    val payloadJson: String
)

@JsonClass(generateAdapter = true)
data class BackupPayload(
    val currencies: List<CurrencyDto>,
    val users: List<UserDto>,
    val companies: List<CompanyDto>,
    val branches: List<BranchDto>,
    val costCenters: List<CostCenterDto>,
    val exchangeRates: List<ExchangeRateDto>,
    val fiscalYears: List<FiscalYearDto>,
    val fiscalPeriods: List<FiscalPeriodDto>,
    val accounts: List<AccountDto>,
    val documentSequences: List<DocumentSequenceDto>,
    val documents: List<AccountingDocumentDto>,
    val journalEntries: List<JournalEntryDto>,
    val journalLines: List<JournalLineDto>,
    val auditLogs: List<AuditLogDto>,
    val openingBalanceBatches: List<OpeningBalanceBatchDto> = emptyList(),
    val openingBalanceLines: List<OpeningBalanceLineDto> = emptyList(),
    val accountMappings: List<AccountMappingDto> = emptyList(),
    val companySettings: List<CompanySettingDto> = emptyList(),
    val parties: List<PartyDto> = emptyList(),
    val treasuryAccounts: List<TreasuryAccountDto> = emptyList(),
    val financialVouchers: List<FinancialVoucherDto> = emptyList(),
    val warehouses: List<WarehouseDto> = emptyList(),
    val inventoryItems: List<InventoryItemDto> = emptyList(),
    val warehouseStocks: List<WarehouseStockDto> = emptyList(),
    val stockMovements: List<StockMovementDto> = emptyList(),
    val taxes: List<TaxDto> = emptyList(),
    val invoices: List<InvoiceDto> = emptyList(),
    val invoiceLines: List<InvoiceLineDto> = emptyList(),
    val bomHeaders: List<BomHeaderDto> = emptyList(),
    val bomLines: List<BomLineDto> = emptyList(),
    val productionOrders: List<ProductionOrderDto> = emptyList(),
    val fixedAssets: List<FixedAssetDto> = emptyList(),
    val assetDepreciationRuns: List<AssetDepreciationRunDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CurrencyDto(
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val symbol: String,
    val decimalPlaces: Int,
    val isBase: Boolean,
    val isActive: Boolean,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class UserDto(
    val id: Long,
    val username: String,
    val fullNameAr: String,
    val role: String,
    val pinHash: String,
    val customPermissionsCsv: String? = null,
    val isActive: Boolean,
    val createdAt: Long,
    val pinSalt: String? = null,
    val failedLoginAttempts: Int = 0,
    val lockedUntilEpochMs: Long = 0L,
    val mustChangePin: Boolean = false
)

@JsonClass(generateAdapter = true)
data class CompanyDto(
    val id: Long,
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val taxNumber: String?,
    val commercialReg: String?,
    val activityType: String,
    val baseCurrencyCode: String,
    val isActive: Boolean,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class BranchDto(
    val id: Long,
    val companyId: Long,
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val address: String?,
    val phone: String?,
    val isMain: Boolean,
    val isActive: Boolean,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class CostCenterDto(
    val id: Long,
    val companyId: Long,
    val parentId: Long?,
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val level: Int,
    val isActive: Boolean,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class ExchangeRateDto(
    val id: Long,
    val companyId: Long,
    val fromCurrencyCode: String,
    val toCurrencyCode: String,
    val rate: BigDecimal,
    val effectiveDate: Long,
    val createdByUserId: Long?,
    val notes: String?,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class FiscalYearDto(
    val id: Long,
    val companyId: Long,
    val code: String,
    val nameAr: String,
    val startDate: Long,
    val endDate: Long,
    val status: String,
    val closedAt: Long?,
    val closedByUserId: Long?,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class FiscalPeriodDto(
    val id: Long,
    val fiscalYearId: Long,
    val companyId: Long,
    val periodNumber: Int,
    val nameAr: String,
    val startDate: Long,
    val endDate: Long,
    val status: String,
    val closedAt: Long?,
    val closedByUserId: Long?,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class AccountDto(
    val id: Long,
    val companyId: Long,
    val parentId: Long?,
    val code: String,
    val path: String,
    val level: Int,
    val nameAr: String,
    val nameEn: String,
    val accountType: String,
    val classification: String = "GENERAL",
    val normalBalance: String,
    val isPostable: Boolean,
    val currencyCode: String?,
    val requireCostCenter: Boolean,
    val isSystemAccount: Boolean,
    val isActive: Boolean,
    val notes: String? = null,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class DocumentSequenceDto(
    val id: Long,
    val companyId: Long,
    val documentType: String,
    val yearCode: String,
    val lastNumber: Long
)

@JsonClass(generateAdapter = true)
data class AccountingDocumentDto(
    val id: Long,
    val companyId: Long,
    val branchId: Long,
    val documentType: String,
    val documentNumber: String,
    val documentDate: Long,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val totalAmount: BigDecimal,
    val status: String,
    val journalEntryId: Long?,
    val referenceNo: String?,
    val description: String,
    val createdByUserId: Long,
    val createdAt: Long,
    val postedByUserId: Long?,
    val postedAt: Long?,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class JournalEntryDto(
    val id: Long,
    val companyId: Long,
    val branchId: Long,
    val fiscalYearId: Long,
    val fiscalPeriodId: Long,
    val documentId: Long?,
    val entryNumber: String,
    val entryDate: Long,
    val entryType: String,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val totalDebitBase: BigDecimal,
    val totalCreditBase: BigDecimal,
    val description: String,
    val status: String,
    val reversedEntryId: Long?,
    val reversedByEntryId: Long?,
    val createdByUserId: Long,
    val createdAt: Long,
    val postedByUserId: Long?,
    val postedAt: Long?,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class JournalLineDto(
    val id: Long,
    val journalEntryId: Long,
    val lineOrder: Int,
    val accountId: Long,
    val costCenterId: Long?,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val debitForeign: BigDecimal,
    val creditForeign: BigDecimal,
    val debitBase: BigDecimal,
    val creditBase: BigDecimal,
    val description: String
)

@JsonClass(generateAdapter = true)
data class AuditLogDto(
    val id: Long,
    val companyId: Long?,
    val userId: Long,
    val username: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val summaryAr: String,
    val oldValuesJson: String?,
    val newValuesJson: String?,
    val createdAt: Long
)

@JsonClass(generateAdapter = true)
data class OpeningBalanceBatchDto(
    val id: Long,
    val companyId: Long,
    val branchId: Long,
    val fiscalYearId: Long,
    val batchNumber: String,
    val asOfDate: Long,
    val description: String,
    val totalDebitBase: BigDecimal,
    val totalCreditBase: BigDecimal,
    val status: String,
    val linkedJournalEntryId: Long?,
    val linkedEntryNumber: String?,
    val createdByUserId: Long,
    val createdAt: Long,
    val approvedByUserId: Long?,
    val approvedAt: Long?,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class OpeningBalanceLineDto(
    val id: Long,
    val batchId: Long,
    val lineOrder: Int,
    val accountId: Long,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val debitForeign: BigDecimal,
    val creditForeign: BigDecimal,
    val debitBase: BigDecimal,
    val creditBase: BigDecimal,
    val notes: String
)

@JsonClass(generateAdapter = true)
data class AccountMappingDto(
    val id: Long,
    val companyId: Long,
    val branchId: Long?,
    val entityType: String,
    val linkRole: String,
    val referenceCode: String,
    val referenceNameAr: String,
    val accountId: Long,
    val currencyCode: String?,
    val isDefault: Boolean,
    val isActive: Boolean,
    val notes: String?,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class CompanySettingDto(
    val companyId: Long,
    val allowNegativeStock: Boolean,
    val enforceCreditLimit: Boolean,
    val defaultVatPercent: BigDecimal,
    val aiCloudEndpointHint: String,
    val aiCloudEnabled: Boolean,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class PartyDto(
    val id: Long,
    val companyId: Long,
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val partyType: String,
    val phone: String?,
    val taxNumber: String?,
    val creditLimit: BigDecimal,
    val paymentTermsDays: Int,
    val receivableAccountId: Long?,
    val payableAccountId: Long?,
    val isActive: Boolean,
    val notes: String?,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class TreasuryAccountDto(
    val id: Long,
    val companyId: Long,
    val branchId: Long,
    val code: String,
    val nameAr: String,
    val treasuryType: String,
    val glAccountId: Long,
    val currencyCode: String,
    val bankAccountNo: String?,
    val iban: String?,
    val isActive: Boolean,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class FinancialVoucherDto(
    val id: Long,
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long?,
    val voucherNumber: String,
    val voucherType: String,
    val voucherDate: Long,
    val treasuryAccountId: Long,
    val targetTreasuryAccountId: Long?,
    val partyId: Long?,
    val counterAccountId: Long?,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val amountForeign: BigDecimal,
    val amountBase: BigDecimal,
    val description: String,
    val referenceNo: String?,
    val status: String,
    val journalEntryId: Long?,
    val isBankReconciled: Boolean,
    val reconciledAt: Long?,
    val reconciledByUserId: Long?,
    val createdByUserId: Long,
    val createdAt: Long,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class WarehouseDto(
    val id: Long,
    val companyId: Long,
    val branchId: Long,
    val code: String,
    val nameAr: String,
    val inventoryAccountId: Long,
    val cogsAccountId: Long,
    val isDefault: Boolean,
    val isActive: Boolean,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class InventoryItemDto(
    val id: Long,
    val companyId: Long,
    val sku: String,
    val nameAr: String,
    val nameEn: String,
    val itemType: String,
    val baseUnit: String,
    val altUnit: String?,
    val altUnitFactor: BigDecimal,
    val salePriceBase: BigDecimal,
    val standardCostBase: BigDecimal,
    val reorderLevel: BigDecimal,
    val defaultTaxId: Long?,
    val isActive: Boolean,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class WarehouseStockDto(
    val id: Long,
    val companyId: Long,
    val warehouseId: Long,
    val itemId: Long,
    val quantityOnHand: BigDecimal,
    val weightedAvgCostBase: BigDecimal,
    val totalValueBase: BigDecimal,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class StockMovementDto(
    val id: Long,
    val companyId: Long,
    val branchId: Long,
    val warehouseId: Long,
    val itemId: Long,
    val movementType: String,
    val movementDate: Long,
    val referenceType: String,
    val referenceNumber: String,
    val referenceId: Long?,
    val quantityDelta: BigDecimal,
    val unitCostBase: BigDecimal,
    val totalCostBase: BigDecimal,
    val balanceAfterQty: BigDecimal,
    val journalEntryId: Long?,
    val notes: String,
    val createdByUserId: Long,
    val createdAt: Long
)

@JsonClass(generateAdapter = true)
data class TaxDto(
    val id: Long,
    val companyId: Long,
    val code: String,
    val nameAr: String,
    val ratePercent: BigDecimal,
    val outputAccountId: Long?,
    val inputAccountId: Long?,
    val isDefault: Boolean,
    val isActive: Boolean,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class InvoiceDto(
    val id: Long,
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long?,
    val invoiceType: String,
    val paymentMethod: String,
    val invoiceNumber: String,
    val invoiceDate: Long,
    val dueDate: Long,
    val partyId: Long?,
    val warehouseId: Long,
    val treasuryAccountId: Long?,
    val currencyCode: String,
    val exchangeRate: BigDecimal,
    val subtotalForeign: BigDecimal,
    val discountForeign: BigDecimal,
    val taxForeign: BigDecimal,
    val totalForeign: BigDecimal,
    val totalBase: BigDecimal,
    val totalCostBase: BigDecimal,
    val paidAmountBase: BigDecimal,
    val status: String,
    val journalEntryId: Long?,
    val originalInvoiceId: Long?,
    val notes: String,
    val createdByUserId: Long,
    val createdAt: Long,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class InvoiceLineDto(
    val id: Long,
    val invoiceId: Long,
    val lineOrder: Int,
    val itemId: Long,
    val unitName: String,
    val unitFactor: BigDecimal,
    val quantity: BigDecimal,
    val baseQuantity: BigDecimal,
    val unitPriceForeign: BigDecimal,
    val discountPercent: BigDecimal,
    val taxId: Long?,
    val taxRatePercent: BigDecimal,
    val lineSubtotalForeign: BigDecimal,
    val lineDiscountForeign: BigDecimal,
    val lineTaxForeign: BigDecimal,
    val lineTotalForeign: BigDecimal,
    val unitCostBase: BigDecimal,
    val lineCostBase: BigDecimal
)

@JsonClass(generateAdapter = true)
data class BomHeaderDto(
    val id: Long,
    val companyId: Long,
    val code: String,
    val finishedItemId: Long,
    val nameAr: String,
    val standardBatchQty: BigDecimal,
    val standardOverheadBase: BigDecimal,
    val isActive: Boolean,
    val notes: String?,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class BomLineDto(
    val id: Long,
    val bomId: Long,
    val rawItemId: Long,
    val quantityPerBatch: BigDecimal,
    val scrapAllowancePercent: BigDecimal
)

@JsonClass(generateAdapter = true)
data class ProductionOrderDto(
    val id: Long,
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long?,
    val orderNumber: String,
    val bomId: Long,
    val finishedItemId: Long,
    val rawWarehouseId: Long,
    val finishedWarehouseId: Long,
    val wipAccountId: Long,
    val overheadAccountId: Long,
    val orderDate: Long,
    val plannedQty: BigDecimal,
    val actualGoodQty: BigDecimal,
    val scrapQty: BigDecimal,
    val materialCostBase: BigDecimal,
    val overheadCostBase: BigDecimal,
    val totalCostBase: BigDecimal,
    val unitCostBase: BigDecimal,
    val status: String,
    val issueJournalEntryId: Long?,
    val completionJournalEntryId: Long?,
    val notes: String,
    val createdByUserId: Long,
    val createdAt: Long,
    val completedAt: Long?,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class FixedAssetDto(
    val id: Long,
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long?,
    val assetCode: String,
    val nameAr: String,
    val categoryNameAr: String,
    val acquisitionDate: Long,
    val costBase: BigDecimal,
    val salvageValueBase: BigDecimal,
    val usefulLifeMonths: Int,
    val depreciationMethod: String,
    val annualDecliningRatePercent: BigDecimal,
    val accumulatedDepreciationBase: BigDecimal,
    val assetAccountId: Long,
    val accumDepAccountId: Long,
    val depExpenseAccountId: Long,
    val status: String,
    val disposalDate: Long?,
    val disposalProceedsBase: BigDecimal?,
    val disposalJournalEntryId: Long?,
    val notes: String?,
    val syncUuid: String,
    val updatedAt: Long,
    val syncStatus: String
)

@JsonClass(generateAdapter = true)
data class AssetDepreciationRunDto(
    val id: Long,
    val companyId: Long,
    val assetId: Long,
    val periodKey: String,
    val runDate: Long,
    val depreciationAmountBase: BigDecimal,
    val accumulatedAfterBase: BigDecimal,
    val journalEntryId: Long?,
    val createdByUserId: Long,
    val createdAt: Long
)
