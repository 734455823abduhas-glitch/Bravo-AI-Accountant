package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.converter.AccountingConverters
import com.example.data.local.dao.AccountDao
import com.example.data.local.dao.AccountMappingDao
import com.example.data.local.dao.CommercialDao
import com.example.data.local.dao.CurrencyDao
import com.example.data.local.dao.FiscalDao
import com.example.data.local.dao.FixedAssetDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.JournalDao
import com.example.data.local.dao.ManufacturingDao
import com.example.data.local.dao.OpeningBalanceDao
import com.example.data.local.dao.OrganizationDao
import com.example.data.local.dao.PartyTreasuryDao
import com.example.data.local.dao.SecurityDao
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountMappingEntity
import com.example.data.local.entity.AccountingDocumentEntity
import com.example.data.local.entity.AssetDepreciationRunEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BomHeaderEntity
import com.example.data.local.entity.BomLineEntity
import com.example.data.local.entity.BranchEntity
import com.example.data.local.entity.CompanyEntity
import com.example.data.local.entity.CompanySettingEntity
import com.example.data.local.entity.CostCenterEntity
import com.example.data.local.entity.CurrencyEntity
import com.example.data.local.entity.DocumentSequenceEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.FinancialVoucherEntity
import com.example.data.local.entity.FiscalPeriodEntity
import com.example.data.local.entity.FiscalYearEntity
import com.example.data.local.entity.FixedAssetEntity
import com.example.data.local.entity.InventoryItemEntity
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceLineEntity
import com.example.data.local.entity.JournalEntryEntity
import com.example.data.local.entity.JournalLineEntity
import com.example.data.local.entity.OpeningBalanceBatchEntity
import com.example.data.local.entity.OpeningBalanceLineEntity
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.ProductionOrderEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.TaxEntity
import com.example.data.local.entity.TreasuryAccountEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.WarehouseEntity
import com.example.data.local.entity.WarehouseStockEntity

