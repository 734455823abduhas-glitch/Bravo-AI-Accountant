package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.enums.DocumentStatus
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
import com.example.domain.engine.InvoiceLineInput
import com.example.domain.engine.JournalLineInput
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
class AccountingPhase3AuditTest {

    private lateinit var context: Context
    private lateinit var db: BravoAccountingDatabase
    private lateinit var repo: BravoRepository

    private var companyId: Long = 0L
    private var branchId: Long = 0L
    private var costCenterId: Long = 0L
    private var adminId: Long = 0L
    private var mainWhId: Long = 0L
    private var rawWhId: Long = 0L
    private var cashBoxId: Long = 0L
    private var bankId: Long = 0L
    private var vat15Id: Long = 0L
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
        costCenterId = db.organizationDao().getAllCostCenters().first { it.companyId == companyId }.id
        adminId = db.securityDao().getAllUsers().first { it.role == UserRole.ADMIN }.id

        val warehouses = db.inventoryDao().getWarehousesForCompany(companyId)
        mainWhId = warehouses.first { it.code == "WH-MAIN" }.id
        rawWhId = warehouses.first { it.code == "WH-RAW" }.id

        val treasuries = db.partyTreasuryDao().getTreasuryForCompany(companyId)
        cashBoxId = treasuries.first { it.code == "CASH-MAIN" }.id
        bankId = treasuries.first { it.code == "BANK-NCB" }.id

