package com.example.ui.viewmodel

import android.graphics.Bitmap
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountMappingEntity
import com.example.data.local.entity.AccountingDocumentEntity
import com.example.data.local.entity.AssetDepreciationRunEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BomWithLines
import com.example.data.local.entity.BranchEntity
import com.example.data.local.entity.CompanyEntity
import com.example.data.local.entity.CompanySettingEntity
import com.example.data.local.entity.CostCenterEntity
import com.example.data.local.entity.CurrencyEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.FinancialVoucherEntity
import com.example.data.local.entity.FiscalPeriodEntity
import com.example.data.local.entity.FiscalYearEntity
import com.example.data.local.entity.FixedAssetEntity
import com.example.data.local.entity.InventoryItemEntity
import com.example.data.local.entity.InvoiceWithLines
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.entity.JournalLineEntity
import com.example.data.local.entity.OpeningBalanceBatchWithLines
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.ProductionOrderEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.TaxEntity
import com.example.data.local.entity.TreasuryAccountEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.WarehouseEntity
import com.example.data.local.entity.WarehouseStockEntity
import com.example.domain.engine.AccountStatementReport
import com.example.domain.engine.AccountTreeNode
import com.example.domain.engine.BalanceSheetReport
import com.example.domain.engine.BranchOrCostCenterPnlRow
import com.example.domain.engine.CashFlowReport
import com.example.domain.engine.DashboardSummary
import com.example.domain.engine.EquityChangesReport
import com.example.domain.engine.FinancialHealthAnalysis
import com.example.domain.engine.FixedAssetsSummaryReport
import com.example.domain.engine.IncomeStatementReport
import com.example.domain.engine.InspectedFileSummary
import com.example.domain.engine.InventoryValuationReport
import com.example.domain.engine.ManufacturingCostSummary
import com.example.domain.engine.MonthlyPnlRow
import com.example.domain.engine.PartyAgingRow
import com.example.domain.engine.SalesAndPurchasesSummary
import com.example.domain.engine.TreasuryStatusRow
import com.example.domain.engine.TrialBalanceReport

enum class ReportKind(val titleAr: String) {
    TRIAL_BALANCE("ميزان المراجعة"),
    INCOME_STATEMENT("قائمة الدخل (الأرباح والخسائر)"),
    BALANCE_SHEET("الميزانية العمومية (المركز المالي)"),
    CASH_FLOW("قائمة التدفقات النقدية"),
    EQUITY_CHANGES("قائمة التغير في حقوق الملكية"),
    MONTHLY_PNL("تحليل الأرباح والخسائر الشهري"),
    SALES_PURCHASES("ملخص المبيعات والمشتريات والمرتجعات"),
    CUSTOMER_AGING("أعمار ديون العملاء (FIFO)"),
    SUPPLIER_AGING("أعمار التزامات الموردين (FIFO)"),
    INVENTORY_VALUATION("جرد وتقييم المخزون والمطابقة"),
    TREASURY_STATUS("أرصدة الصناديق والبنوك والمطابقة"),
    BRANCH_PNL("ربحية الفروع"),
    COST_CENTER_PNL("تحليل مراكز التكلفة"),
    MANUFACTURING("ملخص أوامر التصنيع والتكلفة"),
    FIXED_ASSETS("سجل الأصول الثابتة والإهلاك")
}

data class ComprehensiveReportsBundle(
    val selectedYear: Int = DateUtils.currentYear(),
    val fromDate: Long = DateUtils.startOfYear(DateUtils.currentYear()),
    val toDate: Long = DateUtils.endOfYear(DateUtils.currentYear()),
    val generalLedger: List<AccountStatementReport> = emptyList(),
    val incomeStatement: IncomeStatementReport? = null,
    val balanceSheet: BalanceSheetReport? = null,
    val cashFlow: CashFlowReport? = null,
    val equityChanges: EquityChangesReport? = null,
    val monthlyPnl: List<MonthlyPnlRow> = emptyList(),
    val salesPurchases: SalesAndPurchasesSummary? = null,
    val inventoryValuation: InventoryValuationReport? = null,
    val treasuryStatus: List<TreasuryStatusRow> = emptyList(),
    val branchPnl: List<BranchOrCostCenterPnlRow> = emptyList(),
    val costCenterPnl: List<BranchOrCostCenterPnlRow> = emptyList(),
    val manufacturingSummary: ManufacturingCostSummary? = null,
    val fixedAssetsReport: FixedAssetsSummaryReport? = null,
    val customerAging: List<PartyAgingRow> = emptyList(),
    val supplierAging: List<PartyAgingRow> = emptyList()
)

