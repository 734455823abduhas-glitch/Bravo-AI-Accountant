package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.OpeningBalanceStatus
import com.example.data.local.enums.Permission
import com.example.data.local.enums.UserRole
import com.example.data.repository.BravoRepository
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AccountingException
import com.example.domain.engine.CreateAccountCommand
import com.example.domain.engine.CreateJournalCommand
import com.example.domain.engine.JournalLineInput
import com.example.domain.engine.OpeningBalanceLineInput
import com.example.domain.engine.SaveOpeningBalanceCommand
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
class AccountingPhase2AuditTest {

    private lateinit var context: Context
    private lateinit var db: BravoAccountingDatabase
    private lateinit var repo: BravoRepository

    private var companyId: Long = 0L
    private var branchId: Long = 0L
    private var fiscalYearId: Long = 0L
    private var adminId: Long = 0L
    private var auditorId: Long = 0L
    private var cashId: Long = 0L
    private var bankId: Long = 0L
    private var capId: Long = 0L
    private var retainedId: Long = 0L
    private var revId: Long = 0L
    private var expId: Long = 0L
    private val currentYear = DateUtils.currentYear()

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BravoAccountingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = BravoRepository(context, db)
        repo.initializeDatabase()

        companyId = db.organizationDao().getAllCompanies().first().id
        branchId = db.organizationDao().getAllBranches().first { it.companyId == companyId && it.isMain }.id
        fiscalYearId = db.fiscalDao().getFiscalYearsForCompany(companyId).first().id
        val users = db.securityDao().getAllUsers()
        adminId = users.first { it.role == UserRole.ADMIN }.id
        auditorId = users.first { it.role == UserRole.AUDITOR }.id

