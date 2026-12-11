package com.example.domain.engine

import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.FiscalYearEntity
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.entity.OpeningBalanceBatchWithLines
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.LinkEntityType
import com.example.data.local.enums.LinkRole
import com.example.data.local.enums.NormalBalance
import java.math.BigDecimal

data class JournalLineInput(
    val accountId: Long,
    val costCenterId: Long? = null,
    val currencyCode: String,
    val exchangeRate: BigDecimal? = null,
    val debitForeign: BigDecimal,
    val creditForeign: BigDecimal,
    val description: String = ""
)

data class CreateJournalCommand(
    val companyId: Long,
    val branchId: Long,
    val entryDate: Long,
    val entryType: EntryType = EntryType.STANDARD,
    val documentType: DocumentType = DocumentType.JOURNAL_VOUCHER,
    val currencyCode: String,
    val exchangeRate: BigDecimal? = null,
    val referenceNo: String? = null,
    val description: String,
    val lines: List<JournalLineInput>,
    val userId: Long,
    val postImmediately: Boolean = false
)

data class CreateAccountCommand(
    val companyId: Long,
    val parentId: Long?,
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val accountType: AccountType,
    val classification: AccountClassification = AccountClassification.GENERAL,
    val normalBalance: NormalBalance? = null,
    val isPostable: Boolean,
    val currencyCode: String? = null,
    val requireCostCenter: Boolean = false,
    val notes: String? = null,
    val userId: Long
)

data class UpdateAccountCommand(
    val accountId: Long,
    val companyId: Long,
    val parentId: Long?,
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val accountType: AccountType,
    val classification: AccountClassification,
    val normalBalance: NormalBalance,
    val isPostable: Boolean,
    val currencyCode: String?,
    val requireCostCenter: Boolean,
    val isActive: Boolean,
    val notes: String?,
    val userId: Long
)

data class CoaExcelImportResult(
    val insertedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int,
    val errors: List<String> = emptyList()
)

data class OpeningBalanceLineInput(
    val accountId: Long,
    val currencyCode: String,
    val exchangeRate: BigDecimal? = null,
    val debitForeign: BigDecimal,
    val creditForeign: BigDecimal,
    val notes: String = ""
)

data class SaveOpeningBalanceCommand(
    val batchId: Long? = null,
    val companyId: Long,
    val branchId: Long,
    val fiscalYearId: Long,
    val asOfDate: Long,
    val description: String,
    val lines: List<OpeningBalanceLineInput>,
    val userId: Long
)

data class UpsertAccountMappingCommand(
    val mappingId: Long? = null,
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
    val userId: Long
)

data class AccountTreeNode(
    val account: AccountEntity,
    val balanceBase: BigDecimal,
    val totalDebitBase: BigDecimal,
    val totalCreditBase: BigDecimal,
    val hasChildren: Boolean
)

data class TrialBalanceRow(
    val account: AccountEntity,
    val openingDebit: BigDecimal,
    val openingCredit: BigDecimal,
    val periodDebit: BigDecimal,
    val periodCredit: BigDecimal,
    val closingDebit: BigDecimal,
    val closingCredit: BigDecimal
)

data class TrialBalanceReport(
    val companyId: Long,
    val baseCurrencyCode: String,
    val fromDate: Long,
    val toDate: Long,
    val rows: List<TrialBalanceRow>,
    val totalOpeningDebit: BigDecimal,
    val totalOpeningCredit: BigDecimal,
    val totalPeriodDebit: BigDecimal,
    val totalPeriodCredit: BigDecimal,
    val totalClosingDebit: BigDecimal,
    val totalClosingCredit: BigDecimal,
    val isBalanced: Boolean
)

data class DashboardSummary(
    val totalAssets: BigDecimal,
    val totalLiabilities: BigDecimal,
    val totalEquity: BigDecimal,
    val totalRevenue: BigDecimal,
    val totalExpense: BigDecimal,
    val netIncome: BigDecimal,
    val postedEntriesCount: Int,
    val draftEntriesCount: Int,
    val accountsCount: Int,
    val isBooksBalanced: Boolean
)

data class FxRevaluationResult(
    val accountId: Long,
    val previousBaseValuation: BigDecimal,
    val newBaseValuation: BigDecimal,
    val differenceBase: BigDecimal,
    val isGain: Boolean,
    val journalEntry: JournalEntryWithLines?
)

data class FiscalYearClosingResult(
    val closedYear: FiscalYearEntity,
    val nextYear: FiscalYearEntity,
    val closingEntry: JournalEntryWithLines?,
    val openingBatch: OpeningBalanceBatchWithLines?,
    val netIncomeBase: BigDecimal
)
