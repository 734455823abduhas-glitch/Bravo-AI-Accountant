package com.example.data.repository

import android.content.Context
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
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.Permission
import com.example.domain.engine.AccountLinkingEngine
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AccountingException
import com.example.domain.engine.ChartOfAccountsEngine
import com.example.domain.engine.CoaExcelImportResult
import com.example.domain.engine.CreateAccountCommand
import com.example.domain.engine.CreateJournalCommand
import com.example.domain.engine.JournalLineInput
import com.example.domain.engine.OpeningBalanceEngine
import com.example.domain.engine.PermissionGuard
import com.example.domain.engine.SaveOpeningBalanceCommand
import com.example.domain.engine.TrialBalanceReport
import com.example.domain.engine.UpdateAccountCommand
import com.example.domain.engine.UpsertAccountMappingCommand
import com.example.domain.future.DefaultReportExportGateway
import com.example.domain.future.ReportExportGateway
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.math.BigDecimal

private val Context.bravoSessionDataStore by preferencesDataStore(name = "bravo_session_prefs")

class BravoRepository(
    private val context: Context,
    private val db: BravoAccountingDatabase
) {
    private val seeder = DatabaseSeeder(db)
    val permissionGuard = PermissionGuard(db.securityDao())
    val accountingEngine = AccountingEngine(db, permissionGuard)
    val chartOfAccountsEngine = ChartOfAccountsEngine(db, permissionGuard)
    val openingBalanceEngine = OpeningBalanceEngine(db, permissionGuard, accountingEngine)
    val accountLinkingEngine = AccountLinkingEngine(db, permissionGuard)
    val backupManager = BackupManager(db, permissionGuard)
    val reportExportGateway: ReportExportGateway = DefaultReportExportGateway()

    private object PrefKeys {
        val ACTIVE_COMPANY_ID = longPreferencesKey("active_company_id")
        val ACTIVE_BRANCH_ID = longPreferencesKey("active_branch_id")
        val ACTIVE_USER_ID = longPreferencesKey("active_user_id")
    }

    suspend fun initializeDatabase() {
        seeder.ensureInitialized()
    }

    val activeCompanyIdFlow: Flow<Long?> = context.bravoSessionDataStore.data.map { it[PrefKeys.ACTIVE_COMPANY_ID] }
    val activeBranchIdFlow: Flow<Long?> = context.bravoSessionDataStore.data.map { it[PrefKeys.ACTIVE_BRANCH_ID] }
    val activeUserIdFlow: Flow<Long?> = context.bravoSessionDataStore.data.map { it[PrefKeys.ACTIVE_USER_ID] }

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

    suspend fun setActiveUser(userId: Long, companyId: Long?) {
        val user = db.securityDao().getUserById(userId) ?: return
        context.bravoSessionDataStore.edit { it[PrefKeys.ACTIVE_USER_ID] = userId }
        db.securityDao().insertAuditLog(
            AuditLogEntity(
                companyId = companyId,
                userId = user.id,
                username = user.username,
                action = AuditAction.USER_SWITCH,
                entityType = "User",
                entityId = user.id.toString(),
                summaryAr = "تبديل المستخدم النشط إلى: ${user.fullNameAr} (${user.role.labelAr})"
            )
        )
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

    // Delegations to Accounting Engine, COA Engine, Opening Balance Engine & Account Linking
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

    suspend fun computeTrialBalance(companyId: Long, fromDate: Long, toDate: Long): TrialBalanceReport =
        accountingEngine.computeTrialBalance(companyId, fromDate, toDate)

    suspend fun exportBackupJson(userId: Long): String =
        backupManager.exportBackupJson(userId)

    suspend fun restoreBackupJson(rawJson: String, userId: Long) =
        backupManager.restoreBackupJson(rawJson, userId)
}
