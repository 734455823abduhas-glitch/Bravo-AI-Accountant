package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountMappingEntity
import com.example.data.local.entity.AccountingDocumentEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BranchEntity
import com.example.data.local.entity.CompanyEntity
import com.example.data.local.entity.CostCenterEntity
import com.example.data.local.entity.CurrencyEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.FiscalPeriodEntity
import com.example.data.local.entity.FiscalYearEntity
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.entity.JournalLineEntity
import com.example.data.local.entity.OpeningBalanceBatchWithLines
import com.example.data.local.entity.UserEntity
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.LinkEntityType
import com.example.data.local.enums.LinkRole
import com.example.data.local.enums.NormalBalance
import com.example.data.repository.BravoRepository
import com.example.domain.engine.AccountTreeNode
import com.example.domain.engine.CreateAccountCommand
import com.example.domain.engine.CreateJournalCommand
import com.example.domain.engine.DashboardSummary
import com.example.domain.engine.JournalLineInput
import com.example.domain.engine.OpeningBalanceLineInput
import com.example.domain.engine.SaveOpeningBalanceCommand
import com.example.domain.engine.TrialBalanceReport
import com.example.domain.engine.UpdateAccountCommand
import com.example.domain.engine.UpsertAccountMappingCommand
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal

data class BravoUiState(
    val isLoading: Boolean = true,
    val companies: List<CompanyEntity> = emptyList(),
    val activeCompany: CompanyEntity? = null,
    val branches: List<BranchEntity> = emptyList(),
    val activeBranch: BranchEntity? = null,
    val costCenters: List<CostCenterEntity> = emptyList(),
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
    val accountStatementLines: List<JournalLineEntity> = emptyList(),
    val statementAccount: AccountEntity? = null,
    val snackbarMessage: String? = null,
    val isErrorSnackbar: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class BravoViewModel(application: Application) : AndroidViewModel(application) {

    private val db = BravoAccountingDatabase.getInstance(application)
    val repository = BravoRepository(application, db)

    private val isInitialized = MutableStateFlow(false)
    private val trialBalanceState = MutableStateFlow<TrialBalanceReport?>(null)
    private val statementAccountState = MutableStateFlow<AccountEntity?>(null)
    private val statementLinesState = MutableStateFlow<List<JournalLineEntity>>(emptyList())
    private val snackbarState = MutableStateFlow<Pair<String, Boolean>?>(null)

    init {
        viewModelScope.launch {
            repository.initializeDatabase()
            val companies = repository.observeCompanies().first()
            val users = repository.observeUsers().first()
            if (repository.activeCompanyIdFlow.first() == null && companies.isNotEmpty()) {
                repository.setActiveCompany(companies.first().id)
            }
            if (repository.activeUserIdFlow.first() == null && users.isNotEmpty()) {
                repository.setActiveUser(users.first().id, companies.firstOrNull()?.id)
            }
            isInitialized.value = true
            refreshTrialBalance()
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
        val user = users.firstOrNull { it.id == activeUserId } ?: users.firstOrNull()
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
                repository.observeAccountMappings(cid)
            ) { batches, mappings ->
                batches to mappings
            }
            combine(baseA, baseB, baseC) { setup, ledger, phase2 ->
                val activeBranch = setup.branches.firstOrNull { it.id == slice.activeBranchId }
                    ?: setup.branches.firstOrNull { it.isMain }
                    ?: setup.branches.firstOrNull()
                CompanyDataSlice(
                    branches = setup.branches,
                    activeBranch = activeBranch,
                    costCenters = setup.costCenters,
                    exchangeRates = setup.exchangeRates,
                    fiscalYears = setup.fiscalYears,
                    fiscalPeriods = setup.fiscalPeriods,
                    accounts = ledger.accounts,
                    openingBalanceBatches = phase2.first,
                    accountMappings = phase2.second,
                    documents = ledger.documents,
                    journalEntries = ledger.entries,
                    postedLines = ledger.postedLines
                )
            }
        }
    }

    private val metaFlow = combine(
        isInitialized,
        repository.observeCurrencies(),
        repository.observeAuditLogs(),
        trialBalanceState,
        snackbarState
    ) { ready, currencies, logs, tb, snack ->
        MetaSlice(ready, currencies, logs, tb, snack)
    }

    private val statementFlow = combine(
        statementAccountState,
        statementLinesState
    ) { acc, lines -> acc to lines }

    val uiState: StateFlow<BravoUiState> = combine(
        sessionFlow,
        companyDataFlow,
        metaFlow,
        statementFlow
    ) { session, data, meta, statement ->
        val tree = repository.chartOfAccountsEngine.buildTreeNodes(data.accounts, data.postedLines)
        val summary = repository.accountingEngine.computeDashboardSummary(data.accounts, data.journalEntries)
        BravoUiState(
            isLoading = !meta.ready,
            companies = session.companies,
            activeCompany = session.activeCompany,
            branches = data.branches,
            activeBranch = data.activeBranch,
            costCenters = data.costCenters,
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
            dashboardSummary = summary,
            trialBalance = meta.trialBalance,
            accountStatementLines = statement.second,
            statementAccount = statement.first,
            snackbarMessage = meta.snackbar?.first,
            isErrorSnackbar = meta.snackbar?.second ?: false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BravoUiState()
    )

    fun clearSnackbar() {
        snackbarState.value = null
    }

    private fun showMessage(message: String, isError: Boolean = false) {
        snackbarState.value = message to isError
    }

    fun switchCompany(companyId: Long) = viewModelScope.launch {
        repository.setActiveCompany(companyId)
        refreshTrialBalance()
        showMessage("تم التبديل إلى الشركة المحددة")
    }

    fun switchBranch(branchId: Long) = viewModelScope.launch {
        repository.setActiveBranch(branchId)
        showMessage("تم تغيير الفرع النشط")
    }

    fun switchUser(userId: Long) = viewModelScope.launch {
        repository.setActiveUser(userId, uiState.value.activeCompany?.id)
        showMessage("تم تبديل المستخدم النشط")
    }

    fun refreshTrialBalance(
        fromDate: Long? = null,
        toDate: Long? = null
    ) = viewModelScope.launch {
        val companyId = uiState.value.activeCompany?.id
            ?: repository.observeCompanies().first().firstOrNull()?.id
            ?: return@launch
        val year = DateUtils.currentYear()
        val start = fromDate ?: DateUtils.startOfYear(year)
        val end = toDate ?: DateUtils.endOfYear(year)
        runCatching {
            repository.computeTrialBalance(companyId, start, end)
        }.onSuccess {
            trialBalanceState.value = it
        }.onFailure {
            showMessage(it.message ?: "تعذر حساب ميزان المراجعة", isError = true)
        }
    }

    fun loadAccountStatement(account: AccountEntity) = viewModelScope.launch {
        val companyId = uiState.value.activeCompany?.id ?: return@launch
        statementAccountState.value = account
        statementLinesState.value = db.journalDao().getPostedLinesForAccount(companyId, account.id)
    }

    fun clearAccountStatement() {
        statementAccountState.value = null
        statementLinesState.value = emptyList()
    }

    suspend fun lookupHistoricalRate(currencyCode: String, asOfDate: Long): BigDecimal? {
        val company = uiState.value.activeCompany ?: return null
        return runCatching {
            repository.accountingEngine.resolveHistoricalRate(
                companyId = company.id,
                fromCurrencyCode = currencyCode,
                toCurrencyCode = company.baseCurrencyCode,
                asOfDate = asOfDate
            )
        }.getOrNull()
    }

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
    ) = viewModelScope.launch {
        val company = uiState.value.activeCompany ?: return@launch
        val branch = uiState.value.activeBranch ?: return@launch
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.createJournalEntry(
                CreateJournalCommand(
                    companyId = company.id,
                    branchId = branch.id,
                    entryDate = entryDate,
                    entryType = entryType,
                    documentType = documentType,
                    currencyCode = currencyCode,
                    exchangeRate = exchangeRate,
                    referenceNo = referenceNo,
                    description = description,
                    lines = lines,
                    userId = user.id,
                    postImmediately = postImmediately
                )
            )
        }.onSuccess { saved ->
            refreshTrialBalance()
            showMessage(
                if (postImmediately) "تم إنشاء وترحيل القيد ${saved.entry.entryNumber}"
                else "تم حفظ مسودة القيد ${saved.entry.entryNumber}"
            )
            onSuccess()
        }.onFailure {
            showMessage(it.message ?: "فشل حفظ القيد", isError = true)
        }
    }

    fun postEntry(entryId: Long) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.postJournalEntry(entryId, user.id)
        }.onSuccess { posted ->
            refreshTrialBalance()
            showMessage("تم ترحيل القيد ${posted.entry.entryNumber} بنجاح")
        }.onFailure {
            showMessage(it.message ?: "تعذر ترحيل القيد", isError = true)
        }
    }

    fun deleteDraftEntry(entryId: Long) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.deleteDraftEntry(entryId, user.id)
        }.onSuccess {
            showMessage("تم حذف المسودة بنجاح")
        }.onFailure {
            showMessage(it.message ?: "تعذر حذف القيد", isError = true)
        }
    }

    fun reverseEntry(entryId: Long, reason: String) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.reverseJournalEntry(entryId, reason, System.currentTimeMillis(), user.id)
        }.onSuccess { rev ->
            refreshTrialBalance()
            showMessage("تم إصدار القيد العكسي ${rev.entry.entryNumber} بنجاح")
        }.onFailure {
            showMessage(it.message ?: "تعذر عكس القيد", isError = true)
        }
    }

    suspend fun suggestNextAccountCode(parentId: Long?): String {
        val companyId = uiState.value.activeCompany?.id ?: return ""
        return repository.suggestNextAccountCode(companyId, parentId)
    }

    fun createAccount(
        parentId: Long?,
        code: String,
        nameAr: String,
        nameEn: String,
        accountType: AccountType,
        classification: AccountClassification = AccountClassification.GENERAL,
        normalBalance: NormalBalance? = null,
        isPostable: Boolean,
        currencyCode: String?,
        requireCostCenter: Boolean,
        notes: String? = null,
        onSuccess: () -> Unit = {}
    ) = viewModelScope.launch {
        val company = uiState.value.activeCompany ?: return@launch
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.createAccount(
                CreateAccountCommand(
                    companyId = company.id,
                    parentId = parentId,
                    code = code,
                    nameAr = nameAr,
                    nameEn = nameEn,
                    accountType = accountType,
                    classification = classification,
                    normalBalance = normalBalance,
                    isPostable = isPostable,
                    currencyCode = currencyCode,
                    requireCostCenter = requireCostCenter,
                    notes = notes,
                    userId = user.id
                )
            )
        }.onSuccess { acc ->
            refreshTrialBalance()
            showMessage("تمت إضافة الحساب ${acc.code} - ${acc.nameAr}")
            onSuccess()
        }.onFailure {
            showMessage(it.message ?: "فشل إنشاء الحساب", isError = true)
        }
    }

    fun updateAccount(
        accountId: Long,
        parentId: Long?,
        code: String,
        nameAr: String,
        nameEn: String,
        accountType: AccountType,
        classification: AccountClassification,
        normalBalance: NormalBalance,
        isPostable: Boolean,
        currencyCode: String?,
        requireCostCenter: Boolean,
        isActive: Boolean,
        notes: String?,
        onSuccess: () -> Unit = {}
    ) = viewModelScope.launch {
        val company = uiState.value.activeCompany ?: return@launch
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.updateAccount(
                UpdateAccountCommand(
                    accountId = accountId,
                    companyId = company.id,
                    parentId = parentId,
                    code = code,
                    nameAr = nameAr,
                    nameEn = nameEn,
                    accountType = accountType,
                    classification = classification,
                    normalBalance = normalBalance,
                    isPostable = isPostable,
                    currencyCode = currencyCode,
                    requireCostCenter = requireCostCenter,
                    isActive = isActive,
                    notes = notes,
                    userId = user.id
                )
            )
        }.onSuccess { acc ->
            refreshTrialBalance()
            showMessage("تم تعديل الحساب ${acc.code} - ${acc.nameAr} بنجاح")
            onSuccess()
        }.onFailure {
            showMessage(it.message ?: "تعذر تعديل الحساب", isError = true)
        }
    }

    fun toggleAccountActive(accountId: Long, active: Boolean) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.setAccountActive(accountId, active, user.id)
        }.onSuccess {
            showMessage(if (active) "تم إعادة تفعيل الحساب" else "تم إيقاف الحساب")
        }.onFailure {
            showMessage(it.message ?: "تعذر تحديث حالة الحساب", isError = true)
        }
    }

    fun deleteAccount(accountId: Long) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.deleteAccount(accountId, user.id)
        }.onSuccess {
            showMessage("تم حذف الحساب بنجاح")
        }.onFailure {
            showMessage(it.message ?: "تعذر حذف الحساب", isError = true)
        }
    }

    suspend fun exportCoaExcel(): Result<ByteArray> {
        val company = uiState.value.activeCompany
            ?: return Result.failure(IllegalStateException("لا توجد شركة نشطة"))
        val user = uiState.value.activeUser
            ?: return Result.failure(IllegalStateException("لا يوجد مستخدم نشط"))
        return runCatching {
            repository.exportCoaExcel(company.id, user.id)
        }.onSuccess {
            showMessage("تم تصدير شجرة الحسابات بصيغة Excel بنجاح")
        }.onFailure {
            showMessage(it.message ?: "تعذر تصدير ملف Excel", isError = true)
        }
    }

    fun importCoaExcel(bytes: ByteArray, updateExisting: Boolean = false) = viewModelScope.launch {
        val company = uiState.value.activeCompany ?: return@launch
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.importCoaExcel(company.id, bytes, updateExisting, user.id)
        }.onSuccess { res ->
            val errSuffix = if (res.errors.isNotEmpty()) " • أخطاء: ${res.errors.size}" else ""
            showMessage("استيراد Excel: أضيف ${res.insertedCount}، حُدّث ${res.updatedCount}، تخطي ${res.skippedCount}$errSuffix")
        }.onFailure {
            showMessage(it.message ?: "فشل استيراد شجرة الحسابات من Excel", isError = true)
        }
    }

    fun saveOpeningBalanceDraft(
        batchId: Long?,
        fiscalYearId: Long,
        asOfDate: Long,
        description: String,
        lines: List<OpeningBalanceLineInput>,
        onSaved: (Long) -> Unit = {}
    ) = viewModelScope.launch {
        val company = uiState.value.activeCompany ?: return@launch
        val branch = uiState.value.activeBranch ?: return@launch
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.saveOpeningBalanceDraft(
                SaveOpeningBalanceCommand(
                    batchId = batchId,
                    companyId = company.id,
                    branchId = branch.id,
                    fiscalYearId = fiscalYearId,
                    asOfDate = asOfDate,
                    description = description,
                    lines = lines,
                    userId = user.id
                )
            )
        }.onSuccess { saved ->
            showMessage("تم حفظ مسودة الأرصدة الافتتاحية ${saved.batch.batchNumber}")
            onSaved(saved.batch.id)
        }.onFailure {
            showMessage(it.message ?: "فشل حفظ مسودة الأرصدة الافتتاحية", isError = true)
        }
    }

    fun approveOpeningBalance(
        batchId: Long,
        postOpeningEntry: Boolean = true,
        onSuccess: () -> Unit = {}
    ) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.approveOpeningBalance(batchId, postOpeningEntry, user.id)
        }.onSuccess { approved ->
            refreshTrialBalance()
            showMessage("تم اعتماد الأرصدة الافتتاحية وربطها بالقيد ${approved.batch.linkedEntryNumber ?: ""}")
            onSuccess()
        }.onFailure {
            showMessage(it.message ?: "تعذر اعتماد الأرصدة الافتتاحية", isError = true)
        }
    }

    fun deleteOpeningBalanceDraft(batchId: Long) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.deleteOpeningBalanceDraft(batchId, user.id)
        }.onSuccess {
            showMessage("تم حذف مسودة الأرصدة الافتتاحية")
        }.onFailure {
            showMessage(it.message ?: "تعذر حذف المسودة", isError = true)
        }
    }

    fun upsertAccountMapping(
        mappingId: Long?,
        entityType: LinkEntityType,
        linkRole: LinkRole,
        referenceCode: String,
        referenceNameAr: String,
        accountId: Long,
        currencyCode: String?,
        isDefault: Boolean,
        notes: String?,
        onSuccess: () -> Unit = {}
    ) = viewModelScope.launch {
        val company = uiState.value.activeCompany ?: return@launch
        val branch = uiState.value.activeBranch
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.upsertAccountMapping(
                UpsertAccountMappingCommand(
                    mappingId = mappingId,
                    companyId = company.id,
                    branchId = branch?.id,
                    entityType = entityType,
                    linkRole = linkRole,
                    referenceCode = referenceCode,
                    referenceNameAr = referenceNameAr,
                    accountId = accountId,
                    currencyCode = currencyCode,
                    isDefault = isDefault,
                    isActive = true,
                    notes = notes,
                    userId = user.id
                )
            )
        }.onSuccess {
            showMessage("تم حفظ الربط المحاسبي بنجاح")
            onSuccess()
        }.onFailure {
            showMessage(it.message ?: "تعذر حفظ الربط المحاسبي", isError = true)
        }
    }

    fun toggleAccountMappingActive(mappingId: Long, active: Boolean) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.setAccountMappingActive(mappingId, active, user.id)
        }.onSuccess {
            showMessage(if (active) "تم تفعيل الربط المحاسبي" else "تم إيقاف الربط المحاسبي")
        }.onFailure {
            showMessage(it.message ?: "تعذر تحديث حالة الربط", isError = true)
        }
    }

    fun deleteAccountMapping(mappingId: Long) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.deleteAccountMapping(mappingId, user.id)
        }.onSuccess {
            showMessage("تم حذف الربط المحاسبي")
        }.onFailure {
            showMessage(it.message ?: "تعذر حذف الربط المحاسبي", isError = true)
        }
    }

    fun closeFiscalPeriod(periodId: Long) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.closeFiscalPeriod(periodId, user.id)
        }.onSuccess {
            showMessage("تم إقفال الفترة المالية بنجاح")
        }.onFailure {
            showMessage(it.message ?: "تعذر إقفال الفترة المالية", isError = true)
        }
    }

    fun reopenFiscalPeriod(periodId: Long) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.reopenFiscalPeriod(periodId, user.id)
        }.onSuccess {
            showMessage("تم إعادة فتح الفترة المالية")
        }.onFailure {
            showMessage(it.message ?: "تعذر إعادة فتح الفترة المالية", isError = true)
        }
    }

    fun createCompany(
        code: String,
        nameAr: String,
        nameEn: String,
        activityType: ActivityType,
        baseCurrencyCode: String,
        taxNumber: String?,
        onSuccess: () -> Unit = {}
    ) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.createCompany(code, nameAr, nameEn, activityType, baseCurrencyCode, taxNumber, user.id)
        }.onSuccess { created ->
            repository.setActiveCompany(created.id)
            refreshTrialBalance()
            showMessage("تم تأسيس شركة ${created.nameAr} وتفعيلها")
            onSuccess()
        }.onFailure {
            showMessage(it.message ?: "تعذر إنشاء الشركة", isError = true)
        }
    }

    fun createBranch(code: String, nameAr: String, address: String?, onSuccess: () -> Unit = {}) = viewModelScope.launch {
        val company = uiState.value.activeCompany ?: return@launch
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.createBranch(company.id, code, nameAr, address, user.id)
        }.onSuccess {
            showMessage("تمت إضافة الفرع بنجاح")
            onSuccess()
        }.onFailure {
            showMessage(it.message ?: "تعذر إضافة الفرع", isError = true)
        }
    }

    fun createCostCenter(parentId: Long?, code: String, nameAr: String, onSuccess: () -> Unit = {}) = viewModelScope.launch {
        val company = uiState.value.activeCompany ?: return@launch
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.createCostCenter(company.id, parentId, code, nameAr, user.id)
        }.onSuccess {
            showMessage("تمت إضافة مركز التكلفة بنجاح")
            onSuccess()
        }.onFailure {
            showMessage(it.message ?: "تعذر إضافة مركز التكلفة", isError = true)
        }
    }

    fun addExchangeRate(
        fromCurrencyCode: String,
        rateStr: String,
        notes: String?,
        onSuccess: () -> Unit = {}
    ) = viewModelScope.launch {
        val company = uiState.value.activeCompany ?: return@launch
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            val rate = DecimalMath.parseRateStrict(rateStr)
            repository.addExchangeRate(
                companyId = company.id,
                fromCurrencyCode = fromCurrencyCode,
                toCurrencyCode = company.baseCurrencyCode,
                rate = rate,
                effectiveDate = System.currentTimeMillis(),
                notes = notes,
                userId = user.id
            )
        }.onSuccess {
            showMessage("تم اعتماد سعر الصرف التاريخي بنجاح")
            onSuccess()
        }.onFailure {
            showMessage(it.message ?: "تعذر حفظ سعر الصرف", isError = true)
        }
    }

    suspend fun exportBackupJson(): Result<String> {
        val user = uiState.value.activeUser
            ?: return Result.failure(IllegalStateException("لا يوجد مستخدم نشط"))
        return runCatching {
            repository.exportBackupJson(user.id)
        }.onSuccess {
            showMessage("تم إنشاء ملف النسخة الاحتياطية بنجاح")
        }.onFailure {
            showMessage(it.message ?: "فشل إنشاء النسخة الاحتياطية", isError = true)
        }
    }

    fun restoreBackupJson(rawJson: String) = viewModelScope.launch {
        val user = uiState.value.activeUser ?: return@launch
        runCatching {
            repository.restoreBackupJson(rawJson, user.id)
        }.onSuccess {
            val companies = repository.observeCompanies().first()
            companies.firstOrNull()?.let { repository.setActiveCompany(it.id) }
            refreshTrialBalance()
            showMessage("تمت استعادة النسخة الاحتياطية والتحقق من سلامتها بنجاح")
        }.onFailure {
            showMessage(it.message ?: "فشلت استعادة النسخة الاحتياطية", isError = true)
        }
    }

    fun buildTrialBalanceCsv(): String? {
        val tb = uiState.value.trialBalance ?: return null
        return repository.reportExportGateway.exportTrialBalanceCsv(tb)
    }

    private data class SessionSlice(
        val companies: List<CompanyEntity>,
        val activeCompany: CompanyEntity?,
        val activeBranchId: Long?,
        val users: List<UserEntity>,
        val activeUser: UserEntity?
    )

    private data class CompanySetupPart(
        val branches: List<BranchEntity>,
        val costCenters: List<CostCenterEntity>,
        val exchangeRates: List<ExchangeRateEntity>,
        val fiscalYears: List<FiscalYearEntity>,
        val fiscalPeriods: List<FiscalPeriodEntity>
    )

    private data class CompanyLedgerPart(
        val accounts: List<AccountEntity>,
        val documents: List<AccountingDocumentEntity>,
        val entries: List<JournalEntryWithLines>,
        val postedLines: List<JournalLineEntity>
    )

    private data class CompanyDataSlice(
        val branches: List<BranchEntity> = emptyList(),
        val activeBranch: BranchEntity? = null,
        val costCenters: List<CostCenterEntity> = emptyList(),
        val exchangeRates: List<ExchangeRateEntity> = emptyList(),
        val fiscalYears: List<FiscalYearEntity> = emptyList(),
        val fiscalPeriods: List<FiscalPeriodEntity> = emptyList(),
        val accounts: List<AccountEntity> = emptyList(),
        val openingBalanceBatches: List<OpeningBalanceBatchWithLines> = emptyList(),
        val accountMappings: List<AccountMappingEntity> = emptyList(),
        val documents: List<AccountingDocumentEntity> = emptyList(),
        val journalEntries: List<JournalEntryWithLines> = emptyList(),
        val postedLines: List<JournalLineEntity> = emptyList()
    )

    private data class MetaSlice(
        val ready: Boolean,
        val currencies: List<CurrencyEntity>,
        val auditLogs: List<AuditLogEntity>,
        val trialBalance: TrialBalanceReport?,
        val snackbar: Pair<String, Boolean>?
    )
}
