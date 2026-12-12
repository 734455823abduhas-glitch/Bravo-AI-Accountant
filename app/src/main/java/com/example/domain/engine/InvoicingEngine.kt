package com.example.domain.engine

import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CompanyEntity
import com.example.data.local.entity.CompanySettingEntity
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.InvoiceLineEntity
import com.example.data.local.entity.InvoiceWithLines
import com.example.data.local.entity.InventoryItemEntity
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.TaxEntity
import com.example.data.local.entity.TreasuryAccountEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.WarehouseEntity
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.DocumentStatus
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.InvoiceType
import com.example.data.local.enums.ItemType
import com.example.data.local.enums.PartyType
import com.example.data.local.enums.PaymentMethod
import com.example.data.local.enums.Permission
import com.example.data.local.enums.StockMovementType
import java.math.BigDecimal
import java.util.UUID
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
    val userId: Long,
    val idempotencyKey: String? = null,
    val allowOverdraft: Boolean = false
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

    private data class PreparedLine(
        val lineOrder: Int,
        val item: InventoryItemEntity,
        val unitName: String,
        val unitFactor: BigDecimal,
        val quantity: BigDecimal,
        val baseQuantity: BigDecimal,
        val unitPriceForeign: BigDecimal,
        val discountPercent: BigDecimal,
        val tax: TaxEntity?,
        val taxRatePercent: BigDecimal,
        val subtotalForeign: BigDecimal,
        val lineDiscountForeign: BigDecimal,
        val netBeforeInvDiscForeign: BigDecimal,
        var netAfterInvDiscForeign: BigDecimal = DecimalMath.ZERO,
        var lineTaxForeign: BigDecimal = DecimalMath.ZERO,
        var lineTotalForeign: BigDecimal = DecimalMath.ZERO,
        var lineNetBase: BigDecimal = DecimalMath.ZERO
    )

    private data class PreparedInvoiceContext(
        val company: CompanyEntity,
        val baseDecimals: Int,
        val fiscalYearCode: String,
        val docType: DocumentType,
        val warehouse: WarehouseEntity,
        val party: PartyEntity?,
        val treasury: TreasuryAccountEntity?,
        val rate: BigDecimal,
        val preparedLines: List<PreparedLine>,
        val defaultTax: TaxEntity?,
        val grossSumF: BigDecimal,
        val totalDiscountF: BigDecimal,
        val taxSumF: BigDecimal,
        val totalF: BigDecimal,
        val totalBase: BigDecimal,
        val taxBase: BigDecimal,
        val netBase: BigDecimal,
        val originalLinesByItem: Map<Long, InvoiceLineEntity>
    )

    suspend fun createTax(
        companyId: Long,
        code: String,
        nameAr: String,
        ratePercent: BigDecimal,
        userId: Long
    ): TaxEntity {
        val actor = permissionGuard.requirePermission(userId, Permission.MANAGE_COMPANY_SETUP, companyId, "Tax")
        val cleanCode = code.trim().uppercase()
        val hundred = BigDecimal("100")
        if (cleanCode.isBlank() || nameAr.isBlank() || DecimalMath.isNegative(ratePercent) || ratePercent > hundred) {
            throw AccountingException.ValidationError("بيانات الضريبة غير صالحة")
        }
        return accountingEngine.runInWriteTransaction {
            if (commercialDao.getTaxByCode(companyId, cleanCode) != null) {
                throw AccountingException.ValidationError("رمز الضريبة ($cleanCode) مسجل مسبقاً")
            }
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

    private suspend fun validateAndPrepareInvoiceInTransaction(
        cmd: CreateInvoiceCommand,
        enforceBalancesOnPost: Boolean
    ): PreparedInvoiceContext {
        if (cmd.lines.isEmpty()) {
            throw AccountingException.ValidationError("يجب إضافة صنف واحد على الأقل للفاتورة")
        }
        if (DecimalMath.isNegative(cmd.invoiceDiscountForeign)) {
            throw AccountingException.ValidationError("الخصم العام للفاتورة لا يمكن أن يكون سالباً")
        }

        val company = orgDao.getCompanyById(cmd.companyId)
            ?: throw AccountingException.EntityNotFound("الشركة #${cmd.companyId}")
        val branch = orgDao.getBranchById(cmd.branchId)
            ?: throw AccountingException.EntityNotFound("الفرع #${cmd.branchId}")
        if (branch.companyId != cmd.companyId || !branch.isActive) {
            throw AccountingException.ValidationError("الفرع المحدد لا يتبع الشركة أو موقوف")
        }
        if (cmd.costCenterId != null) {
            val cc = orgDao.getCostCenterById(cmd.costCenterId)
                ?: throw AccountingException.EntityNotFound("مركز التكلفة #${cmd.costCenterId}")
            if (cc.companyId != cmd.companyId || !cc.isActive) {
                throw AccountingException.ValidationError("مركز التكلفة لا يتبع الشركة أو موقوف")
            }
        }

        val headerCurrency = currencyDao.getCurrencyByCode(cmd.currencyCode)
            ?: throw AccountingException.EntityNotFound("العملة ${cmd.currencyCode}")
        if (!headerCurrency.isActive) {
            throw AccountingException.ValidationError("العملة (${cmd.currencyCode}) غير مفعلة")
        }
        val baseDecimals = currencyDao.getCurrencyByCode(company.baseCurrencyCode)?.decimalPlaces ?: 2
        val settings = inventoryDao.getCompanySetting(cmd.companyId) ?: CompanySettingEntity(companyId = cmd.companyId)
        val warehouse = inventoryDao.getWarehouseById(cmd.warehouseId)
            ?: throw AccountingException.EntityNotFound("المستودع #${cmd.warehouseId}")
        if (warehouse.companyId != cmd.companyId || !warehouse.isActive) {
            throw AccountingException.ValidationError("المستودع (${warehouse.code}) لا يتبع الشركة أو موقوف")
        }

        val (fy, _) = accountingEngine.resolveOpenPeriodInTransaction(cmd.companyId, cmd.invoiceDate)

        val party = cmd.partyId?.let {
            val loaded = partyTreasuryDao.getPartyById(it)
                ?: throw AccountingException.EntityNotFound("العميل/المورد #$it")
            if (loaded.companyId != cmd.companyId || !loaded.isActive) {
                throw AccountingException.ValidationError("العميل/المورد (${loaded.code}) لا يتبع الشركة أو موقوف")
            }
            val expectedPartyOk = when (cmd.invoiceType) {
                InvoiceType.SALES, InvoiceType.SALES_RETURN ->
                    loaded.partyType == PartyType.CUSTOMER || loaded.partyType == PartyType.BOTH
                InvoiceType.PURCHASE, InvoiceType.PURCHASE_RETURN ->
                    loaded.partyType == PartyType.SUPPLIER || loaded.partyType == PartyType.BOTH
            }
            if (!expectedPartyOk) {
                throw AccountingException.ValidationError("نوع الطرف (${loaded.partyType.labelAr}) لا يتوافق مع ${cmd.invoiceType.labelAr}")
            }
            loaded
        }
        if (cmd.paymentMethod == PaymentMethod.CREDIT && party == null) {
            throw AccountingException.ValidationError("يجب اختيار العميل أو المورد للفواتير الآجلة")
        }

        val treasury = when (cmd.paymentMethod) {
            PaymentMethod.CREDIT -> null
            PaymentMethod.CASH, PaymentMethod.BANK_TRANSFER -> {
                val trId = cmd.treasuryAccountId
                    ?: throw AccountingException.ValidationError("يجب اختيار الصندوق أو البنك للفواتير النقدية/البنكية")
                val tr = partyTreasuryDao.getTreasuryById(trId)
                    ?: throw AccountingException.EntityNotFound("حساب الخزينة/البنك #$trId")
                if (tr.companyId != cmd.companyId || !tr.isActive) {
                    throw AccountingException.ValidationError("حساب الخزينة/البنك (${tr.code}) لا يتبع الشركة أو موقوف")
                }
                if (tr.currencyCode != cmd.currencyCode) {
                    throw AccountingException.CurrencyMismatch(tr.code, tr.currencyCode, cmd.currencyCode)
                }
                tr
            }
        }

        val rate = when {
            cmd.currencyCode == company.baseCurrencyCode -> {
                if (cmd.exchangeRate != null && (!DecimalMath.isPositive(cmd.exchangeRate) || cmd.exchangeRate.compareTo(BigDecimal.ONE) != 0)) {
                    throw AccountingException.ValidationError("سعر الصرف للعملة الأساسية يجب أن يساوي 1")
                }
                DecimalMath.ONE
            }
            cmd.exchangeRate != null -> {
                if (!DecimalMath.isPositive(cmd.exchangeRate)) {
                    throw AccountingException.ValidationError("سعر الصرف يجب أن يكون أكبر من صفر")
                }
                DecimalMath.scaleRate(cmd.exchangeRate)
            }
            else -> accountingEngine.resolveHistoricalRate(cmd.companyId, cmd.currencyCode, company.baseCurrencyCode, cmd.invoiceDate)
        }

        val taxesById = commercialDao.getTaxesForCompany(cmd.companyId).associateBy { it.id }
        val defaultTax = taxesById.values.firstOrNull { it.isDefault && it.isActive }

        // Original invoice & cumulative return validation
        val isReturn = cmd.invoiceType == InvoiceType.SALES_RETURN || cmd.invoiceType == InvoiceType.PURCHASE_RETURN
        if (!isReturn && cmd.originalInvoiceId != null) {
            throw AccountingException.ValidationError("لا يمكن ربط فاتورة عادية بفاتورة أصلية كمرتجع")
        }

        var originalLinesByItem: Map<Long, InvoiceLineEntity> = emptyMap()
        val originalQtyByItem = HashMap<Long, BigDecimal>()
        val alreadyReturnedByItem = HashMap<Long, BigDecimal>()

        if (cmd.originalInvoiceId != null) {
            val origWithLines = commercialDao.getInvoiceWithLines(cmd.originalInvoiceId)
                ?: throw AccountingException.EntityNotFound("الفاتورة الأصلية #${cmd.originalInvoiceId}")
            val orig = origWithLines.invoice
            if (orig.companyId != cmd.companyId) {
                throw AccountingException.ValidationError("الفاتورة الأصلية لا تتبع هذه الشركة")
            }
            if (orig.status != DocumentStatus.POSTED) {
                throw AccountingException.ValidationError("الفاتورة الأصلية (${orig.invoiceNumber}) غير مرحلة")
            }
            val expectedOrigType = if (cmd.invoiceType == InvoiceType.SALES_RETURN) InvoiceType.SALES else InvoiceType.PURCHASE
            if (orig.invoiceType != expectedOrigType) {
                throw AccountingException.ValidationError("نوع الفاتورة الأصلية لا يتوافق مع ${cmd.invoiceType.labelAr}")
            }
            if (orig.partyId != null && cmd.partyId != null && orig.partyId != cmd.partyId) {
                throw AccountingException.ValidationError("العميل/المورد في فاتورة المرتجع لا يطابق الفاتورة الأصلية")
            }
            originalLinesByItem = origWithLines.lines.associateBy { it.itemId }
            for (ol in origWithLines.lines) {
                originalQtyByItem[ol.itemId] = (originalQtyByItem[ol.itemId] ?: DecimalMath.ZERO).add(ol.baseQuantity)
            }
            val priorReturns = commercialDao.getPostedReturnsForOriginal(cmd.companyId, orig.id)
            for (ret in priorReturns) {
                for (rl in ret.lines) {
                    alreadyReturnedByItem[rl.itemId] = (alreadyReturnedByItem[rl.itemId] ?: DecimalMath.ZERO).add(rl.baseQuantity)
                }
            }
        }

        val hundred = BigDecimal("100")
        val preparedLines = ArrayList<PreparedLine>(cmd.lines.size)
        val requestedReturnByItem = HashMap<Long, BigDecimal>()
        var grossSumF = DecimalMath.ZERO
        var lineDiscountSumF = DecimalMath.ZERO
        var netBeforeInvDiscSumF = DecimalMath.ZERO

        for ((idx, rawLine) in cmd.lines.withIndex()) {
            val lineNum = idx + 1
            val item = inventoryDao.getItemById(rawLine.itemId)
                ?: throw AccountingException.EntityNotFound("الصنف #${rawLine.itemId}")
            if (item.companyId != cmd.companyId || !item.isActive) {
                throw AccountingException.ValidationError("الصنف (${item.sku}) لا يتبع الشركة أو موقوف")
            }
            if (!DecimalMath.isPositive(rawLine.quantity) || DecimalMath.isNegative(rawLine.unitPriceForeign)) {
                throw AccountingException.ValidationError("الكمية والسعر في السطر #$lineNum غير صالحين")
            }
            if (DecimalMath.isNegative(rawLine.discountPercent) || rawLine.discountPercent > hundred) {
                throw AccountingException.ValidationError("نسبة الخصم في السطر #$lineNum يجب أن تكون بين 0% و 100%")
            }
            val tax = if (rawLine.taxId != null) {
                val loadedTax = taxesById[rawLine.taxId]
                    ?: throw AccountingException.EntityNotFound("الضريبة #${rawLine.taxId}")
                if (!loadedTax.isActive) {
                    throw AccountingException.ValidationError("الضريبة (${loadedTax.code}) موقوفة")
                }
                loadedTax
            } else {
                item.defaultTaxId?.let { taxesById[it] } ?: defaultTax
            }

            val altUnitName = item.altUnit?.takeIf { it.isNotBlank() }
            val useAlt = rawLine.useAltUnit && altUnitName != null
            val factor = if (useAlt) item.altUnitFactor else DecimalMath.scaleAmount(BigDecimal.ONE)
            val unitName = if (useAlt) altUnitName else item.baseUnit
            val qty = DecimalMath.scaleAmount(rawLine.quantity)
            val baseQty = DecimalMath.scaleAmount(qty.multiply(factor))
            val priceF = DecimalMath.scaleAmount(rawLine.unitPriceForeign)

            if (cmd.originalInvoiceId != null && isReturn) {
                val origQty = originalQtyByItem[item.id]
                    ?: throw AccountingException.ValidationError("الصنف (${item.nameAr}) غير موجود في الفاتورة الأصلية")
                val alreadyRet = alreadyReturnedByItem[item.id] ?: DecimalMath.ZERO
                val totalReq = (requestedReturnByItem[item.id] ?: DecimalMath.ZERO).add(baseQty)
                requestedReturnByItem[item.id] = totalReq
                val remainingReturnable = origQty.subtract(alreadyRet)
                if (totalReq > remainingReturnable) {
                    throw AccountingException.ValidationError(
                        "الكمية المرتجعة للصنف (${item.nameAr}) تتجاوز المتاح للإرجاع: المتبقي $remainingReturnable والمطلوب $totalReq"
                    )
                }
            }

            val subF = DecimalMath.scaleAmount(qty.multiply(priceF))
            val discPct = DecimalMath.scaleAmount(rawLine.discountPercent)
            val discF = DecimalMath.scaleAmount(
                subF.multiply(discPct).divide(hundred, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
            )
            val netBeforeInvDiscF = subF.subtract(discF)
            val taxPct = tax?.ratePercent ?: DecimalMath.ZERO

            grossSumF = grossSumF.add(subF)
            lineDiscountSumF = lineDiscountSumF.add(discF)
            netBeforeInvDiscSumF = netBeforeInvDiscSumF.add(netBeforeInvDiscF)

            preparedLines.add(
                PreparedLine(
                    lineOrder = lineNum,
                    item = item,
                    unitName = unitName,
                    unitFactor = factor,
                    quantity = qty,
                    baseQuantity = baseQty,
                    unitPriceForeign = priceF,
                    discountPercent = discPct,
                    tax = tax,
                    taxRatePercent = taxPct,
                    subtotalForeign = subF,
                    lineDiscountForeign = discF,
                    netBeforeInvDiscForeign = netBeforeInvDiscF
                )
            )
        }

        val invDiscF = DecimalMath.scaleAmount(cmd.invoiceDiscountForeign)
        if (invDiscF > netBeforeInvDiscSumF) {
            throw AccountingException.ValidationError("الخصم العام للفاتورة ($invDiscF) يتجاوز صافي البنود ($netBeforeInvDiscSumF)")
        }

        // Distribute invoice-level discount proportionally so line net sums and VAT match header totals exactly
        val lastPositiveLineIdx = preparedLines.indexOfLast { DecimalMath.isPositive(it.netBeforeInvDiscForeign) }
        var remainingInvDiscF = invDiscF
        var taxSumF = DecimalMath.ZERO
        var rawNetBaseSum = DecimalMath.ZERO

        for ((idx, line) in preparedLines.withIndex()) {
            val allocatedInvDiscF = when {
                !DecimalMath.isPositive(invDiscF) || !DecimalMath.isPositive(netBeforeInvDiscSumF) -> DecimalMath.ZERO
                idx == lastPositiveLineIdx -> remainingInvDiscF.coerceAtLeast(DecimalMath.ZERO).min(line.netBeforeInvDiscForeign)
                else -> DecimalMath.scaleAmount(
                    invDiscF.multiply(line.netBeforeInvDiscForeign)
                        .divide(netBeforeInvDiscSumF, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
                ).min(remainingInvDiscF).min(line.netBeforeInvDiscForeign)
            }
            remainingInvDiscF = remainingInvDiscF.subtract(allocatedInvDiscF)

            val netAfterInvDiscF = line.netBeforeInvDiscForeign.subtract(allocatedInvDiscF)
            val lineTaxF = DecimalMath.scaleAmount(
                netAfterInvDiscF.multiply(line.taxRatePercent).divide(hundred, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
            )
            val lineTotalF = netAfterInvDiscF.add(lineTaxF)
            val lineNetBase = DecimalMath.convertToBase(netAfterInvDiscF, rate, baseDecimals)

            line.netAfterInvDiscForeign = netAfterInvDiscF
            line.lineTaxForeign = lineTaxF
            line.lineTotalForeign = lineTotalF
            line.lineNetBase = lineNetBase

            taxSumF = taxSumF.add(lineTaxF)
            rawNetBaseSum = rawNetBaseSum.add(lineNetBase)
        }

        val totalDiscountF = lineDiscountSumF.add(invDiscF)
        val finalNetF = netBeforeInvDiscSumF.subtract(invDiscF)
        val taxBase = DecimalMath.convertToBase(taxSumF, rate, baseDecimals)
        val totalF = finalNetF.add(taxSumF)
        val totalBase = DecimalMath.convertToBase(totalF, rate, baseDecimals)
        if (!DecimalMath.isPositive(totalBase)) {
            throw AccountingException.ValidationError("إجمالي الفاتورة يجب أن يكون أكبر من صفر")
        }
        val netBase = totalBase.subtract(taxBase)

        // Sync cent rounding residual between sum(lineNetBase) and netBase on last positive line
        val netResidual = netBase.subtract(rawNetBaseSum)
        if (!DecimalMath.isZero(netResidual) && lastPositiveLineIdx >= 0) {
            val targetLine = preparedLines[lastPositiveLineIdx]
            val adjusted = targetLine.lineNetBase.add(netResidual)
            if (!DecimalMath.isNegative(adjusted)) {
                targetLine.lineNetBase = adjusted
            }
        }

        if (enforceBalancesOnPost &&
            cmd.invoiceType == InvoiceType.SALES &&
            cmd.paymentMethod == PaymentMethod.CREDIT &&
            party != null &&
            settings.enforceCreditLimit &&
            DecimalMath.isPositive(party.creditLimit)
        ) {
            val currentBal = treasuryEngine.computePartyReceivableBalanceBase(cmd.companyId, party.id)
            val projected = currentBal.add(totalBase)
            if (projected > party.creditLimit) {
                throw AccountingException.CreditLimitExceeded(party.nameAr, party.creditLimit, projected)
            }
        }

        val docType = when (cmd.invoiceType) {
            InvoiceType.SALES -> DocumentType.SALES_INVOICE
            InvoiceType.SALES_RETURN -> DocumentType.SALES_RETURN
            InvoiceType.PURCHASE -> DocumentType.PURCHASE_INVOICE
            InvoiceType.PURCHASE_RETURN -> DocumentType.PURCHASE_RETURN
        }

        return PreparedInvoiceContext(
            company = company,
            baseDecimals = baseDecimals,
            fiscalYearCode = fy.code,
            docType = docType,
            warehouse = warehouse,
            party = party,
            treasury = treasury,
            rate = rate,
            preparedLines = preparedLines,
            defaultTax = defaultTax,
            grossSumF = grossSumF,
            totalDiscountF = totalDiscountF,
            taxSumF = taxSumF,
            totalF = totalF,
            totalBase = totalBase,
            taxBase = taxBase,
            netBase = netBase,
            originalLinesByItem = originalLinesByItem
        )
    }

    private suspend fun executePostingInTransaction(
        ctx: PreparedInvoiceContext,
        cmd: CreateInvoiceCommand,
        invoiceNumber: String,
        actor: UserEntity
    ): Triple<List<InvoiceLineEntity>, JournalEntryWithLines, BigDecimal> {
        var servicePurchasesBase = DecimalMath.ZERO
        var totalCostBase = DecimalMath.ZERO
        val builtLines = ArrayList<InvoiceLineEntity>(ctx.preparedLines.size)
        val createdMovementIds = ArrayList<Long>()

        for (line in ctx.preparedLines) {
            var lineUnitCost = DecimalMath.ZERO
            var lineCost = DecimalMath.ZERO

            if (line.item.itemType != ItemType.SERVICE) {
                when (cmd.invoiceType) {
                    InvoiceType.SALES -> {
                        val stockRes = inventoryEngine.applyStockMovementInTransaction(
                            companyId = cmd.companyId,
                            branchId = cmd.branchId,
                            warehouseId = ctx.warehouse.id,
                            itemId = line.item.id,
                            movementType = StockMovementType.SALE_OUT,
                            movementDate = cmd.invoiceDate,
                            baseQtyAbs = line.baseQuantity,
                            inboundUnitCostBase = null,
                            referenceType = "Invoice",
                            referenceNumber = invoiceNumber,
                            referenceId = null,
                            journalEntryId = null,
                            notes = "صرف مبيعات $invoiceNumber",
                            actor = actor,
                            baseDecimalsOverride = ctx.baseDecimals
                        )
                        lineUnitCost = stockRes.unitCostBase
                        lineCost = stockRes.totalCostBase
                        totalCostBase = totalCostBase.add(lineCost)
                        createdMovementIds.add(stockRes.movement.id)
                    }
                    InvoiceType.SALES_RETURN -> {
                        val origCost = ctx.originalLinesByItem[line.item.id]?.unitCostBase
                        val stockRes = inventoryEngine.applyStockMovementInTransaction(
                            companyId = cmd.companyId,
                            branchId = cmd.branchId,
                            warehouseId = ctx.warehouse.id,
                            itemId = line.item.id,
                            movementType = StockMovementType.SALES_RETURN_IN,
                            movementDate = cmd.invoiceDate,
                            baseQtyAbs = line.baseQuantity,
                            inboundUnitCostBase = origCost,
                            referenceType = "Invoice",
                            referenceNumber = invoiceNumber,
                            referenceId = null,
                            journalEntryId = null,
                            notes = "مرتجع مبيعات وارد $invoiceNumber",
                            actor = actor,
                            baseDecimalsOverride = ctx.baseDecimals
                        )
                        lineUnitCost = stockRes.unitCostBase
                        lineCost = stockRes.totalCostBase
                        totalCostBase = totalCostBase.add(lineCost)
                        createdMovementIds.add(stockRes.movement.id)
                    }
                    InvoiceType.PURCHASE -> {
                        val stockRes = inventoryEngine.applyStockMovementInTransaction(
                            companyId = cmd.companyId,
                            branchId = cmd.branchId,
                            warehouseId = ctx.warehouse.id,
                            itemId = line.item.id,
                            movementType = StockMovementType.PURCHASE_IN,
                            movementDate = cmd.invoiceDate,
                            baseQtyAbs = line.baseQuantity,
                            inboundUnitCostBase = null,
                            referenceType = "Invoice",
                            referenceNumber = invoiceNumber,
                            referenceId = null,
                            journalEntryId = null,
                            notes = "توريد مشتريات $invoiceNumber",
                            actor = actor,
                            inboundTotalCostBaseOverride = line.lineNetBase,
                            baseDecimalsOverride = ctx.baseDecimals
                        )
                        lineUnitCost = stockRes.unitCostBase
                        lineCost = stockRes.totalCostBase
                        createdMovementIds.add(stockRes.movement.id)
                    }
                    InvoiceType.PURCHASE_RETURN -> {
                        val stockRes = inventoryEngine.applyStockMovementInTransaction(
                            companyId = cmd.companyId,
                            branchId = cmd.branchId,
                            warehouseId = ctx.warehouse.id,
                            itemId = line.item.id,
                            movementType = StockMovementType.PURCHASE_RETURN_OUT,
                            movementDate = cmd.invoiceDate,
                            baseQtyAbs = line.baseQuantity,
                            inboundUnitCostBase = null,
                            referenceType = "Invoice",
                            referenceNumber = invoiceNumber,
                            referenceId = null,
                            journalEntryId = null,
                            notes = "مرتجع مشتريات صادر $invoiceNumber",
                            actor = actor,
                            baseDecimalsOverride = ctx.baseDecimals
                        )
                        lineUnitCost = stockRes.unitCostBase
                        lineCost = stockRes.totalCostBase
                        totalCostBase = totalCostBase.add(lineCost)
                        createdMovementIds.add(stockRes.movement.id)
                    }
                }
            } else if (cmd.invoiceType == InvoiceType.PURCHASE || cmd.invoiceType == InvoiceType.PURCHASE_RETURN) {
                servicePurchasesBase = servicePurchasesBase.add(line.lineNetBase)
            }

            builtLines.add(
                InvoiceLineEntity(
                    invoiceId = 0,
                    lineOrder = line.lineOrder,
                    itemId = line.item.id,
                    unitName = line.unitName,
                    unitFactor = line.unitFactor,
                    quantity = line.quantity,
                    baseQuantity = line.baseQuantity,
                    unitPriceForeign = line.unitPriceForeign,
                    discountPercent = line.discountPercent,
                    taxId = line.tax?.id,
                    taxRatePercent = line.taxRatePercent,
                    lineSubtotalForeign = line.subtotalForeign,
                    lineDiscountForeign = line.lineDiscountForeign,
                    lineTaxForeign = line.lineTaxForeign,
                    lineTotalForeign = line.lineTotalForeign,
                    unitCostBase = lineUnitCost,
                    lineCostBase = lineCost
                )
            )
        }

        // Enforce treasury overdraft policy for cash/bank outflows after stock availability check
        val isCashOrBankOutflow = (cmd.invoiceType == InvoiceType.PURCHASE || cmd.invoiceType == InvoiceType.SALES_RETURN) &&
            (cmd.paymentMethod == PaymentMethod.CASH || cmd.paymentMethod == PaymentMethod.BANK_TRANSFER)
        if (isCashOrBankOutflow && ctx.treasury != null && !cmd.allowOverdraft) {
            val treasuryGlAcc = accountDao.getAccountById(ctx.treasury.glAccountId)
            if (treasuryGlAcc?.classification != AccountClassification.SHORT_TERM_LOAN) {
                val available = treasuryEngine.computeTreasuryGlBalanceInTransaction(cmd.companyId, ctx.treasury.glAccountId)
                if (ctx.totalBase > available) {
                    throw AccountingException.ValidationError(
                        "رصيد ${ctx.treasury.nameAr} غير كافٍ لسداد ${cmd.invoiceType.labelAr}: المتاح ${DecimalMath.formatMoney(available, ctx.baseDecimals)} والمطلوب ${DecimalMath.formatMoney(ctx.totalBase, ctx.baseDecimals)}"
                    )
                }
            }
        }

        val cashOrPartyAccId = when (cmd.paymentMethod) {
            PaymentMethod.CASH, PaymentMethod.BANK_TRANSFER -> ctx.treasury!!.glAccountId
            PaymentMethod.CREDIT -> when (cmd.invoiceType) {
                InvoiceType.SALES, InvoiceType.SALES_RETURN ->
                    ctx.party?.receivableAccountId ?: accountDao.getAccountByCode(cmd.companyId, "110301")?.id
                InvoiceType.PURCHASE, InvoiceType.PURCHASE_RETURN ->
                    ctx.party?.payableAccountId ?: accountDao.getAccountByCode(cmd.companyId, "210101")?.id
            } ?: throw AccountingException.ValidationError("لم يتم العثور على الحساب الرقابي للطرف")
        }

        val salesRevAcc = accountDao.getAccountByCode(cmd.companyId, "4101")
            ?: throw AccountingException.EntityNotFound("حساب إيرادات المبيعات (4101)")
        val salesReturnAcc = accountDao.getAccountByCode(cmd.companyId, "4102") ?: salesRevAcc
        val vatOutAcc = ctx.defaultTax?.outputAccountId ?: accountDao.getAccountByCode(cmd.companyId, "210201")?.id
            ?: throw AccountingException.EntityNotFound("حساب ضريبة القيمة المضافة المستحقة (210201)")
        val vatInAcc = ctx.defaultTax?.inputAccountId ?: accountDao.getAccountByCode(cmd.companyId, "110501")?.id
            ?: vatOutAcc
        val serviceExpenseAcc = accountDao.getAccountByCode(cmd.companyId, "5201")?.id
            ?: accountDao.getAccountByCode(cmd.companyId, "5101")?.id
            ?: ctx.warehouse.cogsAccountId

        val glLines = ArrayList<JournalLineInput>()
        when (cmd.invoiceType) {
            InvoiceType.SALES -> {
                glLines.add(JournalLineInput(cashOrPartyAccId, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, ctx.totalBase, DecimalMath.ZERO, "فاتورة مبيعات $invoiceNumber"))
                glLines.add(JournalLineInput(salesRevAcc.id, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, ctx.netBase, "إيراد مبيعات $invoiceNumber"))
                if (DecimalMath.isPositive(ctx.taxBase)) {
                    glLines.add(JournalLineInput(vatOutAcc, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, ctx.taxBase, "ضريبة مبيعات $invoiceNumber"))
                }
                if (DecimalMath.isPositive(totalCostBase)) {
                    glLines.add(JournalLineInput(ctx.warehouse.cogsAccountId, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, totalCostBase, DecimalMath.ZERO, "تكلفة بضاعة مباعة $invoiceNumber"))
                    glLines.add(JournalLineInput(ctx.warehouse.inventoryAccountId, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, totalCostBase, "صرف مخزون مبيعات $invoiceNumber"))
                }
            }
            InvoiceType.SALES_RETURN -> {
                glLines.add(JournalLineInput(salesReturnAcc.id, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, ctx.netBase, DecimalMath.ZERO, "مرتجع مبيعات $invoiceNumber"))
                if (DecimalMath.isPositive(ctx.taxBase)) {
                    glLines.add(JournalLineInput(vatOutAcc, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, ctx.taxBase, DecimalMath.ZERO, "عكس ضريبة مبيعات $invoiceNumber"))
                }
                glLines.add(JournalLineInput(cashOrPartyAccId, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, ctx.totalBase, "تسوية مرتجع مبيعات $invoiceNumber"))
                if (DecimalMath.isPositive(totalCostBase)) {
                    glLines.add(JournalLineInput(ctx.warehouse.inventoryAccountId, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, totalCostBase, DecimalMath.ZERO, "إرجاع مخزون $invoiceNumber"))
                    glLines.add(JournalLineInput(ctx.warehouse.cogsAccountId, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, totalCostBase, "تخفيض تكلفة مبيعات $invoiceNumber"))
                }
            }
            InvoiceType.PURCHASE -> {
                val serviceNet = servicePurchasesBase.min(ctx.netBase)
                val stockNet = ctx.netBase.subtract(serviceNet)
                if (DecimalMath.isPositive(stockNet)) {
                    glLines.add(JournalLineInput(ctx.warehouse.inventoryAccountId, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, stockNet, DecimalMath.ZERO, "مشتريات مخزنية $invoiceNumber"))
                }
                if (DecimalMath.isPositive(serviceNet)) {
                    glLines.add(JournalLineInput(serviceExpenseAcc, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, serviceNet, DecimalMath.ZERO, "مشتريات خدمات/مصروفات $invoiceNumber"))
                }
                if (DecimalMath.isPositive(ctx.taxBase)) {
                    glLines.add(JournalLineInput(vatInAcc, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, ctx.taxBase, DecimalMath.ZERO, "ضريبة مدخلات مشتريات $invoiceNumber"))
                }
                glLines.add(JournalLineInput(cashOrPartyAccId, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, ctx.totalBase, "فاتورة مشتريات $invoiceNumber"))
            }
            InvoiceType.PURCHASE_RETURN -> {
                val varianceAcc = accountDao.getAccountByCode(cmd.companyId, "5204")?.id ?: serviceExpenseAcc
                glLines.add(JournalLineInput(cashOrPartyAccId, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, ctx.totalBase, DecimalMath.ZERO, "مرتجع مشتريات $invoiceNumber"))
                val serviceNet = servicePurchasesBase.min(ctx.netBase)
                val stockReturnNet = ctx.netBase.subtract(serviceNet)
                if (DecimalMath.isPositive(totalCostBase)) {
                    glLines.add(JournalLineInput(ctx.warehouse.inventoryAccountId, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, totalCostBase, "صرف مرتجع مشتريات $invoiceNumber"))
                }
                if (DecimalMath.isPositive(serviceNet)) {
                    glLines.add(JournalLineInput(serviceExpenseAcc, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, serviceNet, "عكس مصروف خدمات $invoiceNumber"))
                }
                if (DecimalMath.isPositive(ctx.taxBase)) {
                    glLines.add(JournalLineInput(vatInAcc, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, ctx.taxBase, "عكس ضريبة مدخلات $invoiceNumber"))
                }
                val invDiff = stockReturnNet.subtract(totalCostBase)
                if (DecimalMath.isPositive(invDiff)) {
                    glLines.add(JournalLineInput(varianceAcc, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, invDiff, "فرق سعر مرتجع مشتريات"))
                } else if (DecimalMath.isNegative(invDiff)) {
                    glLines.add(JournalLineInput(varianceAcc, cmd.costCenterId, ctx.company.baseCurrencyCode, DecimalMath.ONE, invDiff.abs(), DecimalMath.ZERO, "فرق تكلفة مرتجع مشتريات"))
                }
            }
        }

        val postedEntry = accountingEngine.createJournalEntryInTransaction(
            CreateJournalCommand(
                companyId = cmd.companyId,
                branchId = cmd.branchId,
                entryDate = cmd.invoiceDate,
                entryType = EntryType.STANDARD,
                documentType = ctx.docType,
                currencyCode = ctx.company.baseCurrencyCode,
                exchangeRate = DecimalMath.ONE,
                referenceNo = invoiceNumber,
                description = "${cmd.invoiceType.labelAr} رقم $invoiceNumber" + (ctx.party?.let { " - ${it.nameAr}" } ?: ""),
                lines = glLines,
                userId = actor.id,
                postImmediately = true
            ),
            actor
        )

        for (movId in createdMovementIds) {
            inventoryDao.updateMovementJournalEntryId(movId, postedEntry.entry.id)
        }

        return Triple(builtLines, postedEntry, totalCostBase)
    }

    suspend fun saveDraftInvoice(cmd: CreateInvoiceCommand): InvoiceWithLines {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.CREATE_INVOICES_VOUCHERS,
            companyId = cmd.companyId,
            entityType = "Invoice"
        )
        return accountingEngine.runInWriteTransaction {
            val cleanKey = cmd.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanKey != null && commercialDao.getInvoiceBySyncUuid(cmd.companyId, cleanKey) != null) {
                throw AccountingException.ValidationError("توجد فاتورة مسجلة مسبقاً بنفس معرف التكرار ($cleanKey)")
            }
            val ctx = validateAndPrepareInvoiceInTransaction(cmd, enforceBalancesOnPost = false)
            val draftNumber = "DRAFT-${ctx.docType.prefix}-${UUID.randomUUID().toString().take(8).uppercase()}"
            val termsDays = ctx.party?.paymentTermsDays ?: 30
            val due = cmd.dueDate ?: (cmd.invoiceDate + TimeUnit.DAYS.toMillis(termsDays.toLong()))

            val invoice = InvoiceEntity(
                companyId = cmd.companyId,
                branchId = cmd.branchId,
                costCenterId = cmd.costCenterId,
                invoiceType = cmd.invoiceType,
                paymentMethod = cmd.paymentMethod,
                invoiceNumber = draftNumber,
                invoiceDate = cmd.invoiceDate,
                dueDate = due,
                partyId = cmd.partyId,
                warehouseId = ctx.warehouse.id,
                treasuryAccountId = ctx.treasury?.id,
                currencyCode = cmd.currencyCode,
                exchangeRate = ctx.rate,
                subtotalForeign = ctx.grossSumF,
                discountForeign = ctx.totalDiscountF,
                taxForeign = ctx.taxSumF,
                totalForeign = ctx.totalF,
                totalBase = ctx.totalBase,
                totalCostBase = DecimalMath.ZERO,
                paidAmountBase = DecimalMath.ZERO,
                status = DocumentStatus.DRAFT,
                journalEntryId = null,
                originalInvoiceId = cmd.originalInvoiceId,
                notes = cmd.notes.trim(),
                createdByUserId = actor.id,
                syncUuid = cleanKey ?: UUID.randomUUID().toString()
            )
            val invoiceId = commercialDao.insertInvoice(invoice)
            val draftLines = ctx.preparedLines.map { line ->
                InvoiceLineEntity(
                    invoiceId = invoiceId,
                    lineOrder = line.lineOrder,
                    itemId = line.item.id,
                    unitName = line.unitName,
                    unitFactor = line.unitFactor,
                    quantity = line.quantity,
                    baseQuantity = line.baseQuantity,
                    unitPriceForeign = line.unitPriceForeign,
                    discountPercent = line.discountPercent,
                    taxId = line.tax?.id,
                    taxRatePercent = line.taxRatePercent,
                    lineSubtotalForeign = line.subtotalForeign,
                    lineDiscountForeign = line.lineDiscountForeign,
                    lineTaxForeign = line.lineTaxForeign,
                    lineTotalForeign = line.lineTotalForeign,
                    unitCostBase = DecimalMath.ZERO,
                    lineCostBase = DecimalMath.ZERO
                )
            }
            commercialDao.insertInvoiceLines(draftLines)

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = cmd.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "Invoice",
                    entityId = invoiceId.toString(),
                    summaryAr = "حفظ مسودة ${cmd.invoiceType.labelAr} رقم $draftNumber"
                )
            )
            InvoiceWithLines(invoice.copy(id = invoiceId), draftLines)
        }
    }

    suspend fun postDraftInvoice(
        invoiceId: Long,
        userId: Long,
        allowOverdraft: Boolean = false
    ): PostedInvoiceResult {
        val pre = commercialDao.getInvoiceWithLines(invoiceId)
            ?: throw AccountingException.EntityNotFound("الفاتورة #$invoiceId")
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.CREATE_INVOICES_VOUCHERS,
            companyId = pre.invoice.companyId,
            entityType = "Invoice",
            entityId = invoiceId.toString()
        )
        return accountingEngine.runInWriteTransaction {
            val loaded = commercialDao.getInvoiceWithLines(invoiceId)
                ?: throw AccountingException.EntityNotFound("الفاتورة #$invoiceId")
            val inv = loaded.invoice
            if (inv.status != DocumentStatus.DRAFT || inv.journalEntryId != null) {
                throw AccountingException.DocumentAlreadyPosted(inv.invoiceNumber)
            }
            val lineInputs = loaded.lines.sortedBy { it.lineOrder }.map { l ->
                val item = inventoryDao.getItemById(l.itemId)
                val useAlt = item != null && !item.altUnit.isNullOrBlank() && l.unitName == item.altUnit
                InvoiceLineInput(
                    itemId = l.itemId,
                    useAltUnit = useAlt,
                    quantity = l.quantity,
                    unitPriceForeign = l.unitPriceForeign,
                    discountPercent = l.discountPercent,
                    taxId = l.taxId
                )
            }
            val lineDiscSum = DecimalMath.sum(loaded.lines.map { it.lineDiscountForeign })
            val headerDiscountF = inv.discountForeign.subtract(lineDiscSum).coerceAtLeast(DecimalMath.ZERO)
            val cmd = CreateInvoiceCommand(
                companyId = inv.companyId,
                branchId = inv.branchId,
                costCenterId = inv.costCenterId,
                invoiceType = inv.invoiceType,
                paymentMethod = inv.paymentMethod,
                invoiceDate = inv.invoiceDate,
                dueDate = inv.dueDate,
                partyId = inv.partyId,
                warehouseId = inv.warehouseId,
                treasuryAccountId = inv.treasuryAccountId,
                currencyCode = inv.currencyCode,
                exchangeRate = inv.exchangeRate,
                invoiceDiscountForeign = headerDiscountF,
                originalInvoiceId = inv.originalInvoiceId,
                notes = inv.notes,
                lines = lineInputs,
                userId = actor.id,
                allowOverdraft = allowOverdraft
            )

            val ctx = validateAndPrepareInvoiceInTransaction(cmd, enforceBalancesOnPost = true)
            val invoiceNumber = accountingEngine.allocateNextDocNumberInTransaction(inv.companyId, ctx.docType, ctx.fiscalYearCode)
            val (builtLines, postedEntry, totalCostBase) = executePostingInTransaction(ctx, cmd, invoiceNumber, actor)
            val paidBase = if (inv.paymentMethod == PaymentMethod.CREDIT) DecimalMath.ZERO else ctx.totalBase
            val now = System.currentTimeMillis()

            val updatedRows = commercialDao.markInvoicePostedIfDraft(
                invoiceId = inv.id,
                invoiceNumber = invoiceNumber,
                journalEntryId = postedEntry.entry.id,
                totalCostBase = totalCostBase,
                paidAmountBase = paidBase,
                updatedAt = now
            )
            if (updatedRows != 1) {
                throw AccountingException.DocumentAlreadyPosted(inv.invoiceNumber)
            }

            val savedLines = builtLines.map { it.copy(invoiceId = inv.id) }
            commercialDao.deleteInvoiceLinesForInvoice(inv.id)
            commercialDao.insertInvoiceLines(savedLines)

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = inv.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.POST,
                    entityType = "Invoice",
                    entityId = inv.id.toString(),
                    summaryAr = "ترحيل مسودة ${inv.invoiceType.labelAr} برقم $invoiceNumber (${postedEntry.entry.entryNumber})"
                )
            )
            val postedInvoice = inv.copy(
                invoiceNumber = invoiceNumber,
                totalCostBase = totalCostBase,
                paidAmountBase = paidBase,
                status = DocumentStatus.POSTED,
                journalEntryId = postedEntry.entry.id,
                updatedAt = now
            )
            PostedInvoiceResult(
                invoiceWithLines = InvoiceWithLines(postedInvoice, savedLines),
                journalEntry = postedEntry
            )
        }
    }

    suspend fun deleteDraftInvoice(invoiceId: Long, userId: Long) {
        val pre = commercialDao.getInvoiceById(invoiceId)
            ?: throw AccountingException.EntityNotFound("الفاتورة #$invoiceId")
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.CREATE_INVOICES_VOUCHERS,
            companyId = pre.companyId,
            entityType = "Invoice",
            entityId = invoiceId.toString()
        )
        accountingEngine.runInWriteTransaction {
            val inv = commercialDao.getInvoiceById(invoiceId)
                ?: throw AccountingException.EntityNotFound("الفاتورة #$invoiceId")
            if (inv.status != DocumentStatus.DRAFT || inv.journalEntryId != null) {
                throw AccountingException.DocumentAlreadyPosted(inv.invoiceNumber)
            }
            commercialDao.deleteInvoiceLinesForInvoice(invoiceId)
            val deleted = commercialDao.deleteInvoiceIfDraft(invoiceId)
            if (deleted != 1) {
                throw AccountingException.DocumentAlreadyPosted(inv.invoiceNumber)
            }
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = inv.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.DELETE,
                    entityType = "Invoice",
                    entityId = invoiceId.toString(),
                    summaryAr = "حذف مسودة فاتورة رقم ${inv.invoiceNumber}"
                )
            )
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

        return accountingEngine.runInWriteTransaction {
            val cleanKey = cmd.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanKey != null) {
                val existing = commercialDao.getInvoiceBySyncUuid(cmd.companyId, cleanKey)
                if (existing != null) {
                    throw AccountingException.DocumentAlreadyPosted(existing.invoiceNumber)
                }
            }

            val ctx = validateAndPrepareInvoiceInTransaction(cmd, enforceBalancesOnPost = true)
            val invoiceNumber = accountingEngine.allocateNextDocNumberInTransaction(cmd.companyId, ctx.docType, ctx.fiscalYearCode)
            val (builtLines, postedEntry, totalCostBase) = executePostingInTransaction(ctx, cmd, invoiceNumber, actor)

            val termsDays = ctx.party?.paymentTermsDays ?: 30
            val due = cmd.dueDate ?: (cmd.invoiceDate + TimeUnit.DAYS.toMillis(termsDays.toLong()))
            val paidBase = if (cmd.paymentMethod == PaymentMethod.CREDIT) DecimalMath.ZERO else ctx.totalBase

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
                warehouseId = ctx.warehouse.id,
                treasuryAccountId = ctx.treasury?.id,
                currencyCode = cmd.currencyCode,
                exchangeRate = ctx.rate,
                subtotalForeign = ctx.grossSumF,
                discountForeign = ctx.totalDiscountF,
                taxForeign = ctx.taxSumF,
                totalForeign = ctx.totalF,
                totalBase = ctx.totalBase,
                totalCostBase = totalCostBase,
                paidAmountBase = paidBase,
                status = DocumentStatus.POSTED,
                journalEntryId = postedEntry.entry.id,
                originalInvoiceId = cmd.originalInvoiceId,
                notes = cmd.notes.trim(),
                createdByUserId = actor.id,
                syncUuid = cleanKey ?: UUID.randomUUID().toString()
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
                    summaryAr = "ترحيل ${cmd.invoiceType.labelAr} رقم $invoiceNumber بمبلغ ${DecimalMath.formatMoney(ctx.totalBase)} ${ctx.company.baseCurrencyCode} (${postedEntry.entry.entryNumber})"
                )
            )

            PostedInvoiceResult(
                invoiceWithLines = InvoiceWithLines(invoice.copy(id = invoiceId), savedLines),
                journalEntry = postedEntry
            )
        }
    }
}
