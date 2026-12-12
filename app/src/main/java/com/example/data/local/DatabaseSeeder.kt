package com.example.data.local

import androidx.room.withTransaction
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.core.security.SecurityUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountMappingEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BranchEntity
import com.example.data.local.entity.CompanyEntity
import com.example.data.local.entity.CompanySettingEntity
import com.example.data.local.entity.CostCenterEntity
import com.example.data.local.entity.CurrencyEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.FiscalPeriodEntity
import com.example.data.local.entity.FiscalYearEntity
import com.example.data.local.entity.TaxEntity
import com.example.data.local.entity.TreasuryAccountEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.WarehouseEntity
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.LinkEntityType
import com.example.data.local.enums.LinkRole
import com.example.data.local.enums.NormalBalance
import com.example.data.local.enums.TreasuryType
import com.example.data.local.enums.UserRole
import java.math.BigDecimal

/**
 * Seeds foundational ERP configuration (currencies, RBAC users, default company,
 * 12-month fiscal year, comprehensive multi-level hierarchical Chart of Accounts,
 * default subledger mappings, warehouses, treasury accounts, taxes, and settings)
 * atomically without posting any financial vouchers on initial boot.
 */
class DatabaseSeeder(private val db: BravoAccountingDatabase) {

    suspend fun ensureInitialized(seedDefaultUsers: Boolean = com.example.BuildConfig.DEBUG) {
        db.withTransaction {
            val existingCompanies = db.organizationDao().getAllCompanies()
            if (existingCompanies.isNotEmpty()) {
                existingCompanies.forEach { company ->
                    ensureExtendedErpDefaults(company.id)
                }
                return@withTransaction
            }

            // 1. Default Currencies
            val currencies = listOf(
                CurrencyEntity("SAR", "ريال سعودي", "Saudi Riyal", "ر.س", 2, isBase = true),
                CurrencyEntity("USD", "دولار أمريكي", "US Dollar", "$", 2, isBase = false),
                CurrencyEntity("EUR", "يورو", "Euro", "€", 2, isBase = false),
                CurrencyEntity("AED", "درهم إماراتي", "UAE Dirham", "د.إ", 2, isBase = false),
                CurrencyEntity("EGP", "جنيه مصري", "Egyptian Pound", "ج.م", 2, isBase = false),
                CurrencyEntity("YER", "ريال يمني", "Yemeni Rial", "ر.ي", 2, isBase = false)
            )
            currencies.forEach { db.currencyDao().upsertCurrency(it) }

            // 2. Default Users (Debug / QA only; Release builds enforce First-Run Admin setup)
            var adminId: Long? = null
            if (seedDefaultUsers && db.securityDao().getAllUsers().isEmpty()) {
                val adminPin = SecurityUtils.hashPin("0000")
                adminId = db.securityDao().insertUser(
                    UserEntity(
                        username = "admin",
                        fullNameAr = "مدير النظام الرئيسي",
                        role = UserRole.ADMIN,
                        pinHash = adminPin.hash,
                        pinSalt = adminPin.salt
                    )
                )
                val chiefPin = SecurityUtils.hashPin("1111")
                db.securityDao().insertUser(
                    UserEntity(
                        username = "chief",
                        fullNameAr = "رئيس الحسابات",
                        role = UserRole.CHIEF_ACCOUNTANT,
                        pinHash = chiefPin.hash,
                        pinSalt = chiefPin.salt
                    )
                )
                val accountantPin = SecurityUtils.hashPin("2222")
                db.securityDao().insertUser(
                    UserEntity(
                        username = "accountant",
                        fullNameAr = "محاسب قيود",
                        role = UserRole.ACCOUNTANT,
                        pinHash = accountantPin.hash,
                        pinSalt = accountantPin.salt
                    )
                )
                val auditorPin = SecurityUtils.hashPin("3333")
                db.securityDao().insertUser(
                    UserEntity(
                        username = "auditor",
                        fullNameAr = "مراجع داخلي",
                        role = UserRole.AUDITOR,
                        pinHash = auditorPin.hash,
                        pinSalt = auditorPin.salt
                    )
                )
            }

            // 3. Default Primary Company
            val companyId = db.organizationDao().insertCompany(
                CompanyEntity(
                    code = "CMP-01",
                    nameAr = "مجموعة براڤو التجارية",
                    nameEn = "Bravo Commercial Group",
                    taxNumber = "300123456700003",
                    commercialReg = "1010456789",
                    activityType = ActivityType.COMMERCIAL,
                    baseCurrencyCode = "SAR"
                )
            )

            // 4. Default Branches & Cost Centers
            db.organizationDao().insertBranch(
                BranchEntity(
                    companyId = companyId,
                    code = "BR-01",
                    nameAr = "المركز الرئيسي",
                    nameEn = "Headquarters",
                    address = "الرياض - حي العليا",
                    isMain = true
                )
            )
            db.organizationDao().insertBranch(
                BranchEntity(
                    companyId = companyId,
                    code = "BR-02",
                    nameAr = "فرع جدة",
                    nameEn = "Jeddah Branch",
                    address = "جدة - طريق الملك",
                    isMain = false
                )
            )

            val mainCcId = db.organizationDao().insertCostCenter(
                CostCenterEntity(
                    companyId = companyId,
                    parentId = null,
                    code = "CC-01",
                    nameAr = "الإدارة العامة",
                    nameEn = "General Administration",
                    level = 1
                )
            )
            db.organizationDao().insertCostCenter(
                CostCenterEntity(
                    companyId = companyId,
                    parentId = mainCcId,
                    code = "CC-01-01",
                    nameAr = "قسم المبيعات والتسويق",
                    nameEn = "Sales & Marketing",
                    level = 2
                )
            )
            db.organizationDao().insertCostCenter(
                CostCenterEntity(
                    companyId = companyId,
                    parentId = mainCcId,
                    code = "CC-01-02",
                    nameAr = "قسم العمليات والمخازن",
                    nameEn = "Operations & Warehousing",
                    level = 2
                )
            )

            // 5. Historical Exchange Rates (Base = SAR)
            val currentYear = DateUtils.currentYear()
            val janStart = DateUtils.startOfYear(currentYear)
            val ratePairs = listOf(
                Triple("USD", "SAR", "3.750000"),
                Triple("EUR", "SAR", "4.050000"),
                Triple("AED", "SAR", "1.021100"),
                Triple("EGP", "SAR", "0.075000"),
                Triple("YER", "SAR", "0.015000")
            )
            ratePairs.forEach { (from, to, rateStr) ->
                db.currencyDao().insertExchangeRate(
                    ExchangeRateEntity(
                        companyId = companyId,
                        fromCurrencyCode = from,
                        toCurrencyCode = to,
                        rate = DecimalMath.parseRateStrict(rateStr),
                        effectiveDate = janStart,
                        createdByUserId = adminId,
                        notes = "سعر الصرف الافتتاحي المعتمد"
                    )
                )
            }

            // 6. Current Fiscal Year & 12 Monthly Periods
            val fyId = db.fiscalDao().insertFiscalYear(
                FiscalYearEntity(
                    companyId = companyId,
                    code = "FY-$currentYear",
                    nameAr = "السنة المالية $currentYear",
                    startDate = DateUtils.startOfYear(currentYear),
                    endDate = DateUtils.endOfYear(currentYear),
                    status = FiscalStatus.OPEN
                )
            )
            for (month in 1..12) {
                db.fiscalDao().insertFiscalPeriod(
                    FiscalPeriodEntity(
                        fiscalYearId = fyId,
                        companyId = companyId,
                        periodNumber = month,
                        nameAr = "${DateUtils.arabicMonthName(month)} $currentYear",
                        startDate = DateUtils.startOfMonth(currentYear, month),
                        endDate = DateUtils.endOfMonth(currentYear, month),
                        status = FiscalStatus.OPEN
                    )
                )
            }

            // 7. Standard Multi-Level ERP Chart of Accounts + Default ERP Operational Structures
            seedDefaultChartOfAccounts(companyId)
            ensureExtendedErpDefaults(companyId)

            db.securityDao().insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = adminId ?: 0L,
                    username = if (adminId != null) "admin" else "system",
                    action = AuditAction.CREATE,
                    entityType = "SystemInit",
                    entityId = companyId.toString(),
                    summaryAr = "تهيئة النظام المحاسبي المتكامل Bravo ERP للسنة $currentYear"
                )
            )
        }
    }

    suspend fun ensureExtendedErpDefaults(companyId: Long) {
        ensureExtendedChartAccounts(companyId)
        if (db.accountMappingDao().getMappingsForCompany(companyId).isEmpty()) {
            seedDefaultAccountMappings(companyId)
        }
        if (db.inventoryDao().getCompanySetting(companyId) == null) {
            db.inventoryDao().upsertCompanySetting(
                CompanySettingEntity(companyId = companyId)
            )
        }

        val accountsByCode = db.accountDao().getAccountsForCompany(companyId).associateBy { it.code }
        val mainBranchId = db.organizationDao().getAllBranches()
            .firstOrNull { it.companyId == companyId && it.isMain }?.id
            ?: db.organizationDao().getAllBranches().firstOrNull { it.companyId == companyId }?.id
            ?: return
        val baseCurrency = db.organizationDao().getCompanyById(companyId)?.baseCurrencyCode ?: "SAR"

        if (db.commercialDao().getTaxesForCompany(companyId).isEmpty()) {
            val vatOut = accountsByCode["210201"]?.id
            val vatIn = accountsByCode["110501"]?.id
            db.commercialDao().insertTax(
                TaxEntity(
                    companyId = companyId,
                    code = "VAT-15",
                    nameAr = "ضريبة القيمة المضافة 15%",
                    ratePercent = DecimalMath.scaleAmount(BigDecimal("15.00")),
                    outputAccountId = vatOut,
                    inputAccountId = vatIn,
                    isDefault = true
                )
            )
            db.commercialDao().insertTax(
                TaxEntity(
                    companyId = companyId,
                    code = "VAT-0",
                    nameAr = "خاضع بنسبة 0% / معفى",
                    ratePercent = DecimalMath.ZERO,
                    outputAccountId = vatOut,
                    inputAccountId = vatIn,
                    isDefault = false
                )
            )
        }

        if (db.inventoryDao().getWarehousesForCompany(companyId).isEmpty()) {
            val finishedInv = accountsByCode["110401"]?.id
            val rawInv = accountsByCode["110402"]?.id ?: finishedInv
            val cogsAcc = accountsByCode["6101"]?.id
            if (finishedInv != null && cogsAcc != null) {
                db.inventoryDao().insertWarehouse(
                    WarehouseEntity(
                        companyId = companyId,
                        branchId = mainBranchId,
                        code = "WH-MAIN",
                        nameAr = "المستودع الرئيسي (بضاعة جاهزة)",
                        inventoryAccountId = finishedInv,
                        cogsAccountId = cogsAcc,
                        isDefault = true
                    )
                )
            }
            if (rawInv != null && cogsAcc != null) {
                db.inventoryDao().insertWarehouse(
                    WarehouseEntity(
                        companyId = companyId,
                        branchId = mainBranchId,
                        code = "WH-RAW",
                        nameAr = "مستودع المواد الخام",
                        inventoryAccountId = rawInv,
                        cogsAccountId = cogsAcc,
                        isDefault = false
                    )
                )
            }
        }

        if (db.partyTreasuryDao().getTreasuryForCompany(companyId).isEmpty()) {
            accountsByCode["110101"]?.let { cashAcc ->
                db.partyTreasuryDao().insertTreasuryAccount(
                    TreasuryAccountEntity(
                        companyId = companyId,
                        branchId = mainBranchId,
                        code = "CASH-MAIN",
                        nameAr = "الصندوق الرئيسي",
                        treasuryType = TreasuryType.CASHBOX,
                        glAccountId = cashAcc.id,
                        currencyCode = cashAcc.currencyCode ?: baseCurrency
                    )
                )
            }
            accountsByCode["110201"]?.let { bankAcc ->
                db.partyTreasuryDao().insertTreasuryAccount(
                    TreasuryAccountEntity(
                        companyId = companyId,
                        branchId = mainBranchId,
                        code = "BANK-NCB",
                        nameAr = "البنك الأهلي - الحساب الجاري",
                        treasuryType = TreasuryType.BANK,
                        glAccountId = bankAcc.id,
                        currencyCode = bankAcc.currencyCode ?: baseCurrency,
                        bankAccountNo = "100234567800"
                    )
                )
            }
        }
    }

    private suspend fun ensureExtendedChartAccounts(companyId: Long) {
        val accountDao = db.accountDao()
        suspend fun ensureChild(
            parentCode: String,
            code: String,
            nameAr: String,
            nameEn: String,
            type: AccountType,
            classification: AccountClassification,
            isPostable: Boolean,
            normalBalance: NormalBalance = type.defaultNormalBalance
        ): AccountEntity? {
            accountDao.getAccountByCode(companyId, code)?.let { return it }
            val parent = accountDao.getAccountByCode(companyId, parentCode) ?: return null
            if (parent.isPostable && accountDao.countJournalLines(parent.id) == 0) {
                accountDao.updateAccount(parent.copy(isPostable = false))
            }
            val entity = AccountEntity(
                companyId = companyId,
                parentId = parent.id,
                code = code,
                path = "${parent.path}$code/",
                level = parent.level + 1,
                nameAr = nameAr,
                nameEn = nameEn,
                accountType = type,
                classification = classification,
                normalBalance = normalBalance,
                isPostable = isPostable,
                requireCostCenter = false,
                isSystemAccount = true
            )
            val id = accountDao.insertAccount(entity)
            return entity.copy(id = id)
        }

        // Note: NEVER touch 1101 children (so next auto-code stays 110103), NEVER touch 4101, NEVER touch 5290
        ensureChild("1104", "110403", "مخزون تحت التشغيل (WIP)", "Work In Progress Inventory", AccountType.ASSET, AccountClassification.INVENTORY, true)
        ensureChild("11", "1105", "الضرائب القابلة للاسترداد", "Recoverable Taxes", AccountType.ASSET, AccountClassification.CURRENT_ASSET, false)
        ensureChild("1105", "110501", "ضريبة القيمة المضافة - مدخلات", "VAT Input Receivable", AccountType.ASSET, AccountClassification.CURRENT_ASSET, true)
        ensureChild("41", "4102", "خصومات ومردودات المبيعات", "Sales Returns & Allowances", AccountType.REVENUE, AccountClassification.SALES_REVENUE, true, normalBalance = NormalBalance.DEBIT)
        ensureChild("43", "4302", "أرباح فروق العملة", "Foreign Exchange Gains", AccountType.REVENUE, AccountClassification.OTHER_REVENUE, true)
        ensureChild("43", "4303", "أرباح بيع واستبعاد أصول", "Gain on Asset Disposal", AccountType.REVENUE, AccountClassification.OTHER_REVENUE, true)
        ensureChild("52", "5203", "خسائر فروق العملة", "Foreign Exchange Losses", AccountType.EXPENSE, AccountClassification.OPERATING_EXPENSE, true)
        ensureChild("52", "5204", "فروق الجرد المخزني", "Inventory Count Variance", AccountType.EXPENSE, AccountClassification.OPERATING_EXPENSE, true)
        ensureChild("52", "5205", "خسائر بيع واستبعاد أصول", "Loss on Asset Disposal", AccountType.EXPENSE, AccountClassification.OPERATING_EXPENSE, true)
    }

    suspend fun seedDefaultChartOfAccounts(companyId: Long) {
        val accountDao = db.accountDao()

        suspend fun addNode(
            parent: AccountEntity?,
            code: String,
            nameAr: String,
            nameEn: String,
            type: AccountType,
            classification: AccountClassification,
            isPostable: Boolean,
            normalBalance: NormalBalance = type.defaultNormalBalance,
            requireCostCenter: Boolean = false,
            isSystemAccount: Boolean = true,
            notes: String? = null
        ): AccountEntity {
            val level = (parent?.level ?: 0) + 1
            val path = if (parent == null) "/$code/" else "${parent.path}$code/"
            val entity = AccountEntity(
                companyId = companyId,
                parentId = parent?.id,
                code = code,
                path = path,
                level = level,
                nameAr = nameAr,
                nameEn = nameEn,
                accountType = type,
                classification = classification,
                normalBalance = normalBalance,
                isPostable = isPostable,
                requireCostCenter = requireCostCenter,
                isSystemAccount = isSystemAccount,
                notes = notes
            )
            val id = accountDao.insertAccount(entity)
            return entity.copy(id = id)
        }

        // 1. الأصول (Assets)
        val assets = addNode(null, "1", "الأصول", "Assets", AccountType.ASSET, AccountClassification.GENERAL, false)
        val currentAssets = addNode(assets, "11", "الأصول المتداولة", "Current Assets", AccountType.ASSET, AccountClassification.CURRENT_ASSET, false)
        val cashGroup = addNode(currentAssets, "1101", "النقدية والصناديق", "Cash & Cashboxes", AccountType.ASSET, AccountClassification.CASH_ON_HAND, false)
        addNode(cashGroup, "110101", "الصندوق الرئيسي", "Main Cashbox", AccountType.ASSET, AccountClassification.CASH_ON_HAND, true)
        addNode(cashGroup, "110102", "صندوق المصروفات النثرية", "Petty Cashbox", AccountType.ASSET, AccountClassification.CASH_ON_HAND, true)

        val bankGroup = addNode(currentAssets, "1102", "البنوك", "Banks", AccountType.ASSET, AccountClassification.BANK_ACCOUNT, false)
        addNode(bankGroup, "110201", "البنك الأهلي - الحساب الجاري", "National Bank Current Account", AccountType.ASSET, AccountClassification.BANK_ACCOUNT, true)
        addNode(bankGroup, "110202", "بنك الراجحي - حساب الشركة", "Al Rajhi Corporate Account", AccountType.ASSET, AccountClassification.BANK_ACCOUNT, true)

        val customersGroup = addNode(currentAssets, "1103", "العملاء", "Customers", AccountType.ASSET, AccountClassification.ACCOUNTS_RECEIVABLE, false)
        addNode(customersGroup, "110301", "ذمم العملاء التجاريين", "Trade Receivables", AccountType.ASSET, AccountClassification.ACCOUNTS_RECEIVABLE, true)

        val inventoryGroup = addNode(currentAssets, "1104", "المخزون", "Inventory", AccountType.ASSET, AccountClassification.INVENTORY, false)
        addNode(inventoryGroup, "110401", "مخزون البضاعة الجاهزة", "Finished Goods Inventory", AccountType.ASSET, AccountClassification.INVENTORY, true)
        addNode(inventoryGroup, "110402", "مخزون المواد الخام", "Raw Materials Inventory", AccountType.ASSET, AccountClassification.INVENTORY, true)
        addNode(inventoryGroup, "110403", "مخزون تحت التشغيل (WIP)", "Work In Progress Inventory", AccountType.ASSET, AccountClassification.INVENTORY, true)

        val vatInputGroup = addNode(currentAssets, "1105", "الضرائب القابلة للاسترداد", "Recoverable Taxes", AccountType.ASSET, AccountClassification.CURRENT_ASSET, false)
        addNode(vatInputGroup, "110501", "ضريبة القيمة المضافة - مدخلات", "VAT Input Receivable", AccountType.ASSET, AccountClassification.CURRENT_ASSET, true)

        val fixedAssets = addNode(assets, "12", "الأصول الثابتة", "Fixed Assets", AccountType.ASSET, AccountClassification.FIXED_ASSET, false)
        addNode(fixedAssets, "1201", "الأراضي والمباني", "Land & Buildings", AccountType.ASSET, AccountClassification.FIXED_ASSET, true)
        addNode(fixedAssets, "1202", "الأثاث والمعدات المكتبية", "Furniture & Equipment", AccountType.ASSET, AccountClassification.FIXED_ASSET, true)
        addNode(fixedAssets, "1203", "الآلات وخطوط الإنتاج", "Machinery & Equipment", AccountType.ASSET, AccountClassification.FIXED_ASSET, true)

        val accumDep = addNode(
            assets, "13", "مجمع الإهلاك", "Accumulated Depreciation",
            AccountType.ASSET, AccountClassification.CONTRA_ASSET, false,
            normalBalance = NormalBalance.CREDIT,
            notes = "حساب مقابل للأصول طبيعته دائن"
        )
        addNode(accumDep, "1301", "مجمع إهلاك المباني والمعدات", "Accumulated Dep. - Equipment & Buildings", AccountType.ASSET, AccountClassification.CONTRA_ASSET, true, normalBalance = NormalBalance.CREDIT)

        // 2. الخصوم (Liabilities)
        val liabilities = addNode(null, "2", "الخصوم", "Liabilities", AccountType.LIABILITY, AccountClassification.GENERAL, false)
        val currentLiab = addNode(liabilities, "21", "الخصوم المتداولة", "Current Liabilities", AccountType.LIABILITY, AccountClassification.CURRENT_LIABILITY, false)
        val suppliersGroup = addNode(currentLiab, "2101", "الموردون", "Suppliers", AccountType.LIABILITY, AccountClassification.ACCOUNTS_PAYABLE, false)
        addNode(suppliersGroup, "210101", "ذمم الموردين التجاريين", "Trade Payables", AccountType.LIABILITY, AccountClassification.ACCOUNTS_PAYABLE, true)

        val taxes = addNode(currentLiab, "2102", "الضرائب المستحقة", "Taxes Payable", AccountType.LIABILITY, AccountClassification.CURRENT_LIABILITY, false)
        addNode(taxes, "210201", "ضريبة القيمة المضافة المستحقة", "VAT Payable", AccountType.LIABILITY, AccountClassification.CURRENT_LIABILITY, true)

        val shortLoans = addNode(currentLiab, "2103", "القروض", "Loans", AccountType.LIABILITY, AccountClassification.SHORT_TERM_LOAN, false)
        addNode(shortLoans, "210301", "قروض وتسهيلات قصيرة الأجل", "Short-Term Loans", AccountType.LIABILITY, AccountClassification.SHORT_TERM_LOAN, true)

        val longTermLiab = addNode(liabilities, "22", "الخصوم طويلة الأجل", "Long-Term Liabilities", AccountType.LIABILITY, AccountClassification.LONG_TERM_LIABILITY, false)
        addNode(longTermLiab, "2201", "قروض وتسهيلات طويلة الأجل", "Long-Term Bank Loans", AccountType.LIABILITY, AccountClassification.LONG_TERM_LIABILITY, true)

        // 3. حقوق الملكية (Equity)
        val equity = addNode(null, "3", "حقوق الملكية", "Equity", AccountType.EQUITY, AccountClassification.GENERAL, false)
        val capitalGroup = addNode(equity, "31", "رأس المال", "Capital", AccountType.EQUITY, AccountClassification.CAPITAL, false)
        addNode(capitalGroup, "3101", "رأس المال المدفوع", "Paid-in Capital", AccountType.EQUITY, AccountClassification.CAPITAL, true)

        val reservesGroup = addNode(equity, "32", "الاحتياطيات", "Reserves", AccountType.EQUITY, AccountClassification.RESERVES, false)
        addNode(reservesGroup, "3201", "الاحتياطي النظامي", "Statutory Reserve", AccountType.EQUITY, AccountClassification.RESERVES, true)

        val retainedGroup = addNode(equity, "33", "الأرباح والخسائر المرحلة", "Retained Earnings & Losses", AccountType.EQUITY, AccountClassification.RETAINED_EARNINGS, false)
        addNode(retainedGroup, "3301", "الأرباح والخسائر المرحلة", "Retained Earnings", AccountType.EQUITY, AccountClassification.RETAINED_EARNINGS, true)

        val netIncomeGroup = addNode(equity, "34", "صافي الربح والخسارة", "Net Profit & Loss", AccountType.EQUITY, AccountClassification.NET_INCOME, false)
        addNode(netIncomeGroup, "3401", "صافي الربح والخسارة للفترة", "Current Year Net Income", AccountType.EQUITY, AccountClassification.NET_INCOME, true)

        // 4. الإيرادات (Revenues)
        val revenues = addNode(null, "4", "الإيرادات", "Revenues", AccountType.REVENUE, AccountClassification.GENERAL, false)
        val salesRev = addNode(revenues, "41", "المبيعات", "Sales", AccountType.REVENUE, AccountClassification.SALES_REVENUE, false)
        addNode(salesRev, "4101", "إيرادات المبيعات", "Sales Revenue", AccountType.REVENUE, AccountClassification.SALES_REVENUE, true)
        addNode(salesRev, "4102", "خصومات ومردودات المبيعات", "Sales Returns & Allowances", AccountType.REVENUE, AccountClassification.SALES_REVENUE, true, normalBalance = NormalBalance.DEBIT)

        val serviceRev = addNode(revenues, "42", "إيرادات الخدمات", "Service Revenues", AccountType.REVENUE, AccountClassification.SERVICE_REVENUE, false)
        addNode(serviceRev, "4201", "إيرادات الخدمات والاستشارات", "Consulting & Service Revenue", AccountType.REVENUE, AccountClassification.SERVICE_REVENUE, true)

        val otherRev = addNode(revenues, "43", "الإيرادات الأخرى", "Other Revenues", AccountType.REVENUE, AccountClassification.OTHER_REVENUE, false)
        addNode(otherRev, "4301", "إيرادات متنوعة وأخرى", "Miscellaneous Other Revenues", AccountType.REVENUE, AccountClassification.OTHER_REVENUE, true)
        addNode(otherRev, "4302", "أرباح فروق العملة", "Foreign Exchange Gains", AccountType.REVENUE, AccountClassification.OTHER_REVENUE, true)
        addNode(otherRev, "4303", "أرباح بيع واستبعاد أصول", "Gain on Asset Disposal", AccountType.REVENUE, AccountClassification.OTHER_REVENUE, true)

        // 5. المصروفات (Expenses)
        val expenses = addNode(null, "5", "المصروفات", "Expenses", AccountType.EXPENSE, AccountClassification.GENERAL, false)
        val adminExp = addNode(expenses, "51", "المصروفات الإدارية", "Administrative Expenses", AccountType.EXPENSE, AccountClassification.ADMIN_EXPENSE, false)
        addNode(adminExp, "5101", "مصروفات إدارية وعمومية", "General & Administrative Expenses", AccountType.EXPENSE, AccountClassification.ADMIN_EXPENSE, true)

        val opExp = addNode(expenses, "52", "المصروفات التشغيلية", "Operating Expenses", AccountType.EXPENSE, AccountClassification.OPERATING_EXPENSE, false)
        addNode(opExp, "5201", "الإيجارات والكهرباء والمرافق", "Rent & Utilities", AccountType.EXPENSE, AccountClassification.OPERATING_EXPENSE, true)
        addNode(opExp, "5202", "مصروف الإهلاك والصيانة", "Depreciation & Maintenance", AccountType.EXPENSE, AccountClassification.OPERATING_EXPENSE, true)
        addNode(opExp, "5203", "خسائر فروق العملة", "Foreign Exchange Losses", AccountType.EXPENSE, AccountClassification.OPERATING_EXPENSE, true)
        addNode(opExp, "5204", "فروق الجرد المخزني", "Inventory Count Variance", AccountType.EXPENSE, AccountClassification.OPERATING_EXPENSE, true)
        addNode(opExp, "5205", "خسائر بيع واستبعاد أصول", "Loss on Asset Disposal", AccountType.EXPENSE, AccountClassification.OPERATING_EXPENSE, true)

        val payrollExp = addNode(expenses, "53", "الرواتب والأجور", "Salaries & Wages", AccountType.EXPENSE, AccountClassification.PAYROLL_EXPENSE, false)
        addNode(payrollExp, "5301", "الرواتب والأجور والبدلات", "Salaries, Wages & Allowances", AccountType.EXPENSE, AccountClassification.PAYROLL_EXPENSE, true)

        val sellingExp = addNode(expenses, "54", "المصروفات البيعية", "Selling Expenses", AccountType.EXPENSE, AccountClassification.SELLING_EXPENSE, false)
        addNode(sellingExp, "5401", "مصروفات البيع والتسويق والشحن", "Selling, Marketing & Freight", AccountType.EXPENSE, AccountClassification.SELLING_EXPENSE, true)

        // 6. تكلفة المبيعات والإنتاج (Cost of Sales & Production)
        val cogsRoot = addNode(null, "6", "تكلفة المبيعات والإنتاج", "Cost of Sales & Production", AccountType.COST_OF_SALES, AccountClassification.GENERAL, false)
        val cogsGroup = addNode(cogsRoot, "61", "تكلفة المبيعات", "Cost of Goods Sold", AccountType.COST_OF_SALES, AccountClassification.COGS, false)
        addNode(cogsGroup, "6101", "تكلفة البضاعة المباعة", "Cost of Goods Sold", AccountType.COST_OF_SALES, AccountClassification.COGS, true)

        val prodGroup = addNode(cogsRoot, "62", "تكلفة الإنتاج", "Production Costs", AccountType.COST_OF_SALES, AccountClassification.PRODUCTION_COST, false)
        addNode(prodGroup, "6201", "تكلفة المواد المباشرة والتصنيع", "Direct Materials & Manufacturing", AccountType.COST_OF_SALES, AccountClassification.PRODUCTION_COST, true)
    }

    suspend fun seedDefaultAccountMappings(companyId: Long) {
        val accountDao = db.accountDao()
        val mappingDao = db.accountMappingDao()
        val accountsByCode = accountDao.getAccountsForCompany(companyId).associateBy { it.code }
        val mainBranchId = db.organizationDao().getAllBranches()
            .firstOrNull { it.companyId == companyId && it.isMain }?.id

        suspend fun linkIfFound(
            type: LinkEntityType,
            role: LinkRole,
            refCode: String,
            refNameAr: String,
            accountCode: String,
            notes: String? = null
        ) {
            val acc = accountsByCode[accountCode] ?: return
            if (!acc.isPostable) return
            if (mappingDao.findDuplicate(companyId, type, refCode, role) != null) return
            mappingDao.insertMapping(
                AccountMappingEntity(
                    companyId = companyId,
                    branchId = mainBranchId,
                    entityType = type,
                    linkRole = role,
                    referenceCode = refCode,
                    referenceNameAr = refNameAr,
                    accountId = acc.id,
                    currencyCode = acc.currencyCode,
                    isDefault = true,
                    isActive = true,
                    notes = notes
                )
            )
        }

        linkIfFound(LinkEntityType.CUSTOMER, LinkRole.PRIMARY_CONTROL, "CUST-DEFAULT", "حساب مراقبة العملاء العام", "110301", "ربط آلي لفواتير المبيعات الآجلة وسندات القبض")
        linkIfFound(LinkEntityType.SUPPLIER, LinkRole.PRIMARY_CONTROL, "SUP-DEFAULT", "حساب مراقبة الموردين العام", "210101", "ربط آلي لفواتير المشتريات الآجلة وسندات الصرف")
        linkIfFound(LinkEntityType.CASHBOX, LinkRole.PRIMARY_CONTROL, "CASH-MAIN", "الصندوق الرئيسي للمنشأة", "110101", "الربط الافتراضي للمقبوضات والمدفوعات النقدية")
        linkIfFound(LinkEntityType.BANK, LinkRole.PRIMARY_CONTROL, "BANK-NCB", "حساب البنك الأهلي الجاري", "110201", "الربط الافتراضي للتحويلات والشيكات البنكية")
        linkIfFound(LinkEntityType.INVENTORY, LinkRole.PRIMARY_CONTROL, "WH-MAIN", "المستودع الرئيسي للبضاعة الجاهزة", "110401", "حساب أصل المخزون في المخزن الرئيسي")
        linkIfFound(LinkEntityType.INVENTORY, LinkRole.COST_OR_EXPENSE, "WH-MAIN", "المستودع الرئيسي للبضاعة الجاهزة", "6101", "حساب تكلفة المبيعات عند الصرف المخزني")
        linkIfFound(LinkEntityType.FIXED_ASSET, LinkRole.PRIMARY_CONTROL, "FA-EQUIP", "مجموعة الأثاث والمعدات المكتبية", "1202", "حساب التكلفة التاريخية للأصل الثابت")
        linkIfFound(LinkEntityType.FIXED_ASSET, LinkRole.ACCUMULATED_DEPRECIATION, "FA-EQUIP", "مجموعة الأثاث والمعدات المكتبية", "1301", "حساب مجمع الإهلاك المتراكم للأصل")
        linkIfFound(LinkEntityType.FIXED_ASSET, LinkRole.COST_OR_EXPENSE, "FA-EQUIP", "مجموعة الأثاث والمعدات المكتبية", "5202", "حساب مصروف الإهلاك الدوري")
    }
}
