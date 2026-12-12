package com.example.domain.engine

import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CompanySettingEntity
import com.example.data.local.entity.InventoryItemEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.WarehouseEntity
import com.example.data.local.entity.WarehouseStockEntity
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.ItemType
import com.example.data.local.enums.Permission
import com.example.data.local.enums.StockMovementType
import java.math.BigDecimal

data class CreateWarehouseCommand(
    val companyId: Long,
    val branchId: Long,
    val code: String,
    val nameAr: String,
    val inventoryAccountId: Long,
    val cogsAccountId: Long,
    val isDefault: Boolean = false,
    val userId: Long
)

data class CreateInventoryItemCommand(
    val companyId: Long,
    val sku: String,
    val nameAr: String,
    val nameEn: String = "",
    val itemType: ItemType,
    val baseUnit: String,
    val altUnit: String? = null,
    val altUnitFactor: BigDecimal = BigDecimal.ONE,
    val salePriceBase: BigDecimal = DecimalMath.ZERO,
    val standardCostBase: BigDecimal = DecimalMath.ZERO,
    val reorderLevel: BigDecimal = DecimalMath.ZERO,
    val defaultTaxId: Long? = null,
    val userId: Long
)

data class StockMovementResult(
    val movement: StockMovementEntity,
    val unitCostBase: BigDecimal,
    val totalCostBase: BigDecimal,
    val balanceAfterQty: BigDecimal
)

