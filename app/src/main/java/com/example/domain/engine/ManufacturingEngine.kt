package com.example.domain.engine

import androidx.room.withTransaction
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BomHeaderEntity
import com.example.data.local.entity.BomLineEntity
import com.example.data.local.entity.BomWithLines
import com.example.data.local.entity.ProductionOrderEntity
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.Permission
import com.example.data.local.enums.ProductionStatus
import com.example.data.local.enums.StockMovementType
import java.math.BigDecimal

data class BomLineInput(
    val rawItemId: Long,
    val quantityPerBatch: BigDecimal,
    val scrapAllowancePercent: BigDecimal = DecimalMath.ZERO
)

data class CreateBomCommand(
    val companyId: Long,
    val code: String,
    val finishedItemId: Long,
    val nameAr: String,
    val standardBatchQty: BigDecimal = BigDecimal.ONE,
    val standardOverheadBase: BigDecimal = DecimalMath.ZERO,
    val lines: List<BomLineInput>,
    val notes: String? = null,
    val userId: Long
)

data class CreateProductionOrderCommand(
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long? = null,
    val bomId: Long,
    val rawWarehouseId: Long,
    val finishedWarehouseId: Long,
    val wipAccountId: Long? = null,
    val overheadAccountId: Long? = null,
    val orderDate: Long,
    val plannedQty: BigDecimal,
    val notes: String = "",
    val userId: Long
)

