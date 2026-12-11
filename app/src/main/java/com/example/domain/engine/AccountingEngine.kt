package com.example.domain.engine

import androidx.room.withTransaction
import com.example.core.date.DateUtils
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AccountingDocumentEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.DocumentSequenceEntity
import com.example.data.local.entity.FiscalPeriodEntity
import com.example.data.local.entity.FiscalYearEntity
import com.example.data.local.entity.JournalEntryEntity
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.entity.JournalLineEntity
import com.example.data.local.entity.OpeningBalanceBatchEntity
import com.example.data.local.entity.OpeningBalanceBatchWithLines
import com.example.data.local.entity.OpeningBalanceLineEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.enums.AccountType
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.DocumentStatus
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.FiscalStatus
import com.example.data.local.enums.NormalBalance
import com.example.data.local.enums.OpeningBalanceStatus
import com.example.data.local.enums.Permission
import java.math.BigDecimal
import java.util.Calendar
import java.util.TimeZone

class AccountingEngine(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard
) {
    private val orgDao = db.organizationDao()
    private val currencyDao = db.currencyDao()
    private val fiscalDao = db.fiscalDao()
    private val accountDao = db.accountDao()
    private val journalDao = db.journalDao()
    private val securityDao = db.securityDao()
    private val openingDao = db.openingBalanceDao()

    suspend fun resolveHistoricalRate(
        companyId: Long,
        fromCurrencyCode: String,
        toCurrencyCode: String,
        asOfDate: Long
    ): BigDecimal {
        if (fromCurrencyCode == toCurrencyCode) return DecimalMath.ONE
        val rateEntity = currencyDao.getHistoricalRate(
            companyId = companyId,
            fromCode = fromCurrencyCode,
            toCode = toCurrencyCode,
            asOfDate = asOfDate
        ) ?: throw AccountingException.MissingExchangeRate(fromCurrencyCode, toCurrencyCode)
        return DecimalMath.scaleRate(rateEntity.rate)
    }

    suspend fun createJournalEntry(command: CreateJournalCommand): JournalEntryWithLines {
        val actor = permissionGuard.requirePermission(
            userId = command.userId,
            permission = Permission.CREATE_JOURNAL,
            companyId = command.companyId,
            entityType = "JournalEntry"
        )
        if (command.postImmediately) {
            permissionGuard.requirePermission(
                userId = command.userId,
                permission = Permission.POST_JOURNAL,
                companyId = command.companyId,
                entityType = "JournalEntry"
            )
        }

        return db.withTransaction {
            createJournalEntryInTransaction(command, actor)
        }
    }

    /**
     * Reusable atomic posting core for both manual entries and ERP modules (invoices, vouchers,
     * manufacturing, fixed asset depreciation/disposals, stock adjustments, FX revaluation).
     * Must be invoked inside db.withTransaction.
     */
    internal suspend fun createJournalEntryInTransaction(
        command: CreateJournalCommand,
        actor: UserEntity
    ): JournalEntryWithLines {
        val company = orgDao.getCompanyById(command.companyId)
            ?: throw AccountingException.EntityNotFound("الشركة #${command.companyId}")
        val branch = orgDao.getBranchById(command.branchId)
            ?: throw AccountingException.EntityNotFound("الفرع #${command.branchId}")
        if (branch.companyId != company.id) {
            throw AccountingException.ValidationError("الفرع المحدد لا يتبع هذه الشركة")
        }

        val baseCurrency = currencyDao.getCurrencyByCode(company.baseCurrencyCode)
            ?: throw AccountingException.EntityNotFound("العملة الأساسية ${company.baseCurrencyCode}")

        val (fiscalYear, period) = resolveOpenPeriod(company.id, command.entryDate)

        val headerRate = if (command.exchangeRate != null && DecimalMath.isPositive(command.exchangeRate)) {
            DecimalMath.scaleRate(command.exchangeRate)
        } else {
            resolveHistoricalRate(
                companyId = company.id,
                fromCurrencyCode = command.currencyCode,
                toCurrencyCode = company.baseCurrencyCode,
                asOfDate = command.entryDate
            )
        }

        val validatedLines = validateAndBuildLines(
            companyId = company.id,
            baseCurrencyCode = company.baseCurrencyCode,
            baseDecimals = baseCurrency.decimalPlaces,
            entryDate = command.entryDate,
            rawLines = command.lines,
            headerCurrency = command.currencyCode,
            headerRate = headerRate
        )

        val totalDebitBase = DecimalMath.sum(validatedLines.map { it.debitBase })
        val totalCreditBase = DecimalMath.sum(validatedLines.map { it.creditBase })

        if (command.postImmediately && !DecimalMath.isBalanced(totalDebitBase, totalCreditBase)) {
            throw AccountingException.UnbalancedEntry(totalDebitBase, totalCreditBase)
        }

        val docNumber = nextSequenceNumber(company.id, command.documentType, fiscalYear.code)
        val entryNumber = if (command.documentType == DocumentType.JOURNAL_VOUCHER) {
            docNumber
        } else {
            nextSequenceNumber(company.id, DocumentType.JOURNAL_VOUCHER, fiscalYear.code)
        }

        val now = System.currentTimeMillis()
        val docEntity = AccountingDocumentEntity(
            companyId = company.id,
            branchId = branch.id,
            documentType = command.documentType,
            documentNumber = docNumber,
            documentDate = command.entryDate,
            currencyCode = command.currencyCode,
            exchangeRate = headerRate,
            totalAmount = totalDebitBase,
            status = if (command.postImmediately) DocumentStatus.POSTED else DocumentStatus.DRAFT,
            journalEntryId = null,
            referenceNo = command.referenceNo?.takeIf { it.isNotBlank() },
            description = command.description.ifBlank { command.documentType.labelAr },
            createdByUserId = actor.id,
            createdAt = now,
            postedByUserId = if (command.postImmediately) actor.id else null,
            postedAt = if (command.postImmediately) now else null
        )
        val docId = journalDao.insertDocument(docEntity)

        val entryEntity = JournalEntryEntity(
            companyId = company.id,
            branchId = branch.id,
            fiscalYearId = fiscalYear.id,
            fiscalPeriodId = period.id,
            documentId = docId,
            entryNumber = entryNumber,
            entryDate = command.entryDate,
            entryType = command.entryType,
            currencyCode = command.currencyCode,
            exchangeRate = headerRate,
            totalDebitBase = totalDebitBase,
            totalCreditBase = totalCreditBase,
            description = command.description.ifBlank { command.documentType.labelAr },
            status = if (command.postImmediately) EntryStatus.POSTED else EntryStatus.DRAFT,
            createdByUserId = actor.id,
            createdAt = now,
            postedByUserId = if (command.postImmediately) actor.id else null,
            postedAt = if (command.postImmediately) now else null
        )
        val entryId = journalDao.insertEntry(entryEntity)

        journalDao.updateDocument(docEntity.copy(id = docId, journalEntryId = entryId))

        val finalLines = validatedLines.mapIndexed { idx, line ->
            line.copy(journalEntryId = entryId, lineOrder = idx + 1)
        }
        journalDao.insertLines(finalLines)

        securityDao.insertAuditLog(
            AuditLogEntity(
                companyId = company.id,
                userId = actor.id,
                username = actor.username,
                action = if (command.postImmediately) AuditAction.POST else AuditAction.CREATE,
                entityType = "JournalEntry",
                entityId = entryId.toString(),
                summaryAr = if (command.postImmediately) {
                    "إنشاء وترحيل القيد رقم $entryNumber بمبلغ ${DecimalMath.formatMoney(totalDebitBase)} ${company.baseCurrencyCode}"
                } else {
                    "حفظ مسودة القيد رقم $entryNumber بمبلغ ${DecimalMath.formatMoney(totalDebitBase)} ${company.baseCurrencyCode}"
                }
            )
        )

        return JournalEntryWithLines(entryEntity.copy(id = entryId), finalLines)
    }

    internal suspend fun allocateNextDocNumberInTransaction(
        companyId: Long,
        docType: DocumentType,
        yearCode: String
    ): String = nextSequenceNumber(companyId, docType, yearCode)

    internal suspend fun resolveOpenPeriodInTransaction(
        companyId: Long,
        date: Long
    ): Pair<FiscalYearEntity, FiscalPeriodEntity> = resolveOpenPeriod(companyId, date)

    suspend fun updateDraftEntry(
        entryId: Long,
        entryDate: Long,
        description: String,
        lines: List<JournalLineInput>,
        userId: Long
    ): JournalEntryWithLines {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.CREATE_JOURNAL,
            entityType = "JournalEntry",
            entityId = entryId.toString()
        )

        return db.withTransaction {
            val existing = journalDao.getEntryById(entryId)
                ?: throw AccountingException.EntityNotFound("القيد #$entryId")

            if (existing.status != EntryStatus.DRAFT) {
                throw AccountingException.EntryAlreadyPosted(existing.entryNumber)
            }

            val company = orgDao.getCompanyById(existing.companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #${existing.companyId}")
            val baseCurrency = currencyDao.getCurrencyByCode(company.baseCurrencyCode)
                ?: throw AccountingException.EntityNotFound("العملة الأساسية")

            val (fiscalYear, period) = resolveOpenPeriod(company.id, entryDate)

            val validatedLines = validateAndBuildLines(
                companyId = company.id,
                baseCurrencyCode = company.baseCurrencyCode,
                baseDecimals = baseCurrency.decimalPlaces,
                entryDate = entryDate,
                rawLines = lines,
                headerCurrency = existing.currencyCode,
                headerRate = existing.exchangeRate
            )

            val totalDebit = DecimalMath.sum(validatedLines.map { it.debitBase })
            val totalCredit = DecimalMath.sum(validatedLines.map { it.creditBase })
            val now = System.currentTimeMillis()

            val updatedEntry = existing.copy(
                fiscalYearId = fiscalYear.id,
                fiscalPeriodId = period.id,
                entryDate = entryDate,
                description = description.ifBlank { existing.description },
                totalDebitBase = totalDebit,
                totalCreditBase = totalCredit,
                updatedAt = now
            )
            journalDao.updateEntry(updatedEntry)
            journalDao.deleteLinesForEntry(entryId)
            val savedLines = validatedLines.mapIndexed { idx, line ->
                line.copy(journalEntryId = entryId, lineOrder = idx + 1)
            }
            journalDao.insertLines(savedLines)

            existing.documentId?.let { docId ->
                journalDao.getDocumentById(docId)?.let { doc ->
                    journalDao.updateDocument(
                        doc.copy(
                            documentDate = entryDate,
                            totalAmount = totalDebit,
                            description = updatedEntry.description,
                            updatedAt = now
                        )
                    )
                }
            }

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = company.id,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.UPDATE,
                    entityType = "JournalEntry",
                    entityId = entryId.toString(),
                    summaryAr = "تعديل مسودة القيد رقم ${existing.entryNumber}"
                )
            )
            JournalEntryWithLines(updatedEntry, savedLines)
        }
    }

    suspend fun deleteDraftEntry(entryId: Long, userId: Long) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.CREATE_JOURNAL,
            entityType = "JournalEntry",
            entityId = entryId.toString()
        )

        db.withTransaction {
            val existing = journalDao.getEntryById(entryId)
                ?: throw AccountingException.EntityNotFound("القيد #$entryId")

            if (existing.status != EntryStatus.DRAFT) {
                throw AccountingException.EntryAlreadyPosted(existing.entryNumber)
            }

            val docId = existing.documentId
            journalDao.deleteEntryById(entryId)

            if (docId != null) {
                journalDao.getDocumentById(docId)?.let { doc ->
                    journalDao.updateDocument(
                        doc.copy(
                            status = DocumentStatus.CANCELLED,
                            journalEntryId = null,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = existing.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.DELETE,
                    entityType = "JournalEntry",
                    entityId = entryId.toString(),
                    summaryAr = "حذف مسودة القيد رقم ${existing.entryNumber}"
                )
            )
        }
    }

    suspend fun postJournalEntry(entryId: Long, userId: Long): JournalEntryWithLines {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.POST_JOURNAL,
            entityType = "JournalEntry",
            entityId = entryId.toString()
        )

        return db.withTransaction {
            val entry = journalDao.getEntryById(entryId)
                ?: throw AccountingException.EntityNotFound("القيد #$entryId")

            if (entry.status != EntryStatus.DRAFT) {
                throw AccountingException.DocumentAlreadyPosted(entry.entryNumber)
            }

            val lines = journalDao.getLinesForEntry(entryId)
            if (lines.size < 2) {
                throw AccountingException.MinimumLinesRequired()
            }

            resolveOpenPeriod(entry.companyId, entry.entryDate)

            for (line in lines) {
                val acc = accountDao.getAccountById(line.accountId)
                    ?: throw AccountingException.EntityNotFound("الحساب #${line.accountId}")
                if (!acc.isActive) throw AccountingException.InactiveAccount(acc.code)
                if (!acc.isPostable) throw AccountingException.NonPostableAccount(acc.code, acc.nameAr)
                if (acc.requireCostCenter && line.costCenterId == null) {
                    throw AccountingException.CostCenterRequired(acc.code)
                }
            }

            val totalDebit = DecimalMath.sum(lines.map { it.debitBase })
            val totalCredit = DecimalMath.sum(lines.map { it.creditBase })
            if (!DecimalMath.isBalanced(totalDebit, totalCredit)) {
                throw AccountingException.UnbalancedEntry(totalDebit, totalCredit)
            }

            val now = System.currentTimeMillis()
            if (entry.documentId != null) {
                val doc = journalDao.getDocumentById(entry.documentId)
                    ?: throw AccountingException.EntityNotFound("المستند #${entry.documentId}")
                if (doc.status != DocumentStatus.DRAFT) {
                    throw AccountingException.DocumentAlreadyPosted(doc.documentNumber)
                }
                journalDao.updateDocument(
                    doc.copy(
                        status = DocumentStatus.POSTED,
                        journalEntryId = entry.id,
                        postedByUserId = actor.id,
                        postedAt = now,
                        updatedAt = now
                    )
                )
            }

            val postedEntry = entry.copy(
                totalDebitBase = totalDebit,
                totalCreditBase = totalCredit,
                status = EntryStatus.POSTED,
                postedByUserId = actor.id,
                postedAt = now,
                updatedAt = now
            )
            journalDao.updateEntry(postedEntry)

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = entry.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.POST,
                    entityType = "JournalEntry",
                    entityId = entry.id.toString(),
                    summaryAr = "ترحيل القيد رقم ${entry.entryNumber} بمبلغ ${DecimalMath.formatMoney(totalDebit)}"
                )
            )
            JournalEntryWithLines(postedEntry, lines)
        }
    }

    suspend fun postDocument(documentId: Long, userId: Long): JournalEntryWithLines {
        val doc = journalDao.getDocumentById(documentId)
            ?: throw AccountingException.EntityNotFound("المستند #$documentId")
        if (doc.status != DocumentStatus.DRAFT) {
            throw AccountingException.DocumentAlreadyPosted(doc.documentNumber)
        }
        val entryId = doc.journalEntryId
            ?: throw AccountingException.EntityNotFound("القيد المرتبط بالمستند ${doc.documentNumber}")
        return postJournalEntry(entryId, userId)
    }

    suspend fun reverseJournalEntry(
        entryId: Long,
        reason: String,
        reversalDate: Long,
        userId: Long
    ): JournalEntryWithLines {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.REVERSE_JOURNAL,
            entityType = "JournalEntry",
            entityId = entryId.toString()
        )
        if (reason.isBlank()) {
            throw AccountingException.ValidationError("يجب إدخال سبب واضح لإصدار القيد العكسي")
        }

        return db.withTransaction {
            val original = journalDao.getEntryById(entryId)
                ?: throw AccountingException.EntityNotFound("القيد #$entryId")

            when (original.status) {
                EntryStatus.DRAFT -> throw AccountingException.CannotReverseEntry(
                    original.entryNumber,
                    "لا يمكن عكس مسودة غير مرحلة؛ يمكنك تعديلها أو حذفها مباشرة"
                )
                EntryStatus.REVERSED -> throw AccountingException.CannotReverseEntry(
                    original.entryNumber,
                    "تم عكس هذا القيد مسبقاً بالقيد رقم #${original.reversedByEntryId}"
                )
                EntryStatus.POSTED -> Unit
            }

            val originalLines = journalDao.getLinesForEntry(entryId)
            val (fiscalYear, period) = resolveOpenPeriod(original.companyId, reversalDate)

            val revDocNumber = nextSequenceNumber(
                original.companyId,
                DocumentType.REVERSAL_ENTRY,
                fiscalYear.code
            )
            val now = System.currentTimeMillis()

            val revDoc = AccountingDocumentEntity(
                companyId = original.companyId,
                branchId = original.branchId,
                documentType = DocumentType.REVERSAL_ENTRY,
                documentNumber = revDocNumber,
                documentDate = reversalDate,
                currencyCode = original.currencyCode,
                exchangeRate = original.exchangeRate,
                totalAmount = original.totalDebitBase,
                status = DocumentStatus.POSTED,
                journalEntryId = null,
                referenceNo = original.entryNumber,
                description = "قيد عكسي للقيد ${original.entryNumber}: ${reason.trim()}",
                createdByUserId = actor.id,
                createdAt = now,
                postedByUserId = actor.id,
                postedAt = now
            )
            val revDocId = journalDao.insertDocument(revDoc)

            val revEntry = JournalEntryEntity(
                companyId = original.companyId,
                branchId = original.branchId,
                fiscalYearId = fiscalYear.id,
                fiscalPeriodId = period.id,
                documentId = revDocId,
                entryNumber = revDocNumber,
                entryDate = reversalDate,
                entryType = EntryType.REVERSAL,
                currencyCode = original.currencyCode,
                exchangeRate = original.exchangeRate,
                totalDebitBase = original.totalCreditBase,
                totalCreditBase = original.totalDebitBase,
                description = "قيد عكسي للقيد ${original.entryNumber}: ${reason.trim()}",
                status = EntryStatus.POSTED,
                reversedEntryId = original.id,
                createdByUserId = actor.id,
                createdAt = now,
                postedByUserId = actor.id,
                postedAt = now
            )
            val revEntryId = journalDao.insertEntry(revEntry)
            journalDao.updateDocument(revDoc.copy(id = revDocId, journalEntryId = revEntryId))

            val reversedLines = originalLines.mapIndexed { idx, line ->
                JournalLineEntity(
                    journalEntryId = revEntryId,
                    lineOrder = idx + 1,
                    accountId = line.accountId,
                    costCenterId = line.costCenterId,
                    currencyCode = line.currencyCode,
                    exchangeRate = line.exchangeRate,
                    debitForeign = line.creditForeign,
                    creditForeign = line.debitForeign,
                    debitBase = line.creditBase,
                    creditBase = line.debitBase,
                    description = "عكس: ${line.description}".trim()
                )
            }
            journalDao.insertLines(reversedLines)

            journalDao.updateEntry(
                original.copy(
                    status = EntryStatus.REVERSED,
                    reversedByEntryId = revEntryId,
                    updatedAt = now
                )
            )

            original.documentId?.let { origDocId ->
                journalDao.getDocumentById(origDocId)?.let { origDoc ->
                    journalDao.updateDocument(
                        origDoc.copy(status = DocumentStatus.REVERSED, updatedAt = now)
                    )
                }
            }

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = original.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.REVERSE,
                    entityType = "JournalEntry",
                    entityId = revEntryId.toString(),
                    summaryAr = "إصدار قيد عكسي رقم $revDocNumber لعكس القيد ${original.entryNumber} - السبب: ${reason.trim()}"
                )
            )
            JournalEntryWithLines(revEntry.copy(id = revEntryId), reversedLines)
        }
    }

    /**
     * Revalues a foreign-currency account (e.g. USD cashbox/bank) against current/target FX rate
     * using base-currency adjustment so foreign currency balance remains intact while SAR base value adjusts.
     */
    suspend fun postFxRevaluation(
        companyId: Long,
        branchId: Long,
        accountId: Long,
        foreignCurrencyCode: String,
        newRate: BigDecimal,
        revaluationDate: Long,
        userId: Long
    ): FxRevaluationResult {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_EXCHANGE_RATES,
            companyId = companyId,
            entityType = "FxRevaluation"
        )
        if (!DecimalMath.isPositive(newRate)) {
            throw AccountingException.ValidationError("سعر الصرف الجديد يجب أن يكون أكبر من صفر")
        }

        return db.withTransaction {
            val company = orgDao.getCompanyById(companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #$companyId")
            if (foreignCurrencyCode == company.baseCurrencyCode) {
                throw AccountingException.ValidationError("اختر عملة أجنبية مختلفة عن عملة الأساس (${company.baseCurrencyCode})")
            }
            val account = accountDao.getAccountById(accountId)
                ?: throw AccountingException.EntityNotFound("الحساب #$accountId")
            if (!account.isPostable || !account.isActive) {
                throw AccountingException.NonPostableAccount(account.code, account.nameAr)
            }
            val baseDecimals = currencyDao.getCurrencyByCode(company.baseCurrencyCode)?.decimalPlaces ?: 2
            val (fy, period) = resolveOpenPeriod(companyId, revaluationDate)

            val postedLines = journalDao.getPostedLinesForAccount(companyId, accountId)
                .filter { it.currencyCode == foreignCurrencyCode }

            var foreignNet = DecimalMath.ZERO
            var bookBaseNet = DecimalMath.ZERO
            for (line in postedLines) {
                foreignNet = foreignNet.add(line.debitForeign).subtract(line.creditForeign)
                bookBaseNet = bookBaseNet.add(line.debitBase).subtract(line.creditBase)
            }

            if (DecimalMath.isZero(foreignNet)) {
                return@withTransaction FxRevaluationResult(
                    accountId = accountId,
                    previousBaseValuation = DecimalMath.scaleAmount(bookBaseNet, baseDecimals),
                    newBaseValuation = DecimalMath.scaleAmount(bookBaseNet, baseDecimals),
                    differenceBase = DecimalMath.ZERO,
                    isGain = true,
                    journalEntry = null
                )
            }

            val scaledRate = DecimalMath.scaleRate(newRate)
            val revaluedBase = DecimalMath.convertToBase(foreignNet, scaledRate, baseDecimals)
            val diff = revaluedBase.subtract(bookBaseNet)
            if (DecimalMath.isZero(diff)) {
                return@withTransaction FxRevaluationResult(
                    accountId = accountId,
                    previousBaseValuation = bookBaseNet,
                    newBaseValuation = revaluedBase,
                    differenceBase = DecimalMath.ZERO,
                    isGain = true,
                    journalEntry = null
                )
            }

            val isGain = DecimalMath.isPositive(diff)
            val absDiff = diff.abs()
            val fxGainAcc = accountDao.getAccountByCode(companyId, "4302")
                ?: accountDao.getAccountByCode(companyId, "4301")
                ?: throw AccountingException.EntityNotFound("حساب أرباح فروق العملة (4302)")
            val fxLossAcc = accountDao.getAccountByCode(companyId, "5203")
                ?: accountDao.getAccountByCode(companyId, "5201")
                ?: throw AccountingException.EntityNotFound("حساب خسائر فروق العملة (5203)")

            val docNumber = nextSequenceNumber(companyId, DocumentType.FX_REVALUATION, fy.code)
            val now = System.currentTimeMillis()
            val desc = "تسوية وإعادة تقييم عملة $foreignCurrencyCode للحساب ${account.code} بسعر ${DecimalMath.formatRate(scaledRate)}"

            val doc = AccountingDocumentEntity(
                companyId = companyId,
                branchId = branchId,
                documentType = DocumentType.FX_REVALUATION,
                documentNumber = docNumber,
                documentDate = revaluationDate,
                currencyCode = company.baseCurrencyCode,
                exchangeRate = DecimalMath.ONE,
                totalAmount = absDiff,
                status = DocumentStatus.POSTED,
                journalEntryId = null,
                referenceNo = foreignCurrencyCode,
                description = desc,
                createdByUserId = actor.id,
                createdAt = now,
                postedByUserId = actor.id,
                postedAt = now
            )
            val docId = journalDao.insertDocument(doc)

            val entry = JournalEntryEntity(
                companyId = companyId,
                branchId = branchId,
                fiscalYearId = fy.id,
                fiscalPeriodId = period.id,
                documentId = docId,
                entryNumber = docNumber,
                entryDate = revaluationDate,
                entryType = EntryType.ADJUSTMENT,
                currencyCode = company.baseCurrencyCode,
                exchangeRate = DecimalMath.ONE,
                totalDebitBase = absDiff,
                totalCreditBase = absDiff,
                description = desc,
                status = EntryStatus.POSTED,
                createdByUserId = actor.id,
                createdAt = now,
                postedByUserId = actor.id,
                postedAt = now
            )
            val entryId = journalDao.insertEntry(entry)
            journalDao.updateDocument(doc.copy(id = docId, journalEntryId = entryId))

            val lines = if (isGain) {
                listOf(
                    JournalLineEntity(
                        journalEntryId = entryId, lineOrder = 1, accountId = account.id, costCenterId = null,
                        currencyCode = foreignCurrencyCode, exchangeRate = scaledRate,
                        debitForeign = DecimalMath.ZERO, creditForeign = DecimalMath.ZERO,
                        debitBase = absDiff, creditBase = DecimalMath.ZERO,
                        description = "زيادة تقييم رصيد $foreignCurrencyCode"
                    ),
                    JournalLineEntity(
                        journalEntryId = entryId, lineOrder = 2, accountId = fxGainAcc.id, costCenterId = null,
                        currencyCode = company.baseCurrencyCode, exchangeRate = DecimalMath.ONE,
                        debitForeign = DecimalMath.ZERO, creditForeign = absDiff,
                        debitBase = DecimalMath.ZERO, creditBase = absDiff,
                        description = "ربح فروق عملة"
                    )
                )
            } else {
                listOf(
                    JournalLineEntity(
                        journalEntryId = entryId, lineOrder = 1, accountId = fxLossAcc.id, costCenterId = null,
                        currencyCode = company.baseCurrencyCode, exchangeRate = DecimalMath.ONE,
                        debitForeign = absDiff, creditForeign = DecimalMath.ZERO,
                        debitBase = absDiff, creditBase = DecimalMath.ZERO,
                        description = "خسارة فروق عملة"
                    ),
                    JournalLineEntity(
                        journalEntryId = entryId, lineOrder = 2, accountId = account.id, costCenterId = null,
                        currencyCode = foreignCurrencyCode, exchangeRate = scaledRate,
                        debitForeign = DecimalMath.ZERO, creditForeign = DecimalMath.ZERO,
                        debitBase = DecimalMath.ZERO, creditBase = absDiff,
                        description = "انخفاض تقييم رصيد $foreignCurrencyCode"
                    )
                )
            }
            journalDao.insertLines(lines)

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.POST,
                    entityType = "FxRevaluation",
                    entityId = entryId.toString(),
                    summaryAr = "$desc (${if (isGain) "ربح" else "خسارة"} ${DecimalMath.formatMoney(absDiff)})"
                )
            )

            FxRevaluationResult(
                accountId = accountId,
                previousBaseValuation = bookBaseNet,
                newBaseValuation = revaluedBase,
                differenceBase = diff,
                isGain = isGain,
                journalEntry = JournalEntryWithLines(entry.copy(id = entryId), lines)
            )
        }
    }

    suspend fun closeFiscalPeriod(periodId: Long, userId: Long) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_FISCAL_PERIODS,
            entityType = "FiscalPeriod",
            entityId = periodId.toString()
        )

        db.withTransaction {
            val period = fiscalDao.getPeriodById(periodId)
                ?: throw AccountingException.EntityNotFound("الفترة المالية #$periodId")
            if (period.status == FiscalStatus.CLOSED) return@withTransaction

            val draftCount = journalDao.countEntriesInPeriodWithStatus(periodId, EntryStatus.DRAFT)
            if (draftCount > 0) {
                throw AccountingException.CannotClosePeriodWithDrafts(period.nameAr, draftCount)
            }

            val now = System.currentTimeMillis()
            fiscalDao.updateFiscalPeriod(
                period.copy(
                    status = FiscalStatus.CLOSED,
                    closedAt = now,
                    closedByUserId = actor.id,
                    updatedAt = now
                )
            )
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = period.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CLOSE_PERIOD,
                    entityType = "FiscalPeriod",
                    entityId = period.id.toString(),
                    summaryAr = "إقفال الفترة المالية: ${period.nameAr}"
                )
            )
        }
    }

    suspend fun reopenFiscalPeriod(periodId: Long, userId: Long) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_FISCAL_PERIODS,
            entityType = "FiscalPeriod",
            entityId = periodId.toString()
        )

        db.withTransaction {
            val period = fiscalDao.getPeriodById(periodId)
                ?: throw AccountingException.EntityNotFound("الفترة المالية #$periodId")
            val fy = fiscalDao.getFiscalYearById(period.fiscalYearId)
                ?: throw AccountingException.EntityNotFound("السنة المالية #${period.fiscalYearId}")
            if (fy.status == FiscalStatus.CLOSED) {
                throw AccountingException.FiscalYearClosed(fy.code)
            }
            val now = System.currentTimeMillis()
            fiscalDao.updateFiscalPeriod(
                period.copy(
                    status = FiscalStatus.OPEN,
                    closedAt = null,
                    closedByUserId = null,
                    updatedAt = now
                )
            )
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = period.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.REOPEN_PERIOD,
                    entityType = "FiscalPeriod",
                    entityId = period.id.toString(),
                    summaryAr = "إعادة فتح الفترة المالية: ${period.nameAr}"
                )
            )
        }
    }

    /**
     * Full Fiscal Year-End Closing:
     * 1. Rejects if closed already or if any DRAFT entries exist in the year.
     * 2. Closes all open periods of the year.
     * 3. Computes Revenue - (Expense + COGS) and posts a balanced Closing Entry transferring net income to Retained Earnings.
     * 4. Locks the Fiscal Year (status = CLOSED).
     * 5. Creates next Fiscal Year + 12 monthly open periods and carries forward Asset/Liability/Equity balances as approved Opening Balances!
     */
    suspend fun closeFiscalYear(
        fiscalYearId: Long,
        retainedEarningsAccountId: Long? = null,
        userId: Long
    ): FiscalYearClosingResult {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_FISCAL_PERIODS,
            entityType = "FiscalYear",
            entityId = fiscalYearId.toString()
        )

        return db.withTransaction {
            val fy = fiscalDao.getFiscalYearById(fiscalYearId)
                ?: throw AccountingException.EntityNotFound("السنة المالية #$fiscalYearId")
            if (fy.status == FiscalStatus.CLOSED) {
                throw AccountingException.FiscalYearClosed(fy.code)
            }

            val draftCount = journalDao.countEntriesInYearWithStatus(fiscalYearId, EntryStatus.DRAFT)
            if (draftCount > 0) {
                throw AccountingException.CannotCloseYearWithDrafts(fy.code, draftCount)
            }

            val company = orgDao.getCompanyById(fy.companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #${fy.companyId}")
            val mainBranch = orgDao.getAllBranches()
                .firstOrNull { it.companyId == company.id && it.isMain }
                ?: orgDao.getAllBranches().first { it.companyId == company.id }
            val now = System.currentTimeMillis()

            val retainedAcc = retainedEarningsAccountId?.let { accountDao.getAccountById(it) }
                ?: accountDao.getAccountByCode(company.id, "3301")
                ?: throw AccountingException.EntityNotFound("حساب الأرباح والخسائر المرحلة (3301)")
            if (!retainedAcc.isPostable || !retainedAcc.isActive || retainedAcc.accountType != AccountType.EQUITY) {
                throw AccountingException.ValidationError("حساب الترحيل المختار (${retainedAcc.code}) يجب أن يكون حساب حقوق ملكية نشطاً وقابلاً للترحيل")
            }

            // Reopen last period momentarily if closed so Closing Entry posts onto fy.endDate
            val periods = fiscalDao.getPeriodsForYear(fiscalYearId)
            val lastPeriod = periods.maxByOrNull { it.periodNumber }
                ?: throw AccountingException.NoMatchingFiscalPeriod()
            if (lastPeriod.status == FiscalStatus.CLOSED) {
                fiscalDao.updateFiscalPeriod(lastPeriod.copy(status = FiscalStatus.OPEN))
            }

            // Compute balances of all P&L nominal accounts in the closing fiscal year
            val accounts = accountDao.getAccountsForCompany(company.id)
            val accMap = accounts.associateBy { it.id }
            val yearLines = journalDao.getPostedLinesInYear(company.id, fiscalYearId)
            val netByAccount = HashMap<Long, BigDecimal>() // debit - credit
            for (l in yearLines) {
                val prev = netByAccount[l.accountId] ?: DecimalMath.ZERO
                netByAccount[l.accountId] = prev.add(l.debitBase).subtract(l.creditBase)
            }

            val closingLineInputs = ArrayList<JournalLineInput>()
            var netIncome = DecimalMath.ZERO // positive = profit
            for ((accId, netDebitMinusCredit) in netByAccount) {
                if (DecimalMath.isZero(netDebitMinusCredit)) continue
                val acc = accMap[accId] ?: continue
                if (acc.accountType == AccountType.REVENUE ||
                    acc.accountType == AccountType.EXPENSE ||
                    acc.accountType == AccountType.COST_OF_SALES
                ) {
                    // netDebitMinusCredit > 0 -> debit balance (expense/cogs) -> credit to zero
                    // netDebitMinusCredit < 0 -> credit balance (revenue) -> debit to zero
                    netIncome = netIncome.subtract(netDebitMinusCredit)
                    if (DecimalMath.isPositive(netDebitMinusCredit)) {
                        closingLineInputs.add(
                            JournalLineInput(
                                accountId = acc.id,
                                currencyCode = company.baseCurrencyCode,
                                debitForeign = DecimalMath.ZERO,
                                creditForeign = netDebitMinusCredit,
                                description = "إقفال ${acc.nameAr}"
                            )
                        )
                    } else {
                        closingLineInputs.add(
                            JournalLineInput(
                                accountId = acc.id,
                                currencyCode = company.baseCurrencyCode,
                                debitForeign = netDebitMinusCredit.abs(),
                                creditForeign = DecimalMath.ZERO,
                                description = "إقفال ${acc.nameAr}"
                            )
                        )
                    }
                }
            }

            var closingEntry: JournalEntryWithLines? = null
            if (closingLineInputs.isNotEmpty() && !DecimalMath.isZero(netIncome)) {
                if (DecimalMath.isPositive(netIncome)) {
                    closingLineInputs.add(
                        JournalLineInput(
                            accountId = retainedAcc.id,
                            currencyCode = company.baseCurrencyCode,
                            debitForeign = DecimalMath.ZERO,
                            creditForeign = netIncome,
                            description = "ترحيل صافي ربح السنة ${fy.code}"
                        )
                    )
                } else {
                    closingLineInputs.add(
                        JournalLineInput(
                            accountId = retainedAcc.id,
                            currencyCode = company.baseCurrencyCode,
                            debitForeign = netIncome.abs(),
                            creditForeign = DecimalMath.ZERO,
                            description = "ترحيل صافي خسارة السنة ${fy.code}"
                        )
                    )
                }
                if (closingLineInputs.size >= 2) {
                    closingEntry = createJournalEntryInTransaction(
                        CreateJournalCommand(
                            companyId = company.id,
                            branchId = mainBranch.id,
                            entryDate = fy.endDate,
                            entryType = EntryType.CLOSING,
                            documentType = DocumentType.CLOSING_ENTRY,
                            currencyCode = company.baseCurrencyCode,
                            description = "قيد إقفال السنة المالية ${fy.code} وترحيل صافي النتيجة إلى ${retainedAcc.nameAr}",
                            lines = closingLineInputs,
                            userId = actor.id,
                            postImmediately = true
                        ),
                        actor
                    )
                }
            }

            // Close all periods and lock fiscal year
            for (p in periods) {
                fiscalDao.updateFiscalPeriod(
                    p.copy(
                        status = FiscalStatus.CLOSED,
                        closedAt = now,
                        closedByUserId = actor.id,
                        updatedAt = now
                    )
                )
            }
            val lockedYear = fy.copy(
                status = FiscalStatus.CLOSED,
                closedAt = now,
                closedByUserId = actor.id,
                updatedAt = now
            )
            fiscalDao.updateFiscalYear(lockedYear)

            // Provision Next Fiscal Year + 12 Monthly Periods
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = fy.startDate }
            val nextYearNum = cal.get(Calendar.YEAR) + 1
            val nextYearCode = "FY-$nextYearNum"
            val nextStart = DateUtils.startOfYear(nextYearNum)
            val nextEnd = DateUtils.endOfYear(nextYearNum)

            val nextYear = fiscalDao.getFiscalYearByCode(company.id, nextYearCode) ?: run {
                val newFy = FiscalYearEntity(
                    companyId = company.id,
                    code = nextYearCode,
                    nameAr = "السنة المالية $nextYearNum",
                    startDate = nextStart,
                    endDate = nextEnd,
                    status = FiscalStatus.OPEN
                )
                val newFyId = fiscalDao.insertFiscalYear(newFy)
                for (m in 1..12) {
                    fiscalDao.insertFiscalPeriod(
                        FiscalPeriodEntity(
                            fiscalYearId = newFyId,
                            companyId = company.id,
                            periodNumber = m,
                            nameAr = "${DateUtils.arabicMonthName(m)} $nextYearNum",
                            startDate = DateUtils.startOfMonth(nextYearNum, m),
                            endDate = DateUtils.endOfMonth(nextYearNum, m),
                            status = FiscalStatus.OPEN
                        )
                    )
                }
                newFy.copy(id = newFyId)
            }

            // Compute cumulative Balance Sheet ending balances through fy.endDate (including Closing Entry!)
            val allLinesUpToClose = journalDao.getPostedLinesInDateRange(company.id, 0L, fy.endDate)
            val bsNet = HashMap<Long, BigDecimal>()
            for (l in allLinesUpToClose) {
                val prev = bsNet[l.accountId] ?: DecimalMath.ZERO
                bsNet[l.accountId] = prev.add(l.debitBase).subtract(l.creditBase)
            }

            val openingLineInputs = ArrayList<JournalLineInput>()
            val openingBatchLines = ArrayList<OpeningBalanceLineEntity>()
            var lineOrd = 1
            for (acc in accounts.filter { it.isPostable }.sortedBy { it.code }) {
                if (acc.accountType != AccountType.ASSET &&
                    acc.accountType != AccountType.LIABILITY &&
                    acc.accountType != AccountType.EQUITY
                ) continue
                val bal = bsNet[acc.id] ?: DecimalMath.ZERO
                if (DecimalMath.isZero(bal)) continue
                val d = if (DecimalMath.isPositive(bal)) bal else DecimalMath.ZERO
                val c = if (DecimalMath.isNegative(bal)) bal.abs() else DecimalMath.ZERO
                openingLineInputs.add(
                    JournalLineInput(
                        accountId = acc.id,
                        currencyCode = company.baseCurrencyCode,
                        debitForeign = d,
                        creditForeign = c,
                        description = "رصيد مدور من ${fy.code}"
                    )
                )
                openingBatchLines.add(
                    OpeningBalanceLineEntity(
                        batchId = 0,
                        lineOrder = lineOrd++,
                        accountId = acc.id,
                        currencyCode = company.baseCurrencyCode,
                        exchangeRate = DecimalMath.ONE,
                        debitForeign = d,
                        creditForeign = c,
                        debitBase = d,
                        creditBase = c,
                        notes = "مدور آلياً عند إقفال ${fy.code}"
                    )
                )
            }

            var openingBatchResult: OpeningBalanceBatchWithLines? = null
            if (openingLineInputs.size >= 2) {
                val openingEntry = createJournalEntryInTransaction(
                    CreateJournalCommand(
                        companyId = company.id,
                        branchId = mainBranch.id,
                        entryDate = nextYear.startDate,
                        entryType = EntryType.OPENING,
                        documentType = DocumentType.OPENING_BALANCE,
                        currencyCode = company.baseCurrencyCode,
                        description = "القيد الافتتاحي المدور للسنة ${nextYear.code} من إقفال ${fy.code}",
                        lines = openingLineInputs,
                        userId = actor.id,
                        postImmediately = true
                    ),
                    actor
                )
                val totalD = openingEntry.entry.totalDebitBase
                val totalC = openingEntry.entry.totalCreditBase
                val batchNumber = "OB-${nextYear.code}-${nextSequenceNumber(company.id, DocumentType.OPENING_BALANCE, nextYear.code).takeLast(4)}"
                val batch = OpeningBalanceBatchEntity(
                    companyId = company.id,
                    branchId = mainBranch.id,
                    fiscalYearId = nextYear.id,
                    batchNumber = batchNumber,
                    asOfDate = nextYear.startDate,
                    description = "أرصدة افتتاحية مرحلة تلقائياً من ${fy.code}",
                    totalDebitBase = totalD,
                    totalCreditBase = totalC,
                    status = OpeningBalanceStatus.APPROVED,
                    linkedJournalEntryId = openingEntry.entry.id,
                    linkedEntryNumber = openingEntry.entry.entryNumber,
                    createdByUserId = actor.id,
                    createdAt = now,
                    approvedByUserId = actor.id,
                    approvedAt = now
                )
                val batchId = openingDao.insertBatch(batch)
                val savedBatchLines = openingBatchLines.map { it.copy(batchId = batchId) }
                openingDao.insertLines(savedBatchLines)
                openingBatchResult = OpeningBalanceBatchWithLines(batch.copy(id = batchId), savedBatchLines)
            }

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = company.id,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.YEAR_CLOSE,
                    entityType = "FiscalYear",
                    entityId = fy.id.toString(),
                    summaryAr = "إقفال السنة المالية ${fy.code} (صافي النتيجة: ${DecimalMath.formatMoney(netIncome)}) وتوليد السنة الجديدة ${nextYear.code}"
                )
            )

            FiscalYearClosingResult(
                closedYear = lockedYear,
                nextYear = nextYear,
                closingEntry = closingEntry,
                openingBatch = openingBatchResult,
                netIncomeBase = netIncome
            )
        }
    }

    suspend fun computeTrialBalance(
        companyId: Long,
        fromDate: Long,
        toDate: Long
    ): TrialBalanceReport {
        val company = orgDao.getCompanyById(companyId)
            ?: throw AccountingException.EntityNotFound("الشركة #$companyId")
        val accounts = accountDao.getAccountsForCompany(companyId).filter { it.isPostable }
        val beforeLines = journalDao.getPostedLinesBeforeDate(companyId, fromDate)
        val periodLines = journalDao.getPostedLinesInDateRange(companyId, fromDate, toDate)

        val openDebitMap = HashMap<Long, BigDecimal>()
        val openCreditMap = HashMap<Long, BigDecimal>()
        for (line in beforeLines) {
            openDebitMap[line.accountId] =
                (openDebitMap[line.accountId] ?: DecimalMath.ZERO).add(line.debitBase)
            openCreditMap[line.accountId] =
                (openCreditMap[line.accountId] ?: DecimalMath.ZERO).add(line.creditBase)
        }

        val periodDebitMap = HashMap<Long, BigDecimal>()
        val periodCreditMap = HashMap<Long, BigDecimal>()
        for (line in periodLines) {
            periodDebitMap[line.accountId] =
                (periodDebitMap[line.accountId] ?: DecimalMath.ZERO).add(line.debitBase)
            periodCreditMap[line.accountId] =
                (periodCreditMap[line.accountId] ?: DecimalMath.ZERO).add(line.creditBase)
        }

        val rows = accounts.mapNotNull { acc ->
            val rawOd = openDebitMap[acc.id] ?: DecimalMath.ZERO
            val rawOc = openCreditMap[acc.id] ?: DecimalMath.ZERO
            val openNet = rawOd.subtract(rawOc)
            val openDebit = if (openNet > BigDecimal.ZERO) openNet else DecimalMath.ZERO
            val openCredit = if (openNet < BigDecimal.ZERO) openNet.abs() else DecimalMath.ZERO

            val pDebit = periodDebitMap[acc.id] ?: DecimalMath.ZERO
            val pCredit = periodCreditMap[acc.id] ?: DecimalMath.ZERO

            val closeNet = openDebit.subtract(openCredit).add(pDebit).subtract(pCredit)
            val closeDebit = if (closeNet > BigDecimal.ZERO) closeNet else DecimalMath.ZERO
            val closeCredit = if (closeNet < BigDecimal.ZERO) closeNet.abs() else DecimalMath.ZERO

            val hasActivity = DecimalMath.isPositive(openDebit) ||
                DecimalMath.isPositive(openCredit) ||
                DecimalMath.isPositive(pDebit) ||
                DecimalMath.isPositive(pCredit)

            if (!hasActivity) null else TrialBalanceRow(
                account = acc,
                openingDebit = openDebit,
                openingCredit = openCredit,
                periodDebit = pDebit,
                periodCredit = pCredit,
                closingDebit = closeDebit,
                closingCredit = closeCredit
            )
        }

        val totOd = DecimalMath.sum(rows.map { it.openingDebit })
        val totOc = DecimalMath.sum(rows.map { it.openingCredit })
        val totPd = DecimalMath.sum(rows.map { it.periodDebit })
        val totPc = DecimalMath.sum(rows.map { it.periodCredit })
        val totCd = DecimalMath.sum(rows.map { it.closingDebit })
        val totCc = DecimalMath.sum(rows.map { it.closingCredit })

        val balanced = totOd.compareTo(totOc) == 0 &&
            totPd.compareTo(totPc) == 0 &&
            totCd.compareTo(totCc) == 0

        return TrialBalanceReport(
            companyId = companyId,
            baseCurrencyCode = company.baseCurrencyCode,
            fromDate = fromDate,
            toDate = toDate,
            rows = rows,
            totalOpeningDebit = totOd,
            totalOpeningCredit = totOc,
            totalPeriodDebit = totPd,
            totalPeriodCredit = totPc,
            totalClosingDebit = totCd,
            totalClosingCredit = totCc,
            isBalanced = balanced
        )
    }

    fun computeDashboardSummary(
        accounts: List<AccountEntityAlias>,
        entries: List<JournalEntryWithLines>
    ): DashboardSummary {
        val postedEntries = entries.filter {
            it.entry.status == EntryStatus.POSTED || it.entry.status == EntryStatus.REVERSED
        }
        val draftCount = entries.count { it.entry.status == EntryStatus.DRAFT }

        val accountById = accounts.associateBy { it.id }
        var assets = DecimalMath.ZERO
        var liabilities = DecimalMath.ZERO
        var equity = DecimalMath.ZERO
        var revenue = DecimalMath.ZERO
        var expense = DecimalMath.ZERO
        var allDebits = DecimalMath.ZERO
        var allCredits = DecimalMath.ZERO

        for (item in postedEntries) {
            for (line in item.lines) {
                allDebits = allDebits.add(line.debitBase)
                allCredits = allCredits.add(line.creditBase)
                val acc = accountById[line.accountId] ?: continue
                val delta = when (acc.normalBalance) {
                    NormalBalance.DEBIT -> line.debitBase.subtract(line.creditBase)
                    NormalBalance.CREDIT -> line.creditBase.subtract(line.debitBase)
                }
                val signedDelta = if (acc.normalBalance == acc.accountType.defaultNormalBalance) {
                    delta
                } else {
                    delta.negate()
                }
                when (acc.accountType) {
                    AccountType.ASSET -> assets = assets.add(signedDelta)
                    AccountType.LIABILITY -> liabilities = liabilities.add(signedDelta)
                    AccountType.EQUITY -> equity = equity.add(signedDelta)
                    AccountType.REVENUE -> revenue = revenue.add(signedDelta)
                    AccountType.EXPENSE, AccountType.COST_OF_SALES -> expense = expense.add(signedDelta)
                }
            }
        }

        val netIncome = revenue.subtract(expense)
        val booksBalanced = allDebits.compareTo(allCredits) == 0

        return DashboardSummary(
            totalAssets = assets,
            totalLiabilities = liabilities,
            totalEquity = equity,
            totalRevenue = revenue,
            totalExpense = expense,
            netIncome = netIncome,
            postedEntriesCount = postedEntries.size,
            draftEntriesCount = draftCount,
            accountsCount = accounts.size,
            isBooksBalanced = booksBalanced
        )
    }

    private suspend fun resolveOpenPeriod(
        companyId: Long,
        date: Long
    ): Pair<FiscalYearEntity, FiscalPeriodEntity> {
        val period = fiscalDao.findPeriodForDate(companyId, date)
            ?: throw AccountingException.NoMatchingFiscalPeriod()
        val year = fiscalDao.getFiscalYearById(period.fiscalYearId)
            ?: throw AccountingException.EntityNotFound("السنة المالية #${period.fiscalYearId}")
        if (year.status == FiscalStatus.CLOSED) {
            throw AccountingException.FiscalYearClosed(year.code)
        }
        if (period.status == FiscalStatus.CLOSED) {
            throw AccountingException.PeriodClosed(period.nameAr)
        }
        return year to period
    }

    private suspend fun validateAndBuildLines(
        companyId: Long,
        baseCurrencyCode: String,
        baseDecimals: Int,
        entryDate: Long,
        rawLines: List<JournalLineInput>,
        headerCurrency: String,
        headerRate: BigDecimal
    ): List<JournalLineEntity> {
        if (rawLines.size < 2) {
            throw AccountingException.MinimumLinesRequired()
        }

        val built = ArrayList<JournalLineEntity>(rawLines.size)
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

            val account = accountDao.getAccountById(raw.accountId)
                ?: throw AccountingException.EntityNotFound("الحساب #${raw.accountId}")
            if (account.companyId != companyId) {
                throw AccountingException.ValidationError("الحساب ${account.code} لا يتبع الشركة المحددة")
            }
            if (!account.isActive) {
                throw AccountingException.InactiveAccount(account.code)
            }
            if (!account.isPostable) {
                throw AccountingException.NonPostableAccount(account.code, account.nameAr)
            }
            if (account.requireCostCenter && raw.costCenterId == null) {
                throw AccountingException.CostCenterRequired(account.code)
            }
            if (raw.costCenterId != null) {
                val cc = orgDao.getCostCenterById(raw.costCenterId)
                    ?: throw AccountingException.EntityNotFound("مركز التكلفة #${raw.costCenterId}")
                if (cc.companyId != companyId || !cc.isActive) {
                    throw AccountingException.ValidationError("مركز التكلفة (${cc.code}) غير صالح أو موقوف")
                }
            }

            val lineCurrency = raw.currencyCode.ifBlank { headerCurrency }
            if (account.currencyCode != null && account.currencyCode != lineCurrency) {
                throw AccountingException.CurrencyMismatch(account.code, account.currencyCode, lineCurrency)
            }

            val lineRate = when {
                lineCurrency == baseCurrencyCode -> DecimalMath.ONE
                raw.exchangeRate != null && DecimalMath.isPositive(raw.exchangeRate) ->
                    DecimalMath.scaleRate(raw.exchangeRate)
                lineCurrency == headerCurrency -> headerRate
                else -> resolveHistoricalRate(companyId, lineCurrency, baseCurrencyCode, entryDate)
            }

            val debitB = if (hasDebit) {
                DecimalMath.convertToBase(debitF, lineRate, baseDecimals)
            } else {
                DecimalMath.ZERO
            }
            val creditB = if (hasCredit) {
                DecimalMath.convertToBase(creditF, lineRate, baseDecimals)
            } else {
                DecimalMath.ZERO
            }

            built.add(
                JournalLineEntity(
                    journalEntryId = 0,
                    lineOrder = lineNum,
                    accountId = account.id,
                    costCenterId = raw.costCenterId,
                    currencyCode = lineCurrency,
                    exchangeRate = lineRate,
                    debitForeign = debitF,
                    creditForeign = creditF,
                    debitBase = debitB,
                    creditBase = creditB,
                    description = raw.description.trim()
                )
            )
        }
        return built
    }

    private suspend fun nextSequenceNumber(
        companyId: Long,
        docType: DocumentType,
        yearCode: String
    ): String {
        val current = journalDao.getSequence(companyId, docType, yearCode)
        val nextNum = if (current == null) {
            journalDao.insertSequence(
                DocumentSequenceEntity(
                    companyId = companyId,
                    documentType = docType,
                    yearCode = yearCode,
                    lastNumber = 1
                )
            )
            1L
        } else {
            val incremented = current.lastNumber + 1
            journalDao.updateSequence(current.copy(lastNumber = incremented))
            incremented
        }
        val yearDigits = yearCode.filter { it.isDigit() }.ifBlank { DateUtils.currentYear().toString() }
        return "${docType.prefix}-$yearDigits-${nextNum.toString().padStart(4, '0')}"
    }
}

private typealias AccountEntityAlias = com.example.data.local.entity.AccountEntity
