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
    val schemaVersion: Int = 2,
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
    val accountMappings: List<AccountMappingDto> = emptyList()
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
    val isActive: Boolean,
    val createdAt: Long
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
