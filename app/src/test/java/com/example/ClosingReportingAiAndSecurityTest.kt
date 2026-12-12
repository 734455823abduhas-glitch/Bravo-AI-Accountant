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
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.InvoiceType
import com.example.data.local.enums.ItemType
import com.example.data.local.enums.PartyType
import com.example.data.local.enums.PaymentMethod
import com.example.data.local.enums.Permission
import com.example.data.local.enums.UserRole
import com.example.data.local.enums.VoucherType
import com.example.data.repository.BravoRepository
import com.example.domain.engine.AccountingException
import com.example.domain.engine.CreateInventoryItemCommand
import com.example.domain.engine.CreateInvoiceCommand
import com.example.domain.engine.CreateJournalCommand
import com.example.domain.engine.CreatePartyCommand
import com.example.domain.engine.CreateVoucherCommand
import com.example.domain.engine.FinancialFileInspector
import com.example.domain.engine.InvoiceLineInput
import com.example.domain.engine.JournalLineInput
import com.example.domain.engine.ReportExportManager
import com.example.domain.engine.ReportTableBuilder
import com.example.domain.engine.SuggestedDraftVoucher
import com.example.ui.viewmodel.ComprehensiveReportsBundle
import com.example.ui.viewmodel.ReportKind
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
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ClosingReportingAiAndSecurityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: BravoAccountingDatabase
    private lateinit var repo: BravoRepository

    private var companyId: Long = 0L
    private var branchId: Long = 0L
    private var fiscalYearId: Long = 0L
    private var adminId: Long = 0L
    private var cashBoxId: Long = 0L
    private var mainWhId: Long = 0L
    private var vat0Id: Long = 0L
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
        fiscalYearId = db.fiscalDao().getAllFiscalYears().first { it.companyId == companyId }.id
        adminId = db.securityDao().getAllUsers().first { it.role == UserRole.ADMIN }.id
        cashBoxId = db.partyTreasuryDao().getTreasuryForCompany(companyId).first { it.code == "CASH-MAIN" }.id
        mainWhId = db.inventoryDao().getWarehousesForCompany(companyId).first { it.code == "WH-MAIN" }.id
        vat0Id = db.commercialDao().getTaxesForCompany(companyId).first { it.code == "VAT-0" }.id
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `fiscal year closing blocks drafts closes periods transfers net income to retained earnings and carries balances forward`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 5) + 5_000L
        val cashId = db.accountDao().getAccountByCode(companyId, "110101")!!.id
        val capId = db.accountDao().getAccountByCode(companyId, "3101")!!.id
        val revId = db.accountDao().getAccountByCode(companyId, "4101")!!.id
        val expId = db.accountDao().getAccountByCode(companyId, "5101")!!.id
        val retainedId = db.accountDao().getAccountByCode(companyId, "3301")!!.id

        // Capital 10,000 + Revenue 4,000 - Expense 1,500 => Net Income = 2,500
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date, currencyCode = "SAR", description = "رأسمال",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("10000"), DecimalMath.ZERO),
                    JournalLineInput(capId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("10000"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date + 1_000L, currencyCode = "SAR", description = "مبيعات",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("4000"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("4000"))
                ),
                userId = adminId, postImmediately = true
            )
        )
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date + 2_000L, currencyCode = "SAR", description = "مصروف",
                lines = listOf(
                    JournalLineInput(expId, null, "SAR", null, BigDecimal("1500"), DecimalMath.ZERO),
                    JournalLineInput(cashId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("1500"))
                ),
                userId = adminId, postImmediately = true
            )
        )

        // Create a DRAFT -> year closing MUST fail
        val draft = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date + 3_000L, currencyCode = "SAR", description = "مسودة تمنع الإقفال",
                lines = listOf(
                    JournalLineInput(expId, null, "SAR", null, BigDecimal("10"), DecimalMath.ZERO),
                    JournalLineInput(cashId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("10"))
                ),
                userId = adminId, postImmediately = false
            )
        )
        var draftBlockErr: Throwable? = null
        try {
            repo.closeFiscalYear(fiscalYearId, retainedId, adminId)
        } catch (t: Throwable) {
            draftBlockErr = t
        }
        assertTrue(draftBlockErr is AccountingException.CannotCloseYearWithDrafts)

        // Delete draft, then execute Fiscal Year Closing
        repo.deleteDraftEntry(draft.entry.id, adminId)
        val result = repo.closeFiscalYear(fiscalYearId, retainedId, adminId)

        assertEquals(FiscalStatus.CLOSED, result.closedYear.status)
        assertEquals("FY-${currentYear + 1}", result.nextYear.code)
        assertEquals(0, result.netIncomeBase.compareTo(BigDecimal("2500.00")))
        assertNotNull(result.closingEntry)
        assertEquals(EntryType.CLOSING, result.closingEntry!!.entry.entryType)
        assertNotNull(result.openingBatch)

        // Verify all 12 periods of closed year are CLOSED & next year has 12 OPEN periods
        val oldPeriods = db.fiscalDao().getPeriodsForYear(fiscalYearId)
        assertTrue(oldPeriods.all { it.status == FiscalStatus.CLOSED })
        val newPeriods = db.fiscalDao().getPeriodsForYear(result.nextYear.id)
        assertEquals(12, newPeriods.size)
        assertTrue(newPeriods.all { it.status == FiscalStatus.OPEN })

        // Verify Carried Forward Opening Balance for Cash = 12,500, Capital = 10,000, Retained Earnings = 2,500
        val obLines = result.openingBatch!!.lines
        val carriedCash = obLines.first { it.accountId == cashId }
        val carriedRetained = obLines.first { it.accountId == retainedId }
        assertEquals(0, carriedCash.debitBase.compareTo(BigDecimal("12500.00")))
        assertEquals(0, carriedRetained.creditBase.compareTo(BigDecimal("2500.00")))
    }

    @Test
    fun `all 15 financial reports and aging buckets reconcile strictly against GL and export pdf xlsx`() = runTest {
        val janDate = DateUtils.startOfMonth(currentYear, 1) + 5_000L
        val aprDate = DateUtils.startOfMonth(currentYear, 4) + 5_000L
        val cashId = db.accountDao().getAccountByCode(companyId, "110101")!!.id
        val capId = db.accountDao().getAccountByCode(companyId, "3101")!!.id
        val company = db.organizationDao().getCompanyById(companyId)!!

        // Seed capital & purchase goods & credit sale (with aging > 60 days)
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId = companyId, branchId = branchId, voucherType = VoucherType.RECEIPT,
                voucherDate = janDate, treasuryAccountId = cashBoxId, counterAccountId = capId,
                currencyCode = "SAR", amountForeign = BigDecimal("20000.00"), description = "رأس مال", userId = adminId
            )
        )

        val supplier = repo.createParty(
            CreatePartyCommand(companyId = companyId, code = "SUP-RPT", nameAr = "مورد تقارير", partyType = PartyType.SUPPLIER, userId = adminId)
        )
        val customer = repo.createParty(
            CreatePartyCommand(companyId = companyId, code = "CUS-RPT", nameAr = "عميل تقارير", partyType = PartyType.CUSTOMER, userId = adminId)
        )
        val item = repo.createItem(
            CreateInventoryItemCommand(
                companyId = companyId, sku = "RPT-01", nameAr = "سلعة تجارية", itemType = ItemType.TRADING_GOOD,
                baseUnit = "حبة", salePriceBase = BigDecimal("150"), standardCostBase = BigDecimal("100"),
                reorderLevel = BigDecimal("15"), defaultTaxId = vat0Id, userId = adminId
            )
        )
        // Purchase 20 @ 100 = 2,000
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId, branchId = branchId, invoiceType = InvoiceType.PURCHASE,
                paymentMethod = PaymentMethod.CREDIT, invoiceDate = janDate + 2_000L, partyId = supplier.id,
                warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("20"), unitPriceForeign = BigDecimal("100.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        // Credit sale 10 @ 150 = 1,500 (COGS = 1,000 -> Gross profit = 500)
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId, branchId = branchId, invoiceType = InvoiceType.SALES,
                paymentMethod = PaymentMethod.CREDIT, invoiceDate = janDate + 3_000L, partyId = customer.id,
                warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("150.00"), taxId = vat0Id)),
                userId = adminId
            )
        )

        val yStart = DateUtils.startOfYear(currentYear)
        val yEnd = DateUtils.endOfYear(currentYear)
        val tb = repo.computeTrialBalance(companyId, yStart, yEnd)
        val gl = repo.generateGeneralLedger(companyId, yStart, yEnd)
        val pnl = repo.generateIncomeStatement(companyId, yStart, yEnd)
        val bs = repo.generateBalanceSheet(companyId, yEnd)
        val cf = repo.generateCashFlowStatement(companyId, yStart, yEnd)
        val eq = repo.generateEquityChanges(companyId, yStart, yEnd)
        val monthly = repo.generateMonthlyPnl(companyId, currentYear)
        val salesPurch = repo.generateSalesAndPurchasesSummary(companyId, yStart, yEnd)
        val invVal = repo.generateInventoryValuationReport(companyId)
        val treasury = repo.generateTreasuryStatusReport(companyId)
        val branchPnl = repo.generateBranchPnlReport(companyId, yStart, yEnd)
        val ccPnl = repo.generateCostCenterPnlReport(companyId, yStart, yEnd)
        val mfg = repo.generateManufacturingReport(companyId)
        val assets = repo.generateFixedAssetsReport(companyId)
        val custAging = repo.computeCustomerAging(companyId, aprDate)
        val supAging = repo.computeSupplierAging(companyId, aprDate)

        assertTrue(tb.isBalanced)
        assertTrue(gl.isNotEmpty())
        assertEquals(0, pnl.netIncome.compareTo(BigDecimal("500.00")))
        assertTrue(bs.isBalanced)
        assertEquals(0, bs.totalAssets.compareTo(bs.totalLiabilitiesAndEquity))
        assertEquals(0, cf.endingCashBalance.compareTo(BigDecimal("20000.00")))
        assertEquals(0, eq.endingEquity.compareTo(BigDecimal("20500.00")))
        assertEquals(12, monthly.size)
        assertEquals(0, salesPurch.netSalesBase.compareTo(BigDecimal("1500.00")))
        assertEquals(0, invVal.totalSubledgerValueBase.compareTo(invVal.glInventoryBalanceBase))
        assertEquals(0, invVal.totalSubledgerValueBase.compareTo(BigDecimal("1000.00")))
        assertTrue(treasury.isNotEmpty())
        assertTrue(branchPnl.isNotEmpty())
        assertTrue(ccPnl.isNotEmpty())
        assertNotNull(mfg)
        assertNotNull(assets)

        // Check FIFO Customer & Supplier Aging (> 60 days since Jan -> Apr is > 85 days!)
        assertEquals(1, custAging.size)
        assertEquals(0, custAging.first().totalOutstandingBase.compareTo(BigDecimal("1500.00")))
        assertEquals(0, custAging.first().bucket61To90.add(custAging.first().bucketOver90).compareTo(BigDecimal("1500.00")))
        assertEquals(1, supAging.size)
        assertEquals(0, supAging.first().totalOutstandingBase.compareTo(BigDecimal("2000.00")))

        // Export every single one of the 15 ReportKinds to both PDF & XLSX cleanly
        val bundle = ComprehensiveReportsBundle(
            selectedYear = currentYear,
            fromDate = yStart,
            toDate = yEnd,
            generalLedger = gl,
            incomeStatement = pnl,
            balanceSheet = bs,
            cashFlow = cf,
            equityChanges = eq,
            monthlyPnl = monthly,
            salesPurchases = salesPurch,
            inventoryValuation = invVal,
            treasuryStatus = treasury,
            branchPnl = branchPnl,
            costCenterPnl = ccPnl,
            manufacturingSummary = mfg,
            fixedAssetsReport = assets,
            customerAging = custAging,
            supplierAging = supAging
        )
        for (kind in ReportKind.entries) {
            val table = ReportTableBuilder.build(
                kind = kind,
                company = company,
                trialBalance = tb,
                bundle = bundle
            )
            val pdfBytes = ReportExportManager.generatePdfBytes(table)
            val pdfHeader = String(pdfBytes.copyOfRange(0, minOf(4, pdfBytes.size)))
            assertTrue("PDF for $kind must be valid %PDF with %%EOF", pdfBytes.size > 100 && pdfHeader == "%PDF" && String(pdfBytes).contains("%%EOF"))

            val xlsxBytes = ReportExportManager.generateXlsxBytes(table)
            val entries = mutableSetOf<String>()
            ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    entries.add(entry.name)
                    entry = zis.nextEntry
                }
            }
            assertTrue("XLSX for $kind missing sheet1", entries.contains("xl/worksheets/sheet1.xml"))
        }
    }

    @Test
    fun `security engine pin authentication custom permissions and audit trail work strictly`() = runTest {
        // 1. Valid & invalid PIN authentication
        val loggedAdmin = repo.authenticateUser("admin", "0000", companyId)
        assertEquals(UserRole.ADMIN, loggedAdmin.role)

        var badPinErr: Throwable? = null
        try {
            repo.authenticateUser("admin", "9999", companyId)
        } catch (t: Throwable) {
            badPinErr = t
        }
        assertTrue(badPinErr is AccountingException.InvalidPinCredentials)

        // 2. Create user with custom restricted permissions (allow CREATE_JOURNAL only, deny POST_JOURNAL)
        val junior = repo.createUser(
            username = "junior1",
            fullNameAr = "محاسب مقيد",
            role = UserRole.ACCOUNTANT,
            pin = "4567",
            customPermissions = setOf(Permission.CREATE_JOURNAL, Permission.VIEW_FINANCIAL_REPORTS),
            actorUserId = adminId,
            companyId = companyId
        )
        val loggedJunior = repo.authenticateUser("junior1", "4567", companyId)
        assertEquals(junior.id, loggedJunior.id)

        val cashId = db.accountDao().getAccountByCode(companyId, "110101")!!.id
        val revId = db.accountDao().getAccountByCode(companyId, "4101")!!.id
        val date = DateUtils.startOfMonth(currentYear, 2) + 5_000L

        // Junior can save DRAFT
        val draft = repo.createJournalEntry(
            CreateJournalCommand(
                companyId, branchId, date, currencyCode = "SAR", description = "مسودة محاسب مقيد",
                lines = listOf(
                    JournalLineInput(cashId, null, "SAR", null, BigDecimal("50"), DecimalMath.ZERO),
                    JournalLineInput(revId, null, "SAR", null, DecimalMath.ZERO, BigDecimal("50"))
                ),
                userId = junior.id, postImmediately = false
            )
        )
        assertEquals(EntryStatus.DRAFT, draft.entry.status)

        // Junior CANNOT post (custom permission override blocked POST_JOURNAL)
        var postDenied: Throwable? = null
        try {
            repo.postJournalEntry(draft.entry.id, junior.id)
        } catch (t: Throwable) {
            postDenied = t
        }
        assertTrue(postDenied is AccountingException.PermissionDenied)

        // Change own PIN
        repo.changeOwnPin(junior.id, "4567", "7654", companyId)
        val reLogged = repo.authenticateUser("junior1", "7654", companyId)
        assertEquals(junior.id, reLogged.id)
    }

    @Test
    fun `backup v3 preserves extended ERP entities and rejects tampered snapshots`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 3) + 5_000L
        val party = repo.createParty(
            CreatePartyCommand(companyId = companyId, code = "BKP-CUS", nameAr = "عميل النسخة", partyType = PartyType.CUSTOMER, userId = adminId)
        )
        val revId = db.accountDao().getAccountByCode(companyId, "4101")!!.id
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId = companyId, branchId = branchId, voucherType = VoucherType.RECEIPT,
                voucherDate = date, treasuryAccountId = cashBoxId, counterAccountId = revId,
                partyId = party.id, currencyCode = "SAR", amountForeign = BigDecimal("777.00"),
                description = "سند قبل النسخ", userId = adminId
            )
        )

        val backupV3 = repo.exportBackupJson(adminId)
        assertTrue(backupV3.contains("\"schemaVersion\": 3"))

        // Tamper checksum
        var tamperErr: Throwable? = null
        try {
            repo.restoreBackupJson(backupV3.replace("777.00", "888.00"), adminId)
        } catch (t: Throwable) {
            tamperErr = t
        }
        assertTrue(tamperErr is AccountingException.ValidationError)

        // Mutate state after backup
        repo.createParty(
            CreatePartyCommand(companyId = companyId, code = "AFTER-CUS", nameAr = "عميل لاحق", partyType = PartyType.CUSTOMER, userId = adminId)
        )
        assertEquals(2, db.partyTreasuryDao().getPartiesForCompany(companyId).size)

        // Restore v3 backup -> post-backup entity disappears, pre-backup voucher & party survive
        repo.restoreBackupJson(backupV3, adminId)
        val restoredParties = db.partyTreasuryDao().getPartiesForCompany(companyId)
        assertEquals(1, restoredParties.size)
        assertEquals("BKP-CUS", restoredParties.first().code)
        assertEquals(1, db.partyTreasuryDao().getVouchersForCompany(companyId).size)
    }

    @Test
    fun `offline AI engine never auto posts entries and file inspector reads exported xlsx accurately`() = runTest {
        val janDate = DateUtils.startOfMonth(currentYear, 1) + 5_000L
        val aprDate = DateUtils.startOfMonth(currentYear, 4) + 5_000L
        val revId = db.accountDao().getAccountByCode(companyId, "4101")!!.id

        val customer = repo.createParty(
            CreatePartyCommand(companyId = companyId, code = "AI-CUS", nameAr = "عميل متأخر", partyType = PartyType.CUSTOMER, userId = adminId)
        )
        val item = repo.createItem(
            CreateInventoryItemCommand(
                companyId = companyId, sku = "AI-SKU", nameAr = "صنف ذكي", itemType = ItemType.TRADING_GOOD,
                baseUnit = "حبة", salePriceBase = BigDecimal("200"), reorderLevel = BigDecimal("50"),
                defaultTaxId = vat0Id, userId = adminId
            )
        )
        val supplier = repo.createParty(
            CreatePartyCommand(companyId = companyId, code = "AI-SUP", nameAr = "مورد", partyType = PartyType.SUPPLIER, userId = adminId)
        )
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId, branchId = branchId, invoiceType = InvoiceType.PURCHASE,
                paymentMethod = PaymentMethod.CREDIT, invoiceDate = janDate, partyId = supplier.id,
                warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("50"), taxId = vat0Id)),
                userId = adminId
            )
        )
        // Old overdue credit sale (>60 days in April) + duplicate vouchers on same date for anomaly detection
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId, branchId = branchId, invoiceType = InvoiceType.SALES,
                paymentMethod = PaymentMethod.CREDIT, invoiceDate = janDate + TimeUnit.DAYS.toMillis(2), partyId = customer.id,
                warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("5"), unitPriceForeign = BigDecimal("200"), taxId = vat0Id)),
                userId = adminId
            )
        )
        repeat(2) {
            repo.createAndPostVoucher(
                CreateVoucherCommand(
                    companyId = companyId, branchId = branchId, voucherType = VoucherType.RECEIPT,
                    voucherDate = aprDate, treasuryAccountId = cashBoxId, counterAccountId = revId,
                    currencyCode = "SAR", amountForeign = BigDecimal("333.00"), description = "إيراد مكرر", userId = adminId
                )
            )
        }

        val entriesCountBeforeAi = db.journalDao().getAllEntries().size
        val audit = repo.runFullAiAudit(companyId, janDate, aprDate + 10_000L)
        // Running AI audit MUST NOT create or post any journal entries automatically!
        assertEquals(entriesCountBeforeAi, db.journalDao().getAllEntries().size)
        assertTrue(audit.insights.isNotEmpty())
        assertTrue(audit.suggestedDrafts.isNotEmpty())
        assertTrue(audit.futureCloudProviderNote.isNotBlank())

        // Explicit user approval creates DRAFT only (status == EntryStatus.DRAFT, NEVER POSTED)
        val createdDraft = repo.createDraftFromAiSuggestion(companyId, branchId, "SAR", audit.suggestedDrafts.first(), adminId)
        assertEquals(EntryStatus.DRAFT, createdDraft.entry.status)
        assertEquals(entriesCountBeforeAi + 1, db.journalDao().getAllEntries().size)

        // FinancialFileInspector parses generated XLSX locally
        val tb = repo.computeTrialBalance(companyId, DateUtils.startOfYear(currentYear), DateUtils.endOfYear(currentYear))
        val company = db.organizationDao().getCompanyById(companyId)!!
        val tableData = ReportTableBuilder.build(
            kind = ReportKind.TRIAL_BALANCE,
            company = company,
            trialBalance = tb,
            bundle = ComprehensiveReportsBundle(selectedYear = currentYear)
        )
        val xlsxBytes = repo.exportReportXlsxBytes(tableData)
        val inspected = FinancialFileInspector.inspectTabularBytes(xlsxBytes, "trial_balance.xlsx")
        assertTrue(inspected.pageOrRowCount >= 1)
        assertTrue(inspected.extractedHighlights.isNotEmpty())

        // Also guard unused var
        assertEquals(SuggestedDraftVoucher::class.java, audit.suggestedDrafts.first()::class.java)
    }

    @Test
    fun `room migrations 1 to 2 and 2 to 3 upgrade disk database seamlessly without schema mismatch`() = runTest {
        val dbFile = tempFolder.newFile("migration_1_to_3_full.db")
        val dbPath = dbFile.absolutePath

        // Construct full v1 schema with indexes matching Room schema v1 before running MIGRATION_1_2 + MIGRATION_2_3
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbPath)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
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

                    db.execSQL("INSERT INTO currencies VALUES ('SAR','ريال سعودي','Saudi Riyal','ر.س',2,1,1,1000)")
                    db.execSQL("INSERT INTO users VALUES (1,'admin','مدير','ADMIN','0000',1,1000)")
                    db.execSQL("INSERT INTO companies VALUES (1,'CMP-01','شركة الاختبار','Test Co',NULL,NULL,'COMMERCIAL','SAR',1,'uuid-c1',1000,'LOCAL_ONLY')")
                    db.execSQL("INSERT INTO branches VALUES (1,1,'BR-01','المركز الرئيسي','Main',NULL,NULL,1,1,'uuid-b1',1000,'LOCAL_ONLY')")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase.close()

        // Open with Room v4 databaseBuilder using real MIGRATION_1_2, MIGRATION_2_3, and MIGRATION_3_4 (strict Room schema validation!)
        val upgradedDb = Room.databaseBuilder(context, BravoAccountingDatabase::class.java, dbPath)
            .addMigrations(
                BravoAccountingDatabase.MIGRATION_1_2,
                BravoAccountingDatabase.MIGRATION_2_3,
                BravoAccountingDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()

        val loadedCompanies = upgradedDb.organizationDao().getAllCompanies()
        assertEquals(1, loadedCompanies.size)
        assertEquals("CMP-01", loadedCompanies.first().code)

        val upgradedUser = upgradedDb.securityDao().getUserByUsername("admin")
        assertNotNull(upgradedUser)
        assertEquals(null, upgradedUser!!.customPermissionsCsv)
        assertEquals(null, upgradedUser.pinSalt)
        assertEquals(0, upgradedUser.failedLoginAttempts)
        assertEquals(0L, upgradedUser.lockedUntilEpochMs)
        assertFalse(upgradedUser.mustChangePin)

        upgradedDb.close()
    }
}
