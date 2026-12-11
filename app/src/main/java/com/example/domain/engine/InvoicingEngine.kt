package com.example.domain.engine

import androidx.room.withTransaction
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CompanySettingEntity
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceLineEntity
import com.example.data.local.entity.InvoiceWithLines
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.entity.TaxEntity
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.DocumentStatus
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.InvoiceType
import com.example.data.local.enums.ItemType
import com.example.data.local.enums.PaymentMethod
import com.example.data.local.enums.Permission
import com.example.data.local.enums.StockMovementType
import java.math.BigDecimal
import java.util.concurrent.TimeUnit

data class InvoiceLineInput(
    val itemId: Long,
    val useAltUnit: Boolean = false,
    val quantity: BigDecimal,
    val unitPriceForeign: BigDecimal,
    val discountPercent: BigDecimal = DecimalMath.ZERO,
    val taxId: Long? = null
)

data class CreateInvoiceCommand(
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long? = null,
    val invoiceType: InvoiceType,
    val paymentMethod: PaymentMethod,
    val invoiceDate: Long,
    val dueDate: Long? = null,
    val partyId: Long? = null,
    val warehouseId: Long,
    val treasuryAccountId: Long? = null,
    val currencyCode: String,
    val exchangeRate: BigDecimal? = null,
    val invoiceDiscountForeign: BigDecimal = DecimalMath.ZERO,
    val originalInvoiceId: Long? = null,
    val notes: String = "",
    val lines: List<InvoiceLineInput>,
    val userId: Long
)

data class PostedInvoiceResult(
    val invoiceWithLines: InvoiceWithLines,
    val journalEntry: JournalEntryWithLines
)

