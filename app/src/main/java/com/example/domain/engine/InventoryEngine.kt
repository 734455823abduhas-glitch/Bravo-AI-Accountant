package com.example.domain.engine

import androidx.room.withTransaction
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
        val updated = CompanySettingEntity(
            companyId = companyId,
            allowNegativeStock = allowNegativeStock,
            enforceCreditLimit = enforceCreditLimit,
            defaultVatPercent = DecimalMath.scaleAmount(defaultVatPercent.coerceAtLeast(BigDecimal.ZERO)),
            aiCloudEndpointHint = aiCloudEndpointHint.trim(),
            aiCloudEnabled = aiCloudEnabled,
            updatedAt = System.currentTimeMillis()
        )
        return db.withTransaction {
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
        val invAcc = accountDao.getAccountById(cmd.inventoryAccountId)
            ?: throw AccountingException.EntityNotFound("حساب المخزون #${cmd.inventoryAccountId}")
        val cogsAcc = accountDao.getAccountById(cmd.cogsAccountId)
            ?: throw AccountingException.EntityNotFound("حساب التكلفة #${cmd.cogsAccountId}")
        if (!invAcc.isPostable || !cogsAcc.isPostable) {
            throw AccountingException.ValidationError("حسابات المستودع يجب أن تكون حسابات حركة قابلة للترحيل")
        }
        return db.withTransaction {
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
        return db.withTransaction {
            val entity = InventoryItemEntity(
                companyId = cmd.companyId,
                sku = cleanSku,
                nameAr = cmd.nameAr.trim(),
                nameEn = cmd.nameEn.trim().ifBlank { cmd.nameAr.trim() },
                itemType = cmd.itemType,
                baseUnit = cmd.baseUnit.trim(),
                altUnit = cmd.altUnit?.trim()?.takeIf { it.isNotEmpty() },
                altUnitFactor = DecimalMath.scaleAmount(cmd.altUnitFactor),
                salePriceBase = DecimalMath.scaleAmount(cmd.salePriceBase.coerceAtLeast(BigDecimal.ZERO)),
                standardCostBase = DecimalMath.scaleAmount(cmd.standardCostBase.coerceAtLeast(BigDecimal.ZERO)),
                reorderLevel = DecimalMath.scaleAmount(cmd.reorderLevel.coerceAtLeast(BigDecimal.ZERO)),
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
     * Weighted Average Costing atomic stock engine. Must run inside db.withTransaction.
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
        actor: UserEntity
    ): StockMovementResult {
        val qtyAbs = DecimalMath.scaleAmount(baseQtyAbs)
        if (!DecimalMath.isPositive(qtyAbs)) {
            throw AccountingException.ValidationError("الكمية المخزنية يجب أن تكون أكبر من صفر")
        }
        val item = inventoryDao.getItemById(itemId)
            ?: throw AccountingException.EntityNotFound("الصنف #$itemId")
        val warehouse = inventoryDao.getWarehouseById(warehouseId)
            ?: throw AccountingException.EntityNotFound("المستودع #$warehouseId")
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
            effectiveUnitCost = DecimalMath.scaleAmount(
                inboundUnitCostBase?.takeIf { !DecimalMath.isNegative(it) } ?: oldAvg
            )
            totalCost = DecimalMath.scaleAmount(qtyAbs.multiply(effectiveUnitCost))
            if (DecimalMath.isPositive(newQty)) {
                val combinedPositiveOldVal = if (DecimalMath.isPositive(oldQty)) oldVal else DecimalMath.ZERO
                newTotalVal = DecimalMath.scaleAmount(combinedPositiveOldVal.add(totalCost))
                newAvgCost = newTotalVal.divide(newQty, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
            } else {
                newTotalVal = DecimalMath.ZERO
                newAvgCost = effectiveUnitCost
            }
        } else {
            effectiveUnitCost = DecimalMath.scaleAmount(oldAvg)
            totalCost = DecimalMath.scaleAmount(qtyAbs.multiply(effectiveUnitCost))
            newAvgCost = effectiveUnitCost
            newTotalVal = if (DecimalMath.isZero(newQty)) {
                DecimalMath.ZERO
            } else {
                DecimalMath.scaleAmount(newQty.multiply(newAvgCost))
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
        userId: Long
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
        return db.withTransaction {
            val company = orgDao.getCompanyById(companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #$companyId")
            val fromWh = inventoryDao.getWarehouseById(fromWarehouseId)
                ?: throw AccountingException.EntityNotFound("المستودع المحول منه")
            val toWh = inventoryDao.getWarehouseById(toWarehouseId)
                ?: throw AccountingException.EntityNotFound("المستودع المحول إليه")
            val refNo = "TR-${System.currentTimeMillis() % 100000}"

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
                actor = actor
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
                actor = actor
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
            outRes to inRes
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
        userId: Long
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

        return db.withTransaction {
            val company = orgDao.getCompanyById(companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #$companyId")
            val warehouse = inventoryDao.getWarehouseById(warehouseId)
                ?: throw AccountingException.EntityNotFound("المستودع #$warehouseId")
            val item = inventoryDao.getItemById(itemId)
                ?: throw AccountingException.EntityNotFound("الصنف #$itemId")
            val (fy, _) = accountingEngine.resolveOpenPeriodInTransaction(companyId, adjustmentDate)

            val currentStock = inventoryDao.getStock(warehouseId, itemId)
            val currentQty = currentStock?.quantityOnHand ?: DecimalMath.ZERO
            val diff = DecimalMath.scaleAmount(countedQtyBase.subtract(currentQty))
            if (DecimalMath.isZero(diff)) {
                throw AccountingException.ValidationError("الرصيد الدفتري يطابق الجرد الفعلي تماماً؛ لا يوجد فرق للتسوية")
            }

            val varianceAcc = accountDao.getAccountByCode(companyId, "5204")
                ?: accountDao.getAccountByCode(companyId, "5201")
                ?: throw AccountingException.EntityNotFound("حساب فروق الجرد (5204)")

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
                actor = actor
            )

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
                accountingEngine.createJournalEntryInTransaction(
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
            movRes
        }
    }
}
