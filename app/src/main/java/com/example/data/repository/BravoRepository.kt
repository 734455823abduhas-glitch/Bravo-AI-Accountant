package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.withTransaction
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.backup.BackupManager
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.DatabaseSeeder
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
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.Permission
import com.example.data.local.enums.UserRole
import com.example.domain.engine.AccountLinkingEngine
import com.example.domain.engine.AccountStatementReport
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AccountingException
import com.example.domain.engine.BalanceSheetReport
import com.example.domain.engine.BranchOrCostCenterPnlRow
import com.example.domain.engine.CashFlowReport
import com.example.domain.engine.ChartOfAccountsEngine
import com.example.domain.engine.CoaExcelCodec
import com.example.domain.engine.CoaExcelImportResult
import com.example.domain.engine.CreateAccountCommand
import com.example.domain.engine.CreateBomCommand
import com.example.domain.engine.CreateFixedAssetCommand
import com.example.domain.engine.CreateInventoryItemCommand
import com.example.domain.engine.CreateInvoiceCommand
import com.example.domain.engine.CreateJournalCommand
import com.example.domain.engine.CreatePartyCommand
import com.example.domain.engine.CreateProductionOrderCommand
import com.example.domain.engine.CreateTreasuryCommand
import com.example.domain.engine.CreateVoucherCommand
import com.example.domain.engine.CreateWarehouseCommand
import com.example.domain.engine.DepreciationBatchSummary
import com.example.domain.engine.EquityChangesReport
import com.example.domain.engine.FinancialFileInspector
import com.example.domain.engine.FinancialHealthAnalysis
import com.example.domain.engine.FiscalYearClosingResult
import com.example.domain.engine.FixedAssetsEngine
import com.example.domain.engine.FixedAssetsSummaryReport
import com.example.domain.engine.FxRevaluationResult
import com.example.domain.engine.IncomeStatementReport
import com.example.domain.engine.InspectedFileSummary
import com.example.domain.engine.InventoryEngine
import com.example.domain.engine.InventoryValuationReport
import com.example.domain.engine.InvoicingEngine
import com.example.domain.engine.JournalLineInput
import com.example.domain.engine.ManufacturingCostSummary
import com.example.domain.engine.ManufacturingEngine
import com.example.domain.engine.MonthlyPnlRow
import com.example.domain.engine.OfflineAiFinancialEngine
import com.example.domain.engine.OpeningBalanceEngine
import com.example.domain.engine.PartyAgingRow
import com.example.domain.engine.PartyStatementReport
import com.example.domain.engine.PermissionGuard
import com.example.domain.engine.PostedInvoiceResult
import com.example.domain.engine.ReportExportManager
import com.example.domain.engine.ReportTableData
import com.example.domain.engine.ReportsEngine
import com.example.domain.engine.SalesAndPurchasesSummary
import com.example.domain.engine.SaveOpeningBalanceCommand
import com.example.domain.engine.SecurityEngine
import com.example.domain.engine.StockMovementResult
import com.example.domain.engine.SuggestedDraftVoucher
import com.example.domain.engine.TreasuryAndPartnersEngine
import com.example.domain.engine.TreasuryStatusRow
import com.example.domain.engine.TrialBalanceReport
import com.example.domain.engine.UpdateAccountCommand
import com.example.domain.engine.UpsertAccountMappingCommand
import com.example.domain.future.DefaultReportExportGateway
import com.example.domain.future.ReportExportGateway
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal

private val Context.bravoSessionDataStore by preferencesDataStore(name = "bravo_session_prefs")

