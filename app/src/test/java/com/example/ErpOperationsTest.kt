package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.DatabaseSeeder
import com.example.data.local.enums.DepreciationMethod
import com.example.data.local.enums.DocumentStatus
import com.example.data.local.enums.FixedAssetStatus
import com.example.data.local.enums.InvoiceType
import com.example.data.local.enums.ItemType
import com.example.data.local.enums.PartyType
import com.example.data.local.enums.PaymentMethod
import com.example.data.local.enums.ProductionStatus
import com.example.data.local.enums.StockMovementType
import com.example.data.local.enums.UserRole
import com.example.data.local.enums.VoucherType
import com.example.data.repository.BravoRepository
import com.example.domain.engine.AccountingException
import com.example.domain.engine.BomLineInput
import com.example.domain.engine.CreateBomCommand
import com.example.domain.engine.CreateFixedAssetCommand
import com.example.domain.engine.CreateInventoryItemCommand
import com.example.domain.engine.CreateInvoiceCommand
import com.example.domain.engine.CreateJournalCommand
import com.example.domain.engine.CreatePartyCommand
import com.example.domain.engine.CreateProductionOrderCommand
import com.example.domain.engine.CreateVoucherCommand
import com.example.domain.engine.CreateWarehouseCommand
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
class ErpOperationsTest {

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

