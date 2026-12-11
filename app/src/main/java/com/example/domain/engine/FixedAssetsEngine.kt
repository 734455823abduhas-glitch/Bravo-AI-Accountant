package com.example.domain.engine

import androidx.room.withTransaction
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AssetDepreciationRunEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.FixedAssetEntity
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.DepreciationMethod
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.FixedAssetStatus
import com.example.data.local.enums.Permission
import java.math.BigDecimal

data class CreateFixedAssetCommand(
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long? = null,
    val assetCode: String,
    val nameAr: String,
    val categoryNameAr: String,
    val acquisitionDate: Long,
    val costBase: BigDecimal,
    val salvageValueBase: BigDecimal = DecimalMath.ZERO,
    val usefulLifeMonths: Int,
    val depreciationMethod: DepreciationMethod,
    val annualDecliningRatePercent: BigDecimal = BigDecimal("20.00"),
    val initialAccumulatedBase: BigDecimal = DecimalMath.ZERO,
    val assetAccountId: Long? = null,
    val accumDepAccountId: Long? = null,
    val depExpenseAccountId: Long? = null,
    val postAcquisitionEntry: Boolean = false,
    val fundingAccountId: Long? = null,
    val notes: String? = null,
    val userId: Long
)

data class DepreciationBatchSummary(
    val periodKey: String,
    val assetsDepreciatedCount: Int,
    val totalDepreciationBase: BigDecimal,
    val journalEntry: JournalEntryWithLines?
)

