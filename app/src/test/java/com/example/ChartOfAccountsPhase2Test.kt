package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.DatabaseSeeder
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.ActivityType
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.LinkEntityType
import com.example.data.local.enums.LinkRole
import com.example.data.local.enums.NormalBalance
import com.example.data.local.enums.OpeningBalanceStatus
import com.example.data.local.enums.UserRole
import com.example.data.repository.BravoRepository
import com.example.domain.engine.AccountLinkingEngine
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AccountingException
import com.example.domain.engine.ChartOfAccountsEngine
import com.example.domain.engine.CreateAccountCommand
import com.example.domain.engine.CreateJournalCommand
import com.example.domain.engine.JournalLineInput
import com.example.domain.engine.OpeningBalanceEngine
import com.example.domain.engine.OpeningBalanceLineInput
import com.example.domain.engine.PermissionGuard
import com.example.domain.engine.SaveOpeningBalanceCommand
import com.example.domain.engine.UpdateAccountCommand
import com.example.domain.engine.UpsertAccountMappingCommand
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChartOfAccountsPhase2Test {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: BravoAccountingDatabase
    private lateinit var permissionGuard: PermissionGuard
    private lateinit var accountingEngine: AccountingEngine
    private lateinit var coaEngine: ChartOfAccountsEngine
    private lateinit var openingEngine: OpeningBalanceEngine
    private lateinit var linkingEngine: AccountLinkingEngine
    private lateinit var repository: BravoRepository

    private var companyId: Long = 0L
    private var branchId: Long = 0L
    private var fiscalYearId: Long = 0L
    private var adminId: Long = 0L
    private val currentYear = DateUtils.currentYear()

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BravoAccountingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DatabaseSeeder(db).ensureInitialized()
        bindEngines(db)
    }

    private suspend fun bindEngines(database: BravoAccountingDatabase) {
        permissionGuard = PermissionGuard(database.securityDao())
        accountingEngine = AccountingEngine(database, permissionGuard)
        coaEngine = ChartOfAccountsEngine(database, permissionGuard)
        openingEngine = OpeningBalanceEngine(database, permissionGuard, accountingEngine)
        linkingEngine = AccountLinkingEngine(database, permissionGuard)
        repository = BravoRepository(context, database)

        val company = database.organizationDao().getAllCompanies().first()
        companyId = company.id
        branchId = database.organizationDao().getAllBranches().first { it.companyId == companyId && it.isMain }.id
        fiscalYearId = database.fiscalDao().getAllFiscalYears().first { it.companyId == companyId }.id
        adminId = database.securityDao().getAllUsers().first { it.role == UserRole.ADMIN }.id
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `seeded chart of accounts covers all six categories subbranches contra asset and default links`() = runTest {
        val accounts = db.accountDao().getAccountsForCompany(companyId)
        val byCode = accounts.associateBy { it.code }

        // All 6 root categories exist
        assertEquals(AccountType.ASSET, byCode["1"]?.accountType)
        assertEquals(AccountType.LIABILITY, byCode["2"]?.accountType)
        assertEquals(AccountType.EQUITY, byCode["3"]?.accountType)
        assertEquals(AccountType.REVENUE, byCode["4"]?.accountType)
        assertEquals(AccountType.EXPENSE, byCode["5"]?.accountType)
        assertEquals(AccountType.COST_OF_SALES, byCode["6"]?.accountType)

        // Required sub-categories exist
        val requiredCodes = listOf(
            "11", "1101", "1102", "1103", "1104", "12", "13", "1301",
            "21", "2101", "2103", "22",
            "31", "32", "33", "34",
            "41", "42", "43",
            "51", "52", "53", "54",
            "61", "62"
        )
        requiredCodes.forEach { code ->
            assertNotNull("Missing seeded account code $code", byCode[code])
        }

        // Contra-asset accumulated depreciation has CREDIT normal balance under ASSET
        val accumDep = byCode["1301"]!!
        assertEquals(AccountType.ASSET, accumDep.accountType)
        assertEquals(AccountClassification.CONTRA_ASSET, accumDep.classification)
        assertEquals(NormalBalance.CREDIT, accumDep.normalBalance)
        assertTrue(accumDep.isPostable)

        // Default subledger mappings exist for all 6 entity types
        val mappings = db.accountMappingDao().getMappingsForCompany(companyId)
        LinkEntityType.entries.forEach { type ->
            assertTrue("Missing seeded mapping for $type", mappings.any { it.entityType == type })
        }
    }

    @Test
    fun `auto numbering custom manual code duplicate guard and editing rules behave strictly`() = runTest {
        val cashGroup = db.accountDao().getAccountByCode(companyId, "1101")!!
        val suggested = coaEngine.suggestNextCode(companyId, cashGroup.id)
        assertEquals("110103", suggested)

        val created = coaEngine.createAccount(
            CreateAccountCommand(
                companyId = companyId,
                parentId = cashGroup.id,
                code = suggested,
                nameAr = "صندوق فرع الرياض",
                nameEn = "Riyadh Branch Cash",
                accountType = AccountType.ASSET,
                classification = AccountClassification.CASH_ON_HAND,
                normalBalance = NormalBalance.DEBIT,
                isPostable = true,
                currencyCode = null,
                requireCostCenter = false,
                notes = "صندوق مضاف آلياً",
                userId = adminId
            )
        )
        assertEquals(4, created.level)
        assertEquals("/1/11/1101/110103/", created.path)

        // Duplicate code within same company is blocked
        var duplicateBlocked = false
        try {
            coaEngine.createAccount(
                CreateAccountCommand(
                    companyId = companyId,
                    parentId = cashGroup.id,
                    code = "110103",
                    nameAr = "مكرر",
                    nameEn = "Dup",
                    accountType = AccountType.ASSET,
                    isPostable = true,
                    userId = adminId
                )
            )
        } catch (e: AccountingException.DuplicateAccountCode) {
            duplicateBlocked = true
        }
        assertTrue("Duplicate account code must throw DuplicateAccountCode", duplicateBlocked)

        // Edit name, classification, custom code & notes
        val updated = coaEngine.updateAccount(
            UpdateAccountCommand(
                accountId = created.id,
                companyId = companyId,
                parentId = cashGroup.id,
                code = "110199",
                nameAr = "صندوق فرع الرياض المحدث",
                nameEn = "Riyadh Cash Updated",
                accountType = AccountType.ASSET,
                classification = AccountClassification.CASH_ON_HAND,
                normalBalance = NormalBalance.DEBIT,
                isPostable = true,
                currencyCode = "SAR",
                requireCostCenter = false,
                isActive = true,
                notes = "محدث",
                userId = adminId
            )
        )
        assertEquals("110199", updated.code)
        assertEquals("/1/11/1101/110199/", updated.path)

        // Cannot make a parent with children postable
        var summaryToPostableBlocked = false
        try {
            coaEngine.updateAccount(
                UpdateAccountCommand(
                    accountId = cashGroup.id,
                    companyId = companyId,
                    parentId = cashGroup.parentId,
                    code = cashGroup.code,
                    nameAr = cashGroup.nameAr,
                    nameEn = cashGroup.nameEn,
                    accountType = cashGroup.accountType,
                    classification = cashGroup.classification,
                    normalBalance = cashGroup.normalBalance,
                    isPostable = true,
                    currencyCode = null,
                    requireCostCenter = false,
                    isActive = true,
                    notes = null,
                    userId = adminId
                )
            )
        } catch (e: AccountingException.AccountHasChildrenCannotBePostable) {
            summaryToPostableBlocked = true
        }
        assertTrue("Parent with children cannot become postable", summaryToPostableBlocked)

        // Unused leaf account deletes cleanly
        coaEngine.deleteAccount(updated.id, adminId)
        assertEquals(null, db.accountDao().getAccountById(updated.id))
    }

    @Test
    fun `summary accounts reject direct posting and deactivate blocks posting while contra assets net accurately`() = runTest {
        val currentAssetsGroup = db.accountDao().getAccountByCode(companyId, "11")!!
        val equipment = db.accountDao().getAccountByCode(companyId, "1202")!!
        val accumDep = db.accountDao().getAccountByCode(companyId, "1301")!!
        val depExpense = db.accountDao().getAccountByCode(companyId, "5202")!!
        val capital = db.accountDao().getAccountByCode(companyId, "3101")!!

        // 1. Direct posting to summary account is rejected
        var nonPostableBlocked = false
        try {
            accountingEngine.createJournalEntry(
                CreateJournalCommand(
                    companyId = companyId,
                    branchId = branchId,
                    entryDate = DateUtils.startOfMonth(currentYear, 2),
                    currencyCode = "SAR",
                    description = "قيد غير مسموح على حساب تجميعي",
                    lines = listOf(
                        JournalLineInput(currentAssetsGroup.id, null, "SAR", null, BigDecimal("100"), BigDecimal.ZERO, "مدين"),
                        JournalLineInput(capital.id, null, "SAR", null, BigDecimal.ZERO, BigDecimal("100"), "دائن")
                    ),
                    userId = adminId,
                    postImmediately = true
                )
            )
        } catch (e: AccountingException.NonPostableAccount) {
            nonPostableBlocked = true
        }
        assertTrue("Posting to summary account must fail", nonPostableBlocked)

        // 2. Deactivating an account blocks posting, reactivating restores it
        coaEngine.setAccountActive(equipment.id, false, adminId)
        var inactiveBlocked = false
        try {
            accountingEngine.createJournalEntry(
                CreateJournalCommand(
                    companyId = companyId,
                    branchId = branchId,
                    entryDate = DateUtils.startOfMonth(currentYear, 2),
                    currencyCode = "SAR",
                    description = "محاولة الترحيل على حساب موقوف",
                    lines = listOf(
                        JournalLineInput(equipment.id, null, "SAR", null, BigDecimal("5000"), BigDecimal.ZERO, "شراء"),
                        JournalLineInput(capital.id, null, "SAR", null, BigDecimal.ZERO, BigDecimal("5000"), "رأسمال")
                    ),
                    userId = adminId,
                    postImmediately = true
                )
            )
        } catch (e: AccountingException.InactiveAccount) {
            inactiveBlocked = true
        }
        assertTrue("Deactivated account must reject posting", inactiveBlocked)

        coaEngine.setAccountActive(equipment.id, true, adminId)

        // 3. Post equipment (10,000 DR) & accumulated depreciation contra-asset (2,000 CR)
        accountingEngine.createJournalEntry(
            CreateJournalCommand(
                companyId = companyId,
                branchId = branchId,
                entryDate = DateUtils.startOfMonth(currentYear, 2),
                currencyCode = "SAR",
                description = "إثبات معدات وإهلاك",
                lines = listOf(
                    JournalLineInput(equipment.id, null, "SAR", null, BigDecimal("10000"), BigDecimal.ZERO, "أصل"),
                    JournalLineInput(capital.id, null, "SAR", null, BigDecimal.ZERO, BigDecimal("10000"), "تمويل"),
                    JournalLineInput(depExpense.id, null, "SAR", null, BigDecimal("2000"), BigDecimal.ZERO, "مصروف إهلاك"),
                    JournalLineInput(accumDep.id, null, "SAR", null, BigDecimal.ZERO, BigDecimal("2000"), "مجمع إهلاك")
                ),
                userId = adminId,
                postImmediately = true
            )
        )

        val entries = db.journalDao().observeEntriesWithLines(companyId).first()
        val accounts = db.accountDao().getAccountsForCompany(companyId)
        val summary = accountingEngine.computeDashboardSummary(accounts, entries)

        // Gross Asset 10,000 - Contra-Asset 2,000 = 8,000 net assets
        assertEquals(0, summary.totalAssets.compareTo(BigDecimal("8000.00")))
        assertEquals(0, summary.totalEquity.compareTo(BigDecimal("10000.00")))
        assertEquals(0, summary.totalExpense.compareTo(BigDecimal("2000.00")))

        // Account with journal movements cannot be deleted
        var usedDeleteBlocked = false
        try {
            coaEngine.deleteAccount(equipment.id, adminId)
        } catch (e: AccountingException.AccountCannotBeDeleted) {
            usedDeleteBlocked = true
        }
        assertTrue("Account with journal lines cannot be deleted", usedDeleteBlocked)
    }

    @Test
    fun `opening balances persist unbalanced drafts reject unbalanced approval and generate balanced opening voucher`() = runTest {
        val dbFile = tempFolder.newFile("phase2_persistence.db")
        val diskDb = Room.databaseBuilder(context, BravoAccountingDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        DatabaseSeeder(diskDb).ensureInitialized()
        bindEngines(diskDb)

        val cash = diskDb.accountDao().getAccountByCode(companyId, "110101")!!
        val bank = diskDb.accountDao().getAccountByCode(companyId, "110201")!!
        val capital = diskDb.accountDao().getAccountByCode(companyId, "3101")!!
        val asOf = DateUtils.startOfYear(currentYear)

        // 1. Save an incomplete unbalanced draft (only DR 1,000 USD @ 3.75 = 3,750 SAR)
        val draft = openingEngine.saveDraftBatch(
            SaveOpeningBalanceCommand(
                batchId = null,
                companyId = companyId,
                branchId = branchId,
                fiscalYearId = fiscalYearId,
                asOfDate = asOf,
                description = "أرصدة افتتاحية 2026 مسودة",
                lines = listOf(
                    OpeningBalanceLineInput(cash.id, "USD", BigDecimal("3.75"), BigDecimal("1000"), BigDecimal.ZERO, "نقدية دولار"),
                    OpeningBalanceLineInput(bank.id, "SAR", null, BigDecimal("6250"), BigDecimal.ZERO, "رصيد بنك")
                ),
                userId = adminId
            )
        )
        assertEquals(OpeningBalanceStatus.DRAFT, draft.batch.status)
        assertEquals(0, draft.batch.totalDebitBase.compareTo(BigDecimal("10000.00")))
        assertEquals(0, draft.batch.totalCreditBase.compareTo(DecimalMath.ZERO))

        // Close and reopen real disk DB to verify true durability across restarts
        diskDb.close()
        val reopenedDb = Room.databaseBuilder(context, BravoAccountingDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        bindEngines(reopenedDb)

        val persistedDraft = reopenedDb.openingBalanceDao().getBatchWithLines(draft.batch.id)!!
        assertEquals(OpeningBalanceStatus.DRAFT, persistedDraft.batch.status)
        assertEquals(2, persistedDraft.lines.size)

        // 2. Attempting to approve unbalanced draft throws UnbalancedOpeningBalance
        var unbalancedRejected = false
        try {
            openingEngine.approveBatch(draft.batch.id, postOpeningEntry = true, userId = adminId)
        } catch (e: AccountingException.UnbalancedOpeningBalance) {
            unbalancedRejected = true
        }
        assertTrue("Unbalanced opening balance must NOT approve", unbalancedRejected)

        // 3. Add balancing Capital CR 10,000 SAR, save & approve
        openingEngine.saveDraftBatch(
            SaveOpeningBalanceCommand(
                batchId = draft.batch.id,
                companyId = companyId,
                branchId = branchId,
                fiscalYearId = fiscalYearId,
                asOfDate = asOf,
                description = "أرصدة افتتاحية متوازنة",
                lines = listOf(
                    OpeningBalanceLineInput(cash.id, "USD", BigDecimal("3.75"), BigDecimal("1000"), BigDecimal.ZERO, "نقدية دولار"),
                    OpeningBalanceLineInput(bank.id, "SAR", null, BigDecimal("6250"), BigDecimal.ZERO, "رصيد بنك"),
                    OpeningBalanceLineInput(capital.id, "SAR", null, BigDecimal.ZERO, BigDecimal("10000"), "رأس المال")
                ),
                userId = adminId
            )
        )

        val approved = openingEngine.approveBatch(draft.batch.id, postOpeningEntry = true, userId = adminId)
        assertEquals(OpeningBalanceStatus.APPROVED, approved.batch.status)
        assertNotNull(approved.batch.linkedJournalEntryId)

        val openingEntry = reopenedDb.journalDao().getEntryWithLines(approved.batch.linkedJournalEntryId!!)!!
        val linkedDoc = reopenedDb.journalDao().getDocumentById(openingEntry.entry.documentId!!)!!
        assertEquals(EntryType.OPENING, openingEntry.entry.entryType)
        assertEquals(DocumentType.OPENING_BALANCE, linkedDoc.documentType)
        assertEquals(EntryStatus.POSTED, openingEntry.entry.status)
        assertEquals(0, openingEntry.entry.totalDebitBase.compareTo(BigDecimal("10000.00")))

        val tb = accountingEngine.computeTrialBalance(companyId, DateUtils.startOfYear(currentYear), DateUtils.endOfYear(currentYear))
        assertTrue(tb.isBalanced)
        assertEquals(0, tb.totalClosingDebit.compareTo(BigDecimal("10000.00")))

        // Duplicate approval or deleting an account used in opening lines is blocked
        var reapproveBlocked = false
        try {
            openingEngine.approveBatch(approved.batch.id, postOpeningEntry = true, userId = adminId)
        } catch (e: AccountingException.OpeningBalanceAlreadyApproved) {
            reapproveBlocked = true
        }
        assertTrue("Approved opening batch cannot be re-approved", reapproveBlocked)

        reopenedDb.close()
    }

    @Test
    fun `subledger account linking enforces active postable accounts and prevents duplicates`() = runTest {
        val receivables = db.accountDao().getAccountByCode(companyId, "110301")!!
        val summaryGroup = db.accountDao().getAccountByCode(companyId, "1103")!!

        // Link to summary group fails
        var summaryLinkBlocked = false
        try {
            linkingEngine.upsertMapping(
                UpsertAccountMappingCommand(
                    companyId = companyId,
                    branchId = branchId,
                    entityType = LinkEntityType.CUSTOMER,
                    linkRole = LinkRole.PRIMARY_CONTROL,
                    referenceCode = "CUST-VIP",
                    referenceNameAr = "عملاء كبار الشخصيات",
                    accountId = summaryGroup.id,
                    userId = adminId
                )
            )
        } catch (e: AccountingException.MappingAccountMustBePostable) {
            summaryLinkBlocked = true
        }
        assertTrue("Summary account cannot be linked directly", summaryLinkBlocked)

        // Valid link succeeds
        val link = linkingEngine.upsertMapping(
            UpsertAccountMappingCommand(
                companyId = companyId,
                branchId = branchId,
                entityType = LinkEntityType.CUSTOMER,
                linkRole = LinkRole.PRIMARY_CONTROL,
                referenceCode = "CUST-VIP",
                referenceNameAr = "عملاء كبار الشخصيات",
                accountId = receivables.id,
                userId = adminId
            )
        )
        assertEquals("CUST-VIP", link.referenceCode)

        // Duplicate mapping with same code & role is blocked
        var duplicateBlocked = false
        try {
            linkingEngine.upsertMapping(
                UpsertAccountMappingCommand(
                    companyId = companyId,
                    branchId = branchId,
                    entityType = LinkEntityType.CUSTOMER,
                    linkRole = LinkRole.PRIMARY_CONTROL,
                    referenceCode = "cust-vip",
                    referenceNameAr = "مكرر",
                    accountId = receivables.id,
                    userId = adminId
                )
            )
        } catch (e: AccountingException.DuplicateAccountMapping) {
            duplicateBlocked = true
        }
        assertTrue("Duplicate subledger mapping must be blocked", duplicateBlocked)

        // Toggle & Delete
        linkingEngine.setMappingActive(link.id, false, adminId)
        assertFalse(db.accountMappingDao().getMappingById(link.id)!!.isActive)
        linkingEngine.deleteMapping(link.id, adminId)
        assertEquals(null, db.accountMappingDao().getMappingById(link.id))
    }

    @Test
    fun `excel xlsx export creates valid workbook and imports hierarchy into another company`() = runTest {
        val xlsxBytes = coaEngine.exportChartOfAccountsExcel(companyId, adminId)
        assertTrue("Exported XLSX must be non-empty", xlsxBytes.isNotEmpty())

        // Verify ZIP structure contains xl/worksheets/sheet1.xml & xl/workbook.xml
        val entries = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertTrue(entries.contains("xl/workbook.xml"))
        assertTrue(entries.contains("xl/worksheets/sheet1.xml"))

        // Create a second company (empty accounts if we delete non-needed or create a custom branch test, or delete & re-import)
        val secondCompany = repository.createCompany(
            code = "COMP-02",
            nameAr = "شركة صناعية تجريبية",
            nameEn = "Test Industrial Co",
            activityType = ActivityType.INDUSTRIAL,
            baseCurrencyCode = "SAR",
            taxNumber = null,
            userId = adminId
        )

        // Add a custom leaf in Company 1, re-export, and import into Company 2 (which skips existing seeded codes & inserts custom hierarchy)
        val opExp = db.accountDao().getAccountByCode(companyId, "52")!!
        val customParent = coaEngine.createAccount(
            CreateAccountCommand(
                companyId = companyId,
                parentId = opExp.id,
                code = "5290",
                nameAr = "مصروفات خطوط الإنتاج الخاصة",
                nameEn = "Special Line Expenses",
                accountType = AccountType.EXPENSE,
                classification = AccountClassification.OPERATING_EXPENSE,
                isPostable = false,
                userId = adminId
            )
        )
        coaEngine.createAccount(
            CreateAccountCommand(
                companyId = companyId,
                parentId = customParent.id,
                code = "529001",
                nameAr = "صيانة خط التغليف",
                nameEn = "Packaging Line Maint",
                accountType = AccountType.EXPENSE,
                classification = AccountClassification.OPERATING_EXPENSE,
                isPostable = true,
                userId = adminId
            )
        )

        val updatedXlsx = coaEngine.exportChartOfAccountsExcel(companyId, adminId)
        val importResult = coaEngine.importChartOfAccountsExcel(
            companyId = secondCompany.id,
            bytes = updatedXlsx,
            updateExisting = false,
            userId = adminId
        )

        assertTrue("No import errors expected, got: ${importResult.errors}", importResult.errors.isEmpty())
        assertEquals(2, importResult.insertedCount)

        val importedLeaf = db.accountDao().getAccountByCode(secondCompany.id, "529001")
        assertNotNull(importedLeaf)
        assertEquals("صيانة خط التغليف", importedLeaf!!.nameAr)
        assertEquals(4, importedLeaf.level)
        assertEquals("/5/52/5290/529001/", importedLeaf.path)
    }

    @Test
    fun `room migration 1 to 2 preserves phase 1 accounts and initializes phase 2 tables`() = runTest {
        val migFile = tempFolder.newFile("migration_1_2_test.db")
        val dbPath = migFile.absolutePath

        // 1. Build real v1 SQLite database before opening with Room v2
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbPath)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE companies (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            code TEXT NOT NULL,
                            nameAr TEXT NOT NULL,
                            nameEn TEXT NOT NULL,
                            activityType TEXT NOT NULL,
                            baseCurrencyCode TEXT NOT NULL,
                            taxNumber TEXT,
                            isActive INTEGER NOT NULL,
                            syncUuid TEXT NOT NULL,
                            updatedAt INTEGER NOT NULL,
                            syncStatus TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE branches (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            companyId INTEGER NOT NULL,
                            code TEXT NOT NULL,
                            nameAr TEXT NOT NULL,
                            nameEn TEXT NOT NULL,
                            address TEXT,
                            isMain INTEGER NOT NULL,
                            isActive INTEGER NOT NULL,
                            syncUuid TEXT NOT NULL,
                            updatedAt INTEGER NOT NULL,
                            syncStatus TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE fiscal_years (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            companyId INTEGER NOT NULL,
                            code TEXT NOT NULL,
                            nameAr TEXT NOT NULL,
                            startDate INTEGER NOT NULL,
                            endDate INTEGER NOT NULL,
                            status TEXT NOT NULL,
                            syncUuid TEXT NOT NULL,
                            updatedAt INTEGER NOT NULL,
                            syncStatus TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE currencies (
                            code TEXT NOT NULL PRIMARY KEY,
                            nameAr TEXT NOT NULL,
                            nameEn TEXT NOT NULL,
                            symbol TEXT NOT NULL,
                            decimalPlaces INTEGER NOT NULL,
                            isBase INTEGER NOT NULL,
                            isActive INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE accounts (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            companyId INTEGER NOT NULL,
                            parentId INTEGER,
                            code TEXT NOT NULL,
                            path TEXT NOT NULL,
                            level INTEGER NOT NULL,
                            nameAr TEXT NOT NULL,
                            nameEn TEXT NOT NULL,
                            accountType TEXT NOT NULL,
                            normalBalance TEXT NOT NULL,
                            isPostable INTEGER NOT NULL,
                            currencyCode TEXT,
                            requireCostCenter INTEGER NOT NULL,
                            isSystemAccount INTEGER NOT NULL,
                            isActive INTEGER NOT NULL,
                            syncUuid TEXT NOT NULL,
                            updatedAt INTEGER NOT NULL,
                            syncStatus TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE journal_entries (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            companyId INTEGER NOT NULL,
                            branchId INTEGER NOT NULL,
                            fiscalYearId INTEGER NOT NULL,
                            fiscalPeriodId INTEGER NOT NULL,
                            documentId INTEGER NOT NULL,
                            entryNumber TEXT NOT NULL,
                            entryDate INTEGER NOT NULL,
                            entryType TEXT NOT NULL,
                            documentType TEXT NOT NULL,
                            currencyCode TEXT NOT NULL,
                            exchangeRate TEXT NOT NULL,
                            totalDebitBase TEXT NOT NULL,
                            totalCreditBase TEXT NOT NULL,
                            status TEXT NOT NULL,
                            description TEXT NOT NULL,
                            reversedEntryId INTEGER,
                            reversalReason TEXT,
                            createdByUserId INTEGER NOT NULL,
                            postedByUserId INTEGER,
                            postedAt INTEGER,
                            syncUuid TEXT NOT NULL,
                            updatedAt INTEGER NOT NULL,
                            syncStatus TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("INSERT INTO currencies VALUES ('SAR','ريال سعودي','Saudi Riyal','ر.س',2,1,1)")
                    db.execSQL("INSERT INTO companies VALUES (1,'COMP-01','الشركة الأم','Parent Co','COMMERCIAL','SAR',NULL,1,'uuid-c1',1000,'LOCAL_ONLY')")
                    db.execSQL("INSERT INTO branches VALUES (1,1,'BR-01','الفرع الرئيسي','Main Branch',NULL,1,1,'uuid-b1',1000,'LOCAL_ONLY')")
                    db.execSQL("INSERT INTO fiscal_years VALUES (1,1,'FY-2026','2026',1767225600000,1798761599999,'OPEN','uuid-fy1',1000,'LOCAL_ONLY')")
                    db.execSQL("INSERT INTO accounts VALUES (1,1,NULL,'1','/1/',1,'الأصول','Assets','ASSET','DEBIT',0,NULL,0,1,1,'uuid-a1',1000,'LOCAL_ONLY')")
                    db.execSQL("INSERT INTO accounts VALUES (2,1,1,'110101','/1/110101/',2,'الصندوق','Cash','ASSET','DEBIT',1,NULL,0,1,1,'uuid-a2',1000,'LOCAL_ONLY')")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        helper.writableDatabase.close()

        // 2. Reopen via SupportSQLiteOpenHelper with MIGRATION_1_2 executed directly against v1 file
        val migratedConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbPath)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                    if (oldVersion == 1 && newVersion == 2) {
                        BravoAccountingDatabase.MIGRATION_1_2.migrate(db)
                    }
                }
            })
            .build()
        val migratedDb = FrameworkSQLiteOpenHelperFactory().create(migratedConfig).writableDatabase

        // Verify v1 accounts retained and got classification='GENERAL' and notes=NULL
        migratedDb.query("SELECT code, classification, notes FROM accounts ORDER BY id").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("1", cursor.getString(0))
            assertEquals("GENERAL", cursor.getString(1))
            assertTrue(cursor.isNull(2))
            assertTrue(cursor.moveToNext())
            assertEquals("110101", cursor.getString(0))
            assertEquals("GENERAL", cursor.getString(1))
        }

        // Verify newly migrated Phase 2 tables exist & enforce schema
        migratedDb.execSQL(
            """
            INSERT INTO account_mappings
            (companyId, branchId, entityType, linkRole, referenceCode, referenceNameAr, accountId, currencyCode, isDefault, isActive, notes, syncUuid, updatedAt, syncStatus)
            VALUES (1, 1, 'CASHBOX', 'PRIMARY_CONTROL', 'CASH-01', 'الصندوق الرئيسي', 2, 'SAR', 1, 1, NULL, 'uuid-m1', 1000, 'LOCAL_ONLY')
            """.trimIndent()
        )
        migratedDb.query("SELECT COUNT(*) FROM account_mappings").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        migratedDb.close()
    }
}
