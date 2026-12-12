package com.example.domain.engine

import androidx.room.withTransaction
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.OpeningBalanceBatchEntity
import com.example.data.local.entity.OpeningBalanceBatchWithLines
import com.example.data.local.entity.OpeningBalanceLineEntity
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.OpeningBalanceStatus
import com.example.data.local.enums.Permission
import java.math.BigDecimal

/**
 * Transactional engine for multi-currency Opening Balances:
 * - Saves incomplete drafts atomically without forcing premature balance
 * - Strictly blocks approval of unbalanced batches or duplicate approvals per fiscal year
 * - Atomically generates & links a real EntryType.OPENING / DocumentType.OPENING_BALANCE voucher in one transaction
 */
class OpeningBalanceEngine(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard,
    private val accountingEngine: AccountingEngine
) {
    private val orgDao = db.organizationDao()
    private val currencyDao = db.currencyDao()
    private val fiscalDao = db.fiscalDao()
    private val accountDao = db.accountDao()
    private val openingDao = db.openingBalanceDao()
    private val securityDao = db.securityDao()

    suspend fun saveDraftBatch(command: SaveOpeningBalanceCommand): OpeningBalanceBatchWithLines {
        val actor = permissionGuard.requirePermission(
            userId = command.userId,
            permission = Permission.CREATE_JOURNAL,
            companyId = command.companyId,
            entityType = "OpeningBalance"
        )
        if (command.lines.isEmpty()) {
            throw AccountingException.ValidationError("يجب إضافة سطر واحد على الأقل لحفظ مسودة الأرصدة الافتتاحية")
        }

        return accountingEngine.runInWriteTransaction {
            val company = orgDao.getCompanyById(command.companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #${command.companyId}")
            val branch = orgDao.getBranchById(command.branchId)
                ?: throw AccountingException.EntityNotFound("الفرع #${command.branchId}")
            if (branch.companyId != company.id) {
                throw AccountingException.ValidationError("الفرع المحدد لا يتبع الشركة النشطة")
            }
            val fy = fiscalDao.getFiscalYearById(command.fiscalYearId)
                ?: throw AccountingException.EntityNotFound("السنة المالية #${command.fiscalYearId}")
            if (fy.companyId != company.id) {
                throw AccountingException.ValidationError("السنة المالية لا تتبع الشركة النشطة")
            }
            if (fy.status == FiscalStatus.CLOSED) {
                throw AccountingException.FiscalYearClosed(fy.code)
            }
            if (command.asOfDate !in fy.startDate..fy.endDate) {
                throw AccountingException.ValidationError("تاريخ الأرصدة الافتتاحية يجب أن يقع ضمن نطاق السنة المالية (${fy.code})")
            }
            accountingEngine.resolveOpenPeriodInTransaction(company.id, command.asOfDate)

            val baseCurrency = currencyDao.getCurrencyByCode(company.baseCurrencyCode)
                ?: throw AccountingException.EntityNotFound("العملة الأساسية ${company.baseCurrencyCode}")

            val builtLines = buildValidatedLines(
                companyId = company.id,
                baseCurrencyCode = company.baseCurrencyCode,
                baseDecimals = baseCurrency.decimalPlaces,
                asOfDate = command.asOfDate,
                rawLines = command.lines
            )

            val totalDebit = DecimalMath.sum(builtLines.map { it.debitBase })
            val totalCredit = DecimalMath.sum(builtLines.map { it.creditBase })
            val now = System.currentTimeMillis()
            val desc = command.description.trim().ifBlank { "أرصدة افتتاحية للسنة ${fy.nameAr}" }

            val existing = command.batchId?.let { openingDao.getBatchById(it) }
            val batchId: Long
            val savedBatch: OpeningBalanceBatchEntity

            if (existing != null) {
                if (existing.companyId != company.id) {
                    throw AccountingException.ValidationError("دفعة الأرصدة الافتتاحية لا تتبع الشركة النشطة")
                }
                if (existing.status == OpeningBalanceStatus.APPROVED) {
                    throw AccountingException.OpeningBalanceAlreadyApproved(existing.batchNumber)
                }
                savedBatch = existing.copy(
                    branchId = branch.id,
                    fiscalYearId = fy.id,
                    asOfDate = command.asOfDate,
                    description = desc,
                    totalDebitBase = totalDebit,
                    totalCreditBase = totalCredit,
                    updatedAt = now
                )
                openingDao.updateBatch(savedBatch)
                openingDao.deleteLinesForBatch(existing.id)
                batchId = existing.id
            } else {
                var seq = openingDao.getBatchesForCompany(company.id).size + 1
                val yearDigits = fy.code.filter { it.isDigit() }.ifBlank { "1" }
                var batchNo = "OB-DRAFT-$yearDigits-${seq.toString().padStart(4, '0')}"
                while (openingDao.countByBatchNumber(company.id, batchNo) > 0) {
                    seq++
                    batchNo = "OB-DRAFT-$yearDigits-${seq.toString().padStart(4, '0')}"
                }
                val newBatch = OpeningBalanceBatchEntity(
                    companyId = company.id,
                    branchId = branch.id,
                    fiscalYearId = fy.id,
                    batchNumber = batchNo,
                    asOfDate = command.asOfDate,
                    description = desc,
                    totalDebitBase = totalDebit,
                    totalCreditBase = totalCredit,
                    status = OpeningBalanceStatus.DRAFT,
                    createdByUserId = actor.id,
                    createdAt = now,
                    updatedAt = now
                )
                batchId = openingDao.insertBatch(newBatch)
                savedBatch = newBatch.copy(id = batchId)
            }

            val finalLines = builtLines.mapIndexed { idx, line ->
                line.copy(batchId = batchId, lineOrder = idx + 1)
            }
            openingDao.insertLines(finalLines)

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = company.id,
                    userId = actor.id,
                    username = actor.username,
                    action = if (existing != null) AuditAction.UPDATE else AuditAction.CREATE,
                    entityType = "OpeningBalance",
                    entityId = batchId.toString(),
                    summaryAr = "حفظ مسودة الأرصدة الافتتاحية ${savedBatch.batchNumber} (${finalLines.size} حساب)"
                )
            )
            OpeningBalanceBatchWithLines(savedBatch, finalLines)
        }
    }

    /**
     * Approves an opening balance batch ONLY when debitBase == creditBase > 0,
     * prevents duplicate approval (same batch or another approved batch for the same fiscal year),
     * and atomically generates & links a real EntryType.OPENING voucher in a single transaction.
     */
    suspend fun approveBatch(
        batchId: Long,
        postOpeningEntry: Boolean = true,
        userId: Long
    ): OpeningBalanceBatchWithLines {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = if (postOpeningEntry) Permission.POST_JOURNAL else Permission.CREATE_JOURNAL,
            entityType = "OpeningBalance",
            entityId = batchId.toString()
        )
        if (postOpeningEntry) {
            permissionGuard.requirePermission(
                userId = userId,
                permission = Permission.CREATE_JOURNAL,
                entityType = "OpeningBalance",
                entityId = batchId.toString()
            )
        }

        return accountingEngine.runInWriteTransaction {
            val batch = openingDao.getBatchById(batchId)
                ?: throw AccountingException.EntityNotFound("دفعة الأرصدة الافتتاحية #$batchId")
            if (batch.status == OpeningBalanceStatus.APPROVED) {
                throw AccountingException.OpeningBalanceAlreadyApproved(batch.batchNumber)
            }

            val existingApprovedForYear = openingDao.getApprovedBatchForFiscalYear(batch.companyId, batch.fiscalYearId)
            if (existingApprovedForYear != null && existingApprovedForYear.id != batch.id) {
                throw AccountingException.OpeningBalanceAlreadyApproved(existingApprovedForYear.batchNumber)
            }

            val fy = fiscalDao.getFiscalYearById(batch.fiscalYearId)
                ?: throw AccountingException.EntityNotFound("السنة المالية #${batch.fiscalYearId}")
            if (fy.status == FiscalStatus.CLOSED) {
                throw AccountingException.FiscalYearClosed(fy.code)
            }
            if (batch.asOfDate !in fy.startDate..fy.endDate) {
                throw AccountingException.ValidationError("تاريخ الأرصدة الافتتاحية لا يقع ضمن نطاق السنة المالية (${fy.code})")
            }

            val lines = openingDao.getLinesForBatch(batchId)
            if (lines.size < 2) {
                throw AccountingException.OpeningBalanceMinimumLinesRequired()
            }

            val company = orgDao.getCompanyById(batch.companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #${batch.companyId}")

            // Re-validate active postable status, company ownership, currency, and amounts before approval
            for ((idx, line) in lines.withIndex()) {
                val lineNum = idx + 1
                val acc = accountDao.getAccountById(line.accountId)
                    ?: throw AccountingException.EntityNotFound("الحساب #${line.accountId}")
                if (acc.companyId != batch.companyId) {
                    throw AccountingException.ValidationError("الحساب ${acc.code} لا يتبع الشركة المحددة")
                }
                if (!acc.isActive) throw AccountingException.InactiveAccount(acc.code)
                if (!acc.isPostable) throw AccountingException.NonPostableAccount(acc.code, acc.nameAr)
                if (acc.currencyCode != null && acc.currencyCode != line.currencyCode) {
                    throw AccountingException.CurrencyMismatch(acc.code, acc.currencyCode, line.currencyCode)
                }
                if (!DecimalMath.isPositive(line.debitBase) && !DecimalMath.isPositive(line.creditBase)) {
                    throw AccountingException.InvalidLineAmount(lineNum)
                }
            }

            val totalDebit = DecimalMath.sum(lines.map { it.debitBase })
            val totalCredit = DecimalMath.sum(lines.map { it.creditBase })
            if (!DecimalMath.isBalanced(totalDebit, totalCredit)) {
                throw AccountingException.UnbalancedOpeningBalance(totalDebit, totalCredit)
            }

            // Generate the real linked EntryType.OPENING voucher atomically inside the SAME DB transaction
            val linkedJournal = accountingEngine.createJournalEntryInTransaction(
                CreateJournalCommand(
                    companyId = batch.companyId,
                    branchId = batch.branchId,
                    entryDate = batch.asOfDate,
                    entryType = EntryType.OPENING,
                    documentType = DocumentType.OPENING_BALANCE,
                    currencyCode = company.baseCurrencyCode,
                    referenceNo = batch.batchNumber,
                    description = "قيد افتتاحي معتمد - ${batch.description}",
                    lines = lines.map { l ->
                        JournalLineInput(
                            accountId = l.accountId,
                            costCenterId = null,
                            currencyCode = l.currencyCode,
                            exchangeRate = l.exchangeRate,
                            debitForeign = l.debitForeign,
                            creditForeign = l.creditForeign,
                            description = l.notes.ifBlank { "رصيد افتتاحي" }
                        )
                    },
                    userId = userId,
                    postImmediately = postOpeningEntry
                ),
                actor
            )

            val now = System.currentTimeMillis()
            val updatedRows = openingDao.markBatchApprovedIfDraft(
                batchId = batch.id,
                totalDebitBase = totalDebit,
                totalCreditBase = totalCredit,
                linkedJournalEntryId = linkedJournal.entry.id,
                linkedEntryNumber = linkedJournal.entry.entryNumber,
                approvedByUserId = actor.id,
                approvedAt = now,
                updatedAt = now
            )
            if (updatedRows != 1) {
                throw AccountingException.OpeningBalanceAlreadyApproved(batch.batchNumber)
            }

            val approvedBatch = batch.copy(
                totalDebitBase = totalDebit,
                totalCreditBase = totalCredit,
                status = OpeningBalanceStatus.APPROVED,
                linkedJournalEntryId = linkedJournal.entry.id,
                linkedEntryNumber = linkedJournal.entry.entryNumber,
                approvedByUserId = actor.id,
                approvedAt = now,
                updatedAt = now
            )

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = batch.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.APPROVE,
                    entityType = "OpeningBalance",
                    entityId = batch.id.toString(),
                    summaryAr = "اعتماد الأرصدة الافتتاحية ${batch.batchNumber} وربطها بالقيد الافتتاحي ${linkedJournal.entry.entryNumber} بمبلغ ${DecimalMath.formatMoney(totalDebit)} ${company.baseCurrencyCode}"
                )
            )
            OpeningBalanceBatchWithLines(approvedBatch, lines)
        }
    }

    suspend fun deleteDraftBatch(batchId: Long, userId: Long) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.CREATE_JOURNAL,
            entityType = "OpeningBalance",
            entityId = batchId.toString()
        )
        accountingEngine.runInWriteTransaction {
            val batch = openingDao.getBatchById(batchId)
                ?: throw AccountingException.EntityNotFound("دفعة الأرصدة #$batchId")
            if (batch.status == OpeningBalanceStatus.APPROVED) {
                throw AccountingException.OpeningBalanceAlreadyApproved(batch.batchNumber)
            }
            val deleted = openingDao.deleteDraftBatchIfDraft(batchId)
            if (deleted != 1) {
                throw AccountingException.OpeningBalanceAlreadyApproved(batch.batchNumber)
            }
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = batch.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.DELETE,
                    entityType = "OpeningBalance",
                    entityId = batchId.toString(),
                    summaryAr = "حذف مسودة الأرصدة الافتتاحية ${batch.batchNumber}"
                )
            )
        }
    }

    private suspend fun buildValidatedLines(
        companyId: Long,
        baseCurrencyCode: String,
        baseDecimals: Int,
        asOfDate: Long,
        rawLines: List<OpeningBalanceLineInput>
    ): List<OpeningBalanceLineEntity> {
        val result = ArrayList<OpeningBalanceLineEntity>(rawLines.size)
        for ((index, raw) in rawLines.withIndex()) {
            val lineNum = index + 1
            val debitF = DecimalMath.scaleAmount(raw.debitForeign)
            val creditF = DecimalMath.scaleAmount(raw.creditForeign)
            if (DecimalMath.isNegative(debitF) || DecimalMath.isNegative(creditF)) {
                throw AccountingException.InvalidLineAmount(lineNum)
            }
            val hasDebit = DecimalMath.isPositive(debitF)
            val hasCredit = DecimalMath.isPositive(creditF)
            if (hasDebit == hasCredit) {
                throw AccountingException.InvalidLineAmount(lineNum)
            }

            val acc = accountDao.getAccountById(raw.accountId)
                ?: throw AccountingException.EntityNotFound("الحساب #${raw.accountId}")
            if (acc.companyId != companyId) {
                throw AccountingException.ValidationError("الحساب ${acc.code} لا يتبع الشركة المحددة")
            }
            if (!acc.isActive) throw AccountingException.InactiveAccount(acc.code)
            if (!acc.isPostable) throw AccountingException.NonPostableAccount(acc.code, acc.nameAr)

            val lineCurrency = raw.currencyCode.ifBlank { acc.currencyCode ?: baseCurrencyCode }
            val currencyEntity = currencyDao.getCurrencyByCode(lineCurrency)
                ?: throw AccountingException.EntityNotFound("العملة $lineCurrency")
            if (!currencyEntity.isActive) {
                throw AccountingException.ValidationError("العملة ($lineCurrency) غير مفعلة")
            }
            if (acc.currencyCode != null && acc.currencyCode != lineCurrency) {
                throw AccountingException.CurrencyMismatch(acc.code, acc.currencyCode, lineCurrency)
            }

            val rate = when {
                lineCurrency == baseCurrencyCode -> DecimalMath.ONE
                raw.exchangeRate != null && DecimalMath.isPositive(raw.exchangeRate) ->
                    DecimalMath.scaleRate(raw.exchangeRate)
                raw.exchangeRate != null && !DecimalMath.isPositive(raw.exchangeRate) ->
                    throw AccountingException.ValidationError("سعر الصرف للسطر رقم $lineNum يجب أن يكون أكبر من صفر")
                else -> accountingEngine.resolveHistoricalRate(companyId, lineCurrency, baseCurrencyCode, asOfDate)
            }

            val debitB = if (hasDebit) DecimalMath.convertToBase(debitF, rate, baseDecimals) else DecimalMath.ZERO
            val creditB = if (hasCredit) DecimalMath.convertToBase(creditF, rate, baseDecimals) else DecimalMath.ZERO
            if ((hasDebit && !DecimalMath.isPositive(debitB)) ||
                (hasCredit && !DecimalMath.isPositive(creditB))
            ) {
                throw AccountingException.InvalidLineAmount(lineNum)
            }

            result.add(
                OpeningBalanceLineEntity(
                    batchId = 0,
                    lineOrder = lineNum,
                    accountId = acc.id,
                    currencyCode = lineCurrency,
                    exchangeRate = rate,
                    debitForeign = debitF,
                    creditForeign = creditF,
                    debitBase = debitB,
                    creditBase = creditB,
                    notes = raw.notes.trim()
                )
            )
        }
        return result
    }
}