class InventoryEngine(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard,
    private val accountingEngine: AccountingEngine
) {
    private val inventoryDao = db.inventoryDao()
    private val accountDao = db.accountDao()
    private val orgDao = db.organizationDao()
    private val currencyDao = db.currencyDao()
    private val commercialDao = db.commercialDao()
    private val securityDao = db.securityDao()

    suspend fun updateCompanySettings(
        companyId: Long,
        allowNegativeStock: Boolean,
        enforceCreditLimit: Boolean,
        defaultVatPercent: BigDecimal,
        aiCloudEndpointHint: String,
        aiCloudEnabled: Boolean,
        userId: Long
    ): CompanySettingEntity {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_COMPANY_SETUP,
            companyId = companyId,
            entityType = "CompanySetting"
        )
        if (DecimalMath.isNegative(defaultVatPercent)) {
            throw AccountingException.ValidationError("نسبة الضريبة الافتراضية لا يمكن أن تكون سالبة")
        }
        val updated = CompanySettingEntity(
            companyId = companyId,
            allowNegativeStock = allowNegativeStock,
            enforceCreditLimit = enforceCreditLimit,
            defaultVatPercent = DecimalMath.scaleAmount(defaultVatPercent),
            aiCloudEndpointHint = aiCloudEndpointHint.trim(),
            aiCloudEnabled = aiCloudEnabled,
            updatedAt = System.currentTimeMillis()
        )
        return accountingEngine.runInWriteTransaction {
            inventoryDao.upsertCompanySetting(updated)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.UPDATE,
                    entityType = "CompanySetting",
                    entityId = companyId.toString(),
                    summaryAr = "تحديث إعدادات الشركة: منع الصرف السالب=${!allowNegativeStock}, ضريبة افتراضية=${defaultVatPercent.toPlainString()}%"
                )
            )
            updated
        }
    }

    suspend fun createWarehouse(cmd: CreateWarehouseCommand): WarehouseEntity {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.MANAGE_PARTIES_INVENTORY,
            companyId = cmd.companyId,
            entityType = "Warehouse"
        )
        val cleanCode = cmd.code.trim().uppercase()
        if (cleanCode.isBlank() || cmd.nameAr.isBlank()) {
            throw AccountingException.ValidationError("رمز المستودع واسمه مطلوبان")
        }
        return accountingEngine.runInWriteTransaction {
            val branch = orgDao.getBranchById(cmd.branchId)
                ?: throw AccountingException.EntityNotFound("الفرع #${cmd.branchId}")
            if (branch.companyId != cmd.companyId || !branch.isActive) {
                throw AccountingException.ValidationError("الفرع المحدد لا يتبع الشركة أو موقوف")
            }
            if (inventoryDao.getWarehouseByCode(cmd.companyId, cleanCode) != null) {
                throw AccountingException.ValidationError("رمز المستودع ($cleanCode) مسجل مسبقاً")
            }
            val invAcc = accountDao.getAccountById(cmd.inventoryAccountId)
                ?: throw AccountingException.EntityNotFound("حساب المخزون #${cmd.inventoryAccountId}")
            val cogsAcc = accountDao.getAccountById(cmd.cogsAccountId)
                ?: throw AccountingException.EntityNotFound("حساب التكلفة #${cmd.cogsAccountId}")
            if (invAcc.companyId != cmd.companyId || cogsAcc.companyId != cmd.companyId) {
                throw AccountingException.ValidationError("حسابات المستودع يجب أن تتبع نفس الشركة")
            }
            if (!invAcc.isActive) throw AccountingException.InactiveAccount(invAcc.code)
            if (!cogsAcc.isActive) throw AccountingException.InactiveAccount(cogsAcc.code)
            if (!invAcc.isPostable || !cogsAcc.isPostable) {
                throw AccountingException.ValidationError("حسابات المستودع يجب أن تكون حسابات حركة قابلة للترحيل")
            }
            val wh = WarehouseEntity(
                companyId = cmd.companyId,
                branchId = cmd.branchId,
                code = cleanCode,
                nameAr = cmd.nameAr.trim(),
                inventoryAccountId = cmd.inventoryAccountId,
                cogsAccountId = cmd.cogsAccountId,
                isDefault = cmd.isDefault
            )
            val id = inventoryDao.insertWarehouse(wh)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = cmd.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "Warehouse",
                    entityId = id.toString(),
                    summaryAr = "إضافة مستودع جديد: ${wh.nameAr} (${wh.code})"
                )
            )
            wh.copy(id = id)
        }
    }

    suspend fun createItem(cmd: CreateInventoryItemCommand): InventoryItemEntity {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.MANAGE_PARTIES_INVENTORY,
            companyId = cmd.companyId,
            entityType = "InventoryItem"
        )
        val cleanSku = cmd.sku.trim().uppercase()
        if (cleanSku.isBlank() || cmd.nameAr.isBlank() || cmd.baseUnit.isBlank()) {
            throw AccountingException.ValidationError("رمز الصنف والاسم والوحدة الأساسية مطلوبة")
        }
        if (!DecimalMath.isPositive(cmd.altUnitFactor)) {
            throw AccountingException.ValidationError("معامل تحويل الوحدة البديلة يجب أن يكون أكبر من صفر")
        }
        if (DecimalMath.isNegative(cmd.salePriceBase) ||
            DecimalMath.isNegative(cmd.standardCostBase) ||
            DecimalMath.isNegative(cmd.reorderLevel)
        ) {
            throw AccountingException.ValidationError("أسعار وحدود إعادة الطلب للصنف لا يمكن أن تكون سالبة")
        }
        return accountingEngine.runInWriteTransaction {
            if (inventoryDao.getItemBySku(cmd.companyId, cleanSku) != null) {
                throw AccountingException.ValidationError("رمز الصنف ($cleanSku) مسجل مسبقاً")
            }
            if (cmd.defaultTaxId != null) {
                val tax = commercialDao.getTaxById(cmd.defaultTaxId)
                    ?: throw AccountingException.EntityNotFound("الضريبة #${cmd.defaultTaxId}")
                if (tax.companyId != cmd.companyId || !tax.isActive) {
                    throw AccountingException.ValidationError("الضريبة المحددة لا تتبع الشركة أو موقوفة")
                }
            }
            val entity = InventoryItemEntity(
                companyId = cmd.companyId,
                sku = cleanSku,
                nameAr = cmd.nameAr.trim(),
                nameEn = cmd.nameEn.trim().ifBlank { cmd.nameAr.trim() },
                itemType = cmd.itemType,
                baseUnit = cmd.baseUnit.trim(),
                altUnit = cmd.altUnit?.trim()?.takeIf { it.isNotEmpty() },
                altUnitFactor = DecimalMath.scaleAmount(cmd.altUnitFactor),
                salePriceBase = DecimalMath.scaleAmount(cmd.salePriceBase),
                standardCostBase = DecimalMath.scaleAmount(cmd.standardCostBase),
                reorderLevel = DecimalMath.scaleAmount(cmd.reorderLevel),
                defaultTaxId = cmd.defaultTaxId
            )
            val id = inventoryDao.insertItem(entity)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = cmd.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "InventoryItem",
                    entityId = id.toString(),
                    summaryAr = "إضافة صنف (${cmd.itemType.labelAr}): ${entity.nameAr} [${entity.sku}]"
                )
            )
            entity.copy(id = id)
        }
    }

    /**
     * Weighted Average Costing atomic stock engine. Must run inside accountingEngine.runInWriteTransaction.
     */
    internal suspend fun applyStockMovementInTransaction(
        companyId: Long,
        branchId: Long,
        warehouseId: Long,
        itemId: Long,
        movementType: StockMovementType,
        movementDate: Long,
        baseQtyAbs: BigDecimal,
        inboundUnitCostBase: BigDecimal?,
        referenceType: String,
        referenceNumber: String,
        referenceId: Long?,
        journalEntryId: Long?,
        notes: String,
        actor: UserEntity,
        inboundTotalCostBaseOverride: BigDecimal? = null,
        baseDecimalsOverride: Int? = null
    ): StockMovementResult {
        val qtyAbs = DecimalMath.scaleAmount(baseQtyAbs)
        if (!DecimalMath.isPositive(qtyAbs)) {
            throw AccountingException.ValidationError("الكمية المخزنية يجب أن تكون أكبر من صفر")
        }
        val item = inventoryDao.getItemById(itemId)
            ?: throw AccountingException.EntityNotFound("الصنف #$itemId")
        if (item.companyId != companyId || !item.isActive) {
            throw AccountingException.ValidationError("الصنف (${item.sku}) لا يتبع الشركة أو موقوف")
        }
        if (item.itemType == ItemType.SERVICE) {
            throw AccountingException.ValidationError("الأصناف الخدمية (${item.nameAr}) لا تقبل حركات مخزنية")
        }
        val warehouse = inventoryDao.getWarehouseById(warehouseId)
            ?: throw AccountingException.EntityNotFound("المستودع #$warehouseId")
        if (warehouse.companyId != companyId || !warehouse.isActive) {
            throw AccountingException.ValidationError("المستودع (${warehouse.code}) لا يتبع الشركة أو موقوف")
        }
        if (inboundUnitCostBase != null && DecimalMath.isNegative(inboundUnitCostBase)) {
            throw AccountingException.ValidationError("تكلفة الوحدة الواردة لا يمكن أن تكون سالبة")
        }
        if (inboundTotalCostBaseOverride != null && DecimalMath.isNegative(inboundTotalCostBaseOverride)) {
            throw AccountingException.ValidationError("إجمالي تكلفة الصنف الوارد لا يمكن أن يكون سالباً")
        }

        val baseDecimals = baseDecimalsOverride
            ?: orgDao.getCompanyById(companyId)?.let { currencyDao.getCurrencyByCode(it.baseCurrencyCode)?.decimalPlaces }
            ?: 2
        val settings = inventoryDao.getCompanySetting(companyId) ?: CompanySettingEntity(companyId = companyId)

        val currentStock = inventoryDao.getStock(warehouseId, itemId)
            ?: WarehouseStockEntity(
                companyId = companyId,
                warehouseId = warehouseId,
                itemId = itemId
            )

        val oldQty = currentStock.quantityOnHand
        val oldAvg = if (DecimalMath.isPositive(currentStock.weightedAvgCostBase)) {
            currentStock.weightedAvgCostBase
        } else {
            item.standardCostBase
        }
        val oldVal = currentStock.totalValueBase

        val isIn = movementType.isInbound
        val qtyDelta = if (isIn) qtyAbs else qtyAbs.negate()
        val newQty = DecimalMath.scaleAmount(oldQty.add(qtyDelta))

        if (!isIn && !settings.allowNegativeStock && DecimalMath.isNegative(newQty)) {
            throw AccountingException.InsufficientStock(
                itemName = item.nameAr,
                warehouseName = warehouse.nameAr,
                available = oldQty,
                requested = qtyAbs
            )
        }

        val effectiveUnitCost: BigDecimal
        val totalCost: BigDecimal
        val newAvgCost: BigDecimal
        val newTotalVal: BigDecimal

        if (isIn) {
            if (inboundTotalCostBaseOverride != null) {
                totalCost = inboundTotalCostBaseOverride
                    .setScale(baseDecimals, DecimalMath.ROUNDING)
                    .setScale(DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
                effectiveUnitCost = DecimalMath.scaleAmount(
                    totalCost.divide(qtyAbs, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
                )
            } else {
                effectiveUnitCost = DecimalMath.scaleAmount(inboundUnitCostBase ?: oldAvg)
                totalCost = qtyAbs.multiply(effectiveUnitCost)
                    .setScale(baseDecimals, DecimalMath.ROUNDING)
                    .setScale(DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
            }

            if (DecimalMath.isPositive(newQty)) {
                val combinedPositiveOldVal = if (DecimalMath.isPositive(oldQty)) oldVal else DecimalMath.ZERO
                newTotalVal = DecimalMath.scaleAmount(combinedPositiveOldVal.add(totalCost))
                newAvgCost = newTotalVal.divide(newQty, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
            } else {
                newTotalVal = DecimalMath.ZERO
                newAvgCost = effectiveUnitCost
            }
        } else {
            newAvgCost = DecimalMath.scaleAmount(oldAvg)
            if (DecimalMath.isZero(newQty) && !DecimalMath.isNegative(oldVal)) {
                // Consume exact remaining subledger book value on full issue to prevent GL cent drift
                totalCost = oldVal
                    .setScale(baseDecimals, DecimalMath.ROUNDING)
                    .setScale(DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
                effectiveUnitCost = DecimalMath.scaleAmount(
                    totalCost.divide(qtyAbs, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
                )
                newTotalVal = DecimalMath.ZERO
            } else {
                effectiveUnitCost = DecimalMath.scaleAmount(oldAvg)
                val rawOut = qtyAbs.multiply(effectiveUnitCost)
                    .setScale(baseDecimals, DecimalMath.ROUNDING)
                    .setScale(DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
                if (!DecimalMath.isNegative(oldQty) && !DecimalMath.isNegative(newQty) && !DecimalMath.isNegative(oldVal)) {
                    totalCost = if (rawOut > oldVal) {
                        oldVal.setScale(baseDecimals, DecimalMath.ROUNDING).setScale(DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
                    } else {
                        rawOut
                    }
                    newTotalVal = DecimalMath.scaleAmount(oldVal.subtract(totalCost).coerceAtLeast(DecimalMath.ZERO))
                } else {
                    totalCost = rawOut
                    newTotalVal = if (DecimalMath.isZero(newQty)) {
                        DecimalMath.ZERO
                    } else {
                        DecimalMath.scaleAmount(newQty.multiply(newAvgCost))
                    }
                }
            }
        }

        inventoryDao.upsertStock(
            currentStock.copy(
                quantityOnHand = newQty,
                weightedAvgCostBase = newAvgCost,
                totalValueBase = newTotalVal,
                updatedAt = System.currentTimeMillis()
            )
        )

        val movement = StockMovementEntity(
            companyId = companyId,
            branchId = branchId,
            warehouseId = warehouseId,
            itemId = itemId,
            movementType = movementType,
            movementDate = movementDate,
            referenceType = referenceType,
            referenceNumber = referenceNumber,
            referenceId = referenceId,
            quantityDelta = qtyDelta,
            unitCostBase = effectiveUnitCost,
            totalCostBase = totalCost,
            balanceAfterQty = newQty,
            journalEntryId = journalEntryId,
            notes = notes,
            createdByUserId = actor.id
        )
        val movId = inventoryDao.insertMovement(movement)
        return StockMovementResult(
            movement = movement.copy(id = movId),
            unitCostBase = effectiveUnitCost,
            totalCostBase = totalCost,
            balanceAfterQty = newQty
        )
    }

    suspend fun transferStock(
        companyId: Long,
        branchId: Long,
        fromWarehouseId: Long,
        toWarehouseId: Long,
        itemId: Long,
        quantityInBaseUnit: BigDecimal,
        transferDate: Long,
        notes: String,
        userId: Long,
        idempotencyKey: String? = null
    ): Pair<StockMovementResult, StockMovementResult> {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_PARTIES_INVENTORY,
            companyId = companyId,
            entityType = "StockTransfer"
        )
        if (fromWarehouseId == toWarehouseId) {
            throw AccountingException.ValidationError("لا يمكن التحويل إلى نفس المستودع")
        }
        if (!DecimalMath.isPositive(quantityInBaseUnit)) {
            throw AccountingException.ValidationError("كمية التحويل المخزني يجب أن تكون أكبر من صفر")
        }
        return accountingEngine.runInWriteTransaction {
            val company = orgDao.getCompanyById(companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #$companyId")
            val branch = orgDao.getBranchById(branchId)
                ?: throw AccountingException.EntityNotFound("الفرع #$branchId")
            if (branch.companyId != companyId || !branch.isActive) {
                throw AccountingException.ValidationError("الفرع المحدد لا يتبع الشركة أو موقوف")
            }
            val (fy, _) = accountingEngine.resolveOpenPeriodInTransaction(companyId, transferDate)
            val fromWh = inventoryDao.getWarehouseById(fromWarehouseId)
                ?: throw AccountingException.EntityNotFound("المستودع المحول منه")
            val toWh = inventoryDao.getWarehouseById(toWarehouseId)
                ?: throw AccountingException.EntityNotFound("المستودع المحول إليه")
            if (fromWh.companyId != companyId || !fromWh.isActive) {
                throw AccountingException.ValidationError("المستودع المحول منه لا يتبع الشركة أو موقوف")
            }
            if (toWh.companyId != companyId || !toWh.isActive) {
                throw AccountingException.ValidationError("المستودع المحول إليه لا يتبع الشركة أو موقوف")
            }

            val cleanKey = idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanKey != null && inventoryDao.countMovementsByReference(companyId, "StockTransfer", cleanKey) > 0) {
                throw AccountingException.DocumentAlreadyPosted(cleanKey)
            }
            val refNo = cleanKey ?: accountingEngine.allocateNextDocNumberInTransaction(
                companyId = companyId,
                docType = DocumentType.STOCK_ADJUSTMENT,
                yearCode = fy.code
            )
            val baseDecimals = currencyDao.getCurrencyByCode(company.baseCurrencyCode)?.decimalPlaces ?: 2

            val outRes = applyStockMovementInTransaction(
                companyId = companyId,
                branchId = fromWh.branchId,
                warehouseId = fromWh.id,
                itemId = itemId,
                movementType = StockMovementType.TRANSFER_OUT,
                movementDate = transferDate,
                baseQtyAbs = quantityInBaseUnit,
                inboundUnitCostBase = null,
                referenceType = "StockTransfer",
                referenceNumber = refNo,
                referenceId = null,
                journalEntryId = null,
                notes = "تحويل صادر إلى ${toWh.nameAr}: $notes",
                actor = actor,
                baseDecimalsOverride = baseDecimals
            )

            var entryId: Long? = null
            if (fromWh.inventoryAccountId != toWh.inventoryAccountId && DecimalMath.isPositive(outRes.totalCostBase)) {
                val je = accountingEngine.createJournalEntryInTransaction(
                    CreateJournalCommand(
                        companyId = companyId,
                        branchId = branchId,
                        entryDate = transferDate,
                        entryType = EntryType.STANDARD,
                        documentType = DocumentType.STOCK_ADJUSTMENT,
                        currencyCode = company.baseCurrencyCode,
                        referenceNo = refNo,
                        description = "تحويل مخزني بين المستودعات ($refNo)",
                        lines = listOf(
                            JournalLineInput(toWh.inventoryAccountId, null, company.baseCurrencyCode, DecimalMath.ONE, outRes.totalCostBase, DecimalMath.ZERO, "استلام تحويل إلى ${toWh.nameAr}"),
                            JournalLineInput(fromWh.inventoryAccountId, null, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, outRes.totalCostBase, "صرف تحويل من ${fromWh.nameAr}")
                        ),
                        userId = actor.id,
                        postImmediately = true
                    ),
                    actor
                )
                entryId = je.entry.id
                inventoryDao.updateMovementJournalEntryId(outRes.movement.id, entryId)
            }

            val inRes = applyStockMovementInTransaction(
                companyId = companyId,
                branchId = toWh.branchId,
                warehouseId = toWh.id,
                itemId = itemId,
                movementType = StockMovementType.TRANSFER_IN,
                movementDate = transferDate,
                baseQtyAbs = quantityInBaseUnit,
                inboundUnitCostBase = outRes.unitCostBase,
                referenceType = "StockTransfer",
                referenceNumber = refNo,
                referenceId = null,
                journalEntryId = entryId,
                notes = "تحويل وارد من ${fromWh.nameAr}: $notes",
                actor = actor,
                inboundTotalCostBaseOverride = outRes.totalCostBase,
                baseDecimalsOverride = baseDecimals
            )

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.STOCK_MOVEMENT,
                    entityType = "StockTransfer",
                    entityId = refNo,
                    summaryAr = "تحويل مخزني كمية ${quantityInBaseUnit.toPlainString()} من ${fromWh.nameAr} إلى ${toWh.nameAr}"
                )
            )
            val finalOut = if (entryId != null) {
                outRes.copy(movement = outRes.movement.copy(journalEntryId = entryId))
            } else {
                outRes
            }
            finalOut to inRes
        }
    }

    suspend fun postStockCountAdjustment(
        companyId: Long,
        branchId: Long,
        warehouseId: Long,
        itemId: Long,
        countedQtyBase: BigDecimal,
        unitCostOverrideBase: BigDecimal?,
        adjustmentDate: Long,
        notes: String,
        userId: Long,
        varianceAccountId: Long? = null
    ): StockMovementResult {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_PARTIES_INVENTORY,
            companyId = companyId,
            entityType = "StockAdjustment"
        )
        if (DecimalMath.isNegative(countedQtyBase)) {
            throw AccountingException.ValidationError("الكمية الفعلية للجرد لا يمكن أن تكون سالبة")
        }
        if (unitCostOverrideBase != null && DecimalMath.isNegative(unitCostOverrideBase)) {
            throw AccountingException.ValidationError("تكلفة الوحدة البديلة لا يمكن أن تكون سالبة")
        }

        return accountingEngine.runInWriteTransaction {
            val company = orgDao.getCompanyById(companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #$companyId")
            val branch = orgDao.getBranchById(branchId)
                ?: throw AccountingException.EntityNotFound("الفرع #$branchId")
            if (branch.companyId != companyId || !branch.isActive) {
                throw AccountingException.ValidationError("الفرع المحدد لا يتبع الشركة أو موقوف")
            }
            val warehouse = inventoryDao.getWarehouseById(warehouseId)
                ?: throw AccountingException.EntityNotFound("المستودع #$warehouseId")
            if (warehouse.companyId != companyId || !warehouse.isActive) {
                throw AccountingException.ValidationError("المستودع (${warehouse.code}) لا يتبع الشركة أو موقوف")
            }
            val item = inventoryDao.getItemById(itemId)
                ?: throw AccountingException.EntityNotFound("الصنف #$itemId")
            if (item.companyId != companyId || !item.isActive || item.itemType == ItemType.SERVICE) {
                throw AccountingException.ValidationError("الصنف غير صالح أو خدمي أو موقوف")
            }
            val (fy, _) = accountingEngine.resolveOpenPeriodInTransaction(companyId, adjustmentDate)
            val baseDecimals = currencyDao.getCurrencyByCode(company.baseCurrencyCode)?.decimalPlaces ?: 2

            val currentStock = inventoryDao.getStock(warehouseId, itemId)
            val currentQty = currentStock?.quantityOnHand ?: DecimalMath.ZERO
            val diff = DecimalMath.scaleAmount(countedQtyBase.subtract(currentQty))
            if (DecimalMath.isZero(diff)) {
                throw AccountingException.ValidationError("الرصيد الدفتري يطابق الجرد الفعلي تماماً؛ لا يوجد فرق للتسوية")
            }

            val varianceAcc = if (varianceAccountId != null) {
                val acc = accountDao.getAccountById(varianceAccountId)
                    ?: throw AccountingException.EntityNotFound("حساب فروق الجرد #$varianceAccountId")
                if (acc.companyId != companyId) {
                    throw AccountingException.ValidationError("حساب فروق الجرد لا يتبع الشركة")
                }
                if (!acc.isActive) throw AccountingException.InactiveAccount(acc.code)
                if (!acc.isPostable) throw AccountingException.NonPostableAccount(acc.code, acc.nameAr)
                acc
            } else {
                accountDao.getAccountByCode(companyId, "5204")
                    ?: accountDao.getAccountByCode(companyId, "5201")
                    ?: throw AccountingException.EntityNotFound("حساب فروق الجرد (5204)")
            }

            val docNumber = accountingEngine.allocateNextDocNumberInTransaction(companyId, DocumentType.STOCK_ADJUSTMENT, fy.code)
            val isSurplus = DecimalMath.isPositive(diff)
            val absDiff = diff.abs()

            val movRes = applyStockMovementInTransaction(
                companyId = companyId,
                branchId = branchId,
                warehouseId = warehouseId,
                itemId = itemId,
                movementType = if (isSurplus) StockMovementType.ADJUSTMENT_IN else StockMovementType.ADJUSTMENT_OUT,
                movementDate = adjustmentDate,
                baseQtyAbs = absDiff,
                inboundUnitCostBase = unitCostOverrideBase,
                referenceType = "StockAdjustment",
                referenceNumber = docNumber,
                referenceId = null,
                journalEntryId = null,
                notes = notes.ifBlank { "تسوية جرد مخزني للصنف ${item.nameAr}" },
                actor = actor,
                baseDecimalsOverride = baseDecimals
            )

            var finalResult = movRes
            if (DecimalMath.isPositive(movRes.totalCostBase)) {
                val lines = if (isSurplus) {
                    listOf(
                        JournalLineInput(warehouse.inventoryAccountId, null, company.baseCurrencyCode, DecimalMath.ONE, movRes.totalCostBase, DecimalMath.ZERO, "زيادة جرد ${item.nameAr}"),
                        JournalLineInput(varianceAcc.id, null, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, movRes.totalCostBase, "فروق جرد بالزيادة")
                    )
                } else {
                    listOf(
                        JournalLineInput(varianceAcc.id, null, company.baseCurrencyCode, DecimalMath.ONE, movRes.totalCostBase, DecimalMath.ZERO, "عجز جرد ${item.nameAr}"),
                        JournalLineInput(warehouse.inventoryAccountId, null, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, movRes.totalCostBase, "نقص مخزون جرد")
                    )
                }
                val je = accountingEngine.createJournalEntryInTransaction(
                    CreateJournalCommand(
                        companyId = companyId,
                        branchId = branchId,
                        entryDate = adjustmentDate,
                        entryType = EntryType.ADJUSTMENT,
                        documentType = DocumentType.STOCK_ADJUSTMENT,
                        currencyCode = company.baseCurrencyCode,
                        referenceNo = docNumber,
                        description = "تسوية جرد مخزني رقم $docNumber (${item.nameAr})",
                        lines = lines,
                        userId = actor.id,
                        postImmediately = true
                    ),
                    actor
                )
                inventoryDao.updateMovementJournalEntryId(movRes.movement.id, je.entry.id)
                finalResult = movRes.copy(movement = movRes.movement.copy(journalEntryId = je.entry.id))
            }

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.STOCK_MOVEMENT,
                    entityType = "StockAdjustment",
                    entityId = docNumber,
                    summaryAr = "تسوية جرد ${item.nameAr} في ${warehouse.nameAr} بفارق ${diff.toPlainString()} (${movRes.totalCostBase})"
                )
            )
            finalResult
        }
    }
}
