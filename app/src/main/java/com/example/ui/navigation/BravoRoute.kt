package com.example.ui.navigation

import com.example.ui.viewmodel.ReportKind

/**
 * Navigation routes for Bravo AI Accountant.
 * Root hubs represent the primary bottom-navigation / rail tabs;
 * every major module, creation/edit form, and record detail view
 * opens as an independent full-screen route on the backstack.
 */
sealed interface BravoRoute {
    // Root Navigation Hubs (show bottom bar on phone / nav rail on tablet)
    data object DashboardHub : BravoRoute
    data object OperationsHub : BravoRoute
    data object SupplyHub : BravoRoute
    data object AccountingHub : BravoRoute
    data object ReportsHub : BravoRoute

    // 1. Chart of Accounts (شجرة الحسابات)
    data object ChartOfAccounts : BravoRoute
    data class AccountForm(val editingAccountId: Long? = null, val initialParentId: Long? = null) : BravoRoute
    data class AccountDetail(val accountId: Long) : BravoRoute
    data object CoaExcelImport : BravoRoute
    data object OpeningBalances : BravoRoute
    data class OpeningBalanceComposer(val editingBatchId: Long? = null) : BravoRoute
    data object AccountLinking : BravoRoute
    data class AccountMappingForm(val editingMappingId: Long? = null, val defaultTypeOrdinal: Int = 0) : BravoRoute

    // 2. Journal Entries (القيود اليومية)
    data object Journals : BravoRoute
    data object JournalComposer : BravoRoute
    data class JournalDetail(val entryId: Long) : BravoRoute
    data object FxRevaluation : BravoRoute

    // 3. Receipt & Payment Vouchers (سندات القبض والصرف)
    data object Vouchers : BravoRoute
    data object VoucherComposer : BravoRoute
    data class VoucherDetail(val voucherId: Long) : BravoRoute

    // 4. Sales & Purchase Invoices (فواتير البيع والشراء)
    data object Invoices : BravoRoute
    data object InvoiceComposer : BravoRoute
    data class InvoiceDetail(val invoiceId: Long) : BravoRoute
    data object Taxes : BravoRoute
    data object TaxForm : BravoRoute

    // 5. Customers & Suppliers (العملاء والموردين)
    data object Parties : BravoRoute
    data object PartyForm : BravoRoute
    data class PartyDetail(val partyId: Long) : BravoRoute

    // 6. Inventory & Warehouses (المخزون والمستودعات)
    data object InventoryAndWarehouses : BravoRoute
    data object WarehouseForm : BravoRoute
    data object InventoryItemForm : BravoRoute
    data object StockTransfer : BravoRoute
    data object StockAdjustment : BravoRoute
    data class ItemDetail(val itemId: Long) : BravoRoute

    // 7. Treasury & Banks (الخزينة والبنوك)
    data object TreasuryAndBanks : BravoRoute
    data object TreasuryForm : BravoRoute
    data class TreasuryDetail(val treasuryId: Long) : BravoRoute

    // 8. Manufacturing & Production (التصنيع والإنتاج)
    data object Manufacturing : BravoRoute
    data object BomForm : BravoRoute
    data object ProductionOrderForm : BravoRoute
    data class CompleteProductionForm(val orderId: Long) : BravoRoute
    data class ProductionOrderDetail(val orderId: Long) : BravoRoute

    // 9. Fixed Assets (الأصول الثابتة)
    data object FixedAssets : BravoRoute
    data object FixedAssetForm : BravoRoute
    data object RunDepreciation : BravoRoute
    data class DisposeAssetForm(val assetId: Long) : BravoRoute
    data class FixedAssetDetail(val assetId: Long) : BravoRoute

    // 10. Financial Reports & AI Advisor (التقارير المالية والمستشار الذكي)
    data class ReportViewer(val kind: ReportKind) : BravoRoute
    data class AccountStatement(val accountId: Long) : BravoRoute
    data object AiAdvisor : BravoRoute

    // 11. Users & Permissions (المستخدمين والصلاحيات)
    data object UsersAndPermissions : BravoRoute
    data object UserCreate : BravoRoute
    data class UserPermissions(val userId: Long) : BravoRoute
    data object ChangePin : BravoRoute

    // 12. Settings & Backup (الإعدادات والنسخ الاحتياطي)
    data object SettingsAndBackup : BravoRoute
    data object CompanyForm : BravoRoute
    data object BranchForm : BravoRoute
    data object CostCenterForm : BravoRoute
    data object ExchangeRateForm : BravoRoute
}

fun BravoRoute.isRootHub(): Boolean = when (this) {
    BravoRoute.DashboardHub,
    BravoRoute.OperationsHub,
    BravoRoute.SupplyHub,
    BravoRoute.AccountingHub,
    BravoRoute.ReportsHub -> true
    else -> false
}