class InvoicingEngine(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard,
    private val accountingEngine: AccountingEngine,
    private val inventoryEngine: InventoryEngine,
    private val treasuryEngine: TreasuryAndPartnersEngine
) {
    private val commercialDao = db.commercialDao()
    private val partyTreasuryDao = db.partyTreasuryDao()
    private val inventoryDao = db.inventoryDao()
    private val accountDao = db.accountDao()
    private val orgDao = db.organizationDao()
    private val currencyDao = db.currencyDao()
    private val securityDao = db.securityDao()

    suspend fun createTax(
        companyId: Long,
        code: String,
        nameAr: String,
        ratePercent: BigDecimal,
        userId: Long
    ): TaxEntity {
        val actor = permissionGuard.requirePermission(userId, Permission.MANAGE_COMPANY_SETUP, companyId, "Tax")
        val cleanCode = code.trim().uppercase()
        if (cleanCode.isBlank() || nameAr.isBlank() || DecimalMath.isNegative(ratePercent)) {
            throw AccountingException.ValidationError("بيانات الضريبة غير صالحة")
        }
        return db.withTransaction {
            val outAcc = accountDao.getAccountByCode(companyId, "210201")?.id
            val inAcc = accountDao.getAccountByCode(companyId, "110501")?.id
            val tax = TaxEntity(
                companyId = companyId,
                code = cleanCode,
                nameAr = nameAr.trim(),
                ratePercent = DecimalMath.scaleAmount(ratePercent),
                outputAccountId = outAcc,
                inputAccountId = inAcc
            )
            val id = commercialDao.insertTax(tax)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "Tax",
                    entityId = id.toString(),
                    summaryAr = "إضافة ضريبة: ${tax.nameAr} (${tax.ratePercent.toPlainString()}%)"
                )
            )
            tax.copy(id = id)
        }
    }

    suspend fun createAndPostInvoice(cmd: CreateInvoiceCommand): PostedInvoiceResult {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.CREATE_INVOICES_VOUCHERS,
            companyId = cmd.companyId,
            entityType = "Invoice"
        )
        if (cmd.lines.isEmpty()) {
            throw AccountingException.ValidationError("يجب إضافة صنف واحد على الأقل للفاتورة")
        }

        return db.withTransaction {
            val company = orgDao.getCompanyById(cmd.companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #${cmd.companyId}")
            val baseDecimals = currencyDao.getCurrencyByCode(company.baseCurrencyCode)?.decimalPlaces ?: 2
            val settings = inventoryDao.getCompanySetting(cmd.companyId) ?: CompanySettingEntity(companyId = cmd.companyId)
            val warehouse = inventoryDao.getWarehouseById(cmd.warehouseId)
                ?: throw AccountingException.EntityNotFound("المستودع #${cmd.warehouseId}")
            val (fy, _) = accountingEngine.resolveOpenPeriodInTransaction(cmd.companyId, cmd.invoiceDate)

            val party = cmd.partyId?.let {
                partyTreasuryDao.getPartyById(it) ?: throw AccountingException.EntityNotFound("العميل/المورد #$it")
            }
            if (cmd.paymentMethod == PaymentMethod.CREDIT && party == null) {
                throw AccountingException.ValidationError("يجب اختيار العميل أو المورد للفواتير الآجلة")
            }

            val treasury = when (cmd.paymentMethod) {
                PaymentMethod.CREDIT -> null
                PaymentMethod.CASH, PaymentMethod.BANK_TRANSFER -> {
                    val trId = cmd.treasuryAccountId
                        ?: throw AccountingException.ValidationError("يجب اختيار الصندوق أو البنك للفواتير النقدية/البنكية")
                    partyTreasuryDao.getTreasuryById(trId)
                        ?: throw AccountingException.EntityNotFound("حساب الخزينة/البنك #$trId")
                }
            }

            val rate = if (cmd.exchangeRate != null && DecimalMath.isPositive(cmd.exchangeRate)) {
                DecimalMath.scaleRate(cmd.exchangeRate)
            } else {
                accountingEngine.resolveHistoricalRate(cmd.companyId, cmd.currencyCode, company.baseCurrencyCode, cmd.invoiceDate)
            }

            val taxesById = commercialDao.getTaxesForCompany(cmd.companyId).associateBy { it.id }
            val defaultTax = taxesById.values.firstOrNull { it.isDefault }

            val docType = when (cmd.invoiceType) {
                InvoiceType.SALES -> DocumentType.SALES_INVOICE
                InvoiceType.SALES_RETURN -> DocumentType.SALES_RETURN
                InvoiceType.PURCHASE -> DocumentType.PURCHASE_INVOICE
                InvoiceType.PURCHASE_RETURN -> DocumentType.PURCHASE_RETURN
            }
            val invoiceNumber = accountingEngine.allocateNextDocNumberInTransaction(cmd.companyId, docType, fy.code)

            val hundred = BigDecimal("100")
            var grossSumF = DecimalMath.ZERO
            var lineDiscountSumF = DecimalMath.ZERO
            var netBeforeTaxSumF = DecimalMath.ZERO
            var taxSumF = DecimalMath.ZERO
            var servicePurchasesBase = DecimalMath.ZERO
            var stockPurchasesBase = DecimalMath.ZERO
            var totalCostBase = DecimalMath.ZERO

            val builtLines = ArrayList<InvoiceLineEntity>(cmd.lines.size)
            val originalLinesByItem = cmd.originalInvoiceId?.let { origId ->
                commercialDao.getInvoiceWithLines(origId)?.lines?.associateBy { it.itemId }
            }.orEmpty()

            for ((idx, rawLine) in cmd.lines.withIndex()) {
                val item = inventoryDao.getItemById(rawLine.itemId)
                    ?: throw AccountingException.EntityNotFound("الصنف #${rawLine.itemId}")
                if (!DecimalMath.isPositive(rawLine.quantity) || DecimalMath.isNegative(rawLine.unitPriceForeign)) {
                    throw AccountingException.ValidationError("الكمية والسعر في السطر #${idx + 1} غير صالحين")
                }
                val factor = if (rawLine.useAltUnit && !item.altUnit.isNullOrBlank()) {
                    item.altUnitFactor
                } else {
                    DecimalMath.scaleAmount(BigDecimal.ONE)
                }
                val unitName = if (rawLine.useAltUnit && !item.altUnit.isNullOrBlank()) item.altUnit else item.baseUnit
                val qty = DecimalMath.scaleAmount(rawLine.quantity)
                val baseQty = DecimalMath.scaleAmount(qty.multiply(factor))
                val priceF = DecimalMath.scaleAmount(rawLine.unitPriceForeign)

                val subF = DecimalMath.scaleAmount(qty.multiply(priceF))
                val discPct = rawLine.discountPercent.coerceIn(BigDecimal.ZERO, hundred)
                val discF = DecimalMath.scaleAmount(subF.multiply(discPct).divide(hundred, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING))
                val netLineF = subF.subtract(discF)

                val tax = rawLine.taxId?.let { taxesById[it] } ?: item.defaultTaxId?.let { taxesById[it] } ?: defaultTax
                val taxPct = tax?.ratePercent ?: DecimalMath.ZERO
                val lineTaxF = DecimalMath.scaleAmount(netLineF.multiply(taxPct).divide(hundred, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING))
                val lineTotalF = netLineF.add(lineTaxF)

                grossSumF = grossSumF.add(subF)
                lineDiscountSumF = lineDiscountSumF.add(discF)
                netBeforeTaxSumF = netBeforeTaxSumF.add(netLineF)
                taxSumF = taxSumF.add(lineTaxF)

                val netLineBase = DecimalMath.convertToBase(netLineF, rate, baseDecimals)

                var lineUnitCost = DecimalMath.ZERO
                var lineCost = DecimalMath.ZERO

                if (item.itemType != ItemType.SERVICE) {
                    val netUnitCostBase = netLineBase.divide(baseQty, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
                    when (cmd.invoiceType) {
                        InvoiceType.SALES -> {
                            val stockRes = inventoryEngine.applyStockMovementInTransaction(
                                companyId = cmd.companyId, branchId = cmd.branchId, warehouseId = warehouse.id,
                                itemId = item.id, movementType = StockMovementType.SALE_OUT,
                                movementDate = cmd.invoiceDate, baseQtyAbs = baseQty, inboundUnitCostBase = null,
                                referenceType = "Invoice", referenceNumber = invoiceNumber, referenceId = null,
                                journalEntryId = null, notes = "صرف مبيعات $invoiceNumber", actor = actor
                            )
                            lineUnitCost = stockRes.unitCostBase
                            lineCost = stockRes.totalCostBase
                            totalCostBase = totalCostBase.add(lineCost)
                        }
                        InvoiceType.SALES_RETURN -> {
                            val origCost = originalLinesByItem[item.id]?.unitCostBase
                            val stockRes = inventoryEngine.applyStockMovementInTransaction(
                                companyId = cmd.companyId, branchId = cmd.branchId, warehouseId = warehouse.id,
                                itemId = item.id, movementType = StockMovementType.SALES_RETURN_IN,
                                movementDate = cmd.invoiceDate, baseQtyAbs = baseQty, inboundUnitCostBase = origCost,
                                referenceType = "Invoice", referenceNumber = invoiceNumber, referenceId = null,
                                journalEntryId = null, notes = "مرتجع مبيعات وارد $invoiceNumber", actor = actor
                            )
                            lineUnitCost = stockRes.unitCostBase
                            lineCost = stockRes.totalCostBase
                            totalCostBase = totalCostBase.add(lineCost)
                        }
                        InvoiceType.PURCHASE -> {
                            val stockRes = inventoryEngine.applyStockMovementInTransaction(
                                companyId = cmd.companyId, branchId = cmd.branchId, warehouseId = warehouse.id,
                                itemId = item.id, movementType = StockMovementType.PURCHASE_IN,
                                movementDate = cmd.invoiceDate, baseQtyAbs = baseQty, inboundUnitCostBase = netUnitCostBase,
                                referenceType = "Invoice", referenceNumber = invoiceNumber, referenceId = null,
                                journalEntryId = null, notes = "توريد مشتريات $invoiceNumber", actor = actor
                            )
                            lineUnitCost = stockRes.unitCostBase
                            lineCost = stockRes.totalCostBase
                            stockPurchasesBase = stockPurchasesBase.add(netLineBase)
                        }
                        InvoiceType.PURCHASE_RETURN -> {
                            val stockRes = inventoryEngine.applyStockMovementInTransaction(
                                companyId = cmd.companyId, branchId = cmd.branchId, warehouseId = warehouse.id,
                                itemId = item.id, movementType = StockMovementType.PURCHASE_RETURN_OUT,
                                movementDate = cmd.invoiceDate, baseQtyAbs = baseQty, inboundUnitCostBase = null,
                                referenceType = "Invoice", referenceNumber = invoiceNumber, referenceId = null,
                                journalEntryId = null, notes = "مرتجع مشتريات صادر $invoiceNumber", actor = actor
                            )
                            lineUnitCost = stockRes.unitCostBase
                            lineCost = stockRes.totalCostBase
                            stockPurchasesBase = stockPurchasesBase.add(netLineBase)
                            totalCostBase = totalCostBase.add(lineCost)
                        }
                    }
                } else if (cmd.invoiceType == InvoiceType.PURCHASE || cmd.invoiceType == InvoiceType.PURCHASE_RETURN) {
                    servicePurchasesBase = servicePurchasesBase.add(netLineBase)
                }

                builtLines.add(
                    InvoiceLineEntity(
                        invoiceId = 0,
                        lineOrder = idx + 1,
                        itemId = item.id,
                        unitName = unitName,
                        unitFactor = factor,
                        quantity = qty,
                        baseQuantity = baseQty,
                        unitPriceForeign = priceF,
                        discountPercent = discPct,
                        taxId = tax?.id,
                        taxRatePercent = taxPct,
                        lineSubtotalForeign = subF,
                        lineDiscountForeign = discF,
                        lineTaxForeign = lineTaxF,
                        lineTotalForeign = lineTotalF,
                        unitCostBase = lineUnitCost,
                        lineCostBase = lineCost
                    )
                )
            }

            val invDiscF = DecimalMath.scaleAmount(cmd.invoiceDiscountForeign.coerceAtLeast(BigDecimal.ZERO)).min(netBeforeTaxSumF)
            val totalDiscountF = lineDiscountSumF.add(invDiscF)
            val finalNetF = netBeforeTaxSumF.subtract(invDiscF)
            // Proportional invoice discount adjustment on base net
            val taxBase = DecimalMath.convertToBase(taxSumF, rate, baseDecimals)
            val totalF = finalNetF.add(taxSumF)
            val totalBase = DecimalMath.convertToBase(totalF, rate, baseDecimals)
            val netBase = totalBase.subtract(taxBase)

            // Credit Limit enforcement for Credit Sales
            if (cmd.invoiceType == InvoiceType.SALES &&
                cmd.paymentMethod == PaymentMethod.CREDIT &&
                party != null &&
                settings.enforceCreditLimit &&
                DecimalMath.isPositive(party.creditLimit)
            ) {
                val currentBal = treasuryEngine.computePartyBalanceBase(cmd.companyId, party.id)
                val projected = currentBal.add(totalBase)
                if (projected > party.creditLimit) {
                    throw AccountingException.CreditLimitExceeded(party.nameAr, party.creditLimit, projected)
                }
            }

            // Determine GL accounts
            val cashOrPartyAccId = when (cmd.paymentMethod) {
                PaymentMethod.CASH, PaymentMethod.BANK_TRANSFER -> treasury!!.glAccountId
                PaymentMethod.CREDIT -> when (cmd.invoiceType) {
                    InvoiceType.SALES, InvoiceType.SALES_RETURN ->
                        party?.receivableAccountId ?: accountDao.getAccountByCode(cmd.companyId, "110301")?.id
                    InvoiceType.PURCHASE, InvoiceType.PURCHASE_RETURN ->
                        party?.payableAccountId ?: accountDao.getAccountByCode(cmd.companyId, "210101")?.id
                } ?: throw AccountingException.ValidationError("لم يتم العثور على الحساب الرقابي للطرف")
            }

            val salesRevAcc = accountDao.getAccountByCode(cmd.companyId, "4101")
                ?: throw AccountingException.EntityNotFound("حساب إيرادات المبيعات (4101)")
            val salesReturnAcc = accountDao.getAccountByCode(cmd.companyId, "4102") ?: salesRevAcc
            val vatOutAcc = defaultTax?.outputAccountId ?: accountDao.getAccountByCode(cmd.companyId, "210201")?.id
                ?: throw AccountingException.EntityNotFound("حساب ضريبة القيمة المضافة المستحقة (210201)")
            val vatInAcc = defaultTax?.inputAccountId ?: accountDao.getAccountByCode(cmd.companyId, "110501")?.id
                ?: vatOutAcc
            val serviceExpenseAcc = accountDao.getAccountByCode(cmd.companyId, "5201")?.id
                ?: accountDao.getAccountByCode(cmd.companyId, "5101")?.id
                ?: warehouse.cogsAccountId

            val glLines = ArrayList<JournalLineInput>()
            when (cmd.invoiceType) {
                InvoiceType.SALES -> {
                    glLines.add(JournalLineInput(cashOrPartyAccId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, totalBase, DecimalMath.ZERO, "فاتورة مبيعات $invoiceNumber"))
                    glLines.add(JournalLineInput(salesRevAcc.id, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, netBase, "إيراد مبيعات $invoiceNumber"))
                    if (DecimalMath.isPositive(taxBase)) {
                        glLines.add(JournalLineInput(vatOutAcc, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, taxBase, "ضريبة مبيعات $invoiceNumber"))
                    }
                    if (DecimalMath.isPositive(totalCostBase)) {
                        glLines.add(JournalLineInput(warehouse.cogsAccountId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, totalCostBase, DecimalMath.ZERO, "تكلفة بضاعة مباعة $invoiceNumber"))
                        glLines.add(JournalLineInput(warehouse.inventoryAccountId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, totalCostBase, "صرف مخزون مبيعات $invoiceNumber"))
                    }
                }
                InvoiceType.SALES_RETURN -> {
                    glLines.add(JournalLineInput(salesReturnAcc.id, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, netBase, DecimalMath.ZERO, "مرتجع مبيعات $invoiceNumber"))
                    if (DecimalMath.isPositive(taxBase)) {
                        glLines.add(JournalLineInput(vatOutAcc, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, taxBase, DecimalMath.ZERO, "عكس ضريبة مبيعات $invoiceNumber"))
                    }
                    glLines.add(JournalLineInput(cashOrPartyAccId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, totalBase, "تسوية مرتجع مبيعات $invoiceNumber"))
                    if (DecimalMath.isPositive(totalCostBase)) {
                        glLines.add(JournalLineInput(warehouse.inventoryAccountId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, totalCostBase, DecimalMath.ZERO, "إرجاع مخزون $invoiceNumber"))
                        glLines.add(JournalLineInput(warehouse.cogsAccountId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, totalCostBase, "تخفيض تكلفة مبيعات $invoiceNumber"))
                    }
                }
                InvoiceType.PURCHASE -> {
                    // Split netBase cleanly into inventory portion & service expense portion
                    val serviceNet = servicePurchasesBase.min(netBase)
                    val stockNet = netBase.subtract(serviceNet)
                    if (DecimalMath.isPositive(stockNet)) {
                        glLines.add(JournalLineInput(warehouse.inventoryAccountId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, stockNet, DecimalMath.ZERO, "مشتريات مخزنية $invoiceNumber"))
                    }
                    if (DecimalMath.isPositive(serviceNet)) {
                        glLines.add(JournalLineInput(serviceExpenseAcc, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, serviceNet, DecimalMath.ZERO, "مشتريات خدمات/مصروفات $invoiceNumber"))
                    }
                    if (DecimalMath.isPositive(taxBase)) {
                        glLines.add(JournalLineInput(vatInAcc, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, taxBase, DecimalMath.ZERO, "ضريبة مدخلات مشتريات $invoiceNumber"))
                    }
                    glLines.add(JournalLineInput(cashOrPartyAccId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, totalBase, "فاتورة مشتريات $invoiceNumber"))
                }
                InvoiceType.PURCHASE_RETURN -> {
                    val varianceAcc = accountDao.getAccountByCode(cmd.companyId, "5204")?.id ?: serviceExpenseAcc
                    glLines.add(JournalLineInput(cashOrPartyAccId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, totalBase, DecimalMath.ZERO, "مرتجع مشتريات $invoiceNumber"))
                    val stockCredit = if (DecimalMath.isPositive(totalCostBase)) totalCostBase else netBase
                    glLines.add(JournalLineInput(warehouse.inventoryAccountId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, stockCredit, "صرف مرتجع مشتريات $invoiceNumber"))
                    if (DecimalMath.isPositive(taxBase)) {
                        glLines.add(JournalLineInput(vatInAcc, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, taxBase, "عكس ضريبة مدخلات $invoiceNumber"))
                    }
                    val invDiff = netBase.subtract(stockCredit)
                    if (DecimalMath.isPositive(invDiff)) {
                        glLines.add(JournalLineInput(varianceAcc, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, invDiff, "فرق سعر مرتجع مشتريات"))
                    } else if (DecimalMath.isNegative(invDiff)) {
                        glLines.add(JournalLineInput(varianceAcc, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, invDiff.abs(), DecimalMath.ZERO, "فرق تكلفة مرتجع مشتريات"))
                    }
                }
            }

            val postedEntry = accountingEngine.createJournalEntryInTransaction(
                CreateJournalCommand(
                    companyId = cmd.companyId,
                    branchId = cmd.branchId,
                    entryDate = cmd.invoiceDate,
                    entryType = EntryType.STANDARD,
                    documentType = docType,
                    currencyCode = company.baseCurrencyCode,
                    exchangeRate = DecimalMath.ONE,
                    referenceNo = invoiceNumber,
                    description = "${cmd.invoiceType.labelAr} رقم $invoiceNumber" + (party?.let { " - ${it.nameAr}" } ?: ""),
                    lines = glLines,
                    userId = actor.id,
                    postImmediately = true
                ),
                actor
            )

            val termsDays = party?.paymentTermsDays ?: 30
            val due = cmd.dueDate ?: (cmd.invoiceDate + TimeUnit.DAYS.toMillis(termsDays.toLong()))
            val paidBase = if (cmd.paymentMethod == PaymentMethod.CREDIT) DecimalMath.ZERO else totalBase

            val invoice = InvoiceEntity(
                companyId = cmd.companyId,
                branchId = cmd.branchId,
                costCenterId = cmd.costCenterId,
                invoiceType = cmd.invoiceType,
                paymentMethod = cmd.paymentMethod,
                invoiceNumber = invoiceNumber,
                invoiceDate = cmd.invoiceDate,
                dueDate = due,
                partyId = cmd.partyId,
                warehouseId = warehouse.id,
                treasuryAccountId = treasury?.id,
                currencyCode = cmd.currencyCode,
                exchangeRate = rate,
                subtotalForeign = grossSumF,
                discountForeign = totalDiscountF,
                taxForeign = taxSumF,
                totalForeign = totalF,
                totalBase = totalBase,
                totalCostBase = totalCostBase,
                paidAmountBase = paidBase,
                status = DocumentStatus.POSTED,
                journalEntryId = postedEntry.entry.id,
                originalInvoiceId = cmd.originalInvoiceId,
                notes = cmd.notes.trim(),
                createdByUserId = actor.id
            )
            val invoiceId = commercialDao.insertInvoice(invoice)
            val savedLines = builtLines.map { it.copy(invoiceId = invoiceId) }
            commercialDao.insertInvoiceLines(savedLines)

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = cmd.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.POST,
                    entityType = "Invoice",
                    entityId = invoiceId.toString(),
                    summaryAr = "ترحيل ${cmd.invoiceType.labelAr} رقم $invoiceNumber بمبلغ ${DecimalMath.formatMoney(totalBase)} ${company.baseCurrencyCode} (${postedEntry.entry.entryNumber})"
                )
            )

            PostedInvoiceResult(
                invoiceWithLines = InvoiceWithLines(invoice.copy(id = invoiceId), savedLines),
                journalEntry = postedEntry
            )
        }
    }
}