class BravoRepository(
    private val context: Context,
    private val db: BravoAccountingDatabase,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        const val DEFAULT_IDLE_TIMEOUT_MS = 5 * 60_000L
        const val DEFAULT_BACKGROUND_GRACE_MS = 15_000L
    }

    private val seeder = DatabaseSeeder(db)
    val permissionGuard = PermissionGuard(db.securityDao())
    val securityEngine = SecurityEngine(db, permissionGuard, clockMs)
    val accountingEngine = AccountingEngine(db, permissionGuard)
    val chartOfAccountsEngine = ChartOfAccountsEngine(db, permissionGuard)
    val openingBalanceEngine = OpeningBalanceEngine(db, permissionGuard, accountingEngine)
    val accountLinkingEngine = AccountLinkingEngine(db, permissionGuard)
    val treasuryEngine = TreasuryAndPartnersEngine(db, permissionGuard, accountingEngine)
    val inventoryEngine = InventoryEngine(db, permissionGuard, accountingEngine)
    val invoicingEngine = InvoicingEngine(db, permissionGuard, accountingEngine, inventoryEngine, treasuryEngine)
    val manufacturingEngine = ManufacturingEngine(db, permissionGuard, accountingEngine, inventoryEngine)
    val fixedAssetsEngine = FixedAssetsEngine(db, permissionGuard, accountingEngine)
    val reportsEngine = ReportsEngine(db, accountingEngine, treasuryEngine)
    val aiEngine = OfflineAiFinancialEngine(db, accountingEngine, reportsEngine)
    val backupManager = BackupManager(db, permissionGuard)
    val reportExportGateway: ReportExportGateway = DefaultReportExportGateway()

    private object PrefKeys {
        val ACTIVE_COMPANY_ID = longPreferencesKey("active_company_id")
        val ACTIVE_BRANCH_ID = longPreferencesKey("active_branch_id")
        // Legacy keys cleaned up during initialization; session state is strictly in-memory
        val LEGACY_ACTIVE_USER_ID = longPreferencesKey("active_user_id")
        val LEGACY_SESSION_UNLOCKED = booleanPreferencesKey("session_unlocked")
    }

    private val _activeUserId = MutableStateFlow<Long?>(null)
    private val _sessionUnlocked = MutableStateFlow(false)
    @Volatile private var lastActivityEpochMs: Long = 0L
    @Volatile private var backgroundedAtEpochMs: Long? = null
    @Volatile var isAwaitingExternalActivity: Boolean = false

    suspend fun initializeDatabase(seedDefaultUsers: Boolean = com.example.BuildConfig.DEBUG) {
        seeder.ensureInitialized(seedDefaultUsers)
        context.bravoSessionDataStore.edit { prefs ->
            prefs.remove(PrefKeys.LEGACY_ACTIVE_USER_ID)
            prefs.remove(PrefKeys.LEGACY_SESSION_UNLOCKED)
        }
    }

    val activeCompanyIdFlow: Flow<Long?> = context.bravoSessionDataStore.data.map { it[PrefKeys.ACTIVE_COMPANY_ID] }
    val activeBranchIdFlow: Flow<Long?> = context.bravoSessionDataStore.data.map { it[PrefKeys.ACTIVE_BRANCH_ID] }
    val activeUserIdFlow: Flow<Long?> = _activeUserId.asStateFlow()
    val sessionUnlockedFlow: Flow<Boolean> = _sessionUnlocked.asStateFlow()

    suspend fun setActiveCompany(companyId: Long) {
        val branches = db.organizationDao().getAllBranches().filter { it.companyId == companyId && it.isActive }
        val defaultBranchId = branches.firstOrNull { it.isMain }?.id ?: branches.firstOrNull()?.id
        context.bravoSessionDataStore.edit { prefs ->
            prefs[PrefKeys.ACTIVE_COMPANY_ID] = companyId
            if (defaultBranchId != null) {
                prefs[PrefKeys.ACTIVE_BRANCH_ID] = defaultBranchId
            } else {
                prefs.remove(PrefKeys.ACTIVE_BRANCH_ID)
            }
        }
    }

    suspend fun setActiveBranch(branchId: Long) {
        context.bravoSessionDataStore.edit { it[PrefKeys.ACTIVE_BRANCH_ID] = branchId }
    }

    suspend fun authenticateUser(username: String, pin: String, companyId: Long?): UserEntity {
        val user = securityEngine.authenticate(username, pin, companyId)
        _activeUserId.value = user.id
        _sessionUnlocked.value = true
        lastActivityEpochMs = clockMs()
        backgroundedAtEpochMs = null
        return user
    }

    suspend fun setupInitialAdmin(
        username: String,
        fullNameAr: String,
        pin: String,
        companyId: Long?
    ): UserEntity {
        val admin = securityEngine.createInitialAdmin(username, fullNameAr, pin, companyId)
        _activeUserId.value = admin.id
        _sessionUnlocked.value = true
        lastActivityEpochMs = clockMs()
        backgroundedAtEpochMs = null
        return admin
    }

    suspend fun switchUserWithPin(targetUserId: Long, pin: String, companyId: Long?): UserEntity {
        val currentUserId = requireActiveAuthenticatedUserId()
        val target = securityEngine.verifyUserSwitch(currentUserId, targetUserId, pin, companyId)
        _activeUserId.value = target.id
        lastActivityEpochMs = clockMs()
        backgroundedAtEpochMs = null
        return target
    }

    fun isSessionUnlockedNow(): Boolean = _sessionUnlocked.value && _activeUserId.value != null

    fun requireActiveAuthenticatedUserId(): Long {
        if (!_sessionUnlocked.value) throw AccountingException.SessionLocked()
        return _activeUserId.value ?: throw AccountingException.SessionLocked()
    }

    fun recordUserActivity() {
        if (_sessionUnlocked.value) {
            lastActivityEpochMs = clockMs()
            backgroundedAtEpochMs = null
        }
    }

    fun onAppBackgrounded() {
        if (_sessionUnlocked.value) {
            backgroundedAtEpochMs = clockMs()
        }
    }

    fun onAppForegrounded(
        backgroundGraceMs: Long = DEFAULT_BACKGROUND_GRACE_MS,
        idleTimeoutMs: Long = DEFAULT_IDLE_TIMEOUT_MS
    ): Boolean {
        if (!_sessionUnlocked.value) return false
        val now = clockMs()
        if (isAwaitingExternalActivity) {
            isAwaitingExternalActivity = false
            backgroundedAtEpochMs = null
            lastActivityEpochMs = now
            return false
        }
        val bgAt = backgroundedAtEpochMs
        val bgExpired = bgAt != null && (now - bgAt) >= backgroundGraceMs
        val idleExpired = lastActivityEpochMs > 0L && (now - lastActivityEpochMs) >= idleTimeoutMs
        if (bgExpired || idleExpired) {
            lockSession()
            return true
        }
        backgroundedAtEpochMs = null
        lastActivityEpochMs = now
        return false
    }

    fun checkIdleTimeout(idleTimeoutMs: Long = DEFAULT_IDLE_TIMEOUT_MS): Boolean {
        if (!_sessionUnlocked.value || isAwaitingExternalActivity) return false
        val now = clockMs()
        if (lastActivityEpochMs > 0L && (now - lastActivityEpochMs) >= idleTimeoutMs) {
            lockSession()
            return true
        }
        return false
    }

    fun lockSession() {
        _sessionUnlocked.value = false
        _activeUserId.value = null
        backgroundedAtEpochMs = null
        isAwaitingExternalActivity = false
    }

    // Reactive Flows
    fun observeCompanies(): Flow<List<CompanyEntity>> = db.organizationDao().observeCompanies()
    fun observeBranches(companyId: Long): Flow<List<BranchEntity>> = db.organizationDao().observeBranches(companyId)
    fun observeCostCenters(companyId: Long): Flow<List<CostCenterEntity>> = db.organizationDao().observeCostCenters(companyId)
    fun observeCurrencies(): Flow<List<CurrencyEntity>> = db.currencyDao().observeCurrencies()
    fun observeExchangeRates(companyId: Long): Flow<List<ExchangeRateEntity>> = db.currencyDao().observeExchangeRates(companyId)
    fun observeFiscalYears(companyId: Long): Flow<List<FiscalYearEntity>> = db.fiscalDao().observeFiscalYears(companyId)
    fun observeFiscalPeriods(companyId: Long): Flow<List<FiscalPeriodEntity>> = db.fiscalDao().observePeriodsForCompany(companyId)
    fun observeAccounts(companyId: Long): Flow<List<AccountEntity>> = db.accountDao().observeAccounts(companyId)
    fun observeOpeningBalanceBatches(companyId: Long): Flow<List<OpeningBalanceBatchWithLines>> =
        db.openingBalanceDao().observeBatchesWithLines(companyId)
    fun observeAccountMappings(companyId: Long): Flow<List<AccountMappingEntity>> =
        db.accountMappingDao().observeMappings(companyId)
    fun observeDocuments(companyId: Long): Flow<List<AccountingDocumentEntity>> = db.journalDao().observeDocuments(companyId)
    fun observeJournalEntries(companyId: Long): Flow<List<JournalEntryWithLines>> = db.journalDao().observeEntriesWithLines(companyId)
    fun observePostedLines(companyId: Long): Flow<List<JournalLineEntity>> = db.journalDao().observePostedLines(companyId)
    fun observeUsers(): Flow<List<UserEntity>> = db.securityDao().observeUsers()
    fun observeAuditLogs(): Flow<List<AuditLogEntity>> = db.securityDao().observeAuditLogs()

    // Phase 3 Reactive Flows
    fun observeCompanySetting(companyId: Long): Flow<CompanySettingEntity?> = db.inventoryDao().observeCompanySetting(companyId)
    fun observeParties(companyId: Long): Flow<List<PartyEntity>> = db.partyTreasuryDao().observeParties(companyId)
    fun observeTreasuryAccounts(companyId: Long): Flow<List<TreasuryAccountEntity>> = db.partyTreasuryDao().observeTreasuryAccounts(companyId)
    fun observeVouchers(companyId: Long): Flow<List<FinancialVoucherEntity>> = db.partyTreasuryDao().observeVouchers(companyId)
    fun observeWarehouses(companyId: Long): Flow<List<WarehouseEntity>> = db.inventoryDao().observeWarehouses(companyId)
    fun observeItems(companyId: Long): Flow<List<InventoryItemEntity>> = db.inventoryDao().observeItems(companyId)
    fun observeStocks(companyId: Long): Flow<List<WarehouseStockEntity>> = db.inventoryDao().observeStocks(companyId)
    fun observeMovements(companyId: Long): Flow<List<StockMovementEntity>> = db.inventoryDao().observeMovements(companyId)
    fun observeTaxes(companyId: Long): Flow<List<TaxEntity>> = db.commercialDao().observeTaxes(companyId)
    fun observeInvoicesWithLines(companyId: Long): Flow<List<InvoiceWithLines>> = db.commercialDao().observeInvoicesWithLines(companyId)
    fun observeBomsWithLines(companyId: Long): Flow<List<BomWithLines>> = db.manufacturingDao().observeBomsWithLines(companyId)
    fun observeProductionOrders(companyId: Long): Flow<List<ProductionOrderEntity>> = db.manufacturingDao().observeProductionOrders(companyId)
    fun observeFixedAssets(companyId: Long): Flow<List<FixedAssetEntity>> = db.fixedAssetDao().observeFixedAssets(companyId)
    fun observeDepreciationRuns(companyId: Long): Flow<List<AssetDepreciationRunEntity>> = db.fixedAssetDao().observeDepreciationRuns(companyId)

    // Organization & Setup Actions
    suspend fun createCompany(
        code: String,
        nameAr: String,
        nameEn: String,
        activityType: ActivityType,
        baseCurrencyCode: String,
        taxNumber: String?,
        userId: Long
    ): CompanyEntity {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_COMPANY_SETUP,
            entityType = "Company"
        )
        if (code.isBlank() || nameAr.isBlank()) {
            throw AccountingException.ValidationError("رمز الشركة والاسم العربي مطلوبان")
        }

        return db.withTransaction {
            val company = CompanyEntity(
                code = code.trim().uppercase(),
                nameAr = nameAr.trim(),
                nameEn = nameEn.trim().ifBlank { nameAr.trim() },
                taxNumber = taxNumber?.trim()?.takeIf { it.isNotEmpty() },
                activityType = activityType,
                baseCurrencyCode = baseCurrencyCode
            )
            val companyId = db.organizationDao().insertCompany(company)

            db.organizationDao().insertBranch(
                BranchEntity(
                    companyId = companyId,
                    code = "BR-01",
                    nameAr = "الفرع الرئيسي",
                    nameEn = "Main Branch",
                    isMain = true
                )
            )
            db.organizationDao().insertCostCenter(
                CostCenterEntity(
                    companyId = companyId,
                    code = "CC-01",
                    nameAr = "الإدارة العامة",
                    nameEn = "General Admin",
                    level = 1
                )
            )
            val year = DateUtils.currentYear()
            val fyId = db.fiscalDao().insertFiscalYear(
                FiscalYearEntity(
                    companyId = companyId,
                    code = "FY-$year",
                    nameAr = "السنة المالية $year",
                    startDate = DateUtils.startOfYear(year),
                    endDate = DateUtils.endOfYear(year),
                    status = FiscalStatus.OPEN
                )
            )
            for (m in 1..12) {
                db.fiscalDao().insertFiscalPeriod(
                    FiscalPeriodEntity(
                        fiscalYearId = fyId,
                        companyId = companyId,
                        periodNumber = m,
                        nameAr = "${DateUtils.arabicMonthName(m)} $year",
                        startDate = DateUtils.startOfMonth(year, m),
                        endDate = DateUtils.endOfMonth(year, m),
                        status = FiscalStatus.OPEN
                    )
                )
            }
            seeder.seedDefaultChartOfAccounts(companyId)
            seeder.seedDefaultAccountMappings(companyId)
            seeder.ensureExtendedErpDefaults(companyId)

            db.securityDao().insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "Company",
                    entityId = companyId.toString(),
                    summaryAr = "تأسيس شركة جديدة: ${company.nameAr} (${company.code}) بعملة ${company.baseCurrencyCode}"
                )
            )
            company.copy(id = companyId)
        }
    }

    suspend fun createBranch(
        companyId: Long,
        code: String,
        nameAr: String,
        address: String?,
        userId: Long
    ) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_COMPANY_SETUP,
            companyId = companyId,
            entityType = "Branch"
        )
        if (code.isBlank() || nameAr.isBlank()) {
            throw AccountingException.ValidationError("رمز الفرع واسمه مطلوبان")
        }
        db.withTransaction {
            val branchId = db.organizationDao().insertBranch(
                BranchEntity(
                    companyId = companyId,
                    code = code.trim().uppercase(),
                    nameAr = nameAr.trim(),
                    nameEn = nameAr.trim(),
                    address = address?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
            db.securityDao().insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "Branch",
                    entityId = branchId.toString(),
                    summaryAr = "إضافة فرع جديد: ${nameAr.trim()} ($code)"
                )
            )
        }
    }

    suspend fun createCostCenter(
        companyId: Long,
        parentId: Long?,
        code: String,
        nameAr: String,
        userId: Long
    ) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_COMPANY_SETUP,
            companyId = companyId,
            entityType = "CostCenter"
        )
        if (code.isBlank() || nameAr.isBlank()) {
            throw AccountingException.ValidationError("رمز مركز التكلفة واسمه مطلوبان")
        }
        db.withTransaction {
            val parentLevel = parentId?.let { db.organizationDao().getCostCenterById(it)?.level } ?: 0
            val ccId = db.organizationDao().insertCostCenter(
                CostCenterEntity(
                    companyId = companyId,
                    parentId = parentId,
                    code = code.trim().uppercase(),
                    nameAr = nameAr.trim(),
                    nameEn = nameAr.trim(),
                    level = parentLevel + 1
                )
            )
            db.securityDao().insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "CostCenter",
                    entityId = ccId.toString(),
                    summaryAr = "إضافة مركز تكلفة: ${nameAr.trim()} ($code)"
                )
            )
        }
    }

    suspend fun addExchangeRate(
        companyId: Long,
        fromCurrencyCode: String,
        toCurrencyCode: String,
        rate: BigDecimal,
        effectiveDate: Long,
        notes: String?,
        userId: Long
    ) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_EXCHANGE_RATES,
            companyId = companyId,
            entityType = "ExchangeRate"
        )
        if (!DecimalMath.isPositive(rate)) {
            throw AccountingException.ValidationError("سعر الصرف يجب أن يكون أكبر من صفر")
        }
        if (fromCurrencyCode == toCurrencyCode) {
            throw AccountingException.ValidationError("لا يمكن تسجيل سعر صرف للعملة نفسها")
        }
        db.withTransaction {
            val id = db.currencyDao().insertExchangeRate(
                ExchangeRateEntity(
                    companyId = companyId,
                    fromCurrencyCode = fromCurrencyCode,
                    toCurrencyCode = toCurrencyCode,
                    rate = DecimalMath.scaleRate(rate),
                    effectiveDate = effectiveDate,
                    createdByUserId = actor.id,
                    notes = notes?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
            db.securityDao().insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "ExchangeRate",
                    entityId = id.toString(),
                    summaryAr = "اعتماد سعر صرف تاريخي: 1 $fromCurrencyCode = ${DecimalMath.formatRate(rate)} $toCurrencyCode"
                )
            )
        }
    }

    suspend fun postFxRevaluation(
        companyId: Long,
        branchId: Long,
        accountId: Long,
        foreignCurrencyCode: String,
        newRate: BigDecimal,
        revaluationDate: Long,
        userId: Long
    ): FxRevaluationResult = accountingEngine.postFxRevaluation(
        companyId = companyId,
        branchId = branchId,
        accountId = accountId,
        foreignCurrencyCode = foreignCurrencyCode,
        newRate = newRate,
        revaluationDate = revaluationDate,
        userId = userId
    )

    // Users & Security Actions
    suspend fun createUser(
        username: String,
        fullNameAr: String,
        role: UserRole,
        pin: String,
        customPermissions: Set<Permission>? = null,
        actorUserId: Long,
        companyId: Long? = null
    ): UserEntity = securityEngine.createUser(username, fullNameAr, role, pin, customPermissions, actorUserId, companyId)

    suspend fun updateUserPermissionsAndStatus(
        targetUserId: Long,
        role: UserRole,
        customPermissions: Set<Permission>?,
        isActive: Boolean,
        newPin: String? = null,
        actorUserId: Long,
        companyId: Long? = null
    ): UserEntity = securityEngine.updateUserPermissionsAndStatus(targetUserId, role, customPermissions, isActive, newPin, actorUserId, companyId)

    suspend fun changeOwnPin(
        userId: Long,
        currentPin: String,
        newPin: String,
        companyId: Long? = null
    ) = securityEngine.changeOwnPin(userId, currentPin, newPin, companyId)

    // Chart of Accounts, Journals & Periods
    suspend fun suggestNextAccountCode(companyId: Long, parentId: Long?): String =
        chartOfAccountsEngine.suggestNextCode(companyId, parentId)

    suspend fun createAccount(command: CreateAccountCommand): AccountEntity =
        chartOfAccountsEngine.createAccount(command)

    suspend fun updateAccount(command: UpdateAccountCommand): AccountEntity =
        chartOfAccountsEngine.updateAccount(command)

    suspend fun setAccountActive(accountId: Long, isActive: Boolean, userId: Long) =
        chartOfAccountsEngine.setAccountActive(accountId, isActive, userId)

    suspend fun deleteAccount(accountId: Long, userId: Long) =
        chartOfAccountsEngine.deleteAccount(accountId, userId)

    fun exportCoaTemplateExcel(): ByteArray =
        CoaExcelCodec.exportTemplateXlsx()

    suspend fun exportCoaExcel(companyId: Long, userId: Long): ByteArray =
        chartOfAccountsEngine.exportChartOfAccountsExcel(companyId, userId)

    suspend fun importCoaExcel(
        companyId: Long,
        bytes: ByteArray,
        updateExisting: Boolean,
        userId: Long
    ): CoaExcelImportResult =
        chartOfAccountsEngine.importChartOfAccountsExcel(companyId, bytes, updateExisting, userId)

    suspend fun saveOpeningBalanceDraft(command: SaveOpeningBalanceCommand): OpeningBalanceBatchWithLines =
        openingBalanceEngine.saveDraftBatch(command)

    suspend fun approveOpeningBalance(
        batchId: Long,
        postOpeningEntry: Boolean,
        userId: Long
    ): OpeningBalanceBatchWithLines =
        openingBalanceEngine.approveBatch(batchId, postOpeningEntry, userId)

    suspend fun deleteOpeningBalanceDraft(batchId: Long, userId: Long) =
        openingBalanceEngine.deleteDraftBatch(batchId, userId)

    suspend fun upsertAccountMapping(command: UpsertAccountMappingCommand): AccountMappingEntity =
        accountLinkingEngine.upsertMapping(command)

    suspend fun setAccountMappingActive(mappingId: Long, isActive: Boolean, userId: Long) =
        accountLinkingEngine.setMappingActive(mappingId, isActive, userId)

    suspend fun deleteAccountMapping(mappingId: Long, userId: Long) =
        accountLinkingEngine.deleteMapping(mappingId, userId)

    suspend fun createJournalEntry(command: CreateJournalCommand): JournalEntryWithLines =
        accountingEngine.createJournalEntry(command)

    suspend fun updateDraftEntry(
        entryId: Long,
        entryDate: Long,
        description: String,
        lines: List<JournalLineInput>,
        userId: Long
    ): JournalEntryWithLines =
        accountingEngine.updateDraftEntry(entryId, entryDate, description, lines, userId)

    suspend fun deleteDraftEntry(entryId: Long, userId: Long) =
        accountingEngine.deleteDraftEntry(entryId, userId)

    suspend fun postJournalEntry(entryId: Long, userId: Long): JournalEntryWithLines =
        accountingEngine.postJournalEntry(entryId, userId)

    suspend fun reverseJournalEntry(
        entryId: Long,
        reason: String,
        reversalDate: Long,
        userId: Long
    ): JournalEntryWithLines =
        accountingEngine.reverseJournalEntry(entryId, reason, reversalDate, userId)

    suspend fun closeFiscalPeriod(periodId: Long, userId: Long) =
        accountingEngine.closeFiscalPeriod(periodId, userId)

    suspend fun reopenFiscalPeriod(periodId: Long, userId: Long) =
        accountingEngine.reopenFiscalPeriod(periodId, userId)

    suspend fun closeFiscalYear(
        fiscalYearId: Long,
        retainedEarningsAccountId: Long? = null,
        userId: Long
    ): FiscalYearClosingResult = accountingEngine.closeFiscalYear(fiscalYearId, retainedEarningsAccountId, userId)

    // Company Settings & Operational ERP Engines
    suspend fun updateCompanySettings(
        companyId: Long,
        allowNegativeStock: Boolean,
        enforceCreditLimit: Boolean,
        defaultVatPercent: BigDecimal,
        aiCloudEndpointHint: String,
        aiCloudEnabled: Boolean,
        userId: Long
    ): CompanySettingEntity = inventoryEngine.updateCompanySettings(
        companyId, allowNegativeStock, enforceCreditLimit, defaultVatPercent, aiCloudEndpointHint, aiCloudEnabled, userId
    )

    suspend fun createParty(cmd: CreatePartyCommand): PartyEntity = treasuryEngine.createParty(cmd)
    suspend fun createTreasuryAccount(cmd: CreateTreasuryCommand): TreasuryAccountEntity = treasuryEngine.createTreasuryAccount(cmd)
    suspend fun computeTreasuryBalanceBase(companyId: Long, treasuryId: Long): BigDecimal =
        treasuryEngine.computeTreasuryBalanceBase(companyId, treasuryId)
    suspend fun computePartyBalanceBase(companyId: Long, partyId: Long): BigDecimal =
        treasuryEngine.computePartyBalanceBase(companyId, partyId)
    suspend fun saveDraftVoucher(cmd: CreateVoucherCommand): FinancialVoucherEntity =
        treasuryEngine.saveDraftVoucher(cmd)
    suspend fun postDraftVoucher(voucherId: Long, userId: Long, allowOverdraft: Boolean = false): Pair<FinancialVoucherEntity, JournalEntryWithLines> =
        treasuryEngine.postDraftVoucher(voucherId, userId, allowOverdraft)
    suspend fun deleteDraftVoucher(voucherId: Long, userId: Long) =
        treasuryEngine.deleteDraftVoucher(voucherId, userId)
    suspend fun createAndPostVoucher(cmd: CreateVoucherCommand): Pair<FinancialVoucherEntity, JournalEntryWithLines> =
        treasuryEngine.createAndPostVoucher(cmd)
    suspend fun reconcileBankVoucher(voucherId: Long, reconciled: Boolean, userId: Long): FinancialVoucherEntity =
        treasuryEngine.reconcileBankVoucher(voucherId, reconciled, userId)

    suspend fun createTax(companyId: Long, code: String, nameAr: String, ratePercent: BigDecimal, userId: Long): TaxEntity =
        invoicingEngine.createTax(companyId, code, nameAr, ratePercent, userId)

    suspend fun saveDraftInvoice(cmd: CreateInvoiceCommand): InvoiceWithLines =
        invoicingEngine.saveDraftInvoice(cmd)
    suspend fun postDraftInvoice(invoiceId: Long, userId: Long, allowOverdraft: Boolean = false): PostedInvoiceResult =
        invoicingEngine.postDraftInvoice(invoiceId, userId, allowOverdraft)
    suspend fun deleteDraftInvoice(invoiceId: Long, userId: Long) =
        invoicingEngine.deleteDraftInvoice(invoiceId, userId)
    suspend fun createAndPostInvoice(cmd: CreateInvoiceCommand): PostedInvoiceResult =
        invoicingEngine.createAndPostInvoice(cmd)

    suspend fun createWarehouse(cmd: CreateWarehouseCommand): WarehouseEntity = inventoryEngine.createWarehouse(cmd)
    suspend fun createItem(cmd: CreateInventoryItemCommand): InventoryItemEntity = inventoryEngine.createItem(cmd)

    suspend fun transferStock(
        companyId: Long,
        branchId: Long,
        fromWarehouseId: Long,
        toWarehouseId: Long,
        itemId: Long,
        quantityInBaseUnit: BigDecimal,
        transferDate: Long,
        notes: String,
        userId: Long,
        idempotencyKey: String? = null
    ): Pair<StockMovementResult, StockMovementResult> = inventoryEngine.transferStock(
        companyId, branchId, fromWarehouseId, toWarehouseId, itemId, quantityInBaseUnit, transferDate, notes, userId, idempotencyKey
    )

    suspend fun postStockCountAdjustment(
        companyId: Long,
        branchId: Long,
        warehouseId: Long,
        itemId: Long,
        countedQtyBase: BigDecimal,
        unitCostOverrideBase: BigDecimal?,
        adjustmentDate: Long,
        notes: String,
        userId: Long,
        varianceAccountId: Long? = null
    ): StockMovementResult = inventoryEngine.postStockCountAdjustment(
        companyId, branchId, warehouseId, itemId, countedQtyBase, unitCostOverrideBase, adjustmentDate, notes, userId, varianceAccountId
    )

    suspend fun createBom(cmd: CreateBomCommand): BomWithLines = manufacturingEngine.createBom(cmd)
    suspend fun createProductionOrder(cmd: CreateProductionOrderCommand): ProductionOrderEntity =
        manufacturingEngine.createProductionOrder(cmd)

    suspend fun releaseProductionOrder(orderId: Long, issueDate: Long, userId: Long): ProductionOrderEntity =
        manufacturingEngine.releaseAndIssueMaterials(orderId, issueDate, userId)

    suspend fun completeProductionOrder(
        orderId: Long,
        actualGoodQty: BigDecimal,
        scrapQty: BigDecimal,
        actualOverheadBase: BigDecimal?,
        completionDate: Long,
        userId: Long
    ): ProductionOrderEntity = manufacturingEngine.completeProductionOrder(
        orderId, actualGoodQty, scrapQty, actualOverheadBase, completionDate, userId
    )

    suspend fun registerFixedAsset(cmd: CreateFixedAssetCommand): FixedAssetEntity = fixedAssetsEngine.registerAsset(cmd)
    suspend fun runMonthlyDepreciation(
        companyId: Long,
        periodKey: String,
        runDate: Long,
        targetAssetId: Long? = null,
        userId: Long
    ): DepreciationBatchSummary = fixedAssetsEngine.runMonthlyDepreciation(companyId, periodKey, runDate, targetAssetId, userId)

    suspend fun disposeFixedAsset(
        assetId: Long,
        disposalDate: Long,
        proceedsBase: BigDecimal,
        proceedsAccountId: Long?,
        userId: Long
    ): Pair<FixedAssetEntity, JournalEntryWithLines> =
        fixedAssetsEngine.disposeAsset(assetId, disposalDate, proceedsBase, proceedsAccountId, userId)

    // Comprehensive Reporting Suite
    suspend fun computeTrialBalance(companyId: Long, fromDate: Long, toDate: Long): TrialBalanceReport =
        accountingEngine.computeTrialBalance(companyId, fromDate, toDate)

    suspend fun generateAccountStatement(companyId: Long, accountId: Long, fromDate: Long, toDate: Long): AccountStatementReport =
        reportsEngine.generateAccountStatement(companyId, accountId, fromDate, toDate)

    suspend fun generateGeneralLedger(companyId: Long, fromDate: Long, toDate: Long): List<AccountStatementReport> =
        reportsEngine.generateGeneralLedger(companyId, fromDate, toDate)

    suspend fun generateIncomeStatement(companyId: Long, fromDate: Long, toDate: Long): IncomeStatementReport =
        reportsEngine.generateIncomeStatement(companyId, fromDate, toDate)

    suspend fun generateBalanceSheet(companyId: Long, asOfDate: Long): BalanceSheetReport =
        reportsEngine.generateBalanceSheet(companyId, asOfDate)

    suspend fun generateCashFlowStatement(companyId: Long, fromDate: Long, toDate: Long): CashFlowReport =
        reportsEngine.generateCashFlowStatement(companyId, fromDate, toDate)

    suspend fun generateEquityChanges(companyId: Long, fromDate: Long, toDate: Long): EquityChangesReport =
        reportsEngine.generateEquityChanges(companyId, fromDate, toDate)

    suspend fun generateMonthlyPnl(companyId: Long, year: Int): List<MonthlyPnlRow> =
        reportsEngine.generateMonthlyPnl(companyId, year)

    suspend fun generateSalesAndPurchasesSummary(companyId: Long, fromDate: Long, toDate: Long): SalesAndPurchasesSummary =
        reportsEngine.generateSalesAndPurchasesSummary(companyId, fromDate, toDate)

    suspend fun generateInventoryValuationReport(companyId: Long): InventoryValuationReport =
        reportsEngine.generateInventoryValuationReport(companyId)

    suspend fun generateTreasuryStatusReport(companyId: Long): List<TreasuryStatusRow> =
        reportsEngine.generateTreasuryStatusReport(companyId)

    suspend fun generateBranchPnlReport(companyId: Long, fromDate: Long, toDate: Long): List<BranchOrCostCenterPnlRow> =
        reportsEngine.generateBranchPnlReport(companyId, fromDate, toDate)

    suspend fun generateCostCenterPnlReport(companyId: Long, fromDate: Long, toDate: Long): List<BranchOrCostCenterPnlRow> =
        reportsEngine.generateCostCenterPnlReport(companyId, fromDate, toDate)

    suspend fun generateManufacturingReport(companyId: Long): ManufacturingCostSummary =
        reportsEngine.generateManufacturingReport(companyId)

    suspend fun generateFixedAssetsReport(companyId: Long): FixedAssetsSummaryReport =
        reportsEngine.generateFixedAssetsReport(companyId)

    suspend fun computeCustomerAging(companyId: Long, asOfDate: Long): List<PartyAgingRow> =
        reportsEngine.computeCustomerAging(companyId, asOfDate)

    suspend fun computeSupplierAging(companyId: Long, asOfDate: Long): List<PartyAgingRow> =
        reportsEngine.computeSupplierAging(companyId, asOfDate)

    suspend fun generatePartyStatement(companyId: Long, partyId: Long, fromDate: Long, toDate: Long): PartyStatementReport =
        reportsEngine.generatePartyStatement(companyId, partyId, fromDate, toDate)

    // AI Financial Advisor + Local Document Inspection
    suspend fun runFullAiAudit(companyId: Long, fromDate: Long, toDate: Long): FinancialHealthAnalysis =
        aiEngine.runFullFinancialAudit(companyId, fromDate, toDate)

    suspend fun createDraftFromAiSuggestion(
        companyId: Long,
        branchId: Long,
        currencyCode: String,
        suggestion: SuggestedDraftVoucher,
        userId: Long
    ): JournalEntryWithLines = aiEngine.createDraftFromSuggestion(companyId, branchId, currencyCode, suggestion, userId)

    fun inspectFinancialFile(uri: Uri, displayName: String): InspectedFileSummary =
        FinancialFileInspector.inspectUri(context, uri, displayName)

    fun exportReportPdfBytes(data: ReportTableData): ByteArray = ReportExportManager.generatePdfBytes(data)
    fun exportReportXlsxBytes(data: ReportTableData): ByteArray = ReportExportManager.generateXlsxBytes(data)

    // Backup & Restore v3
    suspend fun exportBackupJson(userId: Long): String =
        backupManager.exportBackupJson(userId)

    suspend fun restoreBackupJson(rawJson: String, userId: Long) =
        backupManager.restoreBackupJson(rawJson, userId)
}