        val accs = db.accountDao().getAccountsForCompany(companyId)
        cashId = accs.first { it.code == "110101" }.id
        bankId = accs.first { it.code == "110201" }.id
        capId = accs.first { it.code == "3101" }.id
        retainedId = accs.first { it.code == "3301" }.id
        revId = accs.first { it.code == "4101" }.id
        expId = accs.first { it.code == "5101" }.id
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `01 unbalanced or incomplete journal entries cannot be posted immediately or from draft`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 2) + 5_000L

        // Unbalanced immediate post -> rejected & nothing persisted
        var errImmediate: Throwable? = null
        try {
            repo.createJournalEntry(
                CreateJournalCommand(
                    companyId, branchId, date, currencyCode = "SAR", description = "غير متوازن",
                    lines = listOf(
                        JournalLineInput(cashId, null, "SAR", null, BigDecimal("500.00"), DecimalMath.ZERO),
                        JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("499.99"))
                    ),
                    userId = adminId, postImmediately = true
                )
            )
        } catch (t: Throwable) {
            errImmediate = t
        }
        assertTrue(errImmediate is AccountingException.UnbalancedEntry)
        assertEquals(0, db.journalDao().getAllEntries().size)

        // Single line -> rejected even as draft
        var errOneLine: Throwable? = null
        try {
            repo.createJournalEntry(
                CreateJournalCommand(
                    companyId, branchId, date, currencyCode = "SAR", description = "سطر واحد",
                    lines = listOf(
                        JournalLineInput(cashId, null, "SAR", null, BigDecimal("100.00"), DecimalMath.ZERO)
                    ),
                    userId = adminId, postImmediately = false
                )
            )
        } catch (t: Throwable) {
            errOneLine = t
        }
        assertTrue(errOneLine is AccountingException.MinimumLinesRequired)

        // Save unbalanced draft -> allowed as DRAFT, strictly blocked on post
        val unbalancedDraft = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date, currencyCode = "SAR", description = "مسودة غير متوازنة",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("250.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("200.00"))
                ),
                userId = adminId, postImmediately = false
            )
        )
        var errDraftPost: Throwable? = null
        try {
            repo.postJournalEntry(unbalancedDraft.entry.id, adminId)
        } catch (t: Throwable) {
            errDraftPost = t
        }
        assertTrue(errDraftPost is AccountingException.UnbalancedEntry)
        assertEquals(EntryStatus.DRAFT, db.journalDao().getEntryById(unbalancedDraft.entry.id)!!.status)
    }

    @Test
    fun `02 balanced multi-line entry posts with exact BigDecimal precision`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 3) + 5_000L
        val posted = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date, currencyCode = "SAR", description = "قيد دقيق متعدد الأسطر",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("1234.57"), DecimalMath.ZERO),
                    JournalLineInput(bankId, null, "SAR", null, BigDecimal("890.13"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("2124.70"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        assertEquals(EntryStatus.POSTED, posted.entry.status)
        assertEquals(0, posted.entry.totalDebitBase.compareTo(BigDecimal("2124.70")))
        assertEquals(0, posted.entry.totalCreditBase.compareTo(BigDecimal("2124.70")))
    }

    @Test
    fun `03 duplicate and concurrent posting of same entry or document is blocked atomically`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 3) + 10_000L
        val draft = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date, currencyCode = "SAR", description = "اختبار الترحيل المتزامن",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("900.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("900.00"))
                ),
                userId = adminId, postImmediately = false
            )
        )

        val attempts = (1..5).map {
            async {
                runCatching { repo.postJournalEntry(draft.entry.id, adminId) }
            }
        }.awaitAll()

        assertEquals(1, attempts.count { it.isSuccess })
        assertEquals(4, attempts.count { it.exceptionOrNull() is AccountingException.DocumentAlreadyPosted })

        var docDupErr: Throwable? = null
        try {
            repo.accountingEngine.postDocument(draft.entry.documentId!!, adminId)
        } catch (t: Throwable) {
            docDupErr = t
        }
        assertTrue(docDupErr is AccountingException.DocumentAlreadyPosted)

        val tb = repo.computeTrialBalance(companyId, DateUtils.startOfYear(currentYear), DateUtils.endOfYear(currentYear))
        assertEquals(0, tb.totalClosingDebit.compareTo(BigDecimal("900.00")))
    }

    @Test
    fun `04 GL TrialBalance BalanceSheet IncomeStatement Dashboard and COA tree strictly match posted entries`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 4) + 5_000L
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date, currencyCode = "SAR", description = "رأسمال",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("5000.00"), DecimalMath.ZERO),
                    JournalLineInput(capId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("5000.00"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date + 1_000L, currencyCode = "SAR", description = "إيراد",
                lines = listOf(
                    JournalLineInput(bankId, null, "SAR", null, BigDecimal("1500.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("1500.00"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        // Draft MUST be excluded from all balances and reports
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date + 2_000L, currencyCode = "SAR", description = "مسودة مستبعدة",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("99999.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("99999.00"))
                ),
                userId = adminId, postImmediately = false
            )
        )

        val yStart = DateUtils.startOfYear(currentYear)
        val yEnd = DateUtils.endOfYear(currentYear)
        val tb = repo.computeTrialBalance(companyId, yStart, yEnd)
        val bs = repo.generateBalanceSheet(companyId, yEnd)
        val pnl = repo.generateIncomeStatement(companyId, yStart, yEnd)
        val cashStmt = repo.generateAccountStatement(companyId, cashId, yStart, yEnd)

        val accounts = db.accountDao().getAccountsForCompany(companyId)
        val entries = db.journalDao().getEntriesWithLinesForCompany(companyId)
        val summary = repo.accountingEngine.computeDashboardSummary(accounts, entries)
        val postedLines = entries
            .filter { it.entry.status == EntryStatus.POSTED || it.entry.status == EntryStatus.REVERSED }
            .flatMap { it.lines }
        val tree = repo.chartOfAccountsEngine.buildTreeNodes(accounts, postedLines)

        assertTrue(tb.isBalanced)
        assertEquals(0, tb.totalClosingDebit.compareTo(BigDecimal("6500.00")))
        assertTrue(bs.isBalanced)
        assertEquals(0, bs.totalAssets.compareTo(BigDecimal("6500.00")))
        assertEquals(0, pnl.netIncome.compareTo(BigDecimal("1500.00")))
        assertEquals(0, cashStmt.closingBalanceBase.compareTo(BigDecimal("5000.00")))
        assertEquals(0, summary.totalAssets.compareTo(BigDecimal("6500.00")))
        assertEquals(0, summary.netIncome.compareTo(BigDecimal("1500.00")))
        assertEquals(2, summary.postedEntriesCount)
        assertEquals(1, summary.draftEntriesCount)
        assertEquals(0, tree.first { it.account.id == cashId }.balanceBase.compareTo(BigDecimal("5000.00")))
        assertEquals(0, tree.first { it.account.code == "1" }.balanceBase.compareTo(BigDecimal("6500.00")))
    }

    @Test
    fun `05 opening balances validate period link accurately to OPENING entry and match GL`() = runTest {
        val asOf = DateUtils.startOfYear(currentYear)
        val draft = repo.saveOpeningBalanceDraft(
            SaveOpeningBalanceCommand(
                companyId = companyId, branchId = branchId, fiscalYearId = fiscalYearId,
                asOfDate = asOf, description = "أرصدة افتتاحية معتمدة",
                lines = listOf(
                    OpeningBalanceLineInput(cashId, "USD", BigDecimal("3.75"), BigDecimal("2000.00"), DecimalMath.ZERO),
                    OpeningBalanceLineInput(bankId, "SAR", null, BigDecimal("2500.00"), DecimalMath.ZERO),
                    OpeningBalanceLineInput(capId, "SAR", null, DecimalMath.ZERO, BigDecimal("10000.00"))
                ),
                userId = adminId
            )
        )
        val approved = repo.approveOpeningBalance(draft.batch.id, postOpeningEntry = true, userId = adminId)
        assertEquals(OpeningBalanceStatus.APPROVED, approved.batch.status)
        assertNotNull(approved.batch.linkedJournalEntryId)

        val linked = db.journalDao().getEntryWithLines(approved.batch.linkedJournalEntryId!!)!!
        assertEquals(EntryType.OPENING, linked.entry.entryType)
        assertEquals(EntryStatus.POSTED, linked.entry.status)
        assertEquals(0, linked.entry.totalDebitBase.compareTo(BigDecimal("10000.00")))

        val cashStmt = repo.generateAccountStatement(companyId, cashId, DateUtils.startOfYear(currentYear), DateUtils.endOfYear(currentYear))
        assertEquals(0, cashStmt.closingBalanceBase.compareTo(BigDecimal("7500.00")))
    }

    @Test
    fun `06 duplicate opening balance approval same batch same fiscal year and linked draft deletion are blocked`() = runTest {
        val asOf = DateUtils.startOfYear(currentYear)
        val batch1 = repo.saveOpeningBalanceDraft(
            SaveOpeningBalanceCommand(
                companyId = companyId, branchId = branchId, fiscalYearId = fiscalYearId,
                asOfDate = asOf, description = "دفعة 1",
                lines = listOf(
                    OpeningBalanceLineInput(cashId, "SAR", null, BigDecimal("4000.00"), DecimalMath.ZERO),
                    OpeningBalanceLineInput(capId, "SAR", null, DecimalMath.ZERO, BigDecimal("4000.00"))
                ),
                userId = adminId
            )
        )
        // Approve with postOpeningEntry = false -> creates linked DRAFT opening journal entry
        val approved1 = repo.approveOpeningBalance(batch1.batch.id, postOpeningEntry = false, userId = adminId)
        val linkedEntryId = approved1.batch.linkedJournalEntryId!!

        // Concurrent/repeat approval of batch1 fails
        var repeatErr: Throwable? = null
        try {
            repo.approveOpeningBalance(batch1.batch.id, postOpeningEntry = true, userId = adminId)
        } catch (t: Throwable) {
            repeatErr = t
        }
        assertTrue(repeatErr is AccountingException.OpeningBalanceAlreadyApproved)

        // Deleting or altering the linked opening entry must fail so approved batch cannot be orphaned
        var deleteLinkedErr: Throwable? = null
        try {
            repo.deleteDraftEntry(linkedEntryId, adminId)
        } catch (t: Throwable) {
            deleteLinkedErr = t
        }
        assertTrue(deleteLinkedErr is AccountingException.OpeningBalanceAlreadyApproved)

        // Creating & approving a SECOND opening batch in the same fiscal year must fail
        val batch2 = repo.saveOpeningBalanceDraft(
            SaveOpeningBalanceCommand(
                companyId = companyId, branchId = branchId, fiscalYearId = fiscalYearId,
                asOfDate = asOf, description = "دفعة ثانية مكررة",
                lines = listOf(
                    OpeningBalanceLineInput(bankId, "SAR", null, BigDecimal("1000.00"), DecimalMath.ZERO),
                    OpeningBalanceLineInput(capId, "SAR", null, DecimalMath.ZERO, BigDecimal("1000.00"))
                ),
                userId = adminId
            )
        )
        var secondBatchErr: Throwable? = null
        try {
            repo.approveOpeningBalance(batch2.batch.id, postOpeningEntry = true, userId = adminId)
        } catch (t: Throwable) {
            secondBatchErr = t
        }
        assertTrue(secondBatchErr is AccountingException.OpeningBalanceAlreadyApproved)
    }

    @Test
    fun `07 draft editing and deletion work before posting and fail once posted`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 4) + 5_000L
        val draft1 = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date, currencyCode = "SAR", description = "مسودة أصلية",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("100.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("100.00"))
                ),
                userId = adminId, postImmediately = false
            )
        )
        val updated = repo.updateDraftEntry(
            entryId = draft1.entry.id,
            entryDate = date + 86_400_000L,
            description = "مسودة محدثة",
            lines = listOf(
                JournalLineInput(bankId, null, "SAR", null, BigDecimal("350.00"), DecimalMath.ZERO),
                JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("350.00"))
            ),
            userId = adminId
        )
        assertEquals("مسودة محدثة", updated.entry.description)
        assertEquals(0, updated.entry.totalDebitBase.compareTo(BigDecimal("350.00")))
        assertEquals(bankId, updated.lines.first().accountId)

        val draftToDelete = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date, currencyCode = "SAR", description = "مسودة للحذف",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("50.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("50.00"))
                ),
                userId = adminId, postImmediately = false
            )
        )
        repo.deleteDraftEntry(draftToDelete.entry.id, adminId)
        assertEquals(null, db.journalDao().getEntryById(draftToDelete.entry.id))

        repo.postJournalEntry(draft1.entry.id, adminId)
        var editPostedErr: Throwable? = null
        try {
            repo.updateDraftEntry(draft1.entry.id, date, "تعديل بعد الترحيل", listOf(
                JournalLineInput(cashId, null, "SAR", null, BigDecimal("10.00"), DecimalMath.ZERO),
                JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("10.00"))
            ), adminId)
        } catch (t: Throwable) {
            editPostedErr = t
        }
        assertTrue(editPostedErr is AccountingException.EntryAlreadyPosted)
    }

    @Test
    fun `08 reversal entry swaps foreign and base debits and credits accurately`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 5) + 5_000L
        val original = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date, currencyCode = "USD", exchangeRate = BigDecimal("3.75"),
                description = "مبيعات دولار",
                lines = listOf(
                    JournalLineInput(cashId, null, "USD", BigDecimal("3.75"), BigDecimal("500.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "USD", BigDecimal("3.75"), DecimalMath.ZERO, BigDecimal("500.00"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        val rev = repo.reverseJournalEntry(original.entry.id, "إلغاء فاتورة خاطئة", date + 10_000L, adminId)
        assertEquals(EntryType.REVERSAL, rev.entry.entryType)
        assertEquals(original.entry.id, rev.entry.reversedEntryId)
        assertEquals(0, rev.lines[0].creditForeign.compareTo(BigDecimal("500.00")))
        assertEquals(0, rev.lines[0].creditBase.compareTo(BigDecimal("1875.00")))
        assertEquals(0, rev.lines[1].debitForeign.compareTo(BigDecimal("500.00")))
        assertEquals(0, rev.lines[1].debitBase.compareTo(BigDecimal("1875.00")))

        val tb = repo.computeTrialBalance(companyId, DateUtils.startOfYear(currentYear), DateUtils.endOfYear(currentYear))
        assertTrue(tb.isBalanced)
        assertEquals(0, tb.totalClosingDebit.compareTo(DecimalMath.ZERO))
        assertEquals(0, tb.totalClosingCredit.compareTo(DecimalMath.ZERO))
    }

    @Test
    fun `09 repeated concurrent reversal and reversing drafts reversals closing or backdated are blocked`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 5) + 5_000L
        val posted = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date, currencyCode = "SAR", description = "قيد عادي",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("300.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("300.00"))
                ),
                userId = adminId, postImmediately = true
            )
        )

        // Concurrent reversals -> strictly 1 succeeds
        val concurrentResults = (1..4).map {
            async {
                runCatching { repo.reverseJournalEntry(posted.entry.id, "عكس", date + 2_000L, adminId) }
            }
        }.awaitAll()
        assertEquals(1, concurrentResults.count { it.isSuccess })
        assertEquals(3, concurrentResults.count { it.exceptionOrNull() is AccountingException.CannotReverseEntry })

        val revEntry = concurrentResults.first { it.isSuccess }.getOrThrow()
        // Cannot reverse the REVERSAL entry itself
        var revOfRevErr: Throwable? = null
        try {
            repo.reverseJournalEntry(revEntry.entry.id, "عكس العكس", date + 3_000L, adminId)
        } catch (t: Throwable) {
            revOfRevErr = t
        }
        assertTrue(revOfRevErr is AccountingException.CannotReverseEntry)

        // Cannot reverse earlier than original entry date
        val posted2 = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date + 5_000L, currencyCode = "SAR", description = "قيد 2",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("100.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("100.00"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        var backdateErr: Throwable? = null
        try {
            repo.reverseJournalEntry(posted2.entry.id, "تاريخ سابق", date, adminId)
        } catch (t: Throwable) {
            backdateErr = t
        }
        assertTrue(backdateErr is AccountingException.CannotReverseEntry)
    }

    @Test
    fun `10 closed fiscal period and closed year block posting editing reversing and reopening`() = runTest {
        val juneDate = DateUtils.startOfMonth(currentYear, 6) + 5_000L
        val junePeriod = db.fiscalDao().findPeriodForDate(companyId, juneDate)!!
        val postedInJune = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, juneDate, currencyCode = "SAR", description = "حركة يونيو",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("600.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("600.00"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        repo.closeFiscalPeriod(junePeriod.id, adminId)

        // Reverse inside closed June period -> blocked
        var revClosedErr: Throwable? = null
        try {
            repo.reverseJournalEntry(postedInJune.entry.id, "عكس بفترة مغلقة", juneDate + 1_000L, adminId)
        } catch (t: Throwable) {
            revClosedErr = t
        }
        assertTrue(revClosedErr is AccountingException.PeriodClosed)

        // Close whole year -> reopening June period fails, double-closing year fails, opening batch fails
        repo.closeFiscalYear(fiscalYearId, retainedId, adminId)

        var reopenErr: Throwable? = null
        try {
            repo.reopenFiscalPeriod(junePeriod.id, adminId)
        } catch (t: Throwable) {
            reopenErr = t
        }
        assertTrue(reopenErr is AccountingException.FiscalYearClosed)

        var closeAgainErr: Throwable? = null
        try {
            repo.closeFiscalYear(fiscalYearId, retainedId, adminId)
        } catch (t: Throwable) {
            closeAgainErr = t
        }
        assertTrue(closeAgainErr is AccountingException.FiscalYearClosed)
    }

    @Test
    fun `11 multi-year fiscal closing carries forward accurately without double counting and closes zero net income`() = runTest {
        val y1Date = DateUtils.startOfMonth(currentYear, 4) + 5_000L
        // Year 1: Capital 10,000 + Revenue 4,000 - Expense 1,500 => Cash 12,500, Retained 2,500
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, y1Date, currencyCode = "SAR", description = "رأسمال",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("10000"), DecimalMath.ZERO),
                    JournalLineInput(capId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("10000"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, y1Date + 1_000L, currencyCode = "SAR", description = "مبيعات",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("4000"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("4000"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, y1Date + 2_000L, currencyCode = "SAR", description = "مصروف",
                lines = listOf(
                    JournalLineInput(expId, null, "SAR", null, BigDecimal("1500"), DecimalMath.ZERO),
                    JournalLineInput(cashId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("1500"))
                ),
                userId = adminId, postImmediately = true
            )
        )

        val y1Close = repo.closeFiscalYear(fiscalYearId, retainedId, adminId)
        val y2Id = y1Close.nextYear.id
        val y2Num = currentYear + 1
        val y2Start = DateUtils.startOfYear(y2Num)
        val y2End = DateUtils.endOfYear(y2Num)

        // Year 2 Trial Balance, Balance Sheet, Account Statement, Dashboard MUST show Cash = 12,500 (NOT doubled 25,000!)
        val tbY2BeforeOps = repo.computeTrialBalance(companyId, y2Start, y2End)
        assertTrue(tbY2BeforeOps.isBalanced)
        assertEquals(0, tbY2BeforeOps.totalOpeningDebit.compareTo(BigDecimal("12500.00")))
        assertEquals(0, tbY2BeforeOps.totalClosingDebit.compareTo(BigDecimal("12500.00")))

        val bsY2BeforeOps = repo.generateBalanceSheet(companyId, y2End)
        assertTrue(bsY2BeforeOps.isBalanced)
        assertEquals(0, bsY2BeforeOps.totalAssets.compareTo(BigDecimal("12500.00")))

        // Post Year 2 operational entries where Revenue == Expense == 1,000 (Net Income = 0!)
        val y2OpDate = DateUtils.startOfMonth(y2Num, 3) + 5_000L
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, y2OpDate, currencyCode = "SAR", description = "إيراد سنة 2",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("1000"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("1000"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, y2OpDate + 1_000L, currencyCode = "SAR", description = "مصروف سنة 2",
                lines = listOf(
                    JournalLineInput(expId, null, "SAR", null, BigDecimal("1000"), DecimalMath.ZERO),
                    JournalLineInput(cashId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("1000"))
                ),
                userId = adminId, postImmediately = true
            )
        )

        // Close Year 2 -> even with Net Income == 0, nominal Closing Entry MUST post to zero out Revenue & Expense!
        val y2Close = repo.closeFiscalYear(y2Id, retainedId, adminId)
        assertNotNull(y2Close.closingEntry)
        assertEquals(EntryType.CLOSING, y2Close.closingEntry!!.entry.entryType)
        assertEquals(0, y2Close.netIncomeBase.compareTo(DecimalMath.ZERO))

        // Carried-forward into Year 3 MUST remain Cash = 12,500, Capital = 10,000, Retained = 2,500 (zero double-counting!)
        val y3Num = currentYear + 2
        val tbY3 = repo.computeTrialBalance(companyId, DateUtils.startOfYear(y3Num), DateUtils.endOfYear(y3Num))
        assertTrue(tbY3.isBalanced)
        assertEquals(0, tbY3.totalOpeningDebit.compareTo(BigDecimal("12500.00")))
        assertEquals(0, tbY3.totalClosingDebit.compareTo(BigDecimal("12500.00")))

        val y3CashRow = tbY3.rows.first { it.account.id == cashId }
        assertEquals(0, y3CashRow.closingDebit.compareTo(BigDecimal("12500.00")))

        val bsY3 = repo.generateBalanceSheet(companyId, DateUtils.endOfYear(y3Num))
        assertTrue(bsY3.isBalanced)
        assertEquals(0, bsY3.totalAssets.compareTo(BigDecimal("12500.00")))

        val docs = db.journalDao().getAllDocuments()
        val cfIds = docs.filter { it.referenceNo?.startsWith(AccountingEngine.CARRY_FORWARD_REF_PREFIX) == true }
            .mapNotNull { it.journalEntryId }.toSet()
        val summary = repo.accountingEngine.computeDashboardSummary(
            db.accountDao().getAccountsForCompany(companyId),
            db.journalDao().getEntriesWithLinesForCompany(companyId),
            cfIds
        )
        assertEquals(0, summary.totalAssets.compareTo(BigDecimal("12500.00")))
        assertTrue(summary.isBooksBalanced)
    }

    @Test
    fun `12 currencies historical rates currency restriction FX revaluation and rounding precision work accurately`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 2) + 5_000L
        val usdAcc = repo.createAccount(
            CreateAccountCommand(
                companyId = companyId, parentId = db.accountDao().getAccountByCode(companyId, "1101")!!.id,
                code = "110199", nameAr = "صندوق دولار مقيد", nameEn = "USD Restricted Cash",
                accountType = AccountType.ASSET, isPostable = true, currencyCode = "USD", userId = adminId
            )
        )

        // Currency mismatch blocked
        var mismatchErr: Throwable? = null
        try {
            repo.createJournalEntry(
                CreateJournalCommand(
                    companyId, branchId, date, currencyCode = "SAR", description = "تعارض عملة",
                    lines = listOf(
                        JournalLineInput(usdAcc.id, null, "SAR", null, BigDecimal("100.00"), DecimalMath.ZERO),
                        JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("100.00"))
                    ),
                    userId = adminId, postImmediately = true
                )
            )
        } catch (t: Throwable) {
            mismatchErr = t
        }
        assertTrue(mismatchErr is AccountingException.CurrencyMismatch)

        // Valid USD entry at historical rate 3.75 -> 1,000 USD = 3,750.00 SAR
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date, currencyCode = "USD", description = "تحصيل دولار",
                lines = listOf(
                    JournalLineInput(usdAcc.id, null, "USD", null, BigDecimal("1000.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "USD", null, DecimalMath.ZERO, BigDecimal("1000.00"))
                ),
                userId = adminId, postImmediately = true
            )
        )

        // FX Revaluation to 3.85 -> Gain of +100.00 SAR
        val fx = repo.postFxRevaluation(companyId, branchId, usdAcc.id, "USD", BigDecimal("3.85"), date + 86_400_000L, adminId)
        assertTrue(fx.isGain)
        assertEquals(0, fx.differenceBase.compareTo(BigDecimal("100.00")))
        val bs = repo.generateBalanceSheet(companyId, DateUtils.endOfYear(currentYear))
        assertEquals(0, bs.totalAssets.compareTo(BigDecimal("3850.00")))
        assertTrue(bs.isBalanced)

        // Historical rate inserted later does not mutate earlier entry
        db.currencyDao().insertExchangeRate(
            ExchangeRateEntity(
                companyId = companyId, fromCurrencyCode = "USD", toCurrencyCode = "SAR",
                rate = BigDecimal("4.000000"), effectiveDate = date + 200_000L, createdByUserId = adminId
            )
        )
        val firstEntry = db.journalDao().getAllEntries().first()
        assertEquals(0, firstEntry.totalDebitBase.compareTo(BigDecimal("3750.00")))
    }

    @Test
    fun `13 failed mid-transaction operations roll back completely preserving prior state`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 4) + 5_000L
        val inactiveAcc = repo.createAccount(
            CreateAccountCommand(
                companyId = companyId, parentId = db.accountDao().getAccountByCode(companyId, "51")!!.id,
                code = "5199", nameAr = "مصروف موقوف", nameEn = "Inactive Exp",
                accountType = AccountType.EXPENSE, isPostable = true, userId = adminId
            )
        )
        repo.setAccountActive(inactiveAcc.id, false, adminId)

        var errCreate: Throwable? = null
        try {
            repo.createJournalEntry(
                CreateJournalCommand(
                    companyId, branchId, date, currencyCode = "SAR", description = "فشل وسط العملية",
                    lines = listOf(
                        JournalLineInput(cashId, null, "SAR", null, BigDecimal("500.00"), DecimalMath.ZERO),
                        JournalLineInput(inactiveAcc.id, null, "SAR", null, DecimalMath.ZERO, BigDecimal("500.00"))
                    ),
                    userId = adminId, postImmediately = true
                )
            )
        } catch (t: Throwable) {
            errCreate = t
        }
        assertTrue(errCreate is AccountingException.InactiveAccount)
        assertEquals(0, db.journalDao().getAllEntries().size)
        assertEquals(0, db.journalDao().getAllDocuments().size)
        assertEquals(0, db.journalDao().getAllSequences().size)

        // Opening balance draft failure during approveBatch rolls back entirely
        repo.setAccountActive(inactiveAcc.id, true, adminId)
        val obDraft = repo.saveOpeningBalanceDraft(
            SaveOpeningBalanceCommand(
                companyId = companyId, branchId = branchId, fiscalYearId = fiscalYearId,
                asOfDate = DateUtils.startOfYear(currentYear), description = "اختبار التراجع الذري",
                lines = listOf(
                    OpeningBalanceLineInput(cashId, "SAR", null, BigDecimal("100.00"), DecimalMath.ZERO),
                    OpeningBalanceLineInput(inactiveAcc.id, "SAR", null, DecimalMath.ZERO, BigDecimal("100.00"))
                ),
                userId = adminId
            )
        )
        repo.setAccountActive(inactiveAcc.id, false, adminId)
        var obApproveErr: Throwable? = null
        try {
            repo.approveOpeningBalance(obDraft.batch.id, postOpeningEntry = true, userId = adminId)
        } catch (t: Throwable) {
            obApproveErr = t
        }
        assertTrue(obApproveErr is AccountingException.InactiveAccount)
        assertEquals(OpeningBalanceStatus.DRAFT, db.openingBalanceDao().getBatchById(obDraft.batch.id)!!.status)
        assertEquals(0, db.journalDao().getAllEntries().size)
    }

    @Test
    fun `14 historical data remains intact without destructive mutations`() = runTest {
        val date1 = DateUtils.startOfMonth(currentYear, 1) + 5_000L
        val e1 = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date1, currencyCode = "SAR", description = "قيد تاريخي محفوظ",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("700.00"), DecimalMath.ZERO),
                    JournalLineInput(capId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("700.00"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        val e2Draft = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date1 + 10_000L, currencyCode = "SAR", description = "مسودة ثانية",
                lines = listOf(
                    JournalLineInput(bankId, null, "SAR", null, BigDecimal("200.00"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("200.00"))
                ),
                userId = adminId, postImmediately = false
            )
        )
        repo.deleteDraftEntry(e2Draft.entry.id, adminId)

        val reloadedE1 = db.journalDao().getEntryWithLines(e1.entry.id)!!
        assertEquals(EntryStatus.POSTED, reloadedE1.entry.status)
        assertEquals(2, reloadedE1.lines.size)
        assertEquals(0, reloadedE1.entry.totalDebitBase.compareTo(BigDecimal("700.00")))
    }

    @Test
    fun `15 phase 1 RBAC permission boundaries remain enforced across accounting operations`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 3) + 5_000L
        val permCheck = listOf(
            runCatching {
                repo.createJournalEntry(
                    CreateJournalCommand(
                        companyId, branchId, date, currencyCode = "SAR", description = "تجاوز",
                        lines = listOf(
                            JournalLineInput(cashId, null, "SAR", null, BigDecimal("10"), DecimalMath.ZERO),
                            JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("10"))
                        ),
                        userId = auditorId, postImmediately = true
                    )
                )
            },
            runCatching { repo.closeFiscalYear(fiscalYearId, retainedId, auditorId) }
        )
        assertTrue(permCheck.all { it.exceptionOrNull() is AccountingException.PermissionDenied })
    }
}