class ManufacturingEngine(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard,
    private val accountingEngine: AccountingEngine,
    private val inventoryEngine: InventoryEngine
) {
    private val mfgDao = db.manufacturingDao()
    private val invDao = db.inventoryDao()
    private val accountDao = db.accountDao()
    private val orgDao = db.organizationDao()
    private val securityDao = db.securityDao()

    suspend fun createBom(cmd: CreateBomCommand): BomWithLines {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.MANAGE_MANUFACTURING,
            companyId = cmd.companyId,
            entityType = "BOM"
        )
        val cleanCode = cmd.code.trim().uppercase()
        if (cleanCode.isBlank() || cmd.nameAr.isBlank() || cmd.lines.isEmpty() || !DecimalMath.isPositive(cmd.standardBatchQty)) {
            throw AccountingException.ValidationError("بيانات قائمة المواد (BOM) غير مكتملة")
        }
        invDao.getItemById(cmd.finishedItemId)
            ?: throw AccountingException.EntityNotFound("المنتج التام #${cmd.finishedItemId}")

        return db.withTransaction {
            val header = BomHeaderEntity(
                companyId = cmd.companyId,
                code = cleanCode,
                finishedItemId = cmd.finishedItemId,
                nameAr = cmd.nameAr.trim(),
                standardBatchQty = DecimalMath.scaleAmount(cmd.standardBatchQty),
                standardOverheadBase = DecimalMath.scaleAmount(cmd.standardOverheadBase.coerceAtLeast(BigDecimal.ZERO)),
                notes = cmd.notes?.trim()?.takeIf { it.isNotEmpty() }
            )
            val bomId = mfgDao.insertBomHeader(header)
            val lines = cmd.lines.map { line ->
                if (!DecimalMath.isPositive(line.quantityPerBatch)) {
                    throw AccountingException.ValidationError("كمية المادة الخام في BOM يجب أن تكون أكبر من صفر")
                }
                invDao.getItemById(line.rawItemId)
                    ?: throw AccountingException.EntityNotFound("المادة الخام #${line.rawItemId}")
                BomLineEntity(
                    bomId = bomId,
                    rawItemId = line.rawItemId,
                    quantityPerBatch = DecimalMath.scaleAmount(line.quantityPerBatch),
                    scrapAllowancePercent = DecimalMath.scaleAmount(line.scrapAllowancePercent.coerceAtLeast(BigDecimal.ZERO))
                )
            }
            mfgDao.insertBomLines(lines)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = cmd.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "BOM",
                    entityId = bomId.toString(),
                    summaryAr = "إنشاء قائمة مواد BOM: ${header.nameAr} (${header.code})"
                )
            )
            BomWithLines(header.copy(id = bomId), lines)
        }
    }

    suspend fun createProductionOrder(cmd: CreateProductionOrderCommand): ProductionOrderEntity {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.MANAGE_MANUFACTURING,
            companyId = cmd.companyId,
            entityType = "ProductionOrder"
        )
        if (!DecimalMath.isPositive(cmd.plannedQty)) {
            throw AccountingException.ValidationError("الكمية المخططة للإنتاج يجب أن تكون أكبر من صفر")
        }
        return db.withTransaction {
            val bom = mfgDao.getBomWithLines(cmd.bomId)
                ?: throw AccountingException.EntityNotFound("قائمة المواد #${cmd.bomId}")
            val (fy, _) = accountingEngine.resolveOpenPeriodInTransaction(cmd.companyId, cmd.orderDate)
            val orderNo = accountingEngine.allocateNextDocNumberInTransaction(cmd.companyId, DocumentType.PRODUCTION_ORDER, fy.code)

            val wipId = cmd.wipAccountId
                ?: accountDao.getAccountByCode(cmd.companyId, "110403")?.id
                ?: throw AccountingException.EntityNotFound("حساب تحت التشغيل (110403)")
            val overheadId = cmd.overheadAccountId
                ?: accountDao.getAccountByCode(cmd.companyId, "6201")?.id
                ?: throw AccountingException.EntityNotFound("حساب تكاليف التصنيع الإضافية (6201)")

            val order = ProductionOrderEntity(
                companyId = cmd.companyId,
                branchId = cmd.branchId,
                costCenterId = cmd.costCenterId,
                orderNumber = orderNo,
                bomId = bom.header.id,
                finishedItemId = bom.header.finishedItemId,
                rawWarehouseId = cmd.rawWarehouseId,
                finishedWarehouseId = cmd.finishedWarehouseId,
                wipAccountId = wipId,
                overheadAccountId = overheadId,
                orderDate = cmd.orderDate,
                plannedQty = DecimalMath.scaleAmount(cmd.plannedQty),
                overheadCostBase = DecimalMath.scaleAmount(
                    bom.header.standardOverheadBase
                        .multiply(cmd.plannedQty)
                        .divide(bom.header.standardBatchQty, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)
                ),
                status = ProductionStatus.DRAFT,
                notes = cmd.notes.trim(),
                createdByUserId = actor.id
            )
            val id = mfgDao.insertProductionOrder(order)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = cmd.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "ProductionOrder",
                    entityId = id.toString(),
                    summaryAr = "إنشاء أمر إنتاج مسودة رقم $orderNo بكمية ${cmd.plannedQty.toPlainString()}"
                )
            )
            order.copy(id = id)
        }
    }

    /**
     * Step 2 of Production Order: Releases order, consumes raw materials from rawWarehouse (with scrap allowance),
     * respects allowNegativeStock, and posts GL: DR WIP Account -> CR Raw Materials Inventory.
     */
    suspend fun releaseAndIssueMaterials(orderId: Long, issueDate: Long, userId: Long): ProductionOrderEntity {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_MANUFACTURING,
            entityType = "ProductionOrder",
            entityId = orderId.toString()
        )
        return db.withTransaction {
            val order = mfgDao.getProductionOrderById(orderId)
                ?: throw AccountingException.EntityNotFound("أمر الإنتاج #$orderId")
            if (order.status != ProductionStatus.DRAFT) {
                throw AccountingException.ValidationError("يمكن صرف المواد فقط لأمر الإنتاج في حالة مسودة")
            }
            val company = orgDao.getCompanyById(order.companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #${order.companyId}")
            val bom = mfgDao.getBomWithLines(order.bomId)
                ?: throw AccountingException.EntityNotFound("قائمة المواد #${order.bomId}")
            val rawWh = invDao.getWarehouseById(order.rawWarehouseId)
                ?: throw AccountingException.EntityNotFound("مستودع المواد الخام #${order.rawWarehouseId}")

            val hundred = BigDecimal("100")
            val batchRatio = order.plannedQty.divide(bom.header.standardBatchQty, 8, DecimalMath.ROUNDING)
            var totalMaterialCost = DecimalMath.ZERO

            for (line in bom.lines) {
                val scrapMultiplier = BigDecimal.ONE.add(line.scrapAllowancePercent.divide(hundred, 6, DecimalMath.ROUNDING))
                val reqQty = DecimalMath.scaleAmount(line.quantityPerBatch.multiply(batchRatio).multiply(scrapMultiplier))
                val movRes = inventoryEngine.applyStockMovementInTransaction(
                    companyId = order.companyId,
                    branchId = order.branchId,
                    warehouseId = rawWh.id,
                    itemId = line.rawItemId,
                    movementType = StockMovementType.PRODUCTION_ISSUE,
                    movementDate = issueDate,
                    baseQtyAbs = reqQty,
                    inboundUnitCostBase = null,
                    referenceType = "ProductionOrder",
                    referenceNumber = order.orderNumber,
                    referenceId = order.id,
                    journalEntryId = null,
                    notes = "صرف خامات لأمر إنتاج ${order.orderNumber}",
                    actor = actor
                )
                totalMaterialCost = totalMaterialCost.add(movRes.totalCostBase)
            }

            var issueEntryId: Long? = null
            if (DecimalMath.isPositive(totalMaterialCost)) {
                val je = accountingEngine.createJournalEntryInTransaction(
                    CreateJournalCommand(
                        companyId = order.companyId,
                        branchId = order.branchId,
                        entryDate = issueDate,
                        entryType = EntryType.STANDARD,
                        documentType = DocumentType.PRODUCTION_ORDER,
                        currencyCode = company.baseCurrencyCode,
                        exchangeRate = DecimalMath.ONE,
                        referenceNo = order.orderNumber,
                        description = "صرف مواد خام للتشغيل - أمر إنتاج ${order.orderNumber}",
                        lines = listOf(
                            JournalLineInput(order.wipAccountId, order.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, totalMaterialCost, DecimalMath.ZERO, "تحميل تحت التشغيل ${order.orderNumber}"),
                            JournalLineInput(rawWh.inventoryAccountId, order.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, totalMaterialCost, "صرف من مستودع الخامات ${rawWh.nameAr}")
                        ),
                        userId = actor.id,
                        postImmediately = true
                    ),
                    actor
                )
                issueEntryId = je.entry.id
            }

            val updated = order.copy(
                materialCostBase = totalMaterialCost,
                status = ProductionStatus.RELEASED,
                issueJournalEntryId = issueEntryId,
                updatedAt = System.currentTimeMillis()
            )
            mfgDao.updateProductionOrder(updated)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = order.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.PRODUCTION,
                    entityType = "ProductionOrder",
                    entityId = order.id.toString(),
                    summaryAr = "إطلاق أمر الإنتاج ${order.orderNumber} وصرف مواد خام بتكلفة ${DecimalMath.formatMoney(totalMaterialCost)}"
                )
            )
            updated
        }
    }

    /**
     * Step 3 of Production Order: Receives actualGoodQty (+ records scrapQty) and loads actual overhead
     * to compute exact unitCost = (materialCost + overheadCost) / actualGoodQty.
     * Receives finished goods into finishedWarehouse (updating Weighted Average Cost)
     * and posts GL: DR Finished Inventory -> CR WIP + CR Manufacturing Overhead.
     */
    suspend fun completeProductionOrder(
        orderId: Long,
        actualGoodQty: BigDecimal,
        scrapQty: BigDecimal = DecimalMath.ZERO,
        actualOverheadBase: BigDecimal? = null,
        completionDate: Long,
        userId: Long
    ): ProductionOrderEntity {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_MANUFACTURING,
            entityType = "ProductionOrder",
            entityId = orderId.toString()
        )
        if (!DecimalMath.isPositive(actualGoodQty) || DecimalMath.isNegative(scrapQty)) {
            throw AccountingException.ValidationError("الكمية الجيدة المنتجة يجب أن تكون أكبر من صفر والهالك غير سالب")
        }

        return db.withTransaction {
            val order = mfgDao.getProductionOrderById(orderId)
                ?: throw AccountingException.EntityNotFound("أمر الإنتاج #$orderId")
            if (order.status != ProductionStatus.RELEASED) {
                throw AccountingException.ValidationError("يجب صرف المواد الخام لأمر الإنتاج (${order.orderNumber}) أولاً قبل الإتمام")
            }
            val company = orgDao.getCompanyById(order.companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #${order.companyId}")
            val finWh = invDao.getWarehouseById(order.finishedWarehouseId)
                ?: throw AccountingException.EntityNotFound("مستودع الإنتاج التام #${order.finishedWarehouseId}")

            val goodQtyScaled = DecimalMath.scaleAmount(actualGoodQty)
            val scrapScaled = DecimalMath.scaleAmount(scrapQty)
            val overheadCost = DecimalMath.scaleAmount(
                (actualOverheadBase ?: order.overheadCostBase).coerceAtLeast(BigDecimal.ZERO)
            )
            val totalProductionCost = DecimalMath.scaleAmount(order.materialCostBase.add(overheadCost))
            val unitCost = totalProductionCost.divide(goodQtyScaled, DecimalMath.INTERNAL_SCALE, DecimalMath.ROUNDING)

            val glLines = ArrayList<JournalLineInput>()
            if (DecimalMath.isPositive(totalProductionCost)) {
                glLines.add(
                    JournalLineInput(
                        finWh.inventoryAccountId,
                        order.costCenterId,
                        company.baseCurrencyCode,
                        DecimalMath.ONE,
                        totalProductionCost,
                        DecimalMath.ZERO,
                        "توريد إنتاج تام ${order.orderNumber}"
                    )
                )
                if (DecimalMath.isPositive(order.materialCostBase)) {
                    glLines.add(
                        JournalLineInput(
                            order.wipAccountId,
                            order.costCenterId,
                            company.baseCurrencyCode,
                            DecimalMath.ONE,
                            DecimalMath.ZERO,
                            order.materialCostBase,
                            "إقفال تحت التشغيل ${order.orderNumber}"
                        )
                    )
                }
                if (DecimalMath.isPositive(overheadCost)) {
                    glLines.add(
                        JournalLineInput(
                            order.overheadAccountId,
                            order.costCenterId,
                            company.baseCurrencyCode,
                            DecimalMath.ONE,
                            DecimalMath.ZERO,
                            overheadCost,
                            "تحميل تكاليف تشغيل وأجور مباشرة"
                        )
                    )
                }
            }

            var completionEntryId: Long? = null
            if (glLines.size >= 2) {
                val je = accountingEngine.createJournalEntryInTransaction(
                    CreateJournalCommand(
                        companyId = order.companyId,
                        branchId = order.branchId,
                        entryDate = completionDate,
                        entryType = EntryType.STANDARD,
                        documentType = DocumentType.PRODUCTION_ORDER,
                        currencyCode = company.baseCurrencyCode,
                        exchangeRate = DecimalMath.ONE,
                        referenceNo = order.orderNumber,
                        description = "إتمام أمر إنتاج ${order.orderNumber} (إنتاج: ${goodQtyScaled.toPlainString()}, هالك: ${scrapScaled.toPlainString()})",
                        lines = glLines,
                        userId = actor.id,
                        postImmediately = true
                    ),
                    actor
                )
                completionEntryId = je.entry.id
            }

            inventoryEngine.applyStockMovementInTransaction(
                companyId = order.companyId,
                branchId = order.branchId,
                warehouseId = finWh.id,
                itemId = order.finishedItemId,
                movementType = StockMovementType.PRODUCTION_RECEIPT,
                movementDate = completionDate,
                baseQtyAbs = goodQtyScaled,
                inboundUnitCostBase = unitCost,
                referenceType = "ProductionOrder",
                referenceNumber = order.orderNumber,
                referenceId = order.id,
                journalEntryId = completionEntryId,
                notes = "استلام منتج تام (هالك: ${scrapScaled.toPlainString()}) بتكلفة وحدة ${unitCost.toPlainString()}",
                actor = actor
            )

            val now = System.currentTimeMillis()
            val completed = order.copy(
                actualGoodQty = goodQtyScaled,
                scrapQty = scrapScaled,
                overheadCostBase = overheadCost,
                totalCostBase = totalProductionCost,
                unitCostBase = unitCost,
                status = ProductionStatus.COMPLETED,
                completionJournalEntryId = completionEntryId,
                completedAt = completionDate,
                updatedAt = now
            )
            mfgDao.updateProductionOrder(completed)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = order.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.PRODUCTION,
                    entityType = "ProductionOrder",
                    entityId = order.id.toString(),
                    summaryAr = "إتمام أمر الإنتاج ${order.orderNumber}: كمية جيدة ${goodQtyScaled.toPlainString()} بتكلفة وحدة ${DecimalMath.formatMoney(unitCost)}"
                )
            )
            completed
        }
    }
}