    @Test
    fun `treasury receipt payment transfer and bank reconciliation post balanced GL entries`() = runTest {
        val marDate = DateUtils.startOfMonth(currentYear, 3) + 5_000L
        val rentAccId = db.accountDao().getAccountByCode(companyId, "5201")!!.id
        val revAccId = db.accountDao().getAccountByCode(companyId, "4201")!!.id

        // 1. Receipt 5,000 SAR into Main Cashbox
        val (receipt, receiptJe) = repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId = companyId,
                branchId = branchId,
                costCenterId = costCenterId,
                voucherType = VoucherType.RECEIPT,
                voucherDate = marDate,
                treasuryAccountId = cashBoxId,
                counterAccountId = revAccId,
                currencyCode = "SAR",
                amountForeign = BigDecimal("5000.00"),
                description = "تحصيل استشارة",
                userId = adminId
            )
        )
        assertEquals(DocumentStatus.POSTED, receipt.status)
        assertEquals(0, receiptJe.entry.totalDebitBase.compareTo(BigDecimal("5000.00")))

        // 2. Transfer 2,000 SAR from Cashbox to Bank
        val (transfer, _) = repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId = companyId,
                branchId = branchId,
                voucherType = VoucherType.TRANSFER,
                voucherDate = marDate + 1_000L,
                treasuryAccountId = cashBoxId,
                targetTreasuryAccountId = bankId,
                currencyCode = "SAR",
                amountForeign = BigDecimal("2000.00"),
                description = "إيداع بنكي",
                userId = adminId
            )
        )

        // 3. Payment 750 SAR from Bank for Rent
        val (payment, _) = repo.createAndPostVoucher(
            CreateVoucherCommand(
                companyId = companyId,
                branchId = branchId,
                costCenterId = costCenterId,
                voucherType = VoucherType.PAYMENT,
                voucherDate = marDate + 2_000L,
                treasuryAccountId = bankId,
                counterAccountId = rentAccId,
                currencyCode = "SAR",
                amountForeign = BigDecimal("750.00"),
                description = "سداد إيجار",
                userId = adminId
            )
        )

        // 4. Reconcile bank transfer and payment
        val reconciledTransfer = repo.reconcileBankVoucher(transfer.id, true, adminId)
        val reconciledPay = repo.reconcileBankVoucher(payment.id, true, adminId)
        assertTrue(reconciledTransfer.isBankReconciled)
        assertTrue(reconciledPay.isBankReconciled)
        assertNotNull(reconciledPay.reconciledAt)

        // 5. Verify GL-backed Treasury balances: Cash = 5000 - 2000 = 3000; Bank = 2000 - 750 = 1250
        val statusRows = repo.generateTreasuryStatusReport(companyId)
        val cashRow = statusRows.first { it.treasury.id == cashBoxId }
        val bankRow = statusRows.first { it.treasury.id == bankId }
        assertEquals(0, cashRow.glBalanceBase.compareTo(BigDecimal("3000.00")))
        assertEquals(0, bankRow.glBalanceBase.compareTo(BigDecimal("1250.00")))
        assertEquals(2, bankRow.reconciledCount)
        assertEquals(0, bankRow.unreconciledCount)
    }

    @Test
    fun `invoices support multi unit conversion vat discounts returns and enforce credit limit`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 4) + 5_000L
        val supplier = repo.createParty(
            CreatePartyCommand(
                companyId = companyId,
                code = "SUP-01",
                nameAr = "مورد الجملة",
                partyType = PartyType.SUPPLIER,
                userId = adminId
            )
        )
        val customer = repo.createParty(
            CreatePartyCommand(
                companyId = companyId,
                code = "CUS-01",
                nameAr = "عميل تجزئة",
                partyType = PartyType.CUSTOMER,
                creditLimit = BigDecimal("1500.00"),
                paymentTermsDays = 30,
                userId = adminId
            )
        )
        // Product with baseUnit="حبة", altUnit="كرتون" (12 حبة)
        val item = repo.createItem(
            CreateInventoryItemCommand(
                companyId = companyId,
                sku = "SKU-DRINK",
                nameAr = "عصير طازج",
                itemType = ItemType.TRADING_GOOD,
                baseUnit = "حبة",
                altUnit = "كرتون",
                altUnitFactor = BigDecimal("12"),
                salePriceBase = BigDecimal("10.00"),
                standardCostBase = BigDecimal("5.00"),
                defaultTaxId = vat15Id,
                userId = adminId
            )
        )

        // Purchase 2 cartons (24 base units) @ 60 SAR per carton -> net 120 SAR, VAT 15% = 18 SAR, total = 138 SAR (base unit cost = 5.00)
        val purchaseRes = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId,
                branchId = branchId,
                invoiceType = InvoiceType.PURCHASE,
                paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date,
                partyId = supplier.id,
                warehouseId = mainWhId,
                currencyCode = "SAR",
                lines = listOf(
                    InvoiceLineInput(item.id, useAltUnit = true, quantity = BigDecimal("2"), unitPriceForeign = BigDecimal("60.00"), taxId = vat15Id)
                ),
                userId = adminId
            )
        )
        assertEquals(0, purchaseRes.invoiceWithLines.invoice.totalBase.compareTo(BigDecimal("138.00")))
        assertEquals(0, purchaseRes.invoiceWithLines.lines.first().baseQuantity.compareTo(BigDecimal("24.00")))
        val stockAfterPurchase = db.inventoryDao().getStock(mainWhId, item.id)!!
        assertEquals(0, stockAfterPurchase.quantityOnHand.compareTo(BigDecimal("24.00")))
        assertEquals(0, stockAfterPurchase.weightedAvgCostBase.compareTo(BigDecimal("5.0000")))

        // Credit Sale within limit: 1 carton (12 base units) @ 100 SAR with 10% discount => net 90, VAT 15% = 13.50, total = 103.50 (COGS = 12 * 5 = 60)
        val saleRes = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId,
                branchId = branchId,
                invoiceType = InvoiceType.SALES,
                paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 1_000L,
                partyId = customer.id,
                warehouseId = mainWhId,
                currencyCode = "SAR",
                lines = listOf(
                    InvoiceLineInput(item.id, useAltUnit = true, quantity = BigDecimal("1"), unitPriceForeign = BigDecimal("100.00"), discountPercent = BigDecimal("10"), taxId = vat15Id)
                ),
                userId = adminId
            )
        )
        assertEquals(0, saleRes.invoiceWithLines.invoice.totalBase.compareTo(BigDecimal("103.50")))
        assertEquals(0, saleRes.invoiceWithLines.invoice.totalCostBase.compareTo(BigDecimal("60.00")))

        // Sales Return of 2 base units @ 10 SAR tax 0% -> restores 2 units to warehouse & posts return GL
        val retRes = repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId,
                branchId = branchId,
                invoiceType = InvoiceType.SALES_RETURN,
                paymentMethod = PaymentMethod.CREDIT,
                invoiceDate = date + 2_000L,
                partyId = customer.id,
                warehouseId = mainWhId,
                currencyCode = "SAR",
                originalInvoiceId = saleRes.invoiceWithLines.invoice.id,
                lines = listOf(
                    InvoiceLineInput(item.id, useAltUnit = false, quantity = BigDecimal("2"), unitPriceForeign = BigDecimal("10.00"), taxId = vat0Id)
                ),
                userId = adminId
            )
        )
        assertEquals(0, db.inventoryDao().getStock(mainWhId, item.id)!!.quantityOnHand.compareTo(BigDecimal("14.00")))
        assertEquals(0, retRes.invoiceWithLines.invoice.totalCostBase.compareTo(BigDecimal("10.00")))

        // Credit limit exceeded test (creditLimit = 1500, current bal = 83.50, attempt 1450+ => fails & rolls back)
        var creditLimitErr: Throwable? = null
        try {
            repo.createAndPostInvoice(
                CreateInvoiceCommand(
                    companyId = companyId,
                    branchId = branchId,
                    invoiceType = InvoiceType.SALES,
                    paymentMethod = PaymentMethod.CREDIT,
                    invoiceDate = date + 3_000L,
                    partyId = customer.id,
                    warehouseId = mainWhId,
                    currencyCode = "SAR",
                    lines = listOf(
                        InvoiceLineInput(item.id, useAltUnit = false, quantity = BigDecimal("5"), unitPriceForeign = BigDecimal("400.00"), taxId = vat0Id)
                    ),
                    userId = adminId
                )
            )
        } catch (t: Throwable) {
            creditLimitErr = t
        }
        assertTrue(creditLimitErr is AccountingException.CreditLimitExceeded)
        assertEquals(0, db.inventoryDao().getStock(mainWhId, item.id)!!.quantityOnHand.compareTo(BigDecimal("14.00")))
    }

    @Test
    fun `weighted average costing transfer adjustment and negative stock atomic rollback work accurately`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 5) + 5_000L
        val supplier = repo.createParty(
            CreatePartyCommand(companyId = companyId, code = "SUP-WAC", nameAr = "مورد متوسط التكلفة", partyType = PartyType.SUPPLIER, userId = adminId)
        )
        val item = repo.createItem(
            CreateInventoryItemCommand(
                companyId = companyId, sku = "WAC-10", nameAr = "قطع غيار", itemType = ItemType.TRADING_GOOD,
                baseUnit = "قطعة", salePriceBase = BigDecimal("200.00"), standardCostBase = BigDecimal("100.00"),
                defaultTaxId = vat0Id, userId = adminId
            )
        )

        // Batch 1: 10 @ 100.00
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId, branchId = branchId, invoiceType = InvoiceType.PURCHASE,
                paymentMethod = PaymentMethod.CREDIT, invoiceDate = date, partyId = supplier.id,
                warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("100.00"), taxId = vat0Id)),
                userId = adminId
            )
        )
        // Batch 2: 10 @ 140.00 => Weighted Average = (1000 + 1400) / 20 = 120.00
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId, branchId = branchId, invoiceType = InvoiceType.PURCHASE,
                paymentMethod = PaymentMethod.CREDIT, invoiceDate = date + 1_000L, partyId = supplier.id,
                warehouseId = mainWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("10"), unitPriceForeign = BigDecimal("140.00"), taxId = vat0Id)),
                userId = adminId
            )
        )

        val stockAfterBatches = db.inventoryDao().getStock(mainWhId, item.id)!!
        assertEquals(0, stockAfterBatches.quantityOnHand.compareTo(BigDecimal("20.00")))
        assertEquals(0, stockAfterBatches.weightedAvgCostBase.compareTo(BigDecimal("120.0000")))
        assertEquals(0, stockAfterBatches.totalValueBase.compareTo(BigDecimal("2400.00")))

        // Transfer 5 units from WH-MAIN (110401) to WH-RAW (110402) => Value 600 transferred in GL & Subledger
        repo.transferStock(companyId, branchId, mainWhId, rawWhId, item.id, BigDecimal("5"), date + 2_000L, "نقل فرعي", adminId)
        assertEquals(0, db.inventoryDao().getStock(mainWhId, item.id)!!.quantityOnHand.compareTo(BigDecimal("15.00")))
        assertEquals(0, db.inventoryDao().getStock(rawWhId, item.id)!!.quantityOnHand.compareTo(BigDecimal("5.00")))

        // Stock Count Adjustment on WH-MAIN: physical count = 13 (shortage of 2 @ 120 = 240 variance posted to 5204)
        val adjRes = repo.postStockCountAdjustment(companyId, branchId, mainWhId, item.id, BigDecimal("13"), null, date + 3_000L, "جرد فعلي", adminId)
        assertEquals(StockMovementType.ADJUSTMENT_OUT, adjRes.movement.movementType)
        assertEquals(0, adjRes.totalCostBase.compareTo(BigDecimal("240.00")))
        assertEquals(0, db.inventoryDao().getStock(mainWhId, item.id)!!.quantityOnHand.compareTo(BigDecimal("13.00")))

        // Negative stock guard: attempt selling 20 when only 13 available (with allowNegativeStock = false)
        val entriesBefore = db.journalDao().getAllEntries().size
        val invoicesBefore = db.commercialDao().getAllInvoices().size
        var insufficientErr: Throwable? = null
        try {
            repo.createAndPostInvoice(
                CreateInvoiceCommand(
                    companyId = companyId, branchId = branchId, invoiceType = InvoiceType.SALES,
                    paymentMethod = PaymentMethod.CASH, invoiceDate = date + 4_000L, treasuryAccountId = cashBoxId,
                    warehouseId = mainWhId, currencyCode = "SAR",
                    lines = listOf(InvoiceLineInput(item.id, quantity = BigDecimal("20"), unitPriceForeign = BigDecimal("200.00"), taxId = vat0Id)),
                    userId = adminId
                )
            )
        } catch (t: Throwable) {
            insufficientErr = t
        }
        assertTrue(insufficientErr is AccountingException.InsufficientStock)
        // Strict atomic rollback verification
        assertEquals(entriesBefore, db.journalDao().getAllEntries().size)
        assertEquals(invoicesBefore, db.commercialDao().getAllInvoices().size)
        assertEquals(0, db.inventoryDao().getStock(mainWhId, item.id)!!.quantityOnHand.compareTo(BigDecimal("13.00")))
    }

    @Test
    fun `manufacturing bom material issue WIP overhead scrap and completion calculate exact unit cost`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 6) + 5_000L
        val supplier = repo.createParty(
            CreatePartyCommand(companyId = companyId, code = "SUP-MFG", nameAr = "مورد خامات", partyType = PartyType.SUPPLIER, userId = adminId)
        )
        val rawFlour = repo.createItem(
            CreateInventoryItemCommand(
                companyId = companyId, sku = "RAW-FLOUR", nameAr = "دقيق صناعي", itemType = ItemType.RAW_MATERIAL,
                baseUnit = "كجم", standardCostBase = BigDecimal("10.00"), defaultTaxId = vat0Id, userId = adminId
            )
        )
        val finishedProduct = repo.createItem(
            CreateInventoryItemCommand(
                companyId = companyId, sku = "FIN-CAKE", nameAr = "منتج مخبوز جاهز", itemType = ItemType.FINISHED_GOOD,
                baseUnit = "علبة", salePriceBase = BigDecimal("50.00"), defaultTaxId = vat15Id, userId = adminId
            )
        )

        // Stock 100 kg of raw flour @ 10.00 SAR = 1,000 SAR into WH-RAW
        repo.createAndPostInvoice(
            CreateInvoiceCommand(
                companyId = companyId, branchId = branchId, invoiceType = InvoiceType.PURCHASE,
                paymentMethod = PaymentMethod.CREDIT, invoiceDate = date, partyId = supplier.id,
                warehouseId = rawWhId, currencyCode = "SAR",
                lines = listOf(InvoiceLineInput(rawFlour.id, quantity = BigDecimal("100"), unitPriceForeign = BigDecimal("10.00"), taxId = vat0Id)),
                userId = adminId
            )
        )

        // BOM: 10 finished units require 20 kg raw + 10% scrap allowance (= 22 kg -> 220 SAR) + 80 SAR overhead
        val bom = repo.createBom(
            CreateBomCommand(
                companyId = companyId,
                code = "BOM-CK",
                finishedItemId = finishedProduct.id,
                nameAr = "وصفة المنتج التام",
                standardBatchQty = BigDecimal("10"),
                standardOverheadBase = BigDecimal("80.00"),
                lines = listOf(BomLineInput(rawFlour.id, quantityPerBatch = BigDecimal("20"), scrapAllowancePercent = BigDecimal("10"))),
                userId = adminId
            )
        )

        // Create Production Order for 10 units
        val draftOrder = repo.createProductionOrder(
            CreateProductionOrderCommand(
                companyId = companyId, branchId = branchId, costCenterId = costCenterId,
                bomId = bom.header.id, rawWarehouseId = rawWhId, finishedWarehouseId = mainWhId,
                orderDate = date + 1_000L, plannedQty = BigDecimal("10"), userId = adminId
            )
        )
        assertEquals(ProductionStatus.DRAFT, draftOrder.status)

        // Release & issue raw materials (22 kg @ 10 = 220 SAR moved from 110402 to 110403 WIP)
        val releasedOrder = repo.releaseProductionOrder(draftOrder.id, date + 2_000L, adminId)
        assertEquals(ProductionStatus.RELEASED, releasedOrder.status)
        assertEquals(0, releasedOrder.materialCostBase.compareTo(BigDecimal("220.00")))
        assertEquals(0, db.inventoryDao().getStock(rawWhId, rawFlour.id)!!.quantityOnHand.compareTo(BigDecimal("78.00")))

        // Complete order: 8 good units, 2 scrap, 100 SAR actual overhead -> total cost = 220 + 100 = 320 -> unit cost = 40.00
        val completedOrder = repo.completeProductionOrder(
            orderId = releasedOrder.id,
            actualGoodQty = BigDecimal("8"),
            scrapQty = BigDecimal("2"),
            actualOverheadBase = BigDecimal("100.00"),
            completionDate = date + 3_000L,
            userId = adminId
        )
        assertEquals(ProductionStatus.COMPLETED, completedOrder.status)
        assertEquals(0, completedOrder.totalCostBase.compareTo(BigDecimal("320.00")))
        assertEquals(0, completedOrder.unitCostBase.compareTo(BigDecimal("40.00")))

        val finStock = db.inventoryDao().getStock(mainWhId, finishedProduct.id)!!
        assertEquals(0, finStock.quantityOnHand.compareTo(BigDecimal("8.00")))
        assertEquals(0, finStock.weightedAvgCostBase.compareTo(BigDecimal("40.0000")))

        // WIP account (110403) should net to 0 after completion
        val wipAccId = db.accountDao().getAccountByCode(companyId, "110403")!!.id
        val wipStmt = repo.generateAccountStatement(companyId, wipAccId, DateUtils.startOfYear(currentYear), DateUtils.endOfYear(currentYear))
        assertEquals(0, wipStmt.closingBalanceBase.compareTo(BigDecimal.ZERO))
    }

    @Test
    fun `fixed assets straight line declining depreciation duplicate prevention and disposal gain loss`() = runTest {
        val acqDate = DateUtils.startOfMonth(currentYear, 1) + 5_000L
        val periodKey = "$currentYear-01"

        // Asset 1: Straight-line Cost 12,000, Salvage 0, Life 12 months => Monthly Dep = 1,000.00
        val asset1 = repo.registerFixedAsset(
            CreateFixedAssetCommand(
                companyId = companyId, branchId = branchId, assetCode = "FA-SL-01",
                nameAr = "حاسب آلي", categoryNameAr = "أجهزة", acquisitionDate = acqDate,
                costBase = BigDecimal("12000.00"), salvageValueBase = BigDecimal.ZERO,
                usefulLifeMonths = 12, depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
                postAcquisitionEntry = true, userId = adminId
            )
        )

        // Asset 2: Declining Balance 24% annual Cost 10,000 => Monthly Dep = 10,000 * 24 / 1200 = 200.00
        val asset2 = repo.registerFixedAsset(
            CreateFixedAssetCommand(
                companyId = companyId, branchId = branchId, assetCode = "FA-DB-02",
                nameAr = "آلة تغليف", categoryNameAr = "معدات", acquisitionDate = acqDate,
                costBase = BigDecimal("10000.00"), salvageValueBase = BigDecimal("1000.00"),
                usefulLifeMonths = 60, depreciationMethod = DepreciationMethod.DECLINING_BALANCE,
                annualDecliningRatePercent = BigDecimal("24.00"), postAcquisitionEntry = true, userId = adminId
            )
        )

        val depRun = repo.runMonthlyDepreciation(companyId, periodKey, acqDate + 10_000L, null, adminId)
        assertEquals(2, depRun.assetsDepreciatedCount)
        assertEquals(0, depRun.totalDepreciationBase.compareTo(BigDecimal("1200.00")))

        // Duplicate depreciation run targeting asset1 on same period must fail
        var dupErr: Throwable? = null
        try {
            repo.runMonthlyDepreciation(companyId, periodKey, acqDate + 12_000L, asset1.id, adminId)
        } catch (t: Throwable) {
            dupErr = t
        }
        assertTrue(dupErr is AccountingException.DuplicateDepreciationRun)

        // Dispose Asset 1 (NBV = 12,000 - 1,000 = 11,000) for 11,500 => Gain 500 credited to 4303
        val (disposed1, _) = repo.disposeFixedAsset(asset1.id, acqDate + 20_000L, BigDecimal("11500.00"), null, adminId)
        assertEquals(FixedAssetStatus.DISPOSED, disposed1.status)
        val gainAccId = db.accountDao().getAccountByCode(companyId, "4303")!!.id
        val gainBal = repo.generateAccountStatement(companyId, gainAccId, DateUtils.startOfYear(currentYear), DateUtils.endOfYear(currentYear)).closingBalanceBase
        assertEquals(0, gainBal.compareTo(BigDecimal("500.00")))

        // Dispose Asset 2 (NBV = 10,000 - 200 = 9,800) for 9,000 => Loss 800 debited to 5205
        val (disposed2, _) = repo.disposeFixedAsset(asset2.id, acqDate + 25_000L, BigDecimal("9000.00"), null, adminId)
        assertEquals(FixedAssetStatus.DISPOSED, disposed2.status)
        val lossAccId = db.accountDao().getAccountByCode(companyId, "5205")!!.id
        val lossBal = repo.generateAccountStatement(companyId, lossAccId, DateUtils.startOfYear(currentYear), DateUtils.endOfYear(currentYear)).closingBalanceBase
        assertEquals(0, lossBal.compareTo(BigDecimal("800.00")))
    }

    @Test
    fun `fx revaluation posts base currency gain and loss preserving foreign currency position`() = runTest {
        val date = DateUtils.startOfMonth(currentYear, 2) + 5_000L
        val cashAccId = db.accountDao().getAccountByCode(companyId, "110101")!!.id
        val capAccId = db.accountDao().getAccountByCode(companyId, "3101")!!.id

        // Deposit 1,000 USD @ initial 3.75 = 3,750.00 SAR
        repo.createJournalEntry(
            CreateJournalCommand(
                companyId = companyId, branchId = branchId, entryDate = date, currencyCode = "USD",
                description = "إيداع نقدي بالدولار",
                lines = listOf(
                    JournalLineInput(cashAccId, null, "USD", null, BigDecimal("1000.00"), DecimalMath.ZERO),
                    JournalLineInput(capAccId, null, "USD", null, DecimalMath.ZERO, BigDecimal("1000.00"))
                ),
                userId = adminId, postImmediately = true
            )
        )

        // Revalue USD @ 3.85 => 3,850.00 SAR (Gain +100.00 SAR to 4302)
        val gainRes = repo.postFxRevaluation(companyId, branchId, cashAccId, "USD", BigDecimal("3.850000"), date + 5_000L, adminId)
        assertTrue(gainRes.isGain)
        assertEquals(0, gainRes.differenceBase.compareTo(BigDecimal("100.00")))

        // Revalue USD @ 3.70 => 3,700.00 SAR (Loss -150.00 SAR to 5203)
        val lossRes = repo.postFxRevaluation(companyId, branchId, cashAccId, "USD", BigDecimal("3.700000"), date + 10_000L, adminId)
        assertFalse(lossRes.isGain)
        assertEquals(0, lossRes.differenceBase.abs().compareTo(BigDecimal("150.00")))

        val fxGainAccId = db.accountDao().getAccountByCode(companyId, "4302")!!.id
        val fxLossAccId = db.accountDao().getAccountByCode(companyId, "5203")!!.id
        val gainBal = repo.generateAccountStatement(companyId, fxGainAccId, DateUtils.startOfYear(currentYear), DateUtils.endOfYear(currentYear)).closingBalanceBase
        val lossBal = repo.generateAccountStatement(companyId, fxLossAccId, DateUtils.startOfYear(currentYear), DateUtils.endOfYear(currentYear)).closingBalanceBase
        assertEquals(0, gainBal.compareTo(BigDecimal("100.00")))
        assertEquals(0, lossBal.compareTo(BigDecimal("150.00")))
    }
}