data class BravoUiState(
    val isLoading: Boolean = true,
    val isSessionUnlocked: Boolean = false,
    val isFirstRunSetupRequired: Boolean = false,
    val requiresPinChange: Boolean = false,
    val companies: List<CompanyEntity> = emptyList(),
    val activeCompany: CompanyEntity? = null,
    val branches: List<BranchEntity> = emptyList(),
    val activeBranch: BranchEntity? = null,
    val costCenters: List<CostCenterEntity> = emptyList(),
    val companySetting: CompanySettingEntity? = null,
    val currencies: List<CurrencyEntity> = emptyList(),
    val exchangeRates: List<ExchangeRateEntity> = emptyList(),
    val fiscalYears: List<FiscalYearEntity> = emptyList(),
    val fiscalPeriods: List<FiscalPeriodEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val accountTree: List<AccountTreeNode> = emptyList(),
    val openingBalanceBatches: List<OpeningBalanceBatchWithLines> = emptyList(),
    val accountMappings: List<AccountMappingEntity> = emptyList(),
    val documents: List<AccountingDocumentEntity> = emptyList(),
    val journalEntries: List<JournalEntryWithLines> = emptyList(),
    val users: List<UserEntity> = emptyList(),
    val activeUser: UserEntity? = null,
    val auditLogs: List<AuditLogEntity> = emptyList(),
    // Phase 3 Operational State
    val parties: List<PartyEntity> = emptyList(),
    val treasuryAccounts: List<TreasuryAccountEntity> = emptyList(),
    val vouchers: List<FinancialVoucherEntity> = emptyList(),
    val warehouses: List<WarehouseEntity> = emptyList(),
    val items: List<InventoryItemEntity> = emptyList(),
    val stocks: List<WarehouseStockEntity> = emptyList(),
    val movements: List<StockMovementEntity> = emptyList(),
    val taxes: List<TaxEntity> = emptyList(),
    val invoices: List<InvoiceWithLines> = emptyList(),
    val boms: List<BomWithLines> = emptyList(),
    val productionOrders: List<ProductionOrderEntity> = emptyList(),
    val fixedAssets: List<FixedAssetEntity> = emptyList(),
    val depreciationRuns: List<AssetDepreciationRunEntity> = emptyList(),
    // KPI & Reporting
    val dashboardSummary: DashboardSummary = DashboardSummary(
        totalAssets = DecimalMath.ZERO,
        totalLiabilities = DecimalMath.ZERO,
        totalEquity = DecimalMath.ZERO,
        totalRevenue = DecimalMath.ZERO,
        totalExpense = DecimalMath.ZERO,
        netIncome = DecimalMath.ZERO,
        postedEntriesCount = 0,
        draftEntriesCount = 0,
        accountsCount = 0,
        isBooksBalanced = true
    ),
    val trialBalance: TrialBalanceReport? = null,
    val reportsBundle: ComprehensiveReportsBundle = ComprehensiveReportsBundle(),
    val accountStatementLines: List<JournalLineEntity> = emptyList(),
    val statementAccount: AccountEntity? = null,
    val detailedAccountStatement: AccountStatementReport? = null,
    // AI & Inspection
    val aiAnalysis: FinancialHealthAnalysis? = null,
    val isAiRunning: Boolean = false,
    val inspectedFile: InspectedFileSummary? = null,
    val inspectedPdfBitmap: Bitmap? = null,
    // Feedback
    val snackbarMessage: String? = null,
    val isErrorSnackbar: Boolean = false
)
