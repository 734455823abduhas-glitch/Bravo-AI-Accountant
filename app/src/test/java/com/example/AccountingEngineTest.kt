package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.backup.BackupManager
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.DatabaseSeeder
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.UserRole
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AccountingException
import com.example.domain.engine.ChartOfAccountsEngine
import com.example.domain.engine.CreateAccountCommand
import com.example.domain.engine.CreateJournalCommand
import com.example.domain.engine.JournalLineInput
import com.example.domain.engine.PermissionGuard
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccountingEngineTest {

    private lateinit var db: BravoAccountingDatabase
    private lateinit var permissionGuard: PermissionGuard
    private lateinit var engine: AccountingEngine
    private lateinit var coaEngine: ChartOfAccountsEngine
    private lateinit var backupManager: BackupManager

    private var companyId: Long = 0L
    private var branchId: Long = 0L
    private var adminId: Long = 0L
    private var auditorId: Long = 0L
    private var cashAccountId: Long = 0L
    private var salesAccountId: Long = 0L
    private var groupAccountId: Long = 0L
    private var currentYear: Int = DateUtils.currentYear()

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BravoAccountingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        DatabaseSeeder(db).ensureInitialized()

        permissionGuard = PermissionGuard(db.securityDao())
        engine = AccountingEngine(db, permissionGuard)
        coaEngine = ChartOfAccountsEngine(db, permissionGuard)
        backupManager = BackupManager(db, permissionGuard)

        val company = db.organizationDao().getAllCompanies().first()
        companyId = company.id
        branchId = db.organizationDao().getAllBranches().first { it.companyId == companyId }.id

        val users = db.securityDao().getAllUsers()
        adminId = users.first { it.role == UserRole.ADMIN }.id
        auditorId = users.first { it.role == UserRole.AUDITOR }.id

        val accounts = db.accountDao().getAccountsForCompany(companyId)
        cashAccountId = accounts.first { it.code == "110101" }.id
        salesAccountId = accounts.first { it.code == "4101" }.id
        groupAccountId = accounts.first { it.code == "11" }.id
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `balanced double entry posts atomically and updates trial balance with exact BigDecimal`() = runTest {
        val entryDate = DateUtils.startOfMonth(currentYear, 3) + 10_000L
        val amount = BigDecimal("1234.56")

        val posted = engine.createJournalEntry(
            CreateJournalCommand(
                companyId = companyId,
                branchId = branchId,
                entryDate = entryDate,
                currencyCode = "SAR",
                description = "مبيعات نقدية دقيقة",
                lines = listOf(
                    JournalLineInput(cashAccountId, null, "SAR", null, amount, BigDecimal.ZERO, "تحصيل"),
                    JournalLineInput(salesAccountId, null, "SAR", null, BigDecimal.ZERO, amount, "إيراد")
                ),
                userId = adminId,
                postImmediately = true
            )
        )

        assertEquals(EntryStatus.POSTED, posted.entry.status)
        assertEquals(0, posted.entry.totalDebitBase.compareTo(posted.entry.totalCreditBase))

        val tb = engine.computeTrialBalance(
            companyId,
            DateUtils.startOfYear(currentYear),
            DateUtils.endOfYear(currentYear)
        )
        assertTrue(tb.isBalanced)
        assertEquals(0, tb.totalClosingDebit.compareTo(BigDecimal("1234.56")))
        assertEquals(0, tb.totalClosingCredit.compareTo(BigDecimal("1234.56")))
    }

    @Test
    fun `unbalanced entry is rejected and rolled back`() = runTest {
        val entryDate = DateUtils.startOfMonth(currentYear, 4) + 10_000L
        var thrown: Throwable? = null
        try {
            engine.createJournalEntry(
                CreateJournalCommand(
                    companyId = companyId,
                    branchId = branchId,
                    entryDate = entryDate,
                    currencyCode = "SAR",
                    description = "قيد غير متوازن",
                    lines = listOf(
                        JournalLineInput(cashAccountId, null, "SAR", null, BigDecimal("100.00"), BigDecimal.ZERO),
                        JournalLineInput(salesAccountId, null, "SAR", null, BigDecimal.ZERO, BigDecimal("99.99"))
                    ),
                    userId = adminId,
                    postImmediately = true
                )
            )
        } catch (t: Throwable) {
            thrown = t
        }

        assertTrue(thrown is AccountingException.UnbalancedEntry)
        assertEquals(0, db.journalDao().getAllEntries().size)
        assertEquals(0, db.journalDao().getAllDocuments().size)
    }

    @Test
    fun `posting to non-postable group account is prohibited`() = runTest {
        val entryDate = DateUtils.startOfMonth(currentYear, 4) + 10_000L
        var thrown: Throwable? = null
        try {
            engine.createJournalEntry(
                CreateJournalCommand(
                    companyId = companyId,
                    branchId = branchId,
                    entryDate = entryDate,
                    currencyCode = "SAR",
                    description = "محاولة ترحيل لحساب تجميعي",
                    lines = listOf(
                        JournalLineInput(groupAccountId, null, "SAR", null, BigDecimal("500.00"), BigDecimal.ZERO),
                        JournalLineInput(salesAccountId, null, "SAR", null, BigDecimal.ZERO, BigDecimal("500.00"))
                    ),
                    userId = adminId,
                    postImmediately = true
                )
            )
        } catch (t: Throwable) {
            thrown = t
        }

        assertTrue(thrown is AccountingException.NonPostableAccount)
    }

    @Test
    fun `posted entry cannot be modified or deleted and document cannot be posted twice`() = runTest {
        val entryDate = DateUtils.startOfMonth(currentYear, 5) + 10_000L
        val posted = engine.createJournalEntry(
            CreateJournalCommand(
                companyId = companyId,
                branchId = branchId,
                entryDate = entryDate,
                currencyCode = "SAR",
                description = "قيد نهائي",
                lines = listOf(
                    JournalLineInput(cashAccountId, null, "SAR", null, BigDecimal("250.00"), BigDecimal.ZERO),
                    JournalLineInput(salesAccountId, null, "SAR", null, BigDecimal.ZERO, BigDecimal("250.00"))
                ),
                userId = adminId,
                postImmediately = true
            )
        )

        var editError: Throwable? = null
        try {
            engine.updateDraftEntry(
                entryId = posted.entry.id,
                entryDate = entryDate,
                description = "محاولة تعديل",
                lines = listOf(
                    JournalLineInput(cashAccountId, null, "SAR", null, BigDecimal("300.00"), BigDecimal.ZERO),
                    JournalLineInput(salesAccountId, null, "SAR", null, BigDecimal.ZERO, BigDecimal("300.00"))
                ),
                userId = adminId
            )
        } catch (t: Throwable) {
            editError = t
        }
        assertTrue(editError is AccountingException.EntryAlreadyPosted)

        var deleteError: Throwable? = null
        try {
            engine.deleteDraftEntry(posted.entry.id, adminId)
        } catch (t: Throwable) {
            deleteError = t
        }
        assertTrue(deleteError is AccountingException.EntryAlreadyPosted)

        var duplicatePostError: Throwable? = null
        try {
            engine.postDocument(posted.entry.documentId!!, adminId)
        } catch (t: Throwable) {
            duplicatePostError = t
        }
        assertTrue(duplicatePostError is AccountingException.DocumentAlreadyPosted)
    }

    @Test
    fun `reversal entry swaps debits and credits and zeroes net trial balance`() = runTest {
        val entryDate = DateUtils.startOfMonth(currentYear, 6) + 10_000L
        val posted = engine.createJournalEntry(
            CreateJournalCommand(
                companyId = companyId,
                branchId = branchId,
                entryDate = entryDate,
                currencyCode = "SAR",
                description = "قيد سيتم عكسه",
                lines = listOf(
                    JournalLineInput(cashAccountId, null, "SAR", null, BigDecimal("800.00"), BigDecimal.ZERO),
                    JournalLineInput(salesAccountId, null, "SAR", null, BigDecimal.ZERO, BigDecimal("800.00"))
                ),
                userId = adminId,
                postImmediately = true
            )
        )

        val reversal = engine.reverseJournalEntry(
            entryId = posted.entry.id,
            reason = "خطأ في قيمة الفاتورة",
            reversalDate = entryDate + 1_000L,
            userId = adminId
        )

        assertEquals(EntryType.REVERSAL, reversal.entry.entryType)
        assertEquals(posted.entry.id, reversal.entry.reversedEntryId)

        val updatedOriginal = db.journalDao().getEntryById(posted.entry.id)!!
        assertEquals(EntryStatus.REVERSED, updatedOriginal.status)
        assertEquals(reversal.entry.id, updatedOriginal.reversedByEntryId)

        val tb = engine.computeTrialBalance(
            companyId,
            DateUtils.startOfYear(currentYear),
            DateUtils.endOfYear(currentYear)
        )
        assertTrue(tb.isBalanced)
        assertEquals(0, tb.totalClosingDebit.compareTo(BigDecimal.ZERO))
        assertEquals(0, tb.totalClosingCredit.compareTo(BigDecimal.ZERO))

        // Reversing again must fail
        var secondReverseErr: Throwable? = null
        try {
            engine.reverseJournalEntry(posted.entry.id, "تكرار", entryDate + 2_000L, adminId)
        } catch (t: Throwable) {
            secondReverseErr = t
        }
        assertTrue(secondReverseErr is AccountingException.CannotReverseEntry)
    }

    @Test
    fun `fiscal period cannot close with drafts and blocks posting once closed`() = runTest {
        val julyDate = DateUtils.startOfMonth(currentYear, 7) + 10_000L
        val period = db.fiscalDao().findPeriodForDate(companyId, julyDate)!!

        val draft = engine.createJournalEntry(
            CreateJournalCommand(
                companyId = companyId,
                branchId = branchId,
                entryDate = julyDate,
                currencyCode = "SAR",
                description = "مسودة معلقة",
                lines = listOf(
                    JournalLineInput(cashAccountId, null, "SAR", null, BigDecimal("100.00"), BigDecimal.ZERO),
                    JournalLineInput(salesAccountId, null, "SAR", null, BigDecimal.ZERO, BigDecimal("100.00"))
                ),
                userId = adminId,
                postImmediately = false
            )
        )

        var closeWithDraftErr: Throwable? = null
        try {
            engine.closeFiscalPeriod(period.id, adminId)
        } catch (t: Throwable) {
            closeWithDraftErr = t
        }
        assertTrue(closeWithDraftErr is AccountingException.CannotClosePeriodWithDrafts)

        // Post the draft, then close the period
        engine.postJournalEntry(draft.entry.id, adminId)
        engine.closeFiscalPeriod(period.id, adminId)

        val closedPeriod = db.fiscalDao().getPeriodById(period.id)!!
        assertEquals(FiscalStatus.CLOSED, closedPeriod.status)

        // Posting into closed period must fail
        var postInClosedErr: Throwable? = null
        try {
            engine.createJournalEntry(
                CreateJournalCommand(
                    companyId = companyId,
                    branchId = branchId,
                    entryDate = julyDate + 50_000L,
                    currencyCode = "SAR",
                    description = "محاولة ترحيل في فترة مغلقة",
                    lines = listOf(
                        JournalLineInput(cashAccountId, null, "SAR", null, BigDecimal("50.00"), BigDecimal.ZERO),
                        JournalLineInput(salesAccountId, null, "SAR", null, BigDecimal.ZERO, BigDecimal("50.00"))
                    ),
                    userId = adminId,
                    postImmediately = true
                )
            )
        } catch (t: Throwable) {
            postInClosedErr = t
        }
        assertTrue(postInClosedErr is AccountingException.PeriodClosed)
    }

    @Test
    fun `historical exchange rates are preserved on older posted entries when newer rates are added`() = runTest {
        val febDate = DateUtils.startOfMonth(currentYear, 2) + 10_000L
        val augDate = DateUtils.startOfMonth(currentYear, 8) + 10_000L

        // Initial seeded USD -> SAR rate is 3.75
        val febEntry = engine.createJournalEntry(
            CreateJournalCommand(
                companyId = companyId,
                branchId = branchId,
                entryDate = febDate,
                currencyCode = "USD",
                description = "عملية دولار تاريخية",
                lines = listOf(
                    JournalLineInput(cashAccountId, null, "USD", null, BigDecimal("100.00"), BigDecimal.ZERO),
                    JournalLineInput(salesAccountId, null, "USD", null, BigDecimal.ZERO, BigDecimal("100.00"))
                ),
                userId = adminId,
                postImmediately = true
            )
        )
        assertEquals(0, febEntry.entry.totalDebitBase.compareTo(BigDecimal("375.00")))

        // Add new rate 3.90 effective August
        db.currencyDao().insertExchangeRate(
            ExchangeRateEntity(
                companyId = companyId,
                fromCurrencyCode = "USD",
                toCurrencyCode = "SAR",
                rate = DecimalMath.parseRateStrict("3.900000"),
                effectiveDate = augDate - 5_000L,
                createdByUserId = adminId
            )
        )

        val augEntry = engine.createJournalEntry(
            CreateJournalCommand(
                companyId = companyId,
                branchId = branchId,
                entryDate = augDate,
                currencyCode = "USD",
                description = "عملية دولار بالسعر الجديد",
                lines = listOf(
                    JournalLineInput(cashAccountId, null, "USD", null, BigDecimal("100.00"), BigDecimal.ZERO),
                    JournalLineInput(salesAccountId, null, "USD", null, BigDecimal.ZERO, BigDecimal("100.00"))
                ),
                userId = adminId,
                postImmediately = true
            )
        )
        assertEquals(0, augEntry.entry.totalDebitBase.compareTo(BigDecimal("390.00")))

        // Old entry remains untouched at 375.00
        val reloadedFeb = db.journalDao().getEntryById(febEntry.entry.id)!!
        assertEquals(0, reloadedFeb.totalDebitBase.compareTo(BigDecimal("375.00")))
        assertEquals(0, reloadedFeb.exchangeRate.compareTo(BigDecimal("3.75")))
    }

    @Test
    fun `unlimited hierarchical COA supports deep levels and blocks parents with movements`() = runTest {
        val level5 = coaEngine.createAccount(
            CreateAccountCommand(
                companyId = companyId,
                parentId = salesAccountId,
                code = "410101",
                nameAr = "مبيعات التجزئة",
                nameEn = "Retail Sales",
                accountType = AccountType.REVENUE,
                isPostable = true,
                userId = adminId
            )
        )
        assertEquals(4, level5.level)

        val level6 = coaEngine.createAccount(
            CreateAccountCommand(
                companyId = companyId,
                parentId = level5.id,
                code = "41010101",
                nameAr = "مبيعات التجزئة - الإلكترونيات",
                nameEn = "Electronics Retail",
                accountType = AccountType.REVENUE,
                isPostable = true,
                userId = adminId
            )
        )
        assertEquals(5, level6.level)
        assertTrue(level6.path.endsWith("/410101/41010101/"))

        // Parent 410101 must now be non-postable automatically
        val reloadedParent = db.accountDao().getAccountById(level5.id)!!
        assertFalse(reloadedParent.isPostable)

        // Post to level6
        val date = DateUtils.startOfMonth(currentYear, 1) + 10_000L
        engine.createJournalEntry(
            CreateJournalCommand(
                companyId = companyId,
                branchId = branchId,
                entryDate = date,
                currencyCode = "SAR",
                description = "بيع إلكترونيات",
                lines = listOf(
                    JournalLineInput(cashAccountId, null, "SAR", null, BigDecimal("1000.00"), BigDecimal.ZERO),
                    JournalLineInput(level6.id, null, "SAR", null, BigDecimal.ZERO, BigDecimal("1000.00"))
                ),
                userId = adminId,
                postImmediately = true
            )
        )

        // Adding child under level6 which now has movements must fail
        var err: Throwable? = null
        try {
            coaEngine.createAccount(
                CreateAccountCommand(
                    companyId = companyId,
                    parentId = level6.id,
                    code = "4101010101",
                    nameAr = "فرع غير مسموح",
                    nameEn = "Blocked Child",
                    accountType = AccountType.REVENUE,
                    isPostable = true,
                    userId = adminId
                )
            )
        } catch (t: Throwable) {
            err = t
        }
        assertTrue(err is AccountingException.AccountHasMovementsCannotBeParent)
    }

    @Test
    fun `rbac permission guard blocks unauthorized auditor and records audit log`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 9) + 10_000L
        var err: Throwable? = null
        try {
            engine.createJournalEntry(
                CreateJournalCommand(
                    companyId = companyId,
                    branchId = branchId,
                    entryDate = date,
                    currencyCode = "SAR",
                    description = "محاولة غير مصرح بها",
                    lines = listOf(
                        JournalLineInput(cashAccountId, null, "SAR", null, BigDecimal("10.00"), BigDecimal.ZERO),
                        JournalLineInput(salesAccountId, null, "SAR", null, BigDecimal.ZERO, BigDecimal("10.00"))
                    ),
                    userId = auditorId,
                    postImmediately = true
                )
            )
        } catch (t: Throwable) {
            err = t
        }

        assertTrue(err is AccountingException.PermissionDenied)
        val deniedLog = db.securityDao().getAllAuditLogs()
            .lastOrNull { it.action == AuditAction.PERMISSION_DENIED }
        assertNotNull(deniedLog)
    }

    @Test
    fun `backup and restore validates sha256 checksum and restores full database state`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 10) + 10_000L
        val posted = engine.createJournalEntry(
            CreateJournalCommand(
                companyId = companyId,
                branchId = branchId,
                entryDate = date,
                currencyCode = "SAR",
                description = "قيد قبل النسخ الاحتياطي",
                lines = listOf(
                    JournalLineInput(cashAccountId, null, "SAR", null, BigDecimal("450.25"), BigDecimal.ZERO),
                    JournalLineInput(salesAccountId, null, "SAR", null, BigDecimal.ZERO, BigDecimal("450.25"))
                ),
                userId = adminId,
                postImmediately = true
            )
        )

        val backupJson = backupManager.exportBackupJson(adminId)

        // Tampered JSON must be rejected
        val tamperedJson = backupJson.replace("450.25", "999.99")
        var tamperError: Throwable? = null
        try {
            backupManager.restoreBackupJson(tamperedJson, adminId)
        } catch (t: Throwable) {
            tamperError = t
        }
        assertTrue(tamperError is AccountingException.ValidationError)

        // Post another entry after backup, then restore snapshot -> new entry should disappear, old entry restored
        val afterBackup = engine.createJournalEntry(
            CreateJournalCommand(
                companyId = companyId,
                branchId = branchId,
                entryDate = date + 50_000L,
                currencyCode = "SAR",
                description = "قيد بعد النسخ الاحتياطي",
                lines = listOf(
                    JournalLineInput(cashAccountId, null, "SAR", null, BigDecimal("100.00"), BigDecimal.ZERO),
                    JournalLineInput(salesAccountId, null, "SAR", null, BigDecimal.ZERO, BigDecimal("100.00"))
                ),
                userId = adminId,
                postImmediately = true
            )
        )
        assertEquals(2, db.journalDao().getAllEntries().size)

        backupManager.restoreBackupJson(backupJson, adminId)

        val restoredEntries = db.journalDao().getAllEntries()
        assertEquals(1, restoredEntries.size)
        assertEquals(posted.entry.entryNumber, restoredEntries.first().entryNumber)
        assertEquals(0, restoredEntries.first().totalDebitBase.compareTo(BigDecimal("450.25")))
        assertFalse(restoredEntries.any { it.entryNumber == afterBackup.entry.entryNumber })
    }
}
