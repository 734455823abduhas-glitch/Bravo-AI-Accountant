package com.example.domain.engine

import com.example.data.local.entity.AccountEntity
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryType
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
    val isPostable: Boolean,
    val currencyCode: String? = null,
    val requireCostCenter: Boolean = false,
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
