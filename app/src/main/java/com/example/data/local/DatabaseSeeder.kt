package com.example.data.local

import androidx.room.withTransaction
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.core.security.SecurityUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BranchEntity
import com.example.data.local.entity.CompanyEntity
import com.example.data.local.entity.CostCenterEntity
import com.example.data.local.entity.CurrencyEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.FiscalPeriodEntity
import com.example.data.local.entity.FiscalYearEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.NormalBalance
import com.example.data.local.enums.UserRole

/**
 * Seeds foundational ERP configuration (currencies, RBAC users, default company,
 * 12-month fiscal year, and multi-level hierarchical Chart of Accounts) atomically on first launch.
 */
class DatabaseSeeder(private val db: BravoAccountingDatabase) {

    suspend fun ensureInitialized() {
        db.withTransaction {
            if (db.organizationDao().getAllCompanies().isNotEmpty()) {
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

            // 2. Default Users (RBAC roles)
            val adminId = db.securityDao().insertUser(
                UserEntity(
                    username = "admin",
                    fullNameAr = "مدير النظام الرئيسي",
                    role = UserRole.ADMIN,
                    pinHash = SecurityUtils.sha256("0000")
                )
            )
            db.securityDao().insertUser(
                UserEntity(
                    username = "chief",
                    fullNameAr = "رئيس الحسابات",
                    role = UserRole.CHIEF_ACCOUNTANT,
                    pinHash = SecurityUtils.sha256("1111")
                )
            )
            db.securityDao().insertUser(
                UserEntity(
                    username = "accountant",
                    fullNameAr = "محاسب قيود",
                    role = UserRole.ACCOUNTANT,
                    pinHash = SecurityUtils.sha256("2222")
                )
            )
            db.securityDao().insertUser(
                UserEntity(
                    username = "auditor",
                    fullNameAr = "مراجع داخلي",
                    role = UserRole.AUDITOR,
                    pinHash = SecurityUtils.sha256("3333")
                )
            )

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

            // 7. Standard Multi-Level ERP Chart of Accounts (Unlimited Depth Ready)
            seedDefaultChartOfAccounts(companyId)

            db.securityDao().insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = adminId,
                    username = "admin",
                    action = AuditAction.CREATE,
                    entityType = "SystemInit",
                    entityId = companyId.toString(),
                    summaryAr = "تهيئة النظام المحاسبي الأساسي وشجرة الحسابات والفترات المالية للسنة $currentYear"
                )
            )
        }
    }

    suspend fun seedDefaultChartOfAccounts(companyId: Long) {
        val accountDao = db.accountDao()

        suspend fun addNode(
            parent: AccountEntity?,
            code: String,
            nameAr: String,
            nameEn: String,
            type: AccountType,
            isPostable: Boolean,
            requireCostCenter: Boolean = false,
            isSystemAccount: Boolean = true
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
                normalBalance = type.defaultNormalBalance,
                isPostable = isPostable,
                requireCostCenter = requireCostCenter,
                isSystemAccount = isSystemAccount
            )
            val id = accountDao.insertAccount(entity)
            return entity.copy(id = id)
        }

        // Level 1: 1 Assets
        val assets = addNode(null, "1", "الأصول", "Assets", AccountType.ASSET, false)
        val currentAssets = addNode(assets, "11", "الأصول المتداولة", "Current Assets", AccountType.ASSET, false)
        val cashAndBanks = addNode(currentAssets, "1101", "النقدية والبنوك", "Cash & Banks", AccountType.ASSET, false)
        addNode(cashAndBanks, "110101", "الصندوق الرئيسي", "Main Cashbox", AccountType.ASSET, true)
        addNode(cashAndBanks, "110102", "البنك الأهلي - جاري", "National Bank Current", AccountType.ASSET, true)
        val receivables = addNode(currentAssets, "1102", "العملاء والذمم المدينة", "Accounts Receivable", AccountType.ASSET, false)
        addNode(receivables, "110201", "ذمم العملاء التجاريين", "Trade Receivables", AccountType.ASSET, true)
        val inventory = addNode(currentAssets, "1103", "المخزون السلعي", "Inventory", AccountType.ASSET, false)
        addNode(inventory, "110301", "مخزون البضاعة الجاهزة", "Finished Goods Inventory", AccountType.ASSET, true)
        val fixedAssets = addNode(assets, "12", "الأصول غير المتداولة", "Non-Current Assets", AccountType.ASSET, false)
        addNode(fixedAssets, "1201", "الأثاث والمعدات", "Furniture & Equipment", AccountType.ASSET, true)

        // Level 1: 2 Liabilities
        val liabilities = addNode(null, "2", "الالتزامات", "Liabilities", AccountType.LIABILITY, false)
        val currentLiab = addNode(liabilities, "21", "الالتزامات المتداولة", "Current Liabilities", AccountType.LIABILITY, false)
        val payables = addNode(currentLiab, "2101", "الموردون والذمم الدائنة", "Accounts Payable", AccountType.LIABILITY, false)
        addNode(payables, "210101", "ذمم الموردين", "Trade Payables", AccountType.LIABILITY, true)
        val taxes = addNode(currentLiab, "2102", "الضرائب المستحقة", "Taxes Payable", AccountType.LIABILITY, false)
        addNode(taxes, "210201", "ضريبة القيمة المضافة المستحقة", "VAT Payable", AccountType.LIABILITY, true)

        // Level 1: 3 Equity
        val equity = addNode(null, "3", "حقوق الملكية", "Equity", AccountType.EQUITY, false)
        addNode(equity, "3101", "رأس المال المدفوع", "Paid-in Capital", AccountType.EQUITY, true)
        addNode(equity, "3102", "الأرباح المبقاة", "Retained Earnings", AccountType.EQUITY, true)

        // Level 1: 4 Revenues
        val revenues = addNode(null, "4", "الإيرادات", "Revenues", AccountType.REVENUE, false)
        val salesRev = addNode(revenues, "41", "إيرادات النشاط الرئيسي", "Operating Revenues", AccountType.REVENUE, false)
        addNode(salesRev, "4101", "إيرادات المبيعات", "Sales Revenue", AccountType.REVENUE, true)
        addNode(salesRev, "4102", "إيرادات الخدمات الاستشارية", "Service Revenue", AccountType.REVENUE, true)

        // Level 1: 5 Expenses
        val expenses = addNode(null, "5", "المصروفات", "Expenses", AccountType.EXPENSE, false)
        val cogs = addNode(expenses, "51", "تكلفة الإيرادات", "Cost of Revenue", AccountType.EXPENSE, false)
        addNode(cogs, "5101", "تكلفة البضاعة المباعة", "Cost of Goods Sold", AccountType.EXPENSE, true)
        val opex = addNode(expenses, "52", "المصروفات الإدارية والعمومية", "G&A Expenses", AccountType.EXPENSE, false)
        addNode(opex, "5201", "الرواتب والأجور", "Salaries & Wages", AccountType.EXPENSE, true)
        addNode(opex, "5202", "الإيجارات والمرافق", "Rent & Utilities", AccountType.EXPENSE, true)
        addNode(opex, "5203", "مصروفات تشغيلية متنوعة", "Misc Operating Expenses", AccountType.EXPENSE, true)
    }
}