class FixedAssetsEngine(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard,
    private val accountingEngine: AccountingEngine
) {
    private val assetDao = db.fixedAssetDao()
    private val accountDao = db.accountDao()
    private val orgDao = db.organizationDao()
    private val currencyDao = db.currencyDao()
    private val securityDao = db.securityDao()

    suspend fun registerAsset(cmd: CreateFixedAssetCommand): FixedAssetEntity {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.MANAGE_FIXED_ASSETS,
            companyId = cmd.companyId,
            entityType = "FixedAsset"
        )
        val cleanCode = cmd.assetCode.trim().uppercase()
        if (cleanCode.isBlank() || cmd.nameAr.isBlank() || cmd.usefulLifeMonths <= 0 || !DecimalMath.isPositive(cmd.costBase)) {
            throw AccountingException.ValidationError("بيانات الأصل الثابت (الرمز، الاسم، التكلفة، العمر الإنتاجي) غير صالحة")
        }
        val cost = DecimalMath.scaleAmount(cmd.costBase)
        val salvage = DecimalMath.scaleAmount(cmd.salvageValueBase.coerceAtLeast(BigDecimal.ZERO))
        val initAccum = DecimalMath.scaleAmount(cmd.initialAccumulatedBase.coerceAtLeast(BigDecimal.ZERO))
        if (salvage > cost || initAccum > cost.subtract(salvage)) {
            throw AccountingException.ValidationError("قيمة الخردة أو الإهلاك التراكمي تتجاوز القيمة القابلة للإهلاك")
        }

        return db.withTransaction {
            val company = orgDao.getCompanyById(cmd.companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #${cmd.companyId}")
            val assetAccId = cmd.assetAccountId
                ?: accountDao.getAccountByCode(cmd.companyId, "1203")?.id
                ?: accountDao.getAccountByCode(cmd.companyId, "1202")?.id
                ?: throw AccountingException.EntityNotFound("حساب الأصل الثابت (1202/1203)")
            val accumAccId = cmd.accumDepAccountId
                ?: accountDao.getAccountByCode(cmd.companyId, "1301")?.id
                ?: throw AccountingException.EntityNotFound("حساب مجمع الإهلاك (1301)")
            val expAccId = cmd.depExpenseAccountId
                ?: accountDao.getAccountByCode(cmd.companyId, "5202")?.id
                ?: throw AccountingException.EntityNotFound("حساب مصروف الإهلاك (5202)")

            val status = if (cost.subtract(initAccum) <= salvage) {
                FixedAssetStatus.FULLY_DEPRECIATED
            } else {
                FixedAssetStatus.ACTIVE
            }

            if (cmd.postAcquisitionEntry) {
                val fundingId = cmd.fundingAccountId
                    ?: accountDao.getAccountByCode(cmd.companyId, "110201")?.id
                    ?: accountDao.getAccountByCode(cmd.companyId, "110101")?.id
                    ?: throw AccountingException.ValidationError("يرجى تحديد حساب التمويل (بنك/صندوق/مورد) لإثبات قيد شراء الأصل")
                accountingEngine.createJournalEntryInTransaction(
                    CreateJournalCommand(
                        companyId = cmd.companyId,
                        branchId = cmd.branchId,
                        entryDate = cmd.acquisitionDate,
                        entryType = EntryType.STANDARD,
                        documentType = DocumentType.JOURNAL_VOUCHER,
                        currencyCode = company.baseCurrencyCode,
                        exchangeRate = DecimalMath.ONE,
                        referenceNo = cleanCode,
                        description = "إثبات شراء أصل ثابت: ${cmd.nameAr} ($cleanCode)",
                        lines = listOf(
                            JournalLineInput(assetAccId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, cost, DecimalMath.ZERO, "أصل ثابت $cleanCode"),
                            JournalLineInput(fundingId, cmd.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, cost, "سداد/تمويل أصل $cleanCode")
                        ),
                        userId = actor.id,
                        postImmediately = true
                    ),
                    actor
                )
            }

            val asset = FixedAssetEntity(
                companyId = cmd.companyId,
                branchId = cmd.branchId,
                costCenterId = cmd.costCenterId,
                assetCode = cleanCode,
                nameAr = cmd.nameAr.trim(),
                categoryNameAr = cmd.categoryNameAr.trim().ifBlank { "أصول عامة" },
                acquisitionDate = cmd.acquisitionDate,
                costBase = cost,
                salvageValueBase = salvage,
                usefulLifeMonths = cmd.usefulLifeMonths,
                depreciationMethod = cmd.depreciationMethod,
                annualDecliningRatePercent = DecimalMath.scaleAmount(cmd.annualDecliningRatePercent.coerceAtLeast(BigDecimal.ONE)),
                accumulatedDepreciationBase = initAccum,
                assetAccountId = assetAccId,
                accumDepAccountId = accumAccId,
                depExpenseAccountId = expAccId,
                status = status,
                notes = cmd.notes?.trim()?.takeIf { it.isNotEmpty() }
            )
            val id = assetDao.insertAsset(asset)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = cmd.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "FixedAsset",
                    entityId = id.toString(),
                    summaryAr = "تسجيل أصل ثابت: ${asset.nameAr} (${asset.assetCode}) بتكلفة ${DecimalMath.formatMoney(cost)}"
                )
            )
            asset.copy(id = id)
        }
    }

    /**
     * Runs monthly depreciation for all eligible ACTIVE assets in a periodKey (e.g. "2026-03").
     * If targetAssetId is specified, validates duplicate period run strictly and throws DuplicateDepreciationRun.
     */
    suspend fun runMonthlyDepreciation(
        companyId: Long,
        periodKey: String,
        runDate: Long,
        targetAssetId: Long? = null,
        userId: Long
    ): DepreciationBatchSummary {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_FIXED_ASSETS,
            companyId = companyId,
            entityType = "AssetDepreciation"
        )
        if (periodKey.isBlank()) {
            throw AccountingException.ValidationError("يجب تحديد رمز الفترة (مثل 2026-03)")
        }

        return db.withTransaction {
            val company = orgDao.getCompanyById(companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #$companyId")
            val baseDecimals = currencyDao.getCurrencyByCode(company.baseCurrencyCode)?.decimalPlaces ?: 2
            val allAssets = assetDao.getFixedAssetsForCompany(companyId)
            val candidates = if (targetAssetId != null) {
                val target = allAssets.firstOrNull { it.id == targetAssetId }
                    ?: throw AccountingException.EntityNotFound("الأصل الثابت #$targetAssetId")
                if (assetDao.getRunForPeriod(target.id, periodKey) != null) {
                    throw AccountingException.DuplicateDepreciationRun(target.assetCode, periodKey)
                }
                listOf(target)
            } else {
                allAssets.filter { it.status == FixedAssetStatus.ACTIVE && assetDao.getRunForPeriod(it.id, periodKey) == null }
            }

            if (candidates.isEmpty()) {
                return@withTransaction DepreciationBatchSummary(periodKey, 0, DecimalMath.ZERO, null)
            }

            val journalLines = ArrayList<JournalLineInput>()
            val pendingUpdates = ArrayList<Pair<FixedAssetEntity, BigDecimal>>()
            var totalDep = DecimalMath.ZERO

            for (asset in candidates) {
                if (asset.status != FixedAssetStatus.ACTIVE) continue
                val remainingDepreciable = asset.costBase
                    .subtract(asset.salvageValueBase)
                    .subtract(asset.accumulatedDepreciationBase)
                if (!DecimalMath.isPositive(remainingDepreciable)) {
                    assetDao.updateAsset(asset.copy(status = FixedAssetStatus.FULLY_DEPRECIATED))
                    continue
                }

                val monthlyDepRaw = when (asset.depreciationMethod) {
                    DepreciationMethod.STRAIGHT_LINE -> {
                        asset.costBase.subtract(asset.salvageValueBase)
                            .divide(BigDecimal(asset.usefulLifeMonths), baseDecimals, DecimalMath.ROUNDING)
                    }
                    DepreciationMethod.DECLINING_BALANCE -> {
                        val nbv = asset.costBase.subtract(asset.accumulatedDepreciationBase)
                        nbv.multiply(asset.annualDecliningRatePercent)
                            .divide(BigDecimal("1200"), baseDecimals, DecimalMath.ROUNDING)
                    }
                }
                val depAmount = DecimalMath.scaleAmount(monthlyDepRaw.min(remainingDepreciable), baseDecimals)
                if (!DecimalMath.isPositive(depAmount)) continue

                journalLines.add(
                    JournalLineInput(
                        accountId = asset.depExpenseAccountId,
                        costCenterId = asset.costCenterId,
                        currencyCode = company.baseCurrencyCode,
                        exchangeRate = DecimalMath.ONE,
                        debitForeign = depAmount,
                        creditForeign = DecimalMath.ZERO,
                        description = "إهلاك $periodKey - ${asset.nameAr} (${asset.assetCode})"
                    )
                )
                journalLines.add(
                    JournalLineInput(
                        accountId = asset.accumDepAccountId,
                        costCenterId = asset.costCenterId,
                        currencyCode = company.baseCurrencyCode,
                        exchangeRate = DecimalMath.ONE,
                        debitForeign = DecimalMath.ZERO,
                        creditForeign = depAmount,
                        description = "مجمع إهلاك $periodKey - ${asset.assetCode}"
                    )
                )
                pendingUpdates.add(asset to DecimalMath.scaleAmount(depAmount))
                totalDep = totalDep.add(depAmount)
            }

            if (pendingUpdates.isEmpty() || journalLines.size < 2) {
                return@withTransaction DepreciationBatchSummary(periodKey, 0, DecimalMath.ZERO, null)
            }

            val mainBranchId = pendingUpdates.first().first.branchId
            val postedJe = accountingEngine.createJournalEntryInTransaction(
                CreateJournalCommand(
                    companyId = companyId,
                    branchId = mainBranchId,
                    entryDate = runDate,
                    entryType = EntryType.ADJUSTMENT,
                    documentType = DocumentType.DEPRECIATION_ENTRY,
                    currencyCode = company.baseCurrencyCode,
                    exchangeRate = DecimalMath.ONE,
                    referenceNo = "DEP-$periodKey",
                    description = "إثبات الإهلاك الشهري للأصول الثابتة - الفترة $periodKey",
                    lines = journalLines,
                    userId = actor.id,
                    postImmediately = true
                ),
                actor
            )

            for ((asset, depAmt) in pendingUpdates) {
                val newAccum = DecimalMath.scaleAmount(asset.accumulatedDepreciationBase.add(depAmt))
                val newStatus = if (asset.costBase.subtract(newAccum) <= asset.salvageValueBase) {
                    FixedAssetStatus.FULLY_DEPRECIATED
                } else {
                    FixedAssetStatus.ACTIVE
                }
                assetDao.updateAsset(
                    asset.copy(
                        accumulatedDepreciationBase = newAccum,
                        status = newStatus,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                assetDao.insertDepreciationRun(
                    AssetDepreciationRunEntity(
                        companyId = companyId,
                        assetId = asset.id,
                        periodKey = periodKey,
                        runDate = runDate,
                        depreciationAmountBase = depAmt,
                        accumulatedAfterBase = newAccum,
                        journalEntryId = postedJe.entry.id,
                        createdByUserId = actor.id
                    )
                )
            }

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.DEPRECIATION,
                    entityType = "AssetDepreciation",
                    entityId = periodKey,
                    summaryAr = "تشغيل إهلاك الفترة $periodKey لعدد ${pendingUpdates.size} أصل بإجمالي ${DecimalMath.formatMoney(totalDep)} (${postedJe.entry.entryNumber})"
                )
            )

            DepreciationBatchSummary(
                periodKey = periodKey,
                assetsDepreciatedCount = pendingUpdates.size,
                totalDepreciationBase = DecimalMath.scaleAmount(totalDep),
                journalEntry = postedJe
            )
        }
    }

    /**
     * Disposes or sells a fixed asset, writing off Cost & Accumulated Depreciation,
     * recording proceeds, and automatically posting Gain (4303) or Loss (5205) to the GL.
     */
    suspend fun disposeAsset(
        assetId: Long,
        disposalDate: Long,
        proceedsBase: BigDecimal,
        proceedsAccountId: Long?,
        userId: Long
    ): Pair<FixedAssetEntity, JournalEntryWithLines> {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_FIXED_ASSETS,
            entityType = "AssetDisposal",
            entityId = assetId.toString()
        )
        if (DecimalMath.isNegative(proceedsBase)) {
            throw AccountingException.ValidationError("قيمة البيع / التعويض لا يمكن أن تكون سالبة")
        }

        return db.withTransaction {
            val asset = assetDao.getAssetById(assetId)
                ?: throw AccountingException.EntityNotFound("الأصل الثابت #$assetId")
            if (asset.status == FixedAssetStatus.DISPOSED) {
                throw AccountingException.ValidationError("تم بيع أو استبعاد هذا الأصل (${asset.assetCode}) مسبقاً")
            }
            val company = orgDao.getCompanyById(asset.companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #${asset.companyId}")

            val proceeds = DecimalMath.scaleAmount(proceedsBase)
            val accum = asset.accumulatedDepreciationBase
            val nbv = asset.costBase.subtract(accum)
            val gainOrLoss = proceeds.subtract(nbv) // >0 gain, <0 loss

            val glLines = ArrayList<JournalLineInput>()
            if (DecimalMath.isPositive(proceeds)) {
                val cashOrBankId = proceedsAccountId
                    ?: accountDao.getAccountByCode(asset.companyId, "110201")?.id
                    ?: accountDao.getAccountByCode(asset.companyId, "110101")?.id
                    ?: throw AccountingException.ValidationError("يرجى تحديد حساب استلام متحصلات البيع")
                glLines.add(JournalLineInput(cashOrBankId, asset.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, proceeds, DecimalMath.ZERO, "متحصلات بيع ${asset.nameAr}"))
            }
            if (DecimalMath.isPositive(accum)) {
                glLines.add(JournalLineInput(asset.accumDepAccountId, asset.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, accum, DecimalMath.ZERO, "إقفال مجمع إهلاك ${asset.assetCode}"))
            }
            glLines.add(JournalLineInput(asset.assetAccountId, asset.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, asset.costBase, "استبعاد التكلفة التاريخية ${asset.assetCode}"))

            if (DecimalMath.isPositive(gainOrLoss)) {
                val gainAccId = accountDao.getAccountByCode(asset.companyId, "4303")?.id
                    ?: accountDao.getAccountByCode(asset.companyId, "4301")?.id
                    ?: throw AccountingException.EntityNotFound("حساب أرباح بيع الأصول (4303)")
                glLines.add(JournalLineInput(gainAccId, asset.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, DecimalMath.ZERO, gainOrLoss, "ربح بيع أصل ${asset.assetCode}"))
            } else if (DecimalMath.isNegative(gainOrLoss)) {
                val lossAccId = accountDao.getAccountByCode(asset.companyId, "5205")?.id
                    ?: accountDao.getAccountByCode(asset.companyId, "5201")?.id
                    ?: throw AccountingException.EntityNotFound("حساب خسائر استبعاد الأصول (5205)")
                glLines.add(JournalLineInput(lossAccId, asset.costCenterId, company.baseCurrencyCode, DecimalMath.ONE, gainOrLoss.abs(), DecimalMath.ZERO, "خسارة استبعاد أصل ${asset.assetCode}"))
            }

            val je = accountingEngine.createJournalEntryInTransaction(
                CreateJournalCommand(
                    companyId = asset.companyId,
                    branchId = asset.branchId,
                    entryDate = disposalDate,
                    entryType = EntryType.STANDARD,
                    documentType = DocumentType.ASSET_DISPOSAL,
                    currencyCode = company.baseCurrencyCode,
                    exchangeRate = DecimalMath.ONE,
                    referenceNo = asset.assetCode,
                    description = "بيع / استبعاد أصل ثابت: ${asset.nameAr} (${asset.assetCode})",
                    lines = glLines,
                    userId = actor.id,
                    postImmediately = true
                ),
                actor
            )

            val disposed = asset.copy(
                status = FixedAssetStatus.DISPOSED,
                disposalDate = disposalDate,
                disposalProceedsBase = proceeds,
                disposalJournalEntryId = je.entry.id,
                updatedAt = System.currentTimeMillis()
            )
            assetDao.updateAsset(disposed)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = asset.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.DISPOSAL,
                    entityType = "FixedAsset",
                    entityId = asset.id.toString(),
                    summaryAr = "استبعاد الأصل ${asset.nameAr} (${asset.assetCode}) بمتحصل ${DecimalMath.formatMoney(proceeds)} (${je.entry.entryNumber})"
                )
            )
            disposed to je
        }
    }
}
