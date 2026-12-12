package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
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
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.DepreciationMethod
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.InvoiceType
import com.example.data.local.enums.ItemType
import com.example.data.local.enums.LinkEntityType
import com.example.data.local.enums.LinkRole
import com.example.data.local.enums.NormalBalance
import com.example.data.local.enums.PartyType
import com.example.data.local.enums.PaymentMethod
import com.example.data.local.enums.Permission
import com.example.data.local.enums.TreasuryType
import com.example.data.local.enums.UserRole
import com.example.data.local.enums.VoucherType
import com.example.data.repository.BravoRepository
import com.example.domain.engine.AccountStatementReport
import com.example.domain.engine.BomLineInput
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
import com.example.domain.engine.FinancialFileInspector
import com.example.domain.engine.FinancialHealthAnalysis
import com.example.domain.engine.InspectedFileSummary
import com.example.domain.engine.InvoiceLineInput
import com.example.domain.engine.JournalLineInput
import com.example.domain.engine.OpeningBalanceLineInput
import com.example.domain.engine.ReportExportManager
import com.example.domain.engine.ReportTableBuilder
import com.example.domain.engine.ReportTableData
import com.example.domain.engine.SaveOpeningBalanceCommand
import com.example.domain.engine.SuggestedDraftVoucher
import com.example.domain.engine.TrialBalanceReport
import com.example.domain.engine.UpdateAccountCommand
import com.example.domain.engine.UpsertAccountMappingCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class BravoViewModel(application: Application) : AndroidViewModel(application) {

    private val db = BravoAccountingDatabase.getInstance(application)
    val repository = BravoRepository(application, db)

    private val isInitialized = MutableStateFlow(false)
    private val trialBalanceState = MutableStateFlow<TrialBalanceReport?>(null)
    private val reportsBundleState = MutableStateFlow(ComprehensiveReportsBundle())
    private val statementAccountState = MutableStateFlow<AccountEntity?>(null)
    private val statementLinesState = MutableStateFlow<List<JournalLineEntity>>(emptyList())
    private val detailedStatementState = MutableStateFlow<AccountStatementReport?>(null)
    private val aiAnalysisState = MutableStateFlow<FinancialHealthAnalysis?>(null)
    private val isAiRunningState = MutableStateFlow(false)
    private val inspectedFileState = MutableStateFlow<InspectedFileSummary?>(null)
    private val inspectedPdfBitmapState = MutableStateFlow<Bitmap?>(null)
    private val snackbarState = MutableStateFlow<Pair<String, Boolean>?>(null)

    init {
        viewModelScope.launch {
            repository.initializeDatabase()
            val companies = repository.observeCompanies().first()
            if (repository.activeCompanyIdFlow.first() == null && companies.isNotEmpty()) {
                repository.setActiveCompany(companies.first().id)
            }
            // Never auto-activate any user across startup; always require PIN authentication
            isInitialized.value = true
            refreshAllReports()
        }

        // Auto-lock periodically when user stays idle while unlocked
        viewModelScope.launch {
            while (isActive) {
                delay(10_000L)
                if (repository.checkIdleTimeout()) {
                    showMessage("تم قفل الجلسة تلقائياً بعد انتهاء مهلة عدم النشاط", isError = true)
                }
            }
        }

        // Automatically lock if the authenticated active user is deactivated or removed
        viewModelScope.launch {
            combine(
                repository.sessionUnlockedFlow,
                repository.activeUserIdFlow,
                repository.observeUsers()
            ) { unlocked, activeId, users ->
                unlocked && (activeId == null || users.none { it.id == activeId && it.isActive })
            }.collect { shouldLock ->
                if (shouldLock) {
                    repository.lockSession()
                }
            }
        }
    }

    private val sessionFlow = combine(
        repository.observeCompanies(),
        repository.activeCompanyIdFlow,
        repository.activeBranchIdFlow,
        repository.observeUsers(),
        repository.activeUserIdFlow
    ) { companies, activeCompanyId, activeBranchId, users, activeUserId ->
        val company = companies.firstOrNull { it.id == activeCompanyId } ?: companies.firstOrNull()
        val user = activeUserId?.let { uid -> users.firstOrNull { it.id == uid && it.isActive } }
        SessionSlice(companies, company, activeBranchId, users, user)
    }

    private val companyDataFlow = sessionFlow.flatMapLatest { slice ->
        val cid = slice.activeCompany?.id
        if (cid == null) {
            flowOf(CompanyDataSlice())
        } else {
            val baseA = combine(
                repository.observeBranches(cid),
                repository.observeCostCenters(cid),
                repository.observeExchangeRates(cid),
                repository.observeFiscalYears(cid),
                repository.observeFiscalPeriods(cid)
            ) { branches, ccs, rates, years, periods ->
                CompanySetupPart(branches, ccs, rates, years, periods)
            }
            val baseB = combine(
                repository.observeAccounts(cid),
                repository.observeDocuments(cid),
                repository.observeJournalEntries(cid),
                repository.observePostedLines(cid)
            ) { accounts, docs, entries, postedLines ->
                CompanyLedgerPart(accounts, docs, entries, postedLines)
            }
            val baseC = combine(
                repository.observeOpeningBalanceBatches(cid),
                repository.observeAccountMappings(cid),
                repository.observeCompanySetting(cid)
            ) { batches, mappings, setting ->
                Triple(batches, mappings, setting)
            }
            val opsA = combine(
                repository.observeParties(cid),
                repository.observeTreasuryAccounts(cid),
                repository.observeVouchers(cid),
                repository.observeWarehouses(cid),
                repository.observeItems(cid)
            ) { parties, treasuries, vouchers, warehouses, items ->
                OpsPartA(parties, treasuries, vouchers, warehouses, items)
            }
            val opsB = combine(
                repository.observeStocks(cid),
                repository.observeMovements(cid),
                repository.observeTaxes(cid),
                repository.observeInvoicesWithLines(cid)
            ) { stocks, movements, taxes, invoices ->
                OpsPartB(stocks, movements, taxes, invoices)
            }
            val opsC = combine(
                repository.observeBomsWithLines(cid),
                repository.observeProductionOrders(cid),
                repository.observeFixedAssets(cid),
                repository.observeDepreciationRuns(cid)
            ) { boms, orders, assets, depRuns ->
                OpsPartC(boms, orders, assets, depRuns)
            }

            val coreJoined = combine(baseA, baseB, baseC) { setup, ledger, phase2 ->
                Triple(setup, ledger, phase2)
            }
            val opsJoined = combine(opsA, opsB, opsC) { a, b, c ->
                Triple(a, b, c)
            }

            combine(coreJoined, opsJoined) { (setup, ledger, phase2), (a, b, c) ->
                val activeBranch = setup.branches.firstOrNull { it.id == slice.activeBranchId }
                    ?: setup.branches.firstOrNull { it.isMain }
                    ?: setup.branches.firstOrNull()
                CompanyDataSlice(
                    branches = setup.branches,
                    activeBranch = activeBranch,
                    costCenters = setup.costCenters,
                    companySetting = phase2.third,
                    exchangeRates = setup.exchangeRates,
                    fiscalYears = setup.fiscalYears,
                    fiscalPeriods = setup.fiscalPeriods,
                    accounts = ledger.accounts,
                    openingBalanceBatches = phase2.first,
                    accountMappings = phase2.second,
                    documents = ledger.documents,
                    journalEntries = ledger.entries,
                    postedLines = ledger.postedLines,
                    parties = a.parties,
                    treasuryAccounts = a.treasuries,
                    vouchers = a.vouchers,
                    warehouses = a.warehouses,
                    items = a.items,
                    stocks = b.stocks,
                    movements = b.movements,
                    taxes = b.taxes,
                    invoices = b.invoices,
                    boms = c.boms,
                    productionOrders = c.orders,
                    fixedAssets = c.assets,
                    depreciationRuns = c.depRuns
                )
            }
        }
    }

    private val metaFlow = combine(
        isInitialized,
        repository.sessionUnlockedFlow,
        repository.observeCurrencies(),
        repository.observeAuditLogs(),
        snackbarState
    ) { ready, unlocked, currencies, logs, snack ->
        MetaSlice(ready, unlocked, currencies, logs, snack)
    }

    private val reportUiFlow = combine(
        trialBalanceState,
        reportsBundleState,
        statementAccountState,
        statementLinesState,
        detailedStatementState
    ) { tb, bundle, acc, lines, detailed ->
        ReportUiSlice(tb, bundle, acc, lines, detailed)
    }

    private val aiUiFlow = combine(
        aiAnalysisState,
        isAiRunningState,
        inspectedFileState,
        inspectedPdfBitmapState
    ) { analysis, running, file, bmp ->
        AiUiSlice(analysis, running, file, bmp)
    }

    val uiState: StateFlow<BravoUiState> = combine(
        sessionFlow,
        companyDataFlow,
        metaFlow,
        reportUiFlow,
        aiUiFlow
    ) { session, data, meta, rep, ai ->
        val tree = repository.chartOfAccountsEngine.buildTreeNodes(data.accounts, data.postedLines)
        val carryForwardIds = data.documents.asSequence()
            .filter { it.referenceNo?.startsWith(com.example.domain.engine.AccountingEngine.CARRY_FORWARD_REF_PREFIX) == true }
            .mapNotNull { it.journalEntryId }
            .toSet()
        val summary = repository.accountingEngine.computeDashboardSummary(
            accounts = data.accounts,
            entries = data.journalEntries,
            carryForwardEntryIds = carryForwardIds
        )
        val effectiveUnlocked = meta.unlocked && session.activeUser != null
        BravoUiState(
            isLoading = !meta.ready,
            isSessionUnlocked = effectiveUnlocked,
            isFirstRunSetupRequired = meta.ready && session.users.isEmpty(),
            requiresPinChange = effectiveUnlocked && (session.activeUser?.mustChangePin == true),
            companies = session.companies,
            activeCompany = session.activeCompany,
            branches = data.branches,
            activeBranch = data.activeBranch,
            costCenters = data.costCenters,
            companySetting = data.companySetting,
            currencies = meta.currencies,
            exchangeRates = data.exchangeRates,
            fiscalYears = data.fiscalYears,
            fiscalPeriods = data.fiscalPeriods,
            accounts = data.accounts,
            accountTree = tree,
            openingBalanceBatches = data.openingBalanceBatches,
            accountMappings = data.accountMappings,
            documents = data.documents,
            journalEntries = data.journalEntries,
            users = session.users,
            activeUser = session.activeUser,
            auditLogs = meta.auditLogs,
            parties = data.parties,
            treasuryAccounts = data.treasuryAccounts,
            vouchers = data.vouchers,
            warehouses = data.warehouses,
            items = data.items,
            stocks = data.stocks,
            movements = data.movements,
            taxes = data.taxes,
            invoices = data.invoices,
            boms = data.boms,
            productionOrders = data.productionOrders,
            fixedAssets = data.fixedAssets,
            depreciationRuns = data.depreciationRuns,
            dashboardSummary = summary,
            trialBalance = rep.trialBalance,
            reportsBundle = rep.bundle,
            accountStatementLines = rep.statementLines,
            statementAccount = rep.statementAccount,
            detailedAccountStatement = rep.detailedStatement,
            aiAnalysis = ai.analysis,
            isAiRunning = ai.isRunning,
            inspectedFile = ai.inspectedFile,
            inspectedPdfBitmap = ai.inspectedBitmap,
            snackbarMessage = meta.snackbar?.first,
            isErrorSnackbar = meta.snackbar?.second ?: false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BravoUiState()
    )

    fun clearSnackbar() { snackbarState.value = null }
    private fun showMessage(message: String, isError: Boolean = false) { snackbarState.value = message to isError }

    private inline fun launchAction(
        crossinline onSuccessMessage: () -> String,
        crossinline afterSuccess: suspend () -> Unit = {},
        crossinline block: suspend (CompanyEntity, BranchEntity, UserEntity) -> Unit
    ) {
        viewModelScope.launch {
            if (!repository.isSessionUnlockedNow()) {
                showMessage("الجلسة مقفلة؛ يرجى تسجيل الدخول برمز PIN أولاً", isError = true)
                return@launch
            }
            val authUserId = runCatching { repository.requireActiveAuthenticatedUserId() }.getOrNull() ?: return@launch
            val company = uiState.value.activeCompany ?: return@launch
            val branch = uiState.value.activeBranch ?: return@launch
            val user = uiState.value.activeUser?.takeIf { it.id == authUserId && it.isActive } ?: run {
                repository.lockSession()
                showMessage("انتهت صلاحية الجلسة؛ يرجى تسجيل الدخول مجدداً", isError = true)
                return@launch
            }
            repository.recordUserActivity()
            runCatching { block(company, branch, user) }
                .onSuccess {
                    afterSuccess()
                    refreshAllReports()
                    showMessage(onSuccessMessage())
                }
                .onFailure { showMessage(it.message ?: "تعذر تنفيذ العملية", isError = true) }
        }
    }

    // Security & Session
    fun loginWithPin(username: String, pin: String) = viewModelScope.launch {
        runCatching { repository.authenticateUser(username, pin, uiState.value.activeCompany?.id) }
            .onSuccess { showMessage("مرحباً ${it.fullNameAr}") }
            .onFailure { showMessage(it.message ?: "بيانات الدخول غير صحيحة", isError = true) }
    }

    fun setupInitialAdmin(username: String, fullNameAr: String, pin: String) = viewModelScope.launch {
        runCatching { repository.setupInitialAdmin(username, fullNameAr, pin, uiState.value.activeCompany?.id) }
            .onSuccess { showMessage("تم تأسيس حساب مدير النظام (${it.username}) وتفعيله بنجاح") }
            .onFailure { showMessage(it.message ?: "تعذر إعداد حساب المدير", isError = true) }
    }

    fun switchUserWithPin(
        targetUserId: Long,
        pin: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) = viewModelScope.launch {
        if (!repository.isSessionUnlockedNow()) {
            val msg = "الجلسة مقفلة؛ يرجى تسجيل الدخول أولاً"
            onError(msg)
            showMessage(msg, isError = true)
            return@launch
        }
        runCatching { repository.switchUserWithPin(targetUserId, pin, uiState.value.activeCompany?.id) }
            .onSuccess { target ->
                onSuccess()
                showMessage("تم تبديل المستخدم النشط إلى: ${target.fullNameAr} (${target.role.labelAr})")
            }
            .onFailure { err ->
                val msg = err.message ?: "رمز PIN غير صحيح"
                onError(msg)
                showMessage(msg, isError = true)
            }
    }

    fun recordUserInteraction() = repository.recordUserActivity()

    fun setAwaitingExternalActivity(awaiting: Boolean) {
        repository.isAwaitingExternalActivity = awaiting
    }

    fun onAppBackgrounded() = repository.onAppBackgrounded()

    fun onAppForegrounded() {
        if (repository.onAppForegrounded()) {
            showMessage("تم قفل الجلسة تلقائياً عند العودة للحفاظ على الأمان", isError = true)
        }
    }

    fun lockSession() {
        repository.lockSession()
    }

    fun createUser(username: String, fullNameAr: String, role: UserRole, pin: String, customPerms: Set<Permission>?, onDone: () -> Unit = {}) =
        launchAction({ "تم إنشاء المستخدم $username بنجاح" }, { onDone() }) { c, _, u ->
            repository.createUser(username, fullNameAr, role, pin, customPerms, u.id, c.id)
        }

    fun updateUserPermissions(targetId: Long, role: UserRole, customPerms: Set<Permission>?, active: Boolean, newPin: String?, onDone: () -> Unit = {}) =
        launchAction({ "تم تحديث صلاحيات المستخدم بنجاح" }, { onDone() }) { c, _, u ->
            repository.updateUserPermissionsAndStatus(targetId, role, customPerms, active, newPin, u.id, c.id)
        }

    fun changeOwnPin(currentPin: String, newPin: String, onDone: () -> Unit = {}) =
        launchAction({ "تم تغيير رمز PIN الشخصي بنجاح" }, { onDone() }) { c, _, u ->
            repository.changeOwnPin(u.id, currentPin, newPin, c.id)
        }

    fun switchCompany(companyId: Long) = viewModelScope.launch {
        if (!repository.isSessionUnlockedNow()) {
            showMessage("الجلسة مقفلة؛ يرجى تسجيل الدخول أولاً", isError = true)
            return@launch
        }
        repository.recordUserActivity()
        repository.setActiveCompany(companyId)
        refreshAllReports()
        showMessage("تم التبديل إلى الشركة المحددة")
    }

    fun switchBranch(branchId: Long) = viewModelScope.launch {
        if (!repository.isSessionUnlockedNow()) {
            showMessage("الجلسة مقفلة؛ يرجى تسجيل الدخول أولاً", isError = true)
            return@launch
        }
        repository.recordUserActivity()
        repository.setActiveBranch(branchId)
        showMessage("تم تغيير الفرع النشط")
    }

    // Reports & Statements
    fun refreshAllReports(
        year: Int = reportsBundleState.value.selectedYear,
        fromDate: Long = DateUtils.startOfYear(year),
        toDate: Long = DateUtils.endOfYear(year)
    ) = viewModelScope.launch {
        val companyId = uiState.value.activeCompany?.id
            ?: repository.observeCompanies().first().firstOrNull()?.id
            ?: return@launch
        runCatching {
            coroutineScope {
                val tbD = async { repository.computeTrialBalance(companyId, fromDate, toDate) }
                val glD = async { repository.generateGeneralLedger(companyId, fromDate, toDate) }
                val pnlD = async { repository.generateIncomeStatement(companyId, fromDate, toDate) }
                val bsD = async { repository.generateBalanceSheet(companyId, toDate) }
                val cfD = async { repository.generateCashFlowStatement(companyId, fromDate, toDate) }
                val eqD = async { repository.generateEquityChanges(companyId, fromDate, toDate) }
                val mpD = async { repository.generateMonthlyPnl(companyId, year) }
                val spD = async { repository.generateSalesAndPurchasesSummary(companyId, fromDate, toDate) }
                val invD = async { repository.generateInventoryValuationReport(companyId) }
                val trD = async { repository.generateTreasuryStatusReport(companyId) }
                val brD = async { repository.generateBranchPnlReport(companyId, fromDate, toDate) }
                val ccD = async { repository.generateCostCenterPnlReport(companyId, fromDate, toDate) }
                val mfgD = async { repository.generateManufacturingReport(companyId) }
                val faD = async { repository.generateFixedAssetsReport(companyId) }
                val cAgeD = async { repository.computeCustomerAging(companyId, toDate) }
                val sAgeD = async { repository.computeSupplierAging(companyId, toDate) }

                trialBalanceState.value = tbD.await()
                reportsBundleState.value = ComprehensiveReportsBundle(
                    selectedYear = year,
                    fromDate = fromDate,
                    toDate = toDate,
                    generalLedger = glD.await(),
                    incomeStatement = pnlD.await(),
                    balanceSheet = bsD.await(),
                    cashFlow = cfD.await(),
                    equityChanges = eqD.await(),
                    monthlyPnl = mpD.await(),
                    salesPurchases = spD.await(),
                    inventoryValuation = invD.await(),
                    treasuryStatus = trD.await(),
                    branchPnl = brD.await(),
                    costCenterPnl = ccD.await(),
                    manufacturingSummary = mfgD.await(),
                    fixedAssetsReport = faD.await(),
                    customerAging = cAgeD.await(),
                    supplierAging = sAgeD.await()
                )
            }
        }.onFailure { showMessage(it.message ?: "تعذر تحديث التقارير", isError = true) }
    }

    fun refreshTrialBalance(fromDate: Long? = null, toDate: Long? = null) {
        val year = reportsBundleState.value.selectedYear
        refreshAllReports(year, fromDate ?: DateUtils.startOfYear(year), toDate ?: DateUtils.endOfYear(year))
    }

    fun loadAccountStatement(account: AccountEntity) = viewModelScope.launch {
        val companyId = uiState.value.activeCompany?.id ?: return@launch
        statementAccountState.value = account
        statementLinesState.value = db.journalDao().getPostedLinesForAccount(companyId, account.id)
        val b = reportsBundleState.value
        detailedStatementState.value = runCatching {
            repository.generateAccountStatement(companyId, account.id, b.fromDate, b.toDate)
        }.getOrNull()
    }

    fun clearAccountStatement() {
        statementAccountState.value = null
        statementLinesState.value = emptyList()
        detailedStatementState.value = null
    }

    suspend fun lookupHistoricalRate(currencyCode: String, asOfDate: Long): BigDecimal? {
        val company = uiState.value.activeCompany ?: return null
        return runCatching {
            repository.accountingEngine.resolveHistoricalRate(company.id, currencyCode, company.baseCurrencyCode, asOfDate)
        }.getOrNull()
    }

    // Journals & FX Revaluation
    fun createJournalEntry(
        documentType: DocumentType,
        entryType: EntryType,
        entryDate: Long,
        currencyCode: String,
        exchangeRate: BigDecimal?,
        referenceNo: String?,
        description: String,
        lines: List<JournalLineInput>,
        postImmediately: Boolean,
        onSuccess: () -> Unit = {}
    ) = launchAction(
        { if (postImmediately) "تم إنشاء وترحيل القيد بنجاح" else "تم حفظ مسودة القيد" },
        { onSuccess() }
    ) { c, b, u ->
        repository.createJournalEntry(
            CreateJournalCommand(c.id, b.id, entryDate, entryType, documentType, currencyCode, exchangeRate, referenceNo, description, lines, u.id, postImmediately)
        )
    }

    fun postEntry(entryId: Long) = launchAction({ "تم ترحيل القيد بنجاح" }) { _, _, u ->
        repository.postJournalEntry(entryId, u.id)
    }

    fun deleteDraftEntry(entryId: Long) = launchAction({ "تم حذف المسودة بنجاح" }) { _, _, u ->
        repository.deleteDraftEntry(entryId, u.id)
    }

    fun reverseEntry(entryId: Long, reason: String) = launchAction({ "تم إصدار القيد العكسي بنجاح" }) { _, _, u ->
        repository.reverseJournalEntry(entryId, reason, System.currentTimeMillis(), u.id)
    }

    fun postFxRevaluation(accountId: Long, foreignCurrency: String, newRateStr: String, onDone: () -> Unit = {}) =
        launchAction({ "تم تنفيذ وترحيل قيد إعادة تقييم العملة" }, { onDone() }) { c, b, u ->
            repository.postFxRevaluation(c.id, b.id, accountId, foreignCurrency, DecimalMath.parseRateStrict(newRateStr), System.currentTimeMillis(), u.id)
        }

    // COA, Opening Balances & Mappings
    suspend fun suggestNextAccountCode(parentId: Long?): String {
        val companyId = uiState.value.activeCompany?.id ?: return ""
        return repository.suggestNextAccountCode(companyId, parentId)
    }

    fun createAccount(
        parentId: Long?, code: String, nameAr: String, nameEn: String, accountType: AccountType,
        classification: AccountClassification = AccountClassification.GENERAL, normalBalance: NormalBalance? = null,
        isPostable: Boolean, currencyCode: String?, requireCostCenter: Boolean, notes: String? = null, onSuccess: () -> Unit = {}
    ) = launchAction({ "تمت إضافة الحساب $code - $nameAr" }, { onSuccess() }) { c, _, u ->
        repository.createAccount(CreateAccountCommand(c.id, parentId, code, nameAr, nameEn, accountType, classification, normalBalance, isPostable, currencyCode, requireCostCenter, notes, u.id))
    }

    fun updateAccount(
        accountId: Long, parentId: Long?, code: String, nameAr: String, nameEn: String, accountType: AccountType,
        classification: AccountClassification, normalBalance: NormalBalance, isPostable: Boolean,
        currencyCode: String?, requireCostCenter: Boolean, isActive: Boolean, notes: String?, onSuccess: () -> Unit = {}
    ) = launchAction({ "تم تعديل الحساب $code - $nameAr بنجاح" }, { onSuccess() }) { c, _, u ->
        repository.updateAccount(UpdateAccountCommand(accountId, c.id, parentId, code, nameAr, nameEn, accountType, classification, normalBalance, isPostable, currencyCode, requireCostCenter, isActive, notes, u.id))
    }

    fun toggleAccountActive(accountId: Long, active: Boolean) =
        launchAction({ if (active) "تم إعادة تفعيل الحساب" else "تم إيقاف الحساب" }) { _, _, u ->
            repository.setAccountActive(accountId, active, u.id)
        }

    fun deleteAccount(accountId: Long) = launchAction({ "تم حذف الحساب بنجاح" }) { _, _, u ->
        repository.deleteAccount(accountId, u.id)
    }

    fun exportCoaTemplateExcel(): Result<ByteArray> {
        if (!repository.isSessionUnlockedNow()) {
            return Result.failure(IllegalStateException("الجلسة مقفلة؛ يرجى تسجيل الدخول أولاً"))
        }
        repository.recordUserActivity()
        return runCatching { repository.exportCoaTemplateExcel() }
            .onSuccess { showMessage("تم تنزيل نموذج Excel المطابق لاستيراد شجرة الحسابات") }
            .onFailure { showMessage(it.message ?: "تعذر إنشاء نموذج Excel", isError = true) }
    }

    suspend fun exportCoaExcel(): Result<ByteArray> {
        if (!repository.isSessionUnlockedNow()) {
            return Result.failure(IllegalStateException("الجلسة مقفلة؛ يرجى تسجيل الدخول أولاً"))
        }
        val c = uiState.value.activeCompany ?: return Result.failure(IllegalStateException("لا توجد شركة نشطة"))
        val u = uiState.value.activeUser ?: return Result.failure(IllegalStateException("لا يوجد مستخدم نشط"))
        repository.recordUserActivity()
        return runCatching { repository.exportCoaExcel(c.id, u.id) }
            .onSuccess { showMessage("تم تصدير شجرة الحسابات Excel بنجاح") }
            .onFailure { showMessage(it.message ?: "تعذر التصدير", isError = true) }
    }

    fun importCoaExcel(bytes: ByteArray, updateExisting: Boolean = false) {
        var summaryMsg = "تم استيراد شجرة الحسابات من Excel"
        launchAction({ summaryMsg }) { c, _, u ->
            val res = repository.importCoaExcel(c.id, bytes, updateExisting, u.id)
            val errSuffix = if (res.errors.isNotEmpty()) {
                " • ملاحظات (${res.errors.size}): ${res.errors.first()}"
            } else {
                ""
            }
            summaryMsg = "أضيف ${res.insertedCount}، حُدّث ${res.updatedCount}، تخطي ${res.skippedCount}$errSuffix"
        }
    }

    fun saveOpeningBalanceDraft(batchId: Long?, fiscalYearId: Long, asOfDate: Long, description: String, lines: List<OpeningBalanceLineInput>, onSaved: (Long) -> Unit = {}) =
        launchAction({ "تم حفظ مسودة الأرصدة الافتتاحية" }) { c, b, u ->
            val saved = repository.saveOpeningBalanceDraft(SaveOpeningBalanceCommand(batchId, c.id, b.id, fiscalYearId, asOfDate, description, lines, u.id))
            onSaved(saved.batch.id)
        }

    fun approveOpeningBalance(batchId: Long, postOpeningEntry: Boolean = true, onSuccess: () -> Unit = {}) =
        launchAction({ "تم اعتماد وترحيل الأرصدة الافتتاحية" }, { onSuccess() }) { _, _, u ->
            repository.approveOpeningBalance(batchId, postOpeningEntry, u.id)
        }

    fun deleteOpeningBalanceDraft(batchId: Long) = launchAction({ "تم حذف مسودة الأرصدة الافتتاحية" }) { _, _, u ->
        repository.deleteOpeningBalanceDraft(batchId, u.id)
    }

    fun upsertAccountMapping(
        mappingId: Long?, entityType: LinkEntityType, linkRole: LinkRole, referenceCode: String,
        referenceNameAr: String, accountId: Long, currencyCode: String?, isDefault: Boolean, notes: String?, onSuccess: () -> Unit = {}
    ) = launchAction({ "تم حفظ الربط المحاسبي بنجاح" }, { onSuccess() }) { c, b, u ->
        repository.upsertAccountMapping(UpsertAccountMappingCommand(mappingId, c.id, b.id, entityType, linkRole, referenceCode, referenceNameAr, accountId, currencyCode, isDefault, true, notes, u.id))
    }

    fun toggleAccountMappingActive(mappingId: Long, active: Boolean) =
        launchAction({ if (active) "تم تفعيل الربط" else "تم إيقاف الربط" }) { _, _, u ->
            repository.setAccountMappingActive(mappingId, active, u.id)
        }

    fun deleteAccountMapping(mappingId: Long) = launchAction({ "تم حذف الربط المحاسبي" }) { _, _, u ->
        repository.deleteAccountMapping(mappingId, u.id)
    }

    // Treasury, Parties & Invoices
    fun createParty(code: String, nameAr: String, type: PartyType, phone: String?, taxNo: String?, creditLimitStr: String, termsDays: Int, onDone: () -> Unit = {}) =
        launchAction({ "تم تسجيل $nameAr بنجاح" }, { onDone() }) { c, _, u ->
            repository.createParty(CreatePartyCommand(c.id, code, nameAr, nameAr, type, phone, taxNo, DecimalMath.parseOrZero(creditLimitStr), termsDays, userId = u.id))
        }

    fun createTreasuryAccount(code: String, nameAr: String, type: TreasuryType, glAccountId: Long, currencyCode: String, iban: String?, onDone: () -> Unit = {}) =
        launchAction({ "تم إضافة $nameAr وربطه بالأستاذ العام" }, { onDone() }) { c, b, u ->
            repository.createTreasuryAccount(CreateTreasuryCommand(c.id, b.id, code, nameAr, type, glAccountId, currencyCode, iban = iban, userId = u.id))
        }

    fun createVoucher(
        voucherType: VoucherType, treasuryId: Long, targetTreasuryId: Long?, partyId: Long?,
        counterAccountId: Long?, costCenterId: Long?, currencyCode: String, amountStr: String, description: String, onDone: () -> Unit = {}
    ) = launchAction({ "تم إصدار وترحيل ${voucherType.labelAr}" }, { onDone() }) { c, b, u ->
        repository.createAndPostVoucher(
            CreateVoucherCommand(c.id, b.id, costCenterId, voucherType, System.currentTimeMillis(), treasuryId, targetTreasuryId, partyId, counterAccountId, currencyCode, null, DecimalMath.parseStrict(amountStr), description, userId = u.id)
        )
    }

    fun toggleBankReconciliation(voucherId: Long, reconciled: Boolean) =
        launchAction({ if (reconciled) "تمت مطابقة الحركة مع البنك" else "تم إلغاء مطابقة الحركة" }) { _, _, u ->
            repository.reconcileBankVoucher(voucherId, reconciled, u.id)
        }

    fun createTax(code: String, nameAr: String, rateStr: String, onDone: () -> Unit = {}) =
        launchAction({ "تم إضافة الضريبة بنجاح" }, { onDone() }) { c, _, u ->
            repository.createTax(c.id, code, nameAr, DecimalMath.parseStrict(rateStr), u.id)
        }

    fun createAndPostInvoice(
        invoiceType: InvoiceType, paymentMethod: PaymentMethod, partyId: Long?, warehouseId: Long,
        treasuryId: Long?, costCenterId: Long?, currencyCode: String, discountStr: String,
        notes: String, lines: List<InvoiceLineInput>, onDone: () -> Unit = {}
    ) = launchAction({ "تم حفظ وترحيل ${invoiceType.labelAr} وتحديث المخزون والأستاذ" }, { onDone() }) { c, b, u ->
        repository.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = c.id, branchId = b.id, costCenterId = costCenterId, invoiceType = invoiceType,
                paymentMethod = paymentMethod, invoiceDate = System.currentTimeMillis(), partyId = partyId,
                warehouseId = warehouseId, treasuryAccountId = treasuryId, currencyCode = currencyCode,
                invoiceDiscountForeign = DecimalMath.parseOrZero(discountStr), notes = notes, lines = lines, userId = u.id
            )
        )
    }

    // Inventory, Manufacturing & Fixed Assets
    fun createWarehouse(code: String, nameAr: String, invAccId: Long, cogsAccId: Long, onDone: () -> Unit = {}) =
        launchAction({ "تم إضافة المستودع بنجاح" }, { onDone() }) { c, b, u ->
            repository.createWarehouse(CreateWarehouseCommand(c.id, b.id, code, nameAr, invAccId, cogsAccId, userId = u.id))
        }

    fun createInventoryItem(
        sku: String, nameAr: String, itemType: ItemType, baseUnit: String, altUnit: String?,
        altFactorStr: String, salePriceStr: String, costStr: String, reorderStr: String, onDone: () -> Unit = {}
    ) = launchAction({ "تم تعريف الصنف $nameAr بنجاح" }, { onDone() }) { c, _, u ->
        repository.createItem(
            CreateInventoryItemCommand(
                companyId = c.id, sku = sku, nameAr = nameAr, itemType = itemType, baseUnit = baseUnit,
                altUnit = altUnit?.takeIf { it.isNotBlank() },
                altUnitFactor = DecimalMath.parseOrZero(altFactorStr).let { if (DecimalMath.isPositive(it)) it else BigDecimal.ONE },
                salePriceBase = DecimalMath.parseOrZero(salePriceStr), standardCostBase = DecimalMath.parseOrZero(costStr),
                reorderLevel = DecimalMath.parseOrZero(reorderStr), userId = u.id
            )
        )
    }

    fun transferStock(fromWhId: Long, toWhId: Long, itemId: Long, qtyStr: String, notes: String, onDone: () -> Unit = {}) =
        launchAction({ "تم التحويل المخزني بنجاح" }, { onDone() }) { c, b, u ->
            repository.transferStock(c.id, b.id, fromWhId, toWhId, itemId, DecimalMath.parseStrict(qtyStr), System.currentTimeMillis(), notes, u.id)
        }

    fun postStockAdjustment(warehouseId: Long, itemId: Long, countedQtyStr: String, unitCostStr: String?, notes: String, onDone: () -> Unit = {}) =
        launchAction({ "تمت تسوية الجرد المخزني وترحيل الفروقات للأستاذ" }, { onDone() }) { c, b, u ->
            repository.postStockCountAdjustment(
                c.id, b.id, warehouseId, itemId, DecimalMath.parseStrict(countedQtyStr),
                unitCostStr?.takeIf { it.isNotBlank() }?.let { DecimalMath.parseStrict(it) },
                System.currentTimeMillis(), notes, u.id
            )
        }

    fun createBom(code: String, nameAr: String, finishedItemId: Long, batchQtyStr: String, overheadStr: String, lines: List<BomLineInput>, onDone: () -> Unit = {}) =
        launchAction({ "تم حفظ قائمة المواد (BOM) بنجاح" }, { onDone() }) { c, _, u ->
            repository.createBom(CreateBomCommand(c.id, code, finishedItemId, nameAr, DecimalMath.parseStrict(batchQtyStr), DecimalMath.parseOrZero(overheadStr), lines, userId = u.id))
        }

    fun createProductionOrder(bomId: Long, rawWhId: Long, finWhId: Long, costCenterId: Long?, plannedQtyStr: String, notes: String, onDone: () -> Unit = {}) =
        launchAction({ "تم إنشاء أمر الإنتاج بنجاح" }, { onDone() }) { c, b, u ->
            repository.createProductionOrder(CreateProductionOrderCommand(c.id, b.id, costCenterId, bomId, rawWhId, finWhId, orderDate = System.currentTimeMillis(), plannedQty = DecimalMath.parseStrict(plannedQtyStr), notes = notes, userId = u.id))
        }

    fun releaseProductionOrder(orderId: Long) = launchAction({ "تم إطلاق أمر الإنتاج وصرف الخامات لحساب التشغيل" }) { _, _, u ->
        repository.releaseProductionOrder(orderId, System.currentTimeMillis(), u.id)
    }

    fun completeProductionOrder(orderId: Long, goodQtyStr: String, scrapQtyStr: String, overheadStr: String?, onDone: () -> Unit = {}) =
        launchAction({ "تم إتمام الإنتاج واستلام المنتج التام وتحديث المتوسط المرجح" }, { onDone() }) { _, _, u ->
            repository.completeProductionOrder(
                orderId, DecimalMath.parseStrict(goodQtyStr), DecimalMath.parseOrZero(scrapQtyStr),
                overheadStr?.takeIf { it.isNotBlank() }?.let { DecimalMath.parseOrZero(it) }, System.currentTimeMillis(), u.id
            )
        }

    fun registerFixedAsset(
        code: String, nameAr: String, category: String, costStr: String, salvageStr: String, lifeMonths: Int,
        method: DepreciationMethod, decliningRateStr: String, costCenterId: Long?, postAcq: Boolean, fundingAccId: Long?, onDone: () -> Unit = {}
    ) = launchAction({ "تم تسجيل الأصل الثابت $nameAr بنجاح" }, { onDone() }) { c, b, u ->
        repository.registerFixedAsset(
            CreateFixedAssetCommand(
                c.id, b.id, costCenterId, code, nameAr, category, System.currentTimeMillis(),
                DecimalMath.parseStrict(costStr), DecimalMath.parseOrZero(salvageStr), lifeMonths, method,
                DecimalMath.parseOrZero(decliningRateStr).let { if (DecimalMath.isPositive(it)) it else BigDecimal("20.00") },
                postAcquisitionEntry = postAcq, fundingAccountId = fundingAccId, userId = u.id
            )
        )
    }

    fun runMonthlyDepreciation(periodKey: String, onDone: () -> Unit = {}) =
        launchAction({ "تم احتساب وترحيل إهلاك الفترة $periodKey" }, { onDone() }) { c, _, u ->
            val res = repository.runMonthlyDepreciation(c.id, periodKey, System.currentTimeMillis(), null, u.id)
            showMessage("أُهلك ${res.assetsDepreciatedCount} أصل بإجمالي ${DecimalMath.formatMoney(res.totalDepreciationBase)}")
        }

    fun disposeFixedAsset(assetId: Long, proceedsStr: String, proceedsAccId: Long?, onDone: () -> Unit = {}) =
        launchAction({ "تم استبعاد/بيع الأصل وترحيل الأرباح أو الخسائر" }, { onDone() }) { _, _, u ->
            repository.disposeFixedAsset(assetId, System.currentTimeMillis(), DecimalMath.parseOrZero(proceedsStr), proceedsAccId, u.id)
        }

    // Company Setup, Settings & Fiscal Closing
    fun updateCompanySettings(allowNegativeStock: Boolean, enforceCreditLimit: Boolean, vatStr: String, aiHint: String, aiCloudEnabled: Boolean) =
        launchAction({ "تم حفظ إعدادات النظام المالي" }) { c, _, u ->
            repository.updateCompanySettings(c.id, allowNegativeStock, enforceCreditLimit, DecimalMath.parseOrZero(vatStr), aiHint, aiCloudEnabled, u.id)
        }

    fun closeFiscalPeriod(periodId: Long) = launchAction({ "تم إقفال الفترة المالية بنجاح" }) { _, _, u ->
        repository.closeFiscalPeriod(periodId, u.id)
    }

    fun reopenFiscalPeriod(periodId: Long) = launchAction({ "تم إعادة فتح الفترة المالية" }) { _, _, u ->
        repository.reopenFiscalPeriod(periodId, u.id)
    }

    fun closeFiscalYear(fiscalYearId: Long, onDone: () -> Unit = {}) =
        launchAction({ "تم إقفال السنة المالية وترحيل الأرصدة الافتتاحية للسنة الجديدة" }, { onDone() }) { _, _, u ->
            repository.closeFiscalYear(fiscalYearId, null, u.id)
        }

    fun createCompany(code: String, nameAr: String, nameEn: String, activityType: ActivityType, baseCurrencyCode: String, taxNumber: String?, onSuccess: () -> Unit = {}) =
        viewModelScope.launch {
            if (!repository.isSessionUnlockedNow()) {
                showMessage("الجلسة مقفلة؛ يرجى تسجيل الدخول أولاً", isError = true)
                return@launch
            }
            val u = uiState.value.activeUser ?: return@launch
            repository.recordUserActivity()
            runCatching { repository.createCompany(code, nameAr, nameEn, activityType, baseCurrencyCode, taxNumber, u.id) }
                .onSuccess {
                    repository.setActiveCompany(it.id)
                    refreshAllReports()
                    showMessage("تم تأسيس شركة ${it.nameAr} وتفعيلها")
                    onSuccess()
                }
                .onFailure { showMessage(it.message ?: "تعذر إنشاء الشركة", isError = true) }
        }

    fun createBranch(code: String, nameAr: String, address: String?, onSuccess: () -> Unit = {}) =
        launchAction({ "تمت إضافة الفرع بنجاح" }, { onSuccess() }) { c, _, u -> repository.createBranch(c.id, code, nameAr, address, u.id) }

    fun createCostCenter(parentId: Long?, code: String, nameAr: String, onSuccess: () -> Unit = {}) =
        launchAction({ "تمت إضافة مركز التكلفة بنجاح" }, { onSuccess() }) { c, _, u -> repository.createCostCenter(c.id, parentId, code, nameAr, u.id) }

    fun addExchangeRate(fromCurrencyCode: String, rateStr: String, notes: String?, onSuccess: () -> Unit = {}) =
        launchAction({ "تم اعتماد سعر الصرف التاريخي بنجاح" }, { onSuccess() }) { c, _, u ->
            repository.addExchangeRate(c.id, fromCurrencyCode, c.baseCurrencyCode, DecimalMath.parseRateStrict(rateStr), System.currentTimeMillis(), notes, u.id)
        }

    // AI Advisor + Document Inspection
    fun runAiAudit() = viewModelScope.launch {
        if (!repository.isSessionUnlockedNow()) {
            showMessage("الجلسة مقفلة؛ يرجى تسجيل الدخول أولاً", isError = true)
            return@launch
        }
        val u = uiState.value.activeUser ?: return@launch
        if (!u.effectivePermissions().contains(Permission.USE_AI_ADVISOR)) {
            showMessage("ليس لدى المستخدم (${u.username}) صلاحية استخدام المساعد الذكي", isError = true)
            return@launch
        }
        val c = uiState.value.activeCompany ?: return@launch
        val b = uiState.value.reportsBundle
        repository.recordUserActivity()
        isAiRunningState.value = true
        runCatching { repository.runFullAiAudit(c.id, b.fromDate, b.toDate) }
            .onSuccess { aiAnalysisState.value = it; showMessage("اكتمل التدقيق المالي الذكي محلياً") }
            .onFailure { showMessage(it.message ?: "تعذر تشغيل التدقيق الذكي", isError = true) }
        isAiRunningState.value = false
    }

    fun createDraftFromAiSuggestion(suggestion: SuggestedDraftVoucher) =
        launchAction({ "تم حفظ قيد التسوية المقترح كمسودة للمراجعة (غير مرحل)" }) { c, b, u ->
            repository.createDraftFromAiSuggestion(c.id, b.id, c.baseCurrencyCode, suggestion, u.id)
        }

    fun inspectPickedFile(uri: Uri, displayName: String) = viewModelScope.launch {
        if (!repository.isSessionUnlockedNow()) {
            showMessage("الجلسة مقفلة؛ يرجى تسجيل الدخول أولاً", isError = true)
            return@launch
        }
        repository.recordUserActivity()
        runCatching {
            withContext(Dispatchers.IO) {
                val summary = repository.inspectFinancialFile(uri, displayName)
                val bmp = if (displayName.lowercase().endsWith(".pdf")) {
                    FinancialFileInspector.renderFirstPdfPagePreview(getApplication(), uri)
                } else null
                summary to bmp
            }
        }.onSuccess { (sum, bmp) ->
            inspectedFileState.value = sum
            inspectedPdfBitmapState.value = bmp
            showMessage("تم فحص المستند (${sum.fileName}) محلياً بنجاح")
        }.onFailure {
            showMessage(it.message ?: "تعذر قراءة الملف", isError = true)
        }
    }

    // Export / Print / Backup
    fun buildTableForReport(kind: ReportKind): ReportTableData? {
        val c = uiState.value.activeCompany ?: return null
        return ReportTableBuilder.build(kind, c, uiState.value.trialBalance, uiState.value.reportsBundle)
    }

    fun exportReportPdfBytes(kind: ReportKind): ByteArray? = buildTableForReport(kind)?.let { repository.exportReportPdfBytes(it) }
    fun exportReportXlsxBytes(kind: ReportKind): ByteArray? = buildTableForReport(kind)?.let { repository.exportReportXlsxBytes(it) }
    fun printReport(context: android.content.Context, kind: ReportKind) {
        buildTableForReport(kind)?.let { ReportExportManager.printReport(context, it) }
    }

    fun buildTrialBalanceCsv(): String? = uiState.value.trialBalance?.let { repository.reportExportGateway.exportTrialBalanceCsv(it) }

    suspend fun exportBackupJson(): Result<String> {
        if (!repository.isSessionUnlockedNow()) {
            return Result.failure(IllegalStateException("الجلسة مقفلة؛ يرجى تسجيل الدخول أولاً"))
        }
        val u = uiState.value.activeUser ?: return Result.failure(IllegalStateException("لا يوجد مستخدم نشط"))
        repository.recordUserActivity()
        return runCatching { repository.exportBackupJson(u.id) }
            .onSuccess { showMessage("تم إنشاء ملف النسخة الاحتياطية الكاملة بنجاح") }
            .onFailure { showMessage(it.message ?: "فشل إنشاء النسخة الاحتياطية", isError = true) }
    }

    fun restoreBackupJson(rawJson: String) = viewModelScope.launch {
        if (!repository.isSessionUnlockedNow()) {
            showMessage("الجلسة مقفلة؛ يرجى تسجيل الدخول أولاً", isError = true)
            return@launch
        }
        val u = uiState.value.activeUser ?: return@launch
        repository.recordUserActivity()
        runCatching { repository.restoreBackupJson(rawJson, u.id) }
            .onSuccess {
                repository.observeCompanies().first().firstOrNull()?.let { repository.setActiveCompany(it.id) }
                refreshAllReports()
                showMessage("تمت استعادة النسخة الاحتياطية والتحقق من سلامتها بنجاح")
            }
            .onFailure { showMessage(it.message ?: "فشلت استعادة النسخة الاحتياطية", isError = true) }
    }

    private data class SessionSlice(val companies: List<CompanyEntity>, val activeCompany: CompanyEntity?, val activeBranchId: Long?, val users: List<UserEntity>, val activeUser: UserEntity?)
    private data class CompanySetupPart(val branches: List<BranchEntity>, val costCenters: List<CostCenterEntity>, val exchangeRates: List<ExchangeRateEntity>, val fiscalYears: List<FiscalYearEntity>, val fiscalPeriods: List<FiscalPeriodEntity>)
    private data class CompanyLedgerPart(val accounts: List<AccountEntity>, val documents: List<AccountingDocumentEntity>, val entries: List<JournalEntryWithLines>, val postedLines: List<JournalLineEntity>)
    private data class OpsPartA(val parties: List<PartyEntity>, val treasuries: List<TreasuryAccountEntity>, val vouchers: List<FinancialVoucherEntity>, val warehouses: List<WarehouseEntity>, val items: List<InventoryItemEntity>)
    private data class OpsPartB(val stocks: List<WarehouseStockEntity>, val movements: List<StockMovementEntity>, val taxes: List<TaxEntity>, val invoices: List<InvoiceWithLines>)
    private data class OpsPartC(val boms: List<BomWithLines>, val orders: List<ProductionOrderEntity>, val assets: List<FixedAssetEntity>, val depRuns: List<AssetDepreciationRunEntity>)
    private data class MetaSlice(val ready: Boolean, val unlocked: Boolean, val currencies: List<CurrencyEntity>, val auditLogs: List<AuditLogEntity>, val snackbar: Pair<String, Boolean>?)
    private data class ReportUiSlice(val trialBalance: TrialBalanceReport?, val bundle: ComprehensiveReportsBundle, val statementAccount: AccountEntity?, val statementLines: List<JournalLineEntity>, val detailedStatement: AccountStatementReport?)
    private data class AiUiSlice(val analysis: FinancialHealthAnalysis?, val isRunning: Boolean, val inspectedFile: InspectedFileSummary?, val inspectedBitmap: Bitmap?)

    private data class CompanyDataSlice(
        val branches: List<BranchEntity> = emptyList(),
        val activeBranch: BranchEntity? = null,
        val costCenters: List<CostCenterEntity> = emptyList(),
        val companySetting: CompanySettingEntity? = null,
        val exchangeRates: List<ExchangeRateEntity> = emptyList(),
        val fiscalYears: List<FiscalYearEntity> = emptyList(),
        val fiscalPeriods: List<FiscalPeriodEntity> = emptyList(),
        val accounts: List<AccountEntity> = emptyList(),
        val openingBalanceBatches: List<OpeningBalanceBatchWithLines> = emptyList(),
        val accountMappings: List<AccountMappingEntity> = emptyList(),
        val documents: List<AccountingDocumentEntity> = emptyList(),
        val journalEntries: List<JournalEntryWithLines> = emptyList(),
        val postedLines: List<JournalLineEntity> = emptyList(),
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
        val depreciationRuns: List<AssetDepreciationRunEntity> = emptyList()
    )
}