        val taxes = db.commercialDao().getTaxesForCompany(companyId)
        vat15Id = taxes.first { it.code == "VAT-15" }.id
        vat0Id = taxes.first { it.code == "VAT-0" }.id
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun fundTreasury(treasuryId: Long, amount: String, date: Long) {
        val capId = db.accountDao().getAccountByCode(companyId, "3101")!!.id
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId = companyId,
                branchId = branchId,
                voucherType = VoucherType.RECEIPT,
                voucherDate = date,
                treasuryAccountId = treasuryId,
                counterAccountId = capId,
                currencyCode = "SAR",
                amountForeign = BigDecimal(amount),
                description = "تمويل رأس مال افتتاحي",
                userId = adminId
            )
        )
    }

    @Test
    fun `01 multi-item sales invoice computes vat line and invoice discounts alt unit cogs and balanced gl`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 2) + 5_000L
        val supplier = repo.createParty(
            CreatePartyCommand(companyId, "SUP-S01", "مورد مبيعات", partyType = PartyType.SUPPLIER, userId = adminId)
        )
        val customer = repo.createParty(
            CreatePartyCommand(companyId, "CUS-S01", "عميل مبيعات", partyType = PartyType.CUSTOMER, userId = adminId)
        )
        val itemA = repo.createItem(
            CreateInventoryItemCommand(
                companyId, "IT-A", "صنف أ", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة",
                altUnit = "كرتون", altUnitFactor = BigDecimal("10"), standardCostBase = BigDecimal("20.00"),
                defaultTaxId = vat15Id, userId = adminId
            )
        )
        val itemB = repo.createItem(
            CreateInventoryItemCommand(
                companyId, "IT-B", "صنف ب", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة",
                standardCostBase = BigDecimal("50.00"), defaultTaxId = vat0Id, userId = adminId
            )
        )

        // Stock WH-MAIN: 20 units of A @ 20 = 400, 10 units of B @ 50 = 500
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId, branchId = branchId, invoiceType = InvoiceType.PURCHASE,
                paymentMethod = PaymentMethod.CREDIT, invoiceDate = date, partyId = supplier.id,
                warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(
                    InvoiceLineInput(itemA.id, useAltUnit = true, quantity = BigDecimal("2"), unitPriceForeign = BigDecimal("200.00"), taxId = vat0Id),
                    InvoiceLineInput(itemB.id, useAltUnit = false, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("50.00"), taxId = vat0Id)
                ),
                userId = adminId
            )
        )

        // Multi-item sale:
        // Line 1: 1 carton (10 units) of A @ 500 with 10% line discount -> netBeforeInv = 450, VAT 15%
        // Line 2: 3 units of B @ 100 with 0% line discount -> netBeforeInv = 300, VAT 0%
        // Sum netBeforeInv = 750; Invoice discount = 75 (10% proportional: 45 off Line1 -> 405; 30 off Line2 -> 270)
        // Line 1 VAT = 405 * 15% = 60.75; Total Net = 675.00; Total VAT = 60.75; Grand Total = 735.75
        // COGS = 10 * 20 + 3 * 50 = 350.00
        val saleRes = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId, branchId = branchId, costCenterId = costCenterId,
                invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 1_000L, partyId = customer.id, warehouseId = mainWhId,
                currencyCode = "SAR", invoiceDiscountForeign = BigDecimal("75.00"),
                lines = listOf(
                    InvoiceLineInput(itemA.id, useAltUnit = true, quantity = BigDecimal("1"), unitPriceForeign = BigDecimal("500.00"), discountPercent = BigDecimal("10"), taxId = vat15Id),
                    InvoiceLineInput(itemB.id, useAltUnit = false, quantity = BigDecimal("3"), unitPriceForeign = BigDecimal("100.00"), discountPercent = BigDecimal.ZERO, taxId = vat0Id)
                ),
                userId = adminId
            )
        )

        val inv = saleRes.invoiceWithLines.invoice
        assertEquals(0, inv.subtotalForeign.compareTo(BigDecimal("800.00")))
        assertEquals(0, inv.discountForeign.compareTo(BigDecimal("125.00")))
        assertEquals(0, inv.taxForeign.compareTo(BigDecimal("60.75")))
        assertEquals(0, inv.totalBase.compareTo(BigDecimal("735.75")))
        assertEquals(0, inv.totalCostBase.compareTo(BigDecimal("350.00")))

        val je = saleRes.journalEntry
        assertEquals(0, je.entry.totalDebitBase.compareTo(je.entry.totalCreditBase))
        assertEquals(0, je.entry.totalDebitBase.compareTo(BigDecimal("1085.75"))) // 735.75 + 350.00
        val vatOutId = db.accountDao().getAccountByCode(companyId, "210201")!!.id
        val vatLine = je.lines.first { it.accountId == vatOutId }
        assertEquals(0, vatLine.creditBase.compareTo(BigDecimal("60.75")))
    }

    @Test
    fun `02 multi-item purchase with stock service invoice discount vat and alt unit matches gl inventory exactly`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 2) + 5_000L
        val supplier = repo.createParty(
            CreatePartyCommand(companyId, "SUP-P02", "مورد خدمات وبضاعة", partyType = PartyType.SUPPLIER, userId = adminId)
        )
        val goods = repo.createItem(
            CreateInventoryItemCommand(
                companyId, "GOOD-02", "بضاعة مستوردة", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة",
                altUnit = "صندوق", altUnitFactor = BigDecimal("5"), defaultTaxId = vat15Id, userId = adminId
            )
        )
        val deliveryService = repo.createItem(
            CreateInventoryItemCommand(
                companyId, "SRV-02", "رسوم نقل", itemType = ItemType.SERVICE, baseUnit = "خدمة",
                defaultTaxId = vat15Id, userId = adminId
            )
        )

        // Line 1: 2 boxes (10 base units) @ 400 -> 800
        // Line 2: 1 delivery service @ 200 -> 200
        // Invoice discount: 100 (80 allocated to goods -> net 720, 20 allocated to service -> net 180)
        // VAT 15% on 900 = 135 -> Total = 1,035.00
        val purchaseRes = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId, branchId = branchId, invoiceType = InvoiceType.PURCHASE,
                paymentMethod = PaymentMethod.CREDIT, invoiceDate = date, partyId = supplier.id,
                warehouseId = mainWhId, currencyCode = "SAR", invoiceDiscountForeign = BigDecimal("100.00"),
                lines = listOf(
                    InvoiceLineInput(goods.id, useAltUnit = true, quantity = BigDecimal("2"), unitPriceForeign = BigDecimal("400.00"), taxId = vat15Id),
                    InvoiceLineInput(deliveryService.id, quantity = BigDecimal("1"), unitPriceForeign = BigDecimal("200.00"), taxId = vat15Id)
                ),
                userId = adminId
            )
        )

        assertEquals(0, purchaseRes.invoiceWithLines.invoice.totalBase.compareTo(BigDecimal("1035.00")))
        assertEquals(0, purchaseRes.invoiceWithLines.invoice.taxForeign.compareTo(BigDecimal("135.00")))
        val stock = db.inventoryDao().getStock(mainWhId, goods.id)!!
        assertEquals(0, stock.quantityOnHand.compareTo(BigDecimal("10.00")))
        assertEquals(0, stock.totalValueBase.compareTo(BigDecimal("720.00")))
        assertEquals(0, stock.weightedAvgCostBase.compareTo(BigDecimal("72.0000")))

        val valReport = repo.generateInventoryValuationReport(companyId)
        assertEquals(0, valReport.totalSubledgerValueBase.compareTo(valReport.glInventoryBalanceBase))
        assertEquals(0, valReport.glInventoryBalanceBase.compareTo(BigDecimal("720.00")))
    }

    @Test
    fun `03 partial and full sales returns linked to original invoice enforce cumulative return limit`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 3) + 5_000L
        val supplier = repo.createParty(CreatePartyCommand(companyId, "SUP-SR", "مورد", partyType = PartyType.SUPPLIER, userId = adminId))
        val customer = repo.createParty(CreatePartyCommand(companyId, "CUS-SR", "عميل", partyType = PartyType.CUSTOMER, userId = adminId))
        val item = repo.createItem(
            CreateInventoryItemCommand(companyId, "SKU-SR", "صنف مرتجع", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة", defaultTaxId = vat0Id, userId = adminId)
        )

        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("20.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        val sale = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 1_000L, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("6"), unitPriceForeign = BigDecimal("50.00"), taxId = vat0Id)),
                userId = adminId
            )
        )

        // Partial return of 2 units
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.SALES_RETURN, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 2_000L, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                originalInvoiceId = sale.invoiceWithLines.invoice.id,
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("2"), unitPriceForeign = BigDecimal("50.00"), taxId = vat0Id)),
                userId = adminId
            )
        )

        // Attempt to return 5 units when only 4 remain returnable -> must fail
        var overReturnErr: Throwable? = null
        try {
            repo.createAndPostInvoice(
                CreateInvoiceCommand(
                    companyId, branchId, invoiceType = InvoiceType.SALES_RETURN, paymentMethod = PaymentMethod.CREDIT,
                    invoiceDate = date + 3_000L, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                    originalInvoiceId = sale.invoiceWithLines.invoice.id,
                    lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("5"), unitPriceForeign = BigDecimal("50.00"), taxId = vat0Id)),
                    userId = adminId
                )
            )
        } catch (t: Throwable) {
            overReturnErr = t
        }
        assertTrue(overReturnErr is AccountingException.ValidationError)

        // Return remaining 4 units -> succeeds (full cumulative return = 6)
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.SALES_RETURN, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 4_000L, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                originalInvoiceId = sale.invoiceWithLines.invoice.id,
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("4"), unitPriceForeign = BigDecimal("50.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        assertEquals(0, db.inventoryDao().getStock(mainWhId, item.id)!!.quantityOnHand.compareTo(BigDecimal("10.00")))
        assertEquals(0, repo.computePartyBalanceBase(companyId, customer.id).compareTo(BigDecimal.ZERO))
    }

    @Test
    fun `04 purchase return handles cost variance to 5204 service lines and blocks over-return`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 3) + 5_000L
        val supplier = repo.createParty(CreatePartyCommand(companyId, "SUP-PR", "مورد مرتجع", partyType = PartyType.SUPPLIER, userId = adminId))
        val item = repo.createItem(
            CreateInventoryItemCommand(companyId, "SKU-PR", "خام مرتجع", itemType = ItemType.TRADING_GOOD, baseUnit = "كجم", defaultTaxId = vat15Id, userId = adminId)
        )

        // Purchase 1: 10 @ 100 -> total 1000
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("100.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        // Purchase 2: 10 @ 140 -> total 1400 (WAC = 120.00)
        val p2 = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 1_000L, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("140.00"), taxId = vat15Id)),
                userId = adminId
            )
        )

        // Return 5 units from P2 @ 140 (supplier price 700 + VAT 105 = 805), while WAC removed is 5 * 120 = 600 => variance 100 credited to 5204
        val pr = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE_RETURN, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 2_000L, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                originalInvoiceId = p2.invoiceWithLines.invoice.id,
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("5"), unitPriceForeign = BigDecimal("140.00"), taxId = vat15Id)),
                userId = adminId
            )
        )

        assertEquals(0, pr.invoiceWithLines.invoice.totalBase.compareTo(BigDecimal("805.00")))
        assertEquals(0, pr.invoiceWithLines.invoice.totalCostBase.compareTo(BigDecimal("600.00")))
        val varianceId = db.accountDao().getAccountByCode(companyId, "5204")!!.id
        val varianceLine = pr.journalEntry.lines.first { it.accountId == varianceId }
        assertEquals(0, varianceLine.creditBase.compareTo(BigDecimal("100.00")))

        val valReport = repo.generateInventoryValuationReport(companyId)
        assertEquals(0, valReport.totalSubledgerValueBase.compareTo(valReport.glInventoryBalanceBase))
        assertEquals(0, valReport.glInventoryBalanceBase.compareTo(BigDecimal("1800.00")))

        // Over-return 6 more units (only 5 remain on P2) -> must fail
        var err: Throwable? = null
        try {
            repo.createAndPostInvoice(
                CreateInvoiceCommand(
                    companyId, branchId, invoiceType = InvoiceType.PURCHASE_RETURN, paymentMethod = PaymentMethod.CREDIT,
                    invoiceDate = date + 3_000L, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                    originalInvoiceId = p2.invoiceWithLines.invoice.id,
                    lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("6"), unitPriceForeign = BigDecimal("140.00"), taxId = vat15Id)),
                    userId = adminId
                )
            )
        } catch (t: Throwable) {
            err = t
        }
        assertTrue(err is AccountingException.ValidationError)
    }

    @Test
    fun `05 partial customer payments update fifo debt aging and generate party statement`() = runTest {
        val baseDate = DateUtils.startOfMonth(currentYear, 1) + 5_000L
        val supplier = repo.createParty(CreatePartyCommand(companyId, "SUP-C05", "مورد", partyType = PartyType.SUPPLIER, userId = adminId))
        val customer = repo.createParty(CreatePartyCommand(companyId, "CUS-C05", "عميل تقسيط", partyType = PartyType.CUSTOMER, userId = adminId))
        val item = repo.createItem(CreateInventoryItemCommand(companyId, "SKU-C05", "بضاعة", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة", defaultTaxId = vat0Id, userId = adminId))

        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = baseDate, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("20"), unitPriceForeign = BigDecimal("10.00"), taxId = vat0Id)),
                userId = adminId
            )
        )

        val dayMillis = 86_400_000L
        // Invoice 1: Day 0 -> 1,000 SAR
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = baseDate, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("5"), unitPriceForeign = BigDecimal("200.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        // Invoice 2: Day 45 -> 600 SAR
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = baseDate + 45 * dayMillis, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("3"), unitPriceForeign = BigDecimal("200.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        // Partial payment Day 50: 1,200 SAR -> settles Invoice 1 (1,000) + 200 of Invoice 2 -> 400 remains open
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.RECEIPT, voucherDate = baseDate + 50 * dayMillis,
                treasuryAccountId = cashBoxId, partyId = customer.id, currencyCode = "SAR",
                amountForeign = BigDecimal("1200.00"), description = "دفعة جزئية", userId = adminId
            )
        )

        val asOf = baseDate + 65 * dayMillis
        val aging = repo.computeCustomerAging(companyId, asOf).first { it.party.id == customer.id }
        assertEquals(0, aging.totalOutstandingBase.compareTo(BigDecimal("400.00")))
        assertEquals(0, aging.bucket0To30.compareTo(BigDecimal("400.00"))) // 65 - 45 = 20 days old
        assertEquals(1, aging.openInvoicesCount)

        val stmt = repo.generatePartyStatement(companyId, customer.id, baseDate, asOf)
        assertEquals(3, stmt.lines.size)
        assertEquals(0, stmt.totalDebitBase.compareTo(BigDecimal("1600.00")))
        assertEquals(0, stmt.totalCreditBase.compareTo(BigDecimal("1200.00")))
        assertEquals(0, stmt.closingBalanceBase.compareTo(BigDecimal("400.00")))
    }

    @Test
    fun `06 partial supplier payments update fifo payable aging and party statement`() = runTest {
        val baseDate = DateUtils.startOfMonth(currentYear, 1) + 5_000L
        fundTreasury(bankId, "5000.00", baseDate)
        val supplier = repo.createParty(CreatePartyCommand(companyId, "SUP-A06", "مورد آجل", partyType = PartyType.SUPPLIER, userId = adminId))
        val item = repo.createItem(CreateInventoryItemCommand(companyId, "SKU-A06", "خام", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة", defaultTaxId = vat0Id, userId = adminId))

        val dayMillis = 86_400_000L
        // Purchase 1: Day 0 -> 800
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = baseDate, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("8"), unitPriceForeign = BigDecimal("100.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        // Purchase 2: Day 50 -> 500
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = baseDate + 50 * dayMillis, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("5"), unitPriceForeign = BigDecimal("100.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        // Partial payment Day 55: 950 from Bank -> clears Purchase 1 (800) + 150 of Purchase 2 -> 350 remains
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.PAYMENT, voucherDate = baseDate + 55 * dayMillis,
                treasuryAccountId = bankId, partyId = supplier.id, currencyCode = "SAR",
                amountForeign = BigDecimal("950.00"), description = "سداد دفعة للمورد", userId = adminId
            )
        )

        val asOf = baseDate + 70 * dayMillis
        val aging = repo.computeSupplierAging(companyId, asOf).first { it.party.id == supplier.id }
        assertEquals(0, aging.totalOutstandingBase.compareTo(BigDecimal("350.00")))
        assertEquals(0, aging.bucket0To30.compareTo(BigDecimal("350.00")))

        val stmt = repo.generatePartyStatement(companyId, supplier.id, baseDate, asOf)
        assertEquals(3, stmt.lines.size)
        assertEquals(0, stmt.closingBalanceBase.compareTo(BigDecimal("350.00")))
    }

    @Test
    fun `07 receipt and payment vouchers enforce party ar ap expense revenue and block overdraft`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 4) + 5_000L
        fundTreasury(cashBoxId, "1000.00", date)
        val rentAccId = db.accountDao().getAccountByCode(companyId, "5201")!!.id
        val revAccId = db.accountDao().getAccountByCode(companyId, "4201")!!.id

        val (rec, _) = repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.RECEIPT, voucherDate = date + 1_000L,
                treasuryAccountId = cashBoxId, counterAccountId = revAccId, currencyCode = "SAR",
                amountForeign = BigDecimal("250.00"), description = "إيراد خدمات", userId = adminId
            )
        )
        assertEquals(DocumentStatus.POSTED, rec.status)
        assertEquals(0, repo.computeTreasuryBalanceBase(companyId, cashBoxId).compareTo(BigDecimal("1250.00")))

        // Overdraft payment 1300 when cashbox has 1250 -> must fail!
        var overdraftErr: Throwable? = null
        try {
            repo.createAndPostVoucher(
                CreateVoucherCommand(
                    companyId, branchId, voucherType = VoucherType.PAYMENT, voucherDate = date + 2_000L,
                    treasuryAccountId = cashBoxId, counterAccountId = rentAccId, currencyCode = "SAR",
                    amountForeign = BigDecimal("1300.00"), description = "صرف يتجاوز الرصيد", userId = adminId
                )
            )
        } catch (t: Throwable) {
            overdraftErr = t
        }
        assertTrue(overdraftErr is AccountingException.ValidationError)
        assertEquals(0, repo.computeTreasuryBalanceBase(companyId, cashBoxId).compareTo(BigDecimal("1250.00")))

        // Valid payment 400 -> succeeds, remaining 850
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.PAYMENT, voucherDate = date + 3_000L,
                treasuryAccountId = cashBoxId, counterAccountId = rentAccId, currencyCode = "SAR",
                amountForeign = BigDecimal("400.00"), description = "إيجار شهري", userId = adminId
            )
        )
        assertEquals(0, repo.computeTreasuryBalanceBase(companyId, cashBoxId).compareTo(BigDecimal("850.00")))
    }

    @Test
    fun `08 cashbox to bank and bank to cashbox transfers verify balances and block self or overdraft transfer`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 4) + 5_000L
        fundTreasury(cashBoxId, "2000.00", date)

        // Cash -> Bank 1,500
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.TRANSFER, voucherDate = date + 1_000L,
                treasuryAccountId = cashBoxId, targetTreasuryAccountId = bankId, currencyCode = "SAR",
                amountForeign = BigDecimal("1500.00"), description = "إيداع بنكي", userId = adminId
            )
        )
        // Bank -> Cash 400
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.TRANSFER, voucherDate = date + 2_000L,
                treasuryAccountId = bankId, targetTreasuryAccountId = cashBoxId, currencyCode = "SAR",
                amountForeign = BigDecimal("400.00"), description = "تغذية صندوق", userId = adminId
            )
        )
        assertEquals(0, repo.computeTreasuryBalanceBase(companyId, cashBoxId).compareTo(BigDecimal("900.00")))
        assertEquals(0, repo.computeTreasuryBalanceBase(companyId, bankId).compareTo(BigDecimal("1100.00")))

        // Self-transfer rejected
        var selfErr: Throwable? = null
        try {
            repo.createAndPostVoucher(
                CreateVoucherCommand(
                    companyId, branchId, voucherType = VoucherType.TRANSFER, voucherDate = date + 3_000L,
                    treasuryAccountId = bankId, targetTreasuryAccountId = bankId, currencyCode = "SAR",
                    amountForeign = BigDecimal("100.00"), description = "تحويل ذاتي", userId = adminId
                )
            )
        } catch (t: Throwable) {
            selfErr = t
        }
        assertTrue(selfErr is AccountingException.ValidationError)

        // Overdraft transfer Bank -> Cash 2000 when Bank has 1100 rejected
        var odErr: Throwable? = null
        try {
            repo.createAndPostVoucher(
                CreateVoucherCommand(
                    companyId, branchId, voucherType = VoucherType.TRANSFER, voucherDate = date + 4_000L,
                    treasuryAccountId = bankId, targetTreasuryAccountId = cashBoxId, currencyCode = "SAR",
                    amountForeign = BigDecimal("2000.00"), description = "تحويل مكشوف", userId = adminId
                )
            )
        } catch (t: Throwable) {
            odErr = t
        }
        assertTrue(odErr is AccountingException.ValidationError)
    }

    @Test
    fun `09 bank reconciliation enforces posted bank voucher status updates counts and records audit log`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 5) + 5_000L
        val capId = db.accountDao().getAccountByCode(companyId, "3101")!!.id

        val (cashOnly, _) = repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.RECEIPT, voucherDate = date,
                treasuryAccountId = cashBoxId, counterAccountId = capId, currencyCode = "SAR",
                amountForeign = BigDecimal("1000.00"), description = "صندوق فقط", userId = adminId
            )
        )
        val draftBank = repo.saveDraftVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.RECEIPT, voucherDate = date + 1_000L,
                treasuryAccountId = bankId, counterAccountId = capId, currencyCode = "SAR",
                amountForeign = BigDecimal("500.00"), description = "مسودة بنك", userId = adminId
            )
        )

        // Reject reconciling cash-only voucher
        var cashErr: Throwable? = null
        try {
            repo.reconcileBankVoucher(cashOnly.id, true, adminId)
        } catch (t: Throwable) {
            cashErr = t
        }
        assertTrue(cashErr is AccountingException.ValidationError)

        // Reject reconciling DRAFT bank voucher
        var draftErr: Throwable? = null
        try {
            repo.reconcileBankVoucher(draftBank.id, true, adminId)
        } catch (t: Throwable) {
            draftErr = t
        }
        assertTrue(draftErr is AccountingException.ValidationError)

        // Post bank voucher then reconcile
        val (postedBank, _) = repo.postDraftVoucher(draftBank.id, adminId)
        val reconciled = repo.reconcileBankVoucher(postedBank.id, true, adminId)
        assertTrue(reconciled.isBankReconciled)
        assertNotNull(reconciled.reconciledAt)

        val bankRow = repo.generateTreasuryStatusReport(companyId).first { it.treasury.id == bankId }
        assertEquals(1, bankRow.reconciledCount)
        assertEquals(0, bankRow.unreconciledCount)
        assertTrue(db.securityDao().getAllAuditLogs().any { it.entityType == "BankReconciliation" && it.entityId == postedBank.id.toString() })
    }

    @Test
    fun `10 inter-warehouse transfer reconciles subledger and gl and blocks closed periods`() = runTest {
        val marDate = DateUtils.startOfMonth(currentYear, 3) + 5_000L
        val supplier = repo.createParty(CreatePartyCommand(companyId, "SUP-TR", "مورد", partyType = PartyType.SUPPLIER, userId = adminId))
        val item = repo.createItem(CreateInventoryItemCommand(companyId, "SKU-TR", "مادة نقل", itemType = ItemType.RAW_MATERIAL, baseUnit = "كجم", defaultTaxId = vat0Id, userId = adminId))

        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = marDate, partyId = supplier.id, warehouseId = rawWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("30.00"), taxId = vat0Id)),
                userId = adminId
            )
        )

        val (outMov, inMov) = repo.transferStock(companyId, branchId, rawWhId, mainWhId, item.id, BigDecimal("4"), marDate + 1_000L, "نقل للإنتاج", adminId)
        assertNotNull(outMov.movement.journalEntryId)
        assertEquals(outMov.movement.journalEntryId, inMov.movement.journalEntryId)

        val rawStock = db.inventoryDao().getStock(rawWhId, item.id)!!
        val mainStock = db.inventoryDao().getStock(mainWhId, item.id)!!
        assertEquals(0, rawStock.totalValueBase.compareTo(BigDecimal("180.00")))
        assertEquals(0, mainStock.totalValueBase.compareTo(BigDecimal("120.00")))

        val valReport = repo.generateInventoryValuationReport(companyId)
        assertEquals(0, valReport.totalSubledgerValueBase.compareTo(valReport.glInventoryBalanceBase))

        // Close March period and confirm stock transfer is blocked
        val marPeriod = db.fiscalDao().findPeriodForDate(companyId, marDate)!!
        repo.closeFiscalPeriod(marPeriod.id, adminId)
        var closedErr: Throwable? = null
        try {
            repo.transferStock(companyId, branchId, rawWhId, mainWhId, item.id, BigDecimal("1"), marDate + 2_000L, "محاولة بعد الإقفال", adminId)
        } catch (t: Throwable) {
            closedErr = t
        }
        assertTrue(closedErr is AccountingException.PeriodClosed)
    }

    @Test
    fun `11 weighted average costing across multiple purchases and full depletion has zero gl cent drift`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 5) + 5_000L
        val supplier = repo.createParty(CreatePartyCommand(companyId, "SUP-WAC2", "مورد كسور", partyType = PartyType.SUPPLIER, userId = adminId))
        val customer = repo.createParty(CreatePartyCommand(companyId, "CUS-WAC2", "عميل كسور", partyType = PartyType.CUSTOMER, userId = adminId))
        val item = repo.createItem(CreateInventoryItemCommand(companyId, "SKU-FRAC", "صنف كسري", itemType = ItemType.TRADING_GOOD, baseUnit = "وحدة", defaultTaxId = vat0Id, userId = adminId))

        // Buy 3 units for total 10.00 SAR (WAC = 3.3333)
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("3"), unitPriceForeign = BigDecimal("3.3333"), taxId = vat0Id)),
                userId = adminId
            )
        )
        // Sell 1, then 1, then final 1 (total COGS must equal 10.00 exactly, GL inventory = 0.00)
        val s1 = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 1_000L, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("1"), unitPriceForeign = BigDecimal("10.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        val s2 = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 2_000L, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("1"), unitPriceForeign = BigDecimal("10.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        val s3 = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 3_000L, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("1"), unitPriceForeign = BigDecimal("10.00"), taxId = vat0Id)),
                userId = adminId
            )
        )

        val totalCogs = s1.invoiceWithLines.invoice.totalCostBase
            .add(s2.invoiceWithLines.invoice.totalCostBase)
            .add(s3.invoiceWithLines.invoice.totalCostBase)
        assertEquals(0, totalCogs.compareTo(BigDecimal("10.00")))

        val stockAfter = db.inventoryDao().getStock(mainWhId, item.id)!!
        assertEquals(0, stockAfter.quantityOnHand.compareTo(BigDecimal.ZERO))
        assertEquals(0, stockAfter.totalValueBase.compareTo(BigDecimal.ZERO))

        val valReport = repo.generateInventoryValuationReport(companyId)
        assertEquals(0, valReport.totalSubledgerValueBase.compareTo(BigDecimal.ZERO))
        assertEquals(0, valReport.glInventoryBalanceBase.compareTo(BigDecimal.ZERO))
    }

    @Test
    fun `12 negative stock guard blocks when disabled and allows when company setting enables it`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 6) + 5_000L
        val item = repo.createItem(
            CreateInventoryItemCommand(
                companyId, "SKU-NEG", "صنف سالب", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة",
                standardCostBase = BigDecimal("15.00"), defaultTaxId = vat0Id, userId = adminId
            )
        )
        val customer = repo.createParty(CreatePartyCommand(companyId, "CUS-NEG", "عميل", partyType = PartyType.CUSTOMER, userId = adminId))

        // Disabled by default -> throws InsufficientStock
        var err: Throwable? = null
        try {
            repo.createAndPostInvoice(
                CreateInvoiceCommand(
                    companyId, branchId, invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                    invoiceDate = date, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                    lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("3"), unitPriceForeign = BigDecimal("30.00"), taxId = vat0Id)),
                    userId = adminId
                )
            )
        } catch (t: Throwable) {
            err = t
        }
        assertTrue(err is AccountingException.InsufficientStock)

        // Enable allowNegativeStock -> sale succeeds using standardCostBase 15.00
        repo.updateCompanySettings(companyId, allowNegativeStock = true, enforceCreditLimit = true, defaultVatPercent = BigDecimal("15.00"), aiCloudEndpointHint = "", aiCloudEnabled = false, userId = adminId)
        val sale = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 1_000L, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("3"), unitPriceForeign = BigDecimal("30.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        assertEquals(0, sale.invoiceWithLines.invoice.totalCostBase.compareTo(BigDecimal("45.00")))
        assertEquals(0, db.inventoryDao().getStock(mainWhId, item.id)!!.quantityOnHand.compareTo(BigDecimal("-3.00")))
    }

    @Test
    fun `13 duplicate posting and idempotency retries and deleting posted documents are blocked`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 6) + 5_000L
        val supplier = repo.createParty(CreatePartyCommand(companyId, "SUP-DUP", "مورد", partyType = PartyType.SUPPLIER, userId = adminId))
        val item = repo.createItem(CreateInventoryItemCommand(companyId, "SKU-DUP", "صنف", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة", defaultTaxId = vat0Id, userId = adminId))
        val capId = db.accountDao().getAccountByCode(companyId, "3101")!!.id

        // Draft invoice -> post once -> double post fails -> delete posted fails
        val draftInv = repo.saveDraftInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("5"), unitPriceForeign = BigDecimal("20.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        assertEquals(DocumentStatus.DRAFT, draftInv.invoice.status)
        val postedInv = repo.postDraftInvoice(draftInv.invoice.id, adminId)
        assertEquals(DocumentStatus.POSTED, postedInv.invoiceWithLines.invoice.status)

        var dupPostInvErr: Throwable? = null
        try {
            repo.postDraftInvoice(draftInv.invoice.id, adminId)
        } catch (t: Throwable) {
            dupPostInvErr = t
        }
        assertTrue(dupPostInvErr is AccountingException.DocumentAlreadyPosted)

        var delPostedInvErr: Throwable? = null
        try {
            repo.deleteDraftInvoice(draftInv.invoice.id, adminId)
        } catch (t: Throwable) {
            delPostedInvErr = t
        }
        assertTrue(delPostedInvErr is AccountingException.DocumentAlreadyPosted)

        // Idempotency key prevents duplicate voucher posting
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.RECEIPT, voucherDate = date,
                treasuryAccountId = cashBoxId, counterAccountId = capId, currencyCode = "SAR",
                amountForeign = BigDecimal("500.00"), description = "إيداع فريد", userId = adminId,
                idempotencyKey = "IDEMP-V-001"
            )
        )
        var dupIdempErr: Throwable? = null
        try {
            repo.createAndPostVoucher(
                CreateVoucherCommand(
                    companyId, branchId, voucherType = VoucherType.RECEIPT, voucherDate = date,
                    treasuryAccountId = cashBoxId, counterAccountId = capId, currencyCode = "SAR",
                    amountForeign = BigDecimal("500.00"), description = "إيداع مكرر", userId = adminId,
                    idempotencyKey = "IDEMP-V-001"
                )
            )
        } catch (t: Throwable) {
            dupIdempErr = t
        }
        assertTrue(dupIdempErr is AccountingException.DocumentAlreadyPosted)

        // Draft voucher -> post -> double post rejected
        val draftV = repo.saveDraftVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.RECEIPT, voucherDate = date + 1_000L,
                treasuryAccountId = cashBoxId, counterAccountId = capId, currencyCode = "SAR",
                amountForeign = BigDecimal("250.00"), description = "سند مسودة", userId = adminId
            )
        )
        repo.postDraftVoucher(draftV.id, adminId)
        var dupPostVErr: Throwable? = null
        try {
            repo.postDraftVoucher(draftV.id, adminId)
        } catch (t: Throwable) {
            dupPostVErr = t
        }
        assertTrue(dupPostVErr is AccountingException.DocumentAlreadyPosted)
    }

    @Test
    fun `14 inventory subledger strictly reconciles with gl inventory accounts across operations`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 7) + 5_000L
        val supplier = repo.createParty(CreatePartyCommand(companyId, "SUP-R14", "مورد", partyType = PartyType.SUPPLIER, userId = adminId))
        val customer = repo.createParty(CreatePartyCommand(companyId, "CUS-R14", "عميل", partyType = PartyType.CUSTOMER, userId = adminId))
        val item = repo.createItem(CreateInventoryItemCommand(companyId, "SKU-R14", "منتج تسوية", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة", defaultTaxId = vat15Id, userId = adminId))

        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                invoiceDiscountForeign = BigDecimal("50.00"),
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("105.00"), taxId = vat15Id)),
                userId = adminId
            )
        )
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 1_000L, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("4"), unitPriceForeign = BigDecimal("150.00"), taxId = vat15Id)),
                userId = adminId
            )
        )
        repo.transferStock(companyId, branchId, mainWhId, rawWhId, item.id, BigDecimal("2"), date + 2_000L, "نقل", adminId)
        repo.postStockCountAdjustment(companyId, branchId, mainWhId, item.id, BigDecimal("3"), null, date + 3_000L, "عجز جرد", adminId)

        val report = repo.generateInventoryValuationReport(companyId)
        assertEquals(0, report.totalSubledgerValueBase.compareTo(report.glInventoryBalanceBase))
        assertEquals(0, report.glInventoryBalanceBase.compareTo(BigDecimal("500.00")))
        assertTrue(report.movements.all { it.journalEntryId != null })
    }

    @Test
    fun `15 customer and supplier subledgers strictly reconcile with gl ar and ap control accounts`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 7) + 5_000L
        fundTreasury(cashBoxId, "10000.00", date)
        val sup1 = repo.createParty(CreatePartyCommand(companyId, "SUP-15A", "مورد ١", partyType = PartyType.SUPPLIER, userId = adminId))
        val cus1 = repo.createParty(CreatePartyCommand(companyId, "CUS-15A", "عميل ١", partyType = PartyType.CUSTOMER, userId = adminId))
        val revId = db.accountDao().getAccountByCode(companyId, "4101")!!.id
        val item = repo.createItem(CreateInventoryItemCommand(companyId, "SKU-15", "صنف رقابي", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة", defaultTaxId = vat0Id, userId = adminId))

        // Credit purchase 2,000 + Payment 750 => AP subledger = 1,250
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 1_000L, partyId = sup1.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("20"), unitPriceForeign = BigDecimal("100.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.PAYMENT, voucherDate = date + 2_000L,
                treasuryAccountId = cashBoxId, partyId = sup1.id, currencyCode = "SAR",
                amountForeign = BigDecimal("750.00"), description = "دفعة مورد", userId = adminId
            )
        )

        // Credit sale 1,500 + Receipt 400 + unrelated revenue receipt tagged with partyId (counter = 4101) => AR subledger = 1,100
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 3_000L, partyId = cus1.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("150.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.RECEIPT, voucherDate = date + 4_000L,
                treasuryAccountId = cashBoxId, partyId = cus1.id, currencyCode = "SAR",
                amountForeign = BigDecimal("400.00"), description = "تحصيل عميل", userId = adminId
            )
        )
        repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId, branchId, voucherType = VoucherType.RECEIPT, voucherDate = date + 5_000L,
                treasuryAccountId = cashBoxId, partyId = cus1.id, counterAccountId = revId, currencyCode = "SAR",
                amountForeign = BigDecimal("100.00"), description = "إيراد نقدي مباشر", userId = adminId
            )
        )

        val arAccId = db.accountDao().getAccountByCode(companyId, "110301")!!.id
        val apAccId = db.accountDao().getAccountByCode(companyId, "210101")!!.id
        val endYear = DateUtils.endOfYear(currentYear)
        val startYear = DateUtils.startOfYear(currentYear)

        val glAr = repo.generateAccountStatement(companyId, arAccId, startYear, endYear).closingBalanceBase
        val glAp = repo.generateAccountStatement(companyId, apAccId, startYear, endYear).closingBalanceBase
        assertEquals(0, repo.computePartyBalanceBase(companyId, cus1.id).compareTo(glAr))
        assertEquals(0, repo.computePartyBalanceBase(companyId, sup1.id).compareTo(glAp))
        assertEquals(0, glAr.compareTo(BigDecimal("1100.00")))
        assertEquals(0, glAp.compareTo(BigDecimal("1250.00")))
    }

    @Test
    fun `16 mid-transaction failures execute complete atomic rollback across invoices vouchers and stock`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 8) + 5_000L
        val supplier = repo.createParty(CreatePartyCommand(companyId, "SUP-RB", "مورد", partyType = PartyType.SUPPLIER, userId = adminId))
        val customer = repo.createParty(CreatePartyCommand(companyId, "CUS-RB", "عميل محدود", partyType = PartyType.CUSTOMER, creditLimit = BigDecimal("500.00"), userId = adminId))
        val item1 = repo.createItem(CreateInventoryItemCommand(companyId, "RB-1", "صنف متوفر", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة", defaultTaxId = vat0Id, userId = adminId))
        val item2 = repo.createItem(CreateInventoryItemCommand(companyId, "RB-2", "صنف شحيح", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة", defaultTaxId = vat0Id, userId = adminId))

        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(
                    InvoiceLineInput(item1.id, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("10.00"), taxId = vat0Id),
                    InvoiceLineInput(item2.id, quantity = BigDecimal("1"), unitPriceForeign = BigDecimal("10.00"), taxId = vat0Id)
                ),
                userId = adminId
            )
        )

        val jeCountBefore = db.journalDao().getAllEntries().size
        val invCountBefore = db.commercialDao().getAllInvoices().size
        val movCountBefore = db.inventoryDao().getAllMovements().size

        // Line 1 (item1 qty 5) succeeds, Line 2 (item2 qty 5 > 1) fails -> line 1 stock deduction MUST roll back!
        var stockErr: Throwable? = null
        try {
            repo.createAndPostInvoice(
                CreateInvoiceCommand(
                    companyId, branchId, invoiceType = InvoiceType.SALES, paymentMethod = PaymentMethod.CREDIT,
                    invoiceDate = date + 1_000L, partyId = customer.id, warehouseId = mainWhId, currencyCode = "SAR",
                    lines = listOf(
                        InvoiceLineInput(item1.id, quantity = BigDecimal("5"), unitPriceForeign = BigDecimal("20.00"), taxId = vat0Id),
                        InvoiceLineInput(item2.id, quantity = BigDecimal("5"), unitPriceForeign = BigDecimal("20.00"), taxId = vat0Id)
                    ),
                    userId = adminId
                )
            )
        } catch (t: Throwable) {
            stockErr = t
        }
        assertTrue(stockErr is AccountingException.InsufficientStock)
        assertEquals(0, db.inventoryDao().getStock(mainWhId, item1.id)!!.quantityOnHand.compareTo(BigDecimal("10.00")))
        assertEquals(jeCountBefore, db.journalDao().getAllEntries().size)
        assertEquals(invCountBefore, db.commercialDao().getAllInvoices().size)
        assertEquals(movCountBefore, db.inventoryDao().getAllMovements().size)

        // Cash purchase exceeding zero cashbox balance MUST roll back stock addition too!
        var odPurchaseErr: Throwable? = null
        try {
            repo.createAndPostInvoice(
                CreateInvoiceCommand(
                    companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CASH,
                    invoiceDate = date + 2_000L, partyId = supplier.id, warehouseId = mainWhId, treasuryAccountId = cashBoxId,
                    currencyCode = "SAR",
                    lines = listOf(InvoiceLineInput(item1.id, quantity = BigDecimal("5"), unitPriceForeign = BigDecimal("100.00"), taxId = vat0Id)),
                    userId = adminId
                )
            )
        } catch (t: Throwable) {
            odPurchaseErr = t
        }
        assertTrue(odPurchaseErr is AccountingException.ValidationError)
        assertEquals(0, db.inventoryDao().getStock(mainWhId, item1.id)!!.quantityOnHand.compareTo(BigDecimal("10.00")))
        assertEquals(movCountBefore, db.inventoryDao().getAllMovements().size)
    }

    @Test
    fun `17 unauthorized users are blocked across partners treasury invoices and inventory operations`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 8) + 5_000L
        val auditor = repo.createUser("auditor3", "مراجع عمليات", UserRole.AUDITOR, "4829", actorUserId = adminId, companyId = companyId)
        val supplier = repo.createParty(CreatePartyCommand(companyId, "SUP-SEC", "مورد", partyType = PartyType.SUPPLIER, userId = adminId))
        val item = repo.createItem(CreateInventoryItemCommand(companyId, "SKU-SEC", "صنف", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة", defaultTaxId = vat0Id, userId = adminId))

        val actions: List<suspend () -> Unit> = listOf(
            { repo.createParty(CreatePartyCommand(companyId, "C-DENY", "مرفوض", partyType = PartyType.CUSTOMER, userId = auditor.id)) },
            { repo.createAndPostVoucher(CreateVoucherCommand(companyId, branchId, voucherType = VoucherType.RECEIPT, voucherDate = date, treasuryAccountId = cashBoxId, counterAccountId = db.accountDao().getAccountByCode(companyId, "4101")!!.id, currencyCode = "SAR", amountForeign = BigDecimal("10"), description = "رفض", userId = auditor.id)) },
            { repo.createAndPostInvoice(CreateInvoiceCommand(companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT, invoiceDate = date, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR", lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("1"), unitPriceForeign = BigDecimal("10"), taxId = vat0Id)), userId = auditor.id)) },
            { repo.transferStock(companyId, branchId, mainWhId, rawWhId, item.id, BigDecimal("1"), date, "رفض", auditor.id) },
            { repo.postStockCountAdjustment(companyId, branchId, mainWhId, item.id, BigDecimal("1"), null, date, "رفض", auditor.id) }
        )

        for (action in actions) {
            var denied: Throwable? = null
            try {
                action()
            } catch (t: Throwable) {
                denied = t
            }
            assertTrue("Expected PermissionDenied but got $denied", denied is AccountingException.PermissionDenied)
        }
    }

    @Test
    fun `18 operational postings invoices vouchers transfers adjustments are blocked in closed periods and closed fiscal years`() = runTest {
        val janDate = DateUtils.startOfMonth(currentYear, 1) + 5_000L
        val febDate = DateUtils.startOfMonth(currentYear, 2) + 5_000L
        val supplier = repo.createParty(CreatePartyCommand(companyId, "SUP-CL", "مورد", partyType = PartyType.SUPPLIER, userId = adminId))
        val item = repo.createItem(CreateInventoryItemCommand(companyId, "SKU-CL", "صنف إقفال", itemType = ItemType.TRADING_GOOD, baseUnit = "حبة", defaultTaxId = vat0Id, userId = adminId))
        val capId = db.accountDao().getAccountByCode(companyId, "3101")!!.id

        // Stock 5 units in Jan while open
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = janDate, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("5"), unitPriceForeign = BigDecimal("20.00"), taxId = vat0Id)),
                userId = adminId
            )
        )

        // Close January period
        val janPeriod = db.fiscalDao().findPeriodForDate(companyId, janDate)!!
        repo.closeFiscalPeriod(janPeriod.id, adminId)

        suspend fun assertThrowsClosed(block: suspend () -> Unit) {
            var err: Throwable? = null
            try {
                block()
            } catch (t: Throwable) {
                err = t
            }
            assertTrue(
                "Expected PeriodClosed or FiscalYearClosed, got $err",
                err is AccountingException.PeriodClosed || err is AccountingException.FiscalYearClosed
            )
        }

        assertThrowsClosed {
            repo.createAndPostInvoice(
                CreateInvoiceCommand(
                    companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                    invoiceDate = janDate + 1_000L, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                    lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("1"), unitPriceForeign = BigDecimal("20.00"), taxId = vat0Id)),
                    userId = adminId
                )
            )
        }
        assertThrowsClosed {
            repo.createAndPostVoucher(
                CreateVoucherCommand(
                    companyId, branchId, voucherType = VoucherType.RECEIPT, voucherDate = janDate + 1_000L,
                    treasuryAccountId = cashBoxId, counterAccountId = capId, currencyCode = "SAR",
                    amountForeign = BigDecimal("50.00"), description = "فترة مغلقة", userId = adminId
                )
            )
        }
        assertThrowsClosed {
            repo.transferStock(companyId, branchId, mainWhId, rawWhId, item.id, BigDecimal("1"), janDate + 1_000L, "فترة مغلقة", adminId)
        }
        assertThrowsClosed {
            repo.postStockCountAdjustment(companyId, branchId, mainWhId, item.id, BigDecimal("4"), null, janDate + 1_000L, "فترة مغلقة", adminId)
        }

        // Now close the entire fiscal year and verify Feb operations are blocked with FiscalYearClosed
        val fy = db.fiscalDao().getFiscalYearsForCompany(companyId).first { it.id == janPeriod.fiscalYearId }
        repo.closeFiscalYear(fy.id, userId = adminId)

        var yearClosedErr: Throwable? = null
        try {
            repo.createAndPostInvoice(
                CreateInvoiceCommand(
                    companyId, branchId, invoiceType = InvoiceType.PURCHASE, paymentMethod = PaymentMethod.CREDIT,
                    invoiceDate = febDate, partyId = supplier.id, warehouseId = mainWhId, currencyCode = "SAR",
                    lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("1"), unitPriceForeign = BigDecimal("20.00"), taxId = vat0Id)),
                    userId = adminId
                )
            )
        } catch (t: Throwable) {
            yearClosedErr = t
        }
        assertTrue(yearClosedErr is AccountingException.FiscalYearClosed)
    }
}