@Database(
    entities = [
        CompanyEntity::class,
        BranchEntity::class,
        CostCenterEntity::class,
        CurrencyEntity::class,
        ExchangeRateEntity::class,
        FiscalYearEntity::class,
        FiscalPeriodEntity::class,
        AccountEntity::class,
        DocumentSequenceEntity::class,
        AccountingDocumentEntity::class,
        JournalEntryEntity::class,
        JournalLineEntity::class,
        UserEntity::class,
        AuditLogEntity::class,
        OpeningBalanceBatchEntity::class,
        OpeningBalanceLineEntity::class,
        AccountMappingEntity::class,
        CompanySettingEntity::class,
        PartyEntity::class,
        TreasuryAccountEntity::class,
        FinancialVoucherEntity::class,
        WarehouseEntity::class,
        InventoryItemEntity::class,
        WarehouseStockEntity::class,
        StockMovementEntity::class,
        TaxEntity::class,
        InvoiceEntity::class,
        InvoiceLineEntity::class,
        BomHeaderEntity::class,
        BomLineEntity::class,
        ProductionOrderEntity::class,
        FixedAssetEntity::class,
        AssetDepreciationRunEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(AccountingConverters::class)
abstract class BravoAccountingDatabase : RoomDatabase() {
    abstract fun organizationDao(): OrganizationDao
    abstract fun currencyDao(): CurrencyDao
    abstract fun fiscalDao(): FiscalDao
    abstract fun accountDao(): AccountDao
    abstract fun journalDao(): JournalDao
    abstract fun securityDao(): SecurityDao
    abstract fun openingBalanceDao(): OpeningBalanceDao
    abstract fun accountMappingDao(): AccountMappingDao
    abstract fun partyTreasuryDao(): PartyTreasuryDao
    abstract fun commercialDao(): CommercialDao
    abstract fun inventoryDao(): InventoryDao
    abstract fun manufacturingDao(): ManufacturingDao
    abstract fun fixedAssetDao(): FixedAssetDao

    companion object {
        const val DATABASE_NAME = "bravo_accounting.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN classification TEXT NOT NULL DEFAULT 'GENERAL'")
                db.execSQL("ALTER TABLE accounts ADD COLUMN notes TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS opening_balance_batches (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        branchId INTEGER NOT NULL,
                        fiscalYearId INTEGER NOT NULL,
                        batchNumber TEXT NOT NULL,
                        asOfDate INTEGER NOT NULL,
                        description TEXT NOT NULL,
                        totalDebitBase TEXT NOT NULL,
                        totalCreditBase TEXT NOT NULL,
                        status TEXT NOT NULL,
                        linkedJournalEntryId INTEGER,
                        linkedEntryNumber TEXT,
                        createdByUserId INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        approvedByUserId INTEGER,
                        approvedAt INTEGER,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(fiscalYearId) REFERENCES fiscal_years(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(linkedJournalEntryId) REFERENCES journal_entries(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_opening_balance_batches_companyId_batchNumber ON opening_balance_batches (companyId, batchNumber)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_batches_branchId ON opening_balance_batches (branchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_batches_fiscalYearId ON opening_balance_batches (fiscalYearId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_batches_linkedJournalEntryId ON opening_balance_batches (linkedJournalEntryId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_opening_balance_batches_syncUuid ON opening_balance_batches (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS opening_balance_lines (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        batchId INTEGER NOT NULL,
                        lineOrder INTEGER NOT NULL,
                        accountId INTEGER NOT NULL,
                        currencyCode TEXT NOT NULL,
                        exchangeRate TEXT NOT NULL,
                        debitForeign TEXT NOT NULL,
                        creditForeign TEXT NOT NULL,
                        debitBase TEXT NOT NULL,
                        creditBase TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        FOREIGN KEY(batchId) REFERENCES opening_balance_batches(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(accountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(currencyCode) REFERENCES currencies(code) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_lines_batchId ON opening_balance_lines (batchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_lines_accountId ON opening_balance_lines (accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_opening_balance_lines_currencyCode ON opening_balance_lines (currencyCode)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS account_mappings (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        branchId INTEGER,
                        entityType TEXT NOT NULL,
                        linkRole TEXT NOT NULL,
                        referenceCode TEXT NOT NULL,
                        referenceNameAr TEXT NOT NULL,
                        accountId INTEGER NOT NULL,
                        currencyCode TEXT,
                        isDefault INTEGER NOT NULL,
                        isActive INTEGER NOT NULL,
                        notes TEXT,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(accountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_account_mappings_companyId_entityType_referenceCode_linkRole ON account_mappings (companyId, entityType, referenceCode, linkRole)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_account_mappings_branchId ON account_mappings (branchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_account_mappings_accountId ON account_mappings (accountId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_account_mappings_syncUuid ON account_mappings (syncUuid)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN customPermissionsCsv TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS company_settings (
                        companyId INTEGER NOT NULL PRIMARY KEY,
                        allowNegativeStock INTEGER NOT NULL,
                        enforceCreditLimit INTEGER NOT NULL,
                        defaultVatPercent TEXT NOT NULL,
                        aiCloudEndpointHint TEXT NOT NULL,
                        aiCloudEnabled INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS parties (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        code TEXT NOT NULL,
                        nameAr TEXT NOT NULL,
                        nameEn TEXT NOT NULL,
                        partyType TEXT NOT NULL,
                        phone TEXT,
                        taxNumber TEXT,
                        creditLimit TEXT NOT NULL,
                        paymentTermsDays INTEGER NOT NULL,
                        receivableAccountId INTEGER,
                        payableAccountId INTEGER,
                        isActive INTEGER NOT NULL,
                        notes TEXT,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(receivableAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(payableAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_parties_companyId_code ON parties (companyId, code)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_parties_receivableAccountId ON parties (receivableAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_parties_payableAccountId ON parties (payableAccountId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_parties_syncUuid ON parties (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS treasury_accounts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        branchId INTEGER NOT NULL,
                        code TEXT NOT NULL,
                        nameAr TEXT NOT NULL,
                        treasuryType TEXT NOT NULL,
                        glAccountId INTEGER NOT NULL,
                        currencyCode TEXT NOT NULL,
                        bankAccountNo TEXT,
                        iban TEXT,
                        isActive INTEGER NOT NULL,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(glAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(currencyCode) REFERENCES currencies(code) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_treasury_accounts_companyId_code ON treasury_accounts (companyId, code)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_treasury_accounts_branchId ON treasury_accounts (branchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_treasury_accounts_glAccountId ON treasury_accounts (glAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_treasury_accounts_currencyCode ON treasury_accounts (currencyCode)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_treasury_accounts_syncUuid ON treasury_accounts (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS financial_vouchers (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        branchId INTEGER NOT NULL,
                        costCenterId INTEGER,
                        voucherNumber TEXT NOT NULL,
                        voucherType TEXT NOT NULL,
                        voucherDate INTEGER NOT NULL,
                        treasuryAccountId INTEGER NOT NULL,
                        targetTreasuryAccountId INTEGER,
                        partyId INTEGER,
                        counterAccountId INTEGER,
                        currencyCode TEXT NOT NULL,
                        exchangeRate TEXT NOT NULL,
                        amountForeign TEXT NOT NULL,
                        amountBase TEXT NOT NULL,
                        description TEXT NOT NULL,
                        referenceNo TEXT,
                        status TEXT NOT NULL,
                        journalEntryId INTEGER,
                        isBankReconciled INTEGER NOT NULL,
                        reconciledAt INTEGER,
                        reconciledByUserId INTEGER,
                        createdByUserId INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(costCenterId) REFERENCES cost_centers(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(treasuryAccountId) REFERENCES treasury_accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(targetTreasuryAccountId) REFERENCES treasury_accounts(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(partyId) REFERENCES parties(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(counterAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(currencyCode) REFERENCES currencies(code) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(journalEntryId) REFERENCES journal_entries(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_financial_vouchers_companyId_voucherNumber ON financial_vouchers (companyId, voucherNumber)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_vouchers_branchId ON financial_vouchers (branchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_vouchers_costCenterId ON financial_vouchers (costCenterId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_vouchers_treasuryAccountId ON financial_vouchers (treasuryAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_vouchers_targetTreasuryAccountId ON financial_vouchers (targetTreasuryAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_vouchers_partyId ON financial_vouchers (partyId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_vouchers_counterAccountId ON financial_vouchers (counterAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_vouchers_currencyCode ON financial_vouchers (currencyCode)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_financial_vouchers_journalEntryId ON financial_vouchers (journalEntryId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_financial_vouchers_syncUuid ON financial_vouchers (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS warehouses (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        branchId INTEGER NOT NULL,
                        code TEXT NOT NULL,
                        nameAr TEXT NOT NULL,
                        inventoryAccountId INTEGER NOT NULL,
                        cogsAccountId INTEGER NOT NULL,
                        isDefault INTEGER NOT NULL,
                        isActive INTEGER NOT NULL,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(inventoryAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(cogsAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_warehouses_companyId_code ON warehouses (companyId, code)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_warehouses_branchId ON warehouses (branchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_warehouses_inventoryAccountId ON warehouses (inventoryAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_warehouses_cogsAccountId ON warehouses (cogsAccountId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_warehouses_syncUuid ON warehouses (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS inventory_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        sku TEXT NOT NULL,
                        nameAr TEXT NOT NULL,
                        nameEn TEXT NOT NULL,
                        itemType TEXT NOT NULL,
                        baseUnit TEXT NOT NULL,
                        altUnit TEXT,
                        altUnitFactor TEXT NOT NULL,
                        salePriceBase TEXT NOT NULL,
                        standardCostBase TEXT NOT NULL,
                        reorderLevel TEXT NOT NULL,
                        defaultTaxId INTEGER,
                        isActive INTEGER NOT NULL,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_inventory_items_companyId_sku ON inventory_items (companyId, sku)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_inventory_items_syncUuid ON inventory_items (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS warehouse_stocks (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        warehouseId INTEGER NOT NULL,
                        itemId INTEGER NOT NULL,
                        quantityOnHand TEXT NOT NULL,
                        weightedAvgCostBase TEXT NOT NULL,
                        totalValueBase TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(warehouseId) REFERENCES warehouses(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(itemId) REFERENCES inventory_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_warehouse_stocks_warehouseId_itemId ON warehouse_stocks (warehouseId, itemId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_warehouse_stocks_companyId ON warehouse_stocks (companyId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_warehouse_stocks_itemId ON warehouse_stocks (itemId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS stock_movements (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        branchId INTEGER NOT NULL,
                        warehouseId INTEGER NOT NULL,
                        itemId INTEGER NOT NULL,
                        movementType TEXT NOT NULL,
                        movementDate INTEGER NOT NULL,
                        referenceType TEXT NOT NULL,
                        referenceNumber TEXT NOT NULL,
                        referenceId INTEGER,
                        quantityDelta TEXT NOT NULL,
                        unitCostBase TEXT NOT NULL,
                        totalCostBase TEXT NOT NULL,
                        balanceAfterQty TEXT NOT NULL,
                        journalEntryId INTEGER,
                        notes TEXT NOT NULL,
                        createdByUserId INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(warehouseId) REFERENCES warehouses(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(itemId) REFERENCES inventory_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(journalEntryId) REFERENCES journal_entries(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_movements_companyId_movementDate ON stock_movements (companyId, movementDate)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_movements_branchId ON stock_movements (branchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_movements_warehouseId ON stock_movements (warehouseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_movements_itemId ON stock_movements (itemId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_movements_journalEntryId ON stock_movements (journalEntryId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS taxes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        code TEXT NOT NULL,
                        nameAr TEXT NOT NULL,
                        ratePercent TEXT NOT NULL,
                        outputAccountId INTEGER,
                        inputAccountId INTEGER,
                        isDefault INTEGER NOT NULL,
                        isActive INTEGER NOT NULL,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(outputAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(inputAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_taxes_companyId_code ON taxes (companyId, code)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_taxes_outputAccountId ON taxes (outputAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_taxes_inputAccountId ON taxes (inputAccountId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_taxes_syncUuid ON taxes (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS invoices (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        branchId INTEGER NOT NULL,
                        costCenterId INTEGER,
                        invoiceType TEXT NOT NULL,
                        paymentMethod TEXT NOT NULL,
                        invoiceNumber TEXT NOT NULL,
                        invoiceDate INTEGER NOT NULL,
                        dueDate INTEGER NOT NULL,
                        partyId INTEGER,
                        warehouseId INTEGER NOT NULL,
                        treasuryAccountId INTEGER,
                        currencyCode TEXT NOT NULL,
                        exchangeRate TEXT NOT NULL,
                        subtotalForeign TEXT NOT NULL,
                        discountForeign TEXT NOT NULL,
                        taxForeign TEXT NOT NULL,
                        totalForeign TEXT NOT NULL,
                        totalBase TEXT NOT NULL,
                        totalCostBase TEXT NOT NULL,
                        paidAmountBase TEXT NOT NULL,
                        status TEXT NOT NULL,
                        journalEntryId INTEGER,
                        originalInvoiceId INTEGER,
                        notes TEXT NOT NULL,
                        createdByUserId INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(costCenterId) REFERENCES cost_centers(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(partyId) REFERENCES parties(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(warehouseId) REFERENCES warehouses(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(treasuryAccountId) REFERENCES treasury_accounts(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(currencyCode) REFERENCES currencies(code) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(journalEntryId) REFERENCES journal_entries(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_invoices_companyId_invoiceNumber ON invoices (companyId, invoiceNumber)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_invoices_branchId ON invoices (branchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_invoices_costCenterId ON invoices (costCenterId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_invoices_partyId ON invoices (partyId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_invoices_warehouseId ON invoices (warehouseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_invoices_treasuryAccountId ON invoices (treasuryAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_invoices_currencyCode ON invoices (currencyCode)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_invoices_journalEntryId ON invoices (journalEntryId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_invoices_syncUuid ON invoices (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS invoice_lines (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        invoiceId INTEGER NOT NULL,
                        lineOrder INTEGER NOT NULL,
                        itemId INTEGER NOT NULL,
                        unitName TEXT NOT NULL,
                        unitFactor TEXT NOT NULL,
                        quantity TEXT NOT NULL,
                        baseQuantity TEXT NOT NULL,
                        unitPriceForeign TEXT NOT NULL,
                        discountPercent TEXT NOT NULL,
                        taxId INTEGER,
                        taxRatePercent TEXT NOT NULL,
                        lineSubtotalForeign TEXT NOT NULL,
                        lineDiscountForeign TEXT NOT NULL,
                        lineTaxForeign TEXT NOT NULL,
                        lineTotalForeign TEXT NOT NULL,
                        unitCostBase TEXT NOT NULL,
                        lineCostBase TEXT NOT NULL,
                        FOREIGN KEY(invoiceId) REFERENCES invoices(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(itemId) REFERENCES inventory_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_invoice_lines_invoiceId ON invoice_lines (invoiceId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_invoice_lines_itemId ON invoice_lines (itemId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS bom_headers (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        code TEXT NOT NULL,
                        finishedItemId INTEGER NOT NULL,
                        nameAr TEXT NOT NULL,
                        standardBatchQty TEXT NOT NULL,
                        standardOverheadBase TEXT NOT NULL,
                        isActive INTEGER NOT NULL,
                        notes TEXT,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(finishedItemId) REFERENCES inventory_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_bom_headers_companyId_code ON bom_headers (companyId, code)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bom_headers_finishedItemId ON bom_headers (finishedItemId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_bom_headers_syncUuid ON bom_headers (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS bom_lines (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        bomId INTEGER NOT NULL,
                        rawItemId INTEGER NOT NULL,
                        quantityPerBatch TEXT NOT NULL,
                        scrapAllowancePercent TEXT NOT NULL,
                        FOREIGN KEY(bomId) REFERENCES bom_headers(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(rawItemId) REFERENCES inventory_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bom_lines_bomId ON bom_lines (bomId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bom_lines_rawItemId ON bom_lines (rawItemId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS production_orders (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        branchId INTEGER NOT NULL,
                        costCenterId INTEGER,
                        orderNumber TEXT NOT NULL,
                        bomId INTEGER NOT NULL,
                        finishedItemId INTEGER NOT NULL,
                        rawWarehouseId INTEGER NOT NULL,
                        finishedWarehouseId INTEGER NOT NULL,
                        wipAccountId INTEGER NOT NULL,
                        overheadAccountId INTEGER NOT NULL,
                        orderDate INTEGER NOT NULL,
                        plannedQty TEXT NOT NULL,
                        actualGoodQty TEXT NOT NULL,
                        scrapQty TEXT NOT NULL,
                        materialCostBase TEXT NOT NULL,
                        overheadCostBase TEXT NOT NULL,
                        totalCostBase TEXT NOT NULL,
                        unitCostBase TEXT NOT NULL,
                        status TEXT NOT NULL,
                        issueJournalEntryId INTEGER,
                        completionJournalEntryId INTEGER,
                        notes TEXT NOT NULL,
                        createdByUserId INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        completedAt INTEGER,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(costCenterId) REFERENCES cost_centers(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(bomId) REFERENCES bom_headers(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(finishedItemId) REFERENCES inventory_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(rawWarehouseId) REFERENCES warehouses(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(finishedWarehouseId) REFERENCES warehouses(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(wipAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(overheadAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(issueJournalEntryId) REFERENCES journal_entries(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(completionJournalEntryId) REFERENCES journal_entries(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_production_orders_companyId_orderNumber ON production_orders (companyId, orderNumber)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_production_orders_branchId ON production_orders (branchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_production_orders_costCenterId ON production_orders (costCenterId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_production_orders_bomId ON production_orders (bomId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_production_orders_finishedItemId ON production_orders (finishedItemId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_production_orders_rawWarehouseId ON production_orders (rawWarehouseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_production_orders_finishedWarehouseId ON production_orders (finishedWarehouseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_production_orders_wipAccountId ON production_orders (wipAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_production_orders_overheadAccountId ON production_orders (overheadAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_production_orders_issueJournalEntryId ON production_orders (issueJournalEntryId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_production_orders_completionJournalEntryId ON production_orders (completionJournalEntryId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_production_orders_syncUuid ON production_orders (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS fixed_assets (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        branchId INTEGER NOT NULL,
                        costCenterId INTEGER,
                        assetCode TEXT NOT NULL,
                        nameAr TEXT NOT NULL,
                        categoryNameAr TEXT NOT NULL,
                        acquisitionDate INTEGER NOT NULL,
                        costBase TEXT NOT NULL,
                        salvageValueBase TEXT NOT NULL,
                        usefulLifeMonths INTEGER NOT NULL,
                        depreciationMethod TEXT NOT NULL,
                        annualDecliningRatePercent TEXT NOT NULL,
                        accumulatedDepreciationBase TEXT NOT NULL,
                        assetAccountId INTEGER NOT NULL,
                        accumDepAccountId INTEGER NOT NULL,
                        depExpenseAccountId INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        disposalDate INTEGER,
                        disposalProceedsBase TEXT,
                        disposalJournalEntryId INTEGER,
                        notes TEXT,
                        syncUuid TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(costCenterId) REFERENCES cost_centers(id) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(assetAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(accumDepAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(depExpenseAccountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(disposalJournalEntryId) REFERENCES journal_entries(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_fixed_assets_companyId_assetCode ON fixed_assets (companyId, assetCode)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fixed_assets_branchId ON fixed_assets (branchId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fixed_assets_costCenterId ON fixed_assets (costCenterId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fixed_assets_assetAccountId ON fixed_assets (assetAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fixed_assets_accumDepAccountId ON fixed_assets (accumDepAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fixed_assets_depExpenseAccountId ON fixed_assets (depExpenseAccountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_fixed_assets_disposalJournalEntryId ON fixed_assets (disposalJournalEntryId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_fixed_assets_syncUuid ON fixed_assets (syncUuid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS asset_depreciation_runs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        companyId INTEGER NOT NULL,
                        assetId INTEGER NOT NULL,
                        periodKey TEXT NOT NULL,
                        runDate INTEGER NOT NULL,
                        depreciationAmountBase TEXT NOT NULL,
                        accumulatedAfterBase TEXT NOT NULL,
                        journalEntryId INTEGER,
                        createdByUserId INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(assetId) REFERENCES fixed_assets(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(journalEntryId) REFERENCES journal_entries(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_asset_depreciation_runs_assetId_periodKey ON asset_depreciation_runs (assetId, periodKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_asset_depreciation_runs_companyId ON asset_depreciation_runs (companyId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_asset_depreciation_runs_journalEntryId ON asset_depreciation_runs (journalEntryId)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN pinSalt TEXT")
                db.execSQL("ALTER TABLE users ADD COLUMN failedLoginAttempts INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE users ADD COLUMN lockedUntilEpochMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE users ADD COLUMN mustChangePin INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: BravoAccountingDatabase? = null

        fun getInstance(context: Context): BravoAccountingDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): BravoAccountingDatabase {
            return Room.databaseBuilder(
                appContext,
                BravoAccountingDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        db.execSQL("PRAGMA foreign_keys = ON;")
                        db.execSQL("PRAGMA synchronous = FULL;")
                    }
                })
                .build()
        }
    }
}
