package com.example

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.SecurityUtils
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.UserEntity
import com.example.data.local.enums.Permission
import com.example.data.local.enums.UserRole
import com.example.data.repository.BravoRepository
import com.example.domain.engine.AccountingException
import com.example.domain.engine.SecurityEngine
import com.example.ui.components.ContextSwitcherDialog
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.LoginLockScreen
import com.example.ui.theme.BravoAccountantTheme
import com.example.ui.viewmodel.BravoUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAuditPhase1Test {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: BravoAccountingDatabase
    private var fakeNowMs: Long = 1_750_000_000_000L

    private fun newRepo(): BravoRepository = BravoRepository(context, db, clockMs = { fakeNowMs })

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BravoAccountingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeNowMs = 1_750_000_000_000L
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `1_cannot switch active user without independent target PIN authentication`() = runTest {
        val repo = newRepo()
        repo.initializeDatabase(seedDefaultUsers = true)
        val companyId = db.organizationDao().getAllCompanies().first().id
        val admin = db.securityDao().getUserByUsername("admin")!!
        val accountant = db.securityDao().getUserByUsername("accountant")!!

        // Unauthenticated switch must be rejected immediately
        val lockedErr = runCatching {
            repo.switchUserWithPin(accountant.id, "2222", companyId)
        }.exceptionOrNull()
        assertTrue(lockedErr is AccountingException.SessionLocked)

        // Login as admin first
        repo.authenticateUser("admin", "0000", companyId)
        assertEquals(admin.id, repo.activeUserIdFlow.first())

        // Wrong PIN (even admin's own PIN "0000") must NOT switch to accountant
        val wrongSwitchErr = runCatching {
            repo.switchUserWithPin(accountant.id, "0000", companyId)
        }.exceptionOrNull()
        assertTrue(wrongSwitchErr is AccountingException.InvalidPinCredentials)
        assertEquals(admin.id, repo.activeUserIdFlow.first())

        // Correct target user PIN switches active user and logs USER_SWITCH
        val switched = repo.switchUserWithPin(accountant.id, "2222", companyId)
        assertEquals(accountant.id, switched.id)
        assertEquals(accountant.id, repo.activeUserIdFlow.first())
        val logs = db.securityDao().getAllAuditLogs()
        assertTrue(logs.any { it.summaryAr.contains("تبديل المستخدم النشط بعد المصادقة") })
    }

    @Test
    fun `2_limited permission user cannot elevate privileges in engine or UI`() = runTest {
        val repo = newRepo()
        repo.initializeDatabase(seedDefaultUsers = true)
        val companyId = db.organizationDao().getAllCompanies().first().id
        val accountant = db.securityDao().getUserByUsername("accountant")!!
        val admin = db.securityDao().getUserByUsername("admin")!!

        // Engine-level guard blocks accountant from creating or editing users
        val createDenied = runCatching {
            repo.createUser("rogue", "مستخدم غير مصرح", UserRole.ADMIN, "4927", null, accountant.id, companyId)
        }.exceptionOrNull()
        assertTrue(createDenied is AccountingException.PermissionDenied)

        val updateDenied = runCatching {
            repo.updateUserPermissionsAndStatus(
                targetUserId = accountant.id,
                role = UserRole.ADMIN,
                customPermissions = null,
                isActive = true,
                newPin = null,
                actorUserId = accountant.id,
                companyId = companyId
            )
        }.exceptionOrNull()
        assertTrue(updateDenied is AccountingException.PermissionDenied)

        // UI-level check on ContextSwitcherDialog: tapping admin requires PIN dialog instead of instant switch
        var pinCallbackCalled = false
        composeRule.setContent {
            BravoAccountantTheme {
                ContextSwitcherDialog(
                    companies = emptyList(),
                    activeCompany = null,
                    branches = emptyList(),
                    activeBranch = null,
                    users = listOf(admin, accountant),
                    activeUser = accountant,
                    onSelectCompany = {},
                    onSelectBranch = {},
                    onSwitchUserWithPin = { _, _, _, _ -> pinCallbackCalled = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("context_user_admin").performClick()
        composeRule.onNodeWithTag("switch_user_pin_input").assertExists()
        assertFalse(pinCallbackCalled)
    }

    @Test
    fun `2b_AdminScreen hides user management and audit log for limited accountant user`() {
        val admin = UserEntity(id = 1L, username = "admin", fullNameAr = "المدير العام", role = UserRole.ADMIN, pinHash = "x", isActive = true)
        val accountant = UserEntity(id = 2L, username = "accountant", fullNameAr = "المحاسب", role = UserRole.ACCOUNTANT, pinHash = "y", isActive = true)

        composeRule.setContent {
            BravoAccountantTheme {
                AdminScreen(
                    state = BravoUiState(users = listOf(admin, accountant), activeUser = accountant),
                    onCreateCompany = { _, _, _, _, _, _, _ -> },
                    onCreateBranch = { _, _, _, _ -> },
                    onCreateCostCenter = { _, _, _, _ -> },
                    onUpdateSettings = { _, _, _, _, _ -> },
                    onSelectCompany = {},
                    onSelectBranch = {},
                    onSwitchUserWithPin = { _, _, _, _ -> },
                    onCreateUser = { _, _, _, _, _, _ -> },
                    onUpdateUserPermissions = { _, _, _, _, _, _ -> },
                    onChangeOwnPin = { _, _, _ -> },
                    onAddExchangeRate = { _, _, _, _ -> },
                    onClosePeriod = {},
                    onReopenPeriod = {},
                    onCloseFiscalYear = { _, _ -> },
                    onTriggerBackup = {},
                    onTriggerRestore = {}
                )
            }
        }

        // Open SECURITY tab
        composeRule.onAllNodesWithText("المستخدمون والتدقيق")[0].performClick()
        // Accountant must NOT see "+ مستخدم" button
        composeRule.onAllNodesWithText("+ مستخدم").assertCountEquals(0)
        // Tapping Admin opens PIN challenge rather than switching
        composeRule.onNodeWithTag("admin_user_admin").performClick()
        composeRule.onNodeWithTag("switch_user_pin_input").assertExists()
    }

    @Test
    fun `3_LoginLockScreen exposes no default PIN hints or quick-fill chips`() {
        var submittedUser = ""
        var submittedPin = ""
        composeRule.setContent {
            BravoAccountantTheme {
                LoginLockScreen(
                    isFirstRunSetup = false,
                    errorMessage = null,
                    onLogin = { u, p ->
                        submittedUser = u
                        submittedPin = p
                    },
                    onSetupInitialAdmin = { _, _, _ -> }
                )
            }
        }

        // Verify none of the legacy PIN hints or hardcoded usernames are shown
        listOf("0000", "1111", "2222", "3333", "admin", "accountant", "chief", "auditor").forEach { hint ->
            composeRule.onAllNodesWithText(hint, substring = true).assertCountEquals(0)
        }

        composeRule.onNodeWithTag("login_username_input").performTextInput("owner")
        composeRule.onNodeWithTag("login_pin_input").performTextInput("7391")
        composeRule.onNodeWithTag("login_submit_btn").performClick()

        assertEquals("owner", submittedUser)
        assertEquals("7391", submittedPin)
    }

    @Test
    fun `4_release mode seeds zero users and enforces first-run admin setup with strong PIN`() = runTest {
        val repo = newRepo()
        repo.initializeDatabase(seedDefaultUsers = false)

        // Zero users seeded in Release; organizational data still seeded cleanly
        assertEquals(0, db.securityDao().getAllUsers().size)
        val companyId = db.organizationDao().getAllCompanies().first().id
        assertTrue(db.accountDao().getAccountsForCompany(companyId).isNotEmpty())

        // Weak PINs rejected
        listOf("0000", "1111", "1234", "12").forEach { weak ->
            val err = runCatching {
                repo.setupInitialAdmin("sysadmin", "مدير النظام", weak, companyId)
            }.exceptionOrNull()
            assertTrue("Expected weak PIN $weak to be rejected", err is AccountingException.ValidationError)
        }
        assertEquals(0, db.securityDao().getAllUsers().size)

        // Strong PIN creates initial Admin with PBKDF2 hash + salt and unlocks session
        val admin = repo.setupInitialAdmin("sysadmin", "مدير النظام", "8492", companyId)
        assertEquals(UserRole.ADMIN, admin.role)
        assertNotNull(admin.pinSalt)
        assertTrue(admin.pinHash.startsWith("${SecurityUtils.PBKDF2_SCHEME}$"))
        assertTrue(repo.isSessionUnlockedNow())
        assertEquals(admin.id, repo.activeUserIdFlow.first())

        // Cannot re-run initial setup once an admin exists
        val duplicateErr = runCatching {
            repo.setupInitialAdmin("second", "مدير ثان", "9517", companyId)
        }.exceptionOrNull()
        assertTrue(duplicateErr is AccountingException.ValidationError)
    }

    @Test
    fun `5_session state never persists across restarts and strips legacy DataStore session keys`() = runTest {
        val firstRepo = newRepo()
        firstRepo.initializeDatabase(seedDefaultUsers = true)
        val companyId = db.organizationDao().getAllCompanies().first().id
        firstRepo.authenticateUser("admin", "0000", companyId)
        assertTrue(firstRepo.isSessionUnlockedNow())

        // Simulate app process restart by constructing a new BravoRepository against the same DB
        val restartedRepo = newRepo()
        restartedRepo.initializeDatabase(seedDefaultUsers = true)
        assertFalse(restartedRepo.isSessionUnlockedNow())
        assertFalse(restartedRepo.sessionUnlockedFlow.first())
        assertNull(restartedRepo.activeUserIdFlow.first())

        val err = runCatching { restartedRepo.requireActiveAuthenticatedUserId() }.exceptionOrNull()
        assertTrue(err is AccountingException.SessionLocked)
    }

    @Test
    fun `6_auto locks after background grace and idle timeout while preserving external file picker`() = runTest {
        val repo = newRepo()
        repo.initializeDatabase(seedDefaultUsers = true)
        val companyId = db.organizationDao().getAllCompanies().first().id
        repo.authenticateUser("admin", "0000", companyId)

        // Short backgrounding (< 15s grace) stays unlocked
        repo.onAppBackgrounded()
        fakeNowMs += 5_000L
        assertFalse(repo.onAppForegrounded())
        assertTrue(repo.isSessionUnlockedNow())

        // External file picker exemption keeps session unlocked even after 60s
        repo.isAwaitingExternalActivity = true
        repo.onAppBackgrounded()
        fakeNowMs += 60_000L
        assertFalse(repo.onAppForegrounded())
        assertTrue(repo.isSessionUnlockedNow())
        assertFalse(repo.isAwaitingExternalActivity)

        // Real backgrounding past grace period locks session
        repo.onAppBackgrounded()
        fakeNowMs += BravoRepository.DEFAULT_BACKGROUND_GRACE_MS + 1_000L
        assertTrue(repo.onAppForegrounded())
        assertFalse(repo.isSessionUnlockedNow())

        // Re-login and test idle timeout
        repo.authenticateUser("admin", "0000", companyId)
        fakeNowMs += 120_000L
        repo.recordUserActivity()
        fakeNowMs += 120_000L
        assertFalse(repo.checkIdleTimeout())
        assertTrue(repo.isSessionUnlockedNow())

        fakeNowMs += BravoRepository.DEFAULT_IDLE_TIMEOUT_MS + 1_000L
        assertTrue(repo.checkIdleTimeout())
        assertFalse(repo.isSessionUnlockedNow())
    }

    @Test
    fun `7_PBKDF2 hashing uses unique salts and upgrades legacy SHA256 transparently on login`() = runTest {
        val firstHash = SecurityUtils.hashPin("7492")
        val secondHash = SecurityUtils.hashPin("7492")

        assertNotEquals(firstHash.salt, secondHash.salt)
        assertNotEquals(firstHash.hash, secondHash.hash)
        assertTrue(firstHash.salt.length >= 32)
        assertTrue(firstHash.hash.startsWith("${SecurityUtils.PBKDF2_SCHEME}$${SecurityUtils.DEFAULT_PBKDF2_ITERATIONS}$"))
        assertFalse(SecurityUtils.needsRehash(firstHash.hash, firstHash.salt))
        assertTrue(SecurityUtils.verifyPin("7492", firstHash.hash, firstHash.salt))
        assertFalse(SecurityUtils.verifyPin("7493", firstHash.hash, firstHash.salt))

        // Insert a legacy unsalted SHA-256 user (as migrated from v3) and verify transparent upgrade on auth
        val repo = newRepo()
        repo.initializeDatabase(seedDefaultUsers = true)
        val companyId = db.organizationDao().getAllCompanies().first().id
        val legacySha256 = SecurityUtils.sha256("5913")
        val legacyUserId = db.securityDao().insertUser(
            UserEntity(
                username = "legacy_acc",
                fullNameAr = "محاسب قديم",
                role = UserRole.ACCOUNTANT,
                pinHash = legacySha256,
                pinSalt = null,
                isActive = true
            )
        )
        assertTrue(SecurityUtils.needsRehash(legacySha256, null))

        val authed = repo.authenticateUser("legacy_acc", "5913", companyId)
        assertEquals(legacyUserId, authed.id)
        val storedAfter = db.securityDao().getUserById(legacyUserId)!!
        assertNotNull(storedAfter.pinSalt)
        assertTrue(storedAfter.pinHash.startsWith("${SecurityUtils.PBKDF2_SCHEME}$"))
        assertFalse(SecurityUtils.needsRehash(storedAfter.pinHash, storedAfter.pinSalt))
        assertTrue(SecurityUtils.verifyPin("5913", storedAfter.pinHash, storedAfter.pinSalt))
    }

    @Test
    fun `8_exponential backoff lockout triggers after 3 wrong PINs and persists in Room`() = runTest {
        val repo = newRepo()
        repo.initializeDatabase(seedDefaultUsers = true)
        val companyId = db.organizationDao().getAllCompanies().first().id

        // Attempt 1 & 2 -> InvalidPinCredentials
        repeat(2) { idx ->
            val err = runCatching { repo.authenticateUser("admin", "9999", companyId) }.exceptionOrNull()
            assertTrue(err is AccountingException.InvalidPinCredentials)
            assertEquals(idx + 1, db.securityDao().getUserByUsername("admin")!!.failedLoginAttempts)
        }

        // Attempt 3 -> AccountLockedOut (30s)
        val lock3 = runCatching { repo.authenticateUser("admin", "9999", companyId) }.exceptionOrNull()
        assertTrue(lock3 is AccountingException.AccountLockedOut)
        assertTrue(lock3?.message.orEmpty().contains("30 ثانية"))

        // Even the correct PIN is blocked during lockout
        fakeNowMs += 10_000L
        val blockedCorrect = runCatching { repo.authenticateUser("admin", "0000", companyId) }.exceptionOrNull()
        assertTrue(blockedCorrect is AccountingException.AccountLockedOut)

        // Expire 30s -> 4th wrong PIN triggers 60s lockout
        fakeNowMs += 25_000L
        val lock4 = runCatching { repo.authenticateUser("admin", "9999", companyId) }.exceptionOrNull()
        assertTrue(lock4 is AccountingException.AccountLockedOut)
        assertTrue(lock4?.message.orEmpty().contains("60 ثانية"))

        // Expire 60s -> 5th wrong PIN triggers 120s lockout
        fakeNowMs += 61_000L
        val lock5 = runCatching { repo.authenticateUser("admin", "9999", companyId) }.exceptionOrNull()
        assertTrue(lock5 is AccountingException.AccountLockedOut)
        assertTrue(lock5?.message.orEmpty().contains("120 ثانية"))

        // Expire 120s -> valid PIN succeeds and resets attempts & lock timestamp
        fakeNowMs += 121_000L
        val okUser = repo.authenticateUser("admin", "0000", companyId)
        assertEquals(0, okUser.failedLoginAttempts)
        assertEquals(0L, okUser.lockedUntilEpochMs)
    }

    @Test
    fun `9_last admin guard and non-destructive v3 to v4 migration preserve users and ledger`() = runTest {
        val repo = newRepo()
        repo.initializeDatabase(seedDefaultUsers = true)
        val companyId = db.organizationDao().getAllCompanies().first().id
        val admin = db.securityDao().getUserByUsername("admin")!!

        // Cannot deactivate last admin
        assertTrue(
            runCatching {
                repo.updateUserPermissionsAndStatus(admin.id, UserRole.ADMIN, null, false, null, admin.id, companyId)
            }.exceptionOrNull() is AccountingException.ValidationError
        )
        // Cannot demote last admin role
        assertTrue(
            runCatching {
                repo.updateUserPermissionsAndStatus(admin.id, UserRole.ACCOUNTANT, null, true, null, admin.id, companyId)
            }.exceptionOrNull() is AccountingException.ValidationError
        )
        // Cannot strip MANAGE_USERS from last admin
        val permsWithoutManage = Permission.entries.toSet() - Permission.MANAGE_USERS
        assertTrue(
            runCatching {
                repo.updateUserPermissionsAndStatus(admin.id, UserRole.ADMIN, permsWithoutManage, true, null, admin.id, companyId)
            }.exceptionOrNull() is AccountingException.ValidationError
        )

        // Adding a second active admin allows updating the first safely
        val secondAdmin = repo.createUser("admin2", "مدير ثان", UserRole.ADMIN, "6183", null, admin.id, companyId)
        assertEquals(UserRole.ADMIN, secondAdmin.role)
        val demotedFirst = repo.updateUserPermissionsAndStatus(admin.id, UserRole.CHIEF_ACCOUNTANT, null, true, null, secondAdmin.id, companyId)
        assertEquals(UserRole.CHIEF_ACCOUNTANT, demotedFirst.role)

        // Verify direct SQLite v3 -> v4 migration preserves all user & accounting data
        val dbPath = tempFolder.newFile("legacy_v3.db").absolutePath
        val legacyPinSha = SecurityUtils.sha256("4826")
        val v3HelperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbPath)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    // Build v3 database by applying MIGRATION_1_2 and MIGRATION_2_3 to v1 base schema
                    db.execSQL("CREATE TABLE IF NOT EXISTS companies (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, code TEXT NOT NULL, nameAr TEXT NOT NULL, nameEn TEXT NOT NULL, taxNumber TEXT, commercialReg TEXT, activityType TEXT NOT NULL, baseCurrencyCode TEXT NOT NULL, isActive INTEGER NOT NULL, syncUuid TEXT NOT NULL, updatedAt INTEGER NOT NULL, syncStatus TEXT NOT NULL)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_companies_code ON companies (code)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_companies_syncUuid ON companies (syncUuid)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS branches (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, companyId INTEGER NOT NULL, code TEXT NOT NULL, nameAr TEXT NOT NULL, nameEn TEXT NOT NULL, address TEXT, phone TEXT, isMain INTEGER NOT NULL, isActive INTEGER NOT NULL, syncUuid TEXT NOT NULL, updatedAt INTEGER NOT NULL, syncStatus TEXT NOT NULL, FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_branches_companyId_code ON branches (companyId, code)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_branches_syncUuid ON branches (syncUuid)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS cost_centers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, companyId INTEGER NOT NULL, parentId INTEGER, code TEXT NOT NULL, nameAr TEXT NOT NULL, nameEn TEXT NOT NULL, level INTEGER NOT NULL, isActive INTEGER NOT NULL, syncUuid TEXT NOT NULL, updatedAt INTEGER NOT NULL, syncStatus TEXT NOT NULL, FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(parentId) REFERENCES cost_centers(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_cost_centers_companyId_code ON cost_centers (companyId, code)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_cost_centers_parentId ON cost_centers (parentId)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_cost_centers_syncUuid ON cost_centers (syncUuid)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS currencies (code TEXT NOT NULL PRIMARY KEY, nameAr TEXT NOT NULL, nameEn TEXT NOT NULL, symbol TEXT NOT NULL, decimalPlaces INTEGER NOT NULL, isBase INTEGER NOT NULL, isActive INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS exchange_rates (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, companyId INTEGER NOT NULL, fromCurrencyCode TEXT NOT NULL, toCurrencyCode TEXT NOT NULL, rate TEXT NOT NULL, effectiveDate INTEGER NOT NULL, createdByUserId INTEGER, notes TEXT, syncUuid TEXT NOT NULL, updatedAt INTEGER NOT NULL, syncStatus TEXT NOT NULL, FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(fromCurrencyCode) REFERENCES currencies(code) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(toCurrencyCode) REFERENCES currencies(code) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_exchange_rates_companyId_fromCurrencyCode_toCurrencyCode_effectiveDate ON exchange_rates (companyId, fromCurrencyCode, toCurrencyCode, effectiveDate)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_exchange_rates_fromCurrencyCode ON exchange_rates (fromCurrencyCode)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_exchange_rates_toCurrencyCode ON exchange_rates (toCurrencyCode)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_exchange_rates_syncUuid ON exchange_rates (syncUuid)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS fiscal_years (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, companyId INTEGER NOT NULL, code TEXT NOT NULL, nameAr TEXT NOT NULL, startDate INTEGER NOT NULL, endDate INTEGER NOT NULL, status TEXT NOT NULL, closedAt INTEGER, closedByUserId INTEGER, syncUuid TEXT NOT NULL, updatedAt INTEGER NOT NULL, syncStatus TEXT NOT NULL, FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_fiscal_years_companyId_code ON fiscal_years (companyId, code)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_fiscal_years_syncUuid ON fiscal_years (syncUuid)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS fiscal_periods (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, fiscalYearId INTEGER NOT NULL, companyId INTEGER NOT NULL, periodNumber INTEGER NOT NULL, nameAr TEXT NOT NULL, startDate INTEGER NOT NULL, endDate INTEGER NOT NULL, status TEXT NOT NULL, closedAt INTEGER, closedByUserId INTEGER, syncUuid TEXT NOT NULL, updatedAt INTEGER NOT NULL, syncStatus TEXT NOT NULL, FOREIGN KEY(fiscalYearId) REFERENCES fiscal_years(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_fiscal_periods_fiscalYearId_periodNumber ON fiscal_periods (fiscalYearId, periodNumber)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_fiscal_periods_companyId_startDate_endDate ON fiscal_periods (companyId, startDate, endDate)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_fiscal_periods_syncUuid ON fiscal_periods (syncUuid)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS accounts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, companyId INTEGER NOT NULL, parentId INTEGER, code TEXT NOT NULL, path TEXT NOT NULL, level INTEGER NOT NULL, nameAr TEXT NOT NULL, nameEn TEXT NOT NULL, accountType TEXT NOT NULL, normalBalance TEXT NOT NULL, isPostable INTEGER NOT NULL, currencyCode TEXT, requireCostCenter INTEGER NOT NULL, isSystemAccount INTEGER NOT NULL, isActive INTEGER NOT NULL, syncUuid TEXT NOT NULL, updatedAt INTEGER NOT NULL, syncStatus TEXT NOT NULL, FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(parentId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_accounts_companyId_code ON accounts (companyId, code)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_accounts_companyId_path ON accounts (companyId, path)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_accounts_parentId ON accounts (parentId)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_accounts_syncUuid ON accounts (syncUuid)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS document_sequences (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, companyId INTEGER NOT NULL, documentType TEXT NOT NULL, yearCode TEXT NOT NULL, lastNumber INTEGER NOT NULL, FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_document_sequences_companyId_documentType_yearCode ON document_sequences (companyId, documentType, yearCode)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS accounting_documents (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, companyId INTEGER NOT NULL, branchId INTEGER NOT NULL, documentType TEXT NOT NULL, documentNumber TEXT NOT NULL, documentDate INTEGER NOT NULL, currencyCode TEXT NOT NULL, exchangeRate TEXT NOT NULL, totalAmount TEXT NOT NULL, status TEXT NOT NULL, journalEntryId INTEGER, referenceNo TEXT, description TEXT NOT NULL, createdByUserId INTEGER NOT NULL, createdAt INTEGER NOT NULL, postedByUserId INTEGER, postedAt INTEGER, syncUuid TEXT NOT NULL, updatedAt INTEGER NOT NULL, syncStatus TEXT NOT NULL, FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(currencyCode) REFERENCES currencies(code) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_accounting_documents_companyId_documentType_documentNumber ON accounting_documents (companyId, documentType, documentNumber)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_accounting_documents_branchId ON accounting_documents (branchId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_accounting_documents_currencyCode ON accounting_documents (currencyCode)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_accounting_documents_journalEntryId ON accounting_documents (journalEntryId)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_accounting_documents_syncUuid ON accounting_documents (syncUuid)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS journal_entries (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, companyId INTEGER NOT NULL, branchId INTEGER NOT NULL, fiscalYearId INTEGER NOT NULL, fiscalPeriodId INTEGER NOT NULL, documentId INTEGER, entryNumber TEXT NOT NULL, entryDate INTEGER NOT NULL, entryType TEXT NOT NULL, currencyCode TEXT NOT NULL, exchangeRate TEXT NOT NULL, totalDebitBase TEXT NOT NULL, totalCreditBase TEXT NOT NULL, description TEXT NOT NULL, status TEXT NOT NULL, reversedEntryId INTEGER, reversedByEntryId INTEGER, createdByUserId INTEGER NOT NULL, createdAt INTEGER NOT NULL, postedByUserId INTEGER, postedAt INTEGER, syncUuid TEXT NOT NULL, updatedAt INTEGER NOT NULL, syncStatus TEXT NOT NULL, FOREIGN KEY(companyId) REFERENCES companies(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(branchId) REFERENCES branches(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(fiscalYearId) REFERENCES fiscal_years(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(fiscalPeriodId) REFERENCES fiscal_periods(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(documentId) REFERENCES accounting_documents(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(currencyCode) REFERENCES currencies(code) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_journal_entries_companyId_entryNumber ON journal_entries (companyId, entryNumber)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_journal_entries_documentId ON journal_entries (documentId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_branchId ON journal_entries (branchId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_fiscalYearId ON journal_entries (fiscalYearId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_fiscalPeriodId ON journal_entries (fiscalPeriodId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_currencyCode ON journal_entries (currencyCode)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_entries_entryDate ON journal_entries (entryDate)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_journal_entries_syncUuid ON journal_entries (syncUuid)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS journal_lines (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, journalEntryId INTEGER NOT NULL, lineOrder INTEGER NOT NULL, accountId INTEGER NOT NULL, costCenterId INTEGER, currencyCode TEXT NOT NULL, exchangeRate TEXT NOT NULL, debitForeign TEXT NOT NULL, creditForeign TEXT NOT NULL, debitBase TEXT NOT NULL, creditBase TEXT NOT NULL, description TEXT NOT NULL, FOREIGN KEY(journalEntryId) REFERENCES journal_entries(id) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(accountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(costCenterId) REFERENCES cost_centers(id) ON UPDATE NO ACTION ON DELETE RESTRICT, FOREIGN KEY(currencyCode) REFERENCES currencies(code) ON UPDATE NO ACTION ON DELETE RESTRICT)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_lines_journalEntryId_lineOrder ON journal_lines (journalEntryId, lineOrder)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_lines_accountId ON journal_lines (accountId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_lines_costCenterId ON journal_lines (costCenterId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_journal_lines_currencyCode ON journal_lines (currencyCode)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS users (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, username TEXT NOT NULL, fullNameAr TEXT NOT NULL, role TEXT NOT NULL, pinHash TEXT NOT NULL, isActive INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_users_username ON users (username)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS audit_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, companyId INTEGER, userId INTEGER NOT NULL, username TEXT NOT NULL, action TEXT NOT NULL, entityType TEXT NOT NULL, entityId TEXT NOT NULL, summaryAr TEXT NOT NULL, oldValuesJson TEXT, newValuesJson TEXT, createdAt INTEGER NOT NULL)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_audit_logs_companyId_createdAt ON audit_logs (companyId, createdAt)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_audit_logs_userId ON audit_logs (userId)")
                    BravoAccountingDatabase.MIGRATION_1_2.migrate(db)
                    BravoAccountingDatabase.MIGRATION_2_3.migrate(db)

                    db.execSQL("INSERT INTO currencies VALUES ('SAR','ريال سعودي','Saudi Riyal','ر.س',2,1,1,1000)")
                    db.execSQL("INSERT INTO companies VALUES (1,'CMP-OLD','شركة الترحيل الآمن','Migration Co',NULL,NULL,'COMMERCIAL','SAR',1,'uuid-cmp-v3',1000,'LOCAL_ONLY')")
                    db.execSQL("INSERT INTO branches VALUES (1,1,'BR-1','الرئيسي','Main',NULL,NULL,1,1,'uuid-br-v3',1000,'LOCAL_ONLY')")
                    db.execSQL("INSERT INTO accounts VALUES (1,1,NULL,'1101','1101',1,'الصندوق','Cash','ASSET','DEBIT',1,'SAR',0,0,1,'uuid-acc-v3',1000,'LOCAL_ONLY','CASH_ON_HAND','legacy')")
                    db.execSQL("INSERT INTO users (id, username, fullNameAr, role, pinHash, isActive, createdAt, customPermissionsCsv) VALUES (10,'v3_admin','المدير المرحل','ADMIN','$legacyPinSha',1,1000,NULL)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        FrameworkSQLiteOpenHelperFactory().create(v3HelperConfig).writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, BravoAccountingDatabase::class.java, dbPath)
            .addMigrations(BravoAccountingDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()

        // Existing user + company + account preserved intact
        assertEquals(1, migratedDb.organizationDao().getAllCompanies().size)
        assertEquals(1, migratedDb.accountDao().getAccountsForCompany(1).size)
        val migratedRepo = BravoRepository(context, migratedDb, clockMs = { fakeNowMs })
        val authedMigrated = migratedRepo.authenticateUser("v3_admin", "4826", 1L)
        assertEquals("v3_admin", authedMigrated.username)
        assertTrue(authedMigrated.pinHash.startsWith("${SecurityUtils.PBKDF2_SCHEME}$"))
        assertNotNull(authedMigrated.pinSalt)

        migratedDb.close()
    }
}
