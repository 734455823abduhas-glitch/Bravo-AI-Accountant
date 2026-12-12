package com.example.domain.engine

import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.FinancialVoucherEntity
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.TreasuryAccountEntity
import com.example.data.local.enums.AccountClassification
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.DocumentStatus
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryStatus
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.InvoiceType
import com.example.data.local.enums.PartyType
import com.example.data.local.enums.PaymentMethod
import com.example.data.local.enums.Permission
import com.example.data.local.enums.TreasuryType
import com.example.data.local.enums.VoucherType
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.TimeUnit

data class CreatePartyCommand(
    val companyId: Long,
    val code: String,
    val nameAr: String,
    val nameEn: String = "",
    val partyType: PartyType,
    val phone: String? = null,
    val taxNumber: String? = null,
    val creditLimit: BigDecimal = DecimalMath.ZERO,
    val paymentTermsDays: Int = 30,
    val receivableAccountId: Long? = null,
    val payableAccountId: Long? = null,
    val notes: String? = null,
    val userId: Long
)

data class CreateTreasuryCommand(
    val companyId: Long,
    val branchId: Long,
    val code: String,
    val nameAr: String,
    val treasuryType: TreasuryType,
    val glAccountId: Long,
    val currencyCode: String,
    val bankAccountNo: String? = null,
    val iban: String? = null,
    val userId: Long
)

data class CreateVoucherCommand(
    val companyId: Long,
    val branchId: Long,
    val costCenterId: Long? = null,
    val voucherType: VoucherType,
    val voucherDate: Long,
    val treasuryAccountId: Long,
    val targetTreasuryAccountId: Long? = null,
    val partyId: Long? = null,
    val counterAccountId: Long? = null,
    val currencyCode: String,
    val exchangeRate: BigDecimal? = null,
    val amountForeign: BigDecimal,
    val description: String,
    val referenceNo: String? = null,
    val userId: Long,
    val idempotencyKey: String? = null,
    val allowOverdraft: Boolean = false
)

data class PartyAgingRow(
    val party: PartyEntity,
    val totalOutstandingBase: BigDecimal,
    val bucket0To30: BigDecimal,
    val bucket31To60: BigDecimal,
    val bucket61To90: BigDecimal,
    val bucketOver90: BigDecimal,
    val openInvoicesCount: Int
)

data class PartyStatementLine(
    val date: Long,
    val documentNumber: String,
    val documentTypeLabelAr: String,
    val description: String,
    val debitBase: BigDecimal,
    val creditBase: BigDecimal,
    val runningBalanceBase: BigDecimal
)

data class PartyStatementReport(
    val party: PartyEntity,
    val fromDate: Long,
    val toDate: Long,
    val openingBalanceBase: BigDecimal,
    val lines: List<PartyStatementLine>,
    val totalDebitBase: BigDecimal,
    val totalCreditBase: BigDecimal,
    val closingBalanceBase: BigDecimal
)

class TreasuryAndPartnersEngine(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard,
    private val accountingEngine: AccountingEngine
) {
    private val partyTreasuryDao = db.partyTreasuryDao()
    private val accountDao = db.accountDao()
    private val journalDao = db.journalDao()
    private val commercialDao = db.commercialDao()
    private val orgDao = db.organizationDao()
    private val currencyDao = db.currencyDao()
    private val securityDao = db.securityDao()

    suspend fun createParty(cmd: CreatePartyCommand): PartyEntity {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.MANAGE_PARTIES_INVENTORY,
            companyId = cmd.companyId,
            entityType = "Party"
        )
        val cleanCode = cmd.code.trim().uppercase()
        if (cleanCode.isBlank() || cmd.nameAr.isBlank()) {
            throw AccountingException.ValidationError("رمز الطرف واسمه العربي مطلوبان")
        }
        if (DecimalMath.isNegative(cmd.creditLimit) || cmd.paymentTermsDays < 0) {
            throw AccountingException.ValidationError("حد الائتمان ومدة السداد لا يمكن أن يكونا سالبين")
        }

        return accountingEngine.runInWriteTransaction {
            if (partyTreasuryDao.getPartyByCode(cmd.companyId, cleanCode) != null) {
                throw AccountingException.ValidationError("رمز العميل/المورد ($cleanCode) مسجل مسبقاً")
            }

            val defaultAr = if (cmd.receivableAccountId != null) {
                val acc = accountDao.getAccountById(cmd.receivableAccountId)
                    ?: throw AccountingException.EntityNotFound("حساب الذمم المدينة #${cmd.receivableAccountId}")
                if (acc.companyId != cmd.companyId) {
                    throw AccountingException.ValidationError("حساب الذمم المدينة لا يتبع هذه الشركة")
                }
                if (!acc.isActive) throw AccountingException.InactiveAccount(acc.code)
                if (!acc.isPostable) throw AccountingException.NonPostableAccount(acc.code, acc.nameAr)
                acc.id
            } else {
                accountDao.getAccountByCode(cmd.companyId, "110301")?.id
            }

            val defaultAp = if (cmd.payableAccountId != null) {
                val acc = accountDao.getAccountById(cmd.payableAccountId)
                    ?: throw AccountingException.EntityNotFound("حساب الذمم الدائنة #${cmd.payableAccountId}")
                if (acc.companyId != cmd.companyId) {
                    throw AccountingException.ValidationError("حساب الذمم الدائنة لا يتبع هذه الشركة")
                }
                if (!acc.isActive) throw AccountingException.InactiveAccount(acc.code)
                if (!acc.isPostable) throw AccountingException.NonPostableAccount(acc.code, acc.nameAr)
                acc.id
            } else {
                accountDao.getAccountByCode(cmd.companyId, "210101")?.id
            }

            val entity = PartyEntity(
                companyId = cmd.companyId,
                code = cleanCode,
                nameAr = cmd.nameAr.trim(),
                nameEn = cmd.nameEn.trim().ifBlank { cmd.nameAr.trim() },
                partyType = cmd.partyType,
                phone = cmd.phone?.trim()?.takeIf { it.isNotEmpty() },
                taxNumber = cmd.taxNumber?.trim()?.takeIf { it.isNotEmpty() },
                creditLimit = DecimalMath.scaleAmount(cmd.creditLimit),
                paymentTermsDays = cmd.paymentTermsDays,
                receivableAccountId = defaultAr,
                payableAccountId = defaultAp,
                notes = cmd.notes?.trim()?.takeIf { it.isNotEmpty() }
            )
            val id = partyTreasuryDao.insertParty(entity)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = cmd.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "Party",
                    entityId = id.toString(),
                    summaryAr = "إضافة ${cmd.partyType.labelAr}: ${entity.nameAr} (${entity.code})"
                )
            )
            entity.copy(id = id)
        }
    }

    suspend fun createTreasuryAccount(cmd: CreateTreasuryCommand): TreasuryAccountEntity {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.MANAGE_COMPANY_SETUP,
            companyId = cmd.companyId,
            entityType = "Treasury"
        )
        val cleanCode = cmd.code.trim().uppercase()
        if (cleanCode.isBlank() || cmd.nameAr.isBlank()) {
            throw AccountingException.ValidationError("رمز الصندوق/البنك واسمه مطلوبان")
        }

        return accountingEngine.runInWriteTransaction {
            val branch = orgDao.getBranchById(cmd.branchId)
                ?: throw AccountingException.EntityNotFound("الفرع #${cmd.branchId}")
            if (branch.companyId != cmd.companyId || !branch.isActive) {
                throw AccountingException.ValidationError("الفرع المحدد لا يتبع الشركة أو موقوف")
            }
            if (partyTreasuryDao.getTreasuryByCode(cmd.companyId, cleanCode) != null) {
                throw AccountingException.ValidationError("رمز الصندوق/البنك ($cleanCode) مسجل مسبقاً")
            }
            val currency = currencyDao.getCurrencyByCode(cmd.currencyCode)
                ?: throw AccountingException.EntityNotFound("العملة ${cmd.currencyCode}")
            if (!currency.isActive) {
                throw AccountingException.ValidationError("العملة (${currency.code}) غير مفعلة")
            }
            val glAccount = accountDao.getAccountById(cmd.glAccountId)
                ?: throw AccountingException.EntityNotFound("الحساب المحاسبي #${cmd.glAccountId}")
            if (glAccount.companyId != cmd.companyId) {
                throw AccountingException.ValidationError("الحساب المحاسبي لا يتبع هذه الشركة")
            }
            if (!glAccount.isActive) {
                throw AccountingException.InactiveAccount(glAccount.code)
            }
            if (!glAccount.isPostable) {
                throw AccountingException.NonPostableAccount(glAccount.code, glAccount.nameAr)
            }
            if (glAccount.currencyCode != null && glAccount.currencyCode != cmd.currencyCode) {
                throw AccountingException.CurrencyMismatch(glAccount.code, glAccount.currencyCode, cmd.currencyCode)
            }

            val entity = TreasuryAccountEntity(
                companyId = cmd.companyId,
                branchId = cmd.branchId,
                code = cleanCode,
                nameAr = cmd.nameAr.trim(),
                treasuryType = cmd.treasuryType,
                glAccountId = cmd.glAccountId,
                currencyCode = cmd.currencyCode,
                bankAccountNo = cmd.bankAccountNo?.trim()?.takeIf { it.isNotEmpty() },
                iban = cmd.iban?.trim()?.takeIf { it.isNotEmpty() }
            )
            val id = partyTreasuryDao.insertTreasuryAccount(entity)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = cmd.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "Treasury",
                    entityId = id.toString(),
                    summaryAr = "إنشاء ${cmd.treasuryType.labelAr}: ${entity.nameAr} مرتبط بالحساب ${glAccount.code}"
                )
            )
            entity.copy(id = id)
        }
    }

    internal suspend fun computeTreasuryGlBalanceInTransaction(companyId: Long, glAccountId: Long): BigDecimal {
        val postedEntries = journalDao.getEntriesWithLinesForCompany(companyId)
            .filter { it.entry.status == EntryStatus.POSTED || it.entry.status == EntryStatus.REVERSED }
        val carryForwardIds = journalDao.getCarryForwardEntryRefs(companyId).map { it.id }.toSet()
        val snapshot = AccountingEngine.filterSnapshotEntries(postedEntries, carryForwardIds, Long.MAX_VALUE)
        return DecimalMath.sum(
            snapshot.flatMap { it.lines }
                .filter { it.accountId == glAccountId }
                .map { it.debitBase.subtract(it.creditBase) }
        )
    }

    suspend fun computeTreasuryBalanceBase(companyId: Long, treasuryId: Long): BigDecimal {
        val treasury = partyTreasuryDao.getTreasuryById(treasuryId)
            ?: throw AccountingException.EntityNotFound("حساب الخزينة/البنك #$treasuryId")
        if (treasury.companyId != companyId) {
            throw AccountingException.ValidationError("حساب الخزينة/البنك لا يتبع هذه الشركة")
        }
        return computeTreasuryGlBalanceInTransaction(companyId, treasury.glAccountId)
    }

    private data class ValidatedVoucherContext(
        val baseDecimals: Int,
        val fiscalYearCode: String,
        val treasury: TreasuryAccountEntity,
        val targetTreasury: TreasuryAccountEntity?,
        val party: PartyEntity?,
        val rate: BigDecimal,
        val amountForeign: BigDecimal,
        val amountBase: BigDecimal,
        val description: String,
        val resolvedCounterAccountId: Long,
        val journalLines: List<JournalLineInput>,
        val docType: DocumentType
    )

    private suspend fun validateAndPrepareVoucherInTransaction(
        companyId: Long,
        branchId: Long,
        costCenterId: Long?,
        voucherType: VoucherType,
        voucherDate: Long,
        treasuryAccountId: Long,
        targetTreasuryAccountId: Long?,
        partyId: Long?,
        counterAccountId: Long?,
        currencyCode: String,
        exchangeRate: BigDecimal?,
        amountForeign: BigDecimal,
        description: String,
        allowOverdraft: Boolean
    ): ValidatedVoucherContext {
        if (!DecimalMath.isPositive(amountForeign)) {
            throw AccountingException.ValidationError("مبلغ السند يجب أن يكون أكبر من صفر")
        }
        val company = orgDao.getCompanyById(companyId)
            ?: throw AccountingException.EntityNotFound("الشركة #$companyId")
        val branch = orgDao.getBranchById(branchId)
            ?: throw AccountingException.EntityNotFound("الفرع #$branchId")
        if (branch.companyId != companyId || !branch.isActive) {
            throw AccountingException.ValidationError("الفرع المحدد لا يتبع الشركة أو موقوف")
        }
        val currency = currencyDao.getCurrencyByCode(currencyCode)
            ?: throw AccountingException.EntityNotFound("العملة $currencyCode")
        if (!currency.isActive) {
            throw AccountingException.ValidationError("العملة ($currencyCode) غير مفعلة")
        }
        val baseDecimals = currencyDao.getCurrencyByCode(company.baseCurrencyCode)?.decimalPlaces ?: 2
        val (fy, _) = accountingEngine.resolveOpenPeriodInTransaction(companyId, voucherDate)

        val treasury = partyTreasuryDao.getTreasuryById(treasuryAccountId)
            ?: throw AccountingException.EntityNotFound("حساب الخزينة/البنك #$treasuryAccountId")
        if (treasury.companyId != companyId || !treasury.isActive) {
            throw AccountingException.ValidationError("حساب الخزينة/البنك غير صالح أو موقوف")
        }
        if (treasury.currencyCode != currencyCode) {
            throw AccountingException.CurrencyMismatch(treasury.code, treasury.currencyCode, currencyCode)
        }
        val treasuryGlAcc = accountDao.getAccountById(treasury.glAccountId)
            ?: throw AccountingException.EntityNotFound("حساب الأستاذ للخزينة #${treasury.glAccountId}")
        if (treasuryGlAcc.companyId != companyId || !treasuryGlAcc.isActive || !treasuryGlAcc.isPostable) {
            throw AccountingException.ValidationError("حساب الأستاذ العام المرتبط بالخزينة غير نشط أو غير قابل للترحيل")
        }

        val party = partyId?.let {
            val loaded = partyTreasuryDao.getPartyById(it)
                ?: throw AccountingException.EntityNotFound("العميل/المورد #$it")
            if (loaded.companyId != companyId || !loaded.isActive) {
                throw AccountingException.ValidationError("العميل/المورد (${loaded.code}) لا يتبع الشركة أو موقوف")
            }
            loaded
        }

        val rate = when {
            currencyCode == company.baseCurrencyCode -> {
                if (exchangeRate != null && (!DecimalMath.isPositive(exchangeRate) || exchangeRate.compareTo(BigDecimal.ONE) != 0)) {
                    throw AccountingException.ValidationError("سعر الصرف للعملة الأساسية يجب أن يساوي 1")
                }
                DecimalMath.ONE
            }
            exchangeRate != null -> {
                if (!DecimalMath.isPositive(exchangeRate)) {
                    throw AccountingException.ValidationError("سعر الصرف يجب أن يكون أكبر من صفر")
                }
                DecimalMath.scaleRate(exchangeRate)
            }
            else -> accountingEngine.resolveHistoricalRate(companyId, currencyCode, company.baseCurrencyCode, voucherDate)
        }

        val amountF = DecimalMath.scaleAmount(amountForeign)
        val amountBase = DecimalMath.convertToBase(amountF, rate, baseDecimals)
        if (!DecimalMath.isPositive(amountBase)) {
            throw AccountingException.ValidationError("المبلغ المعادل بالعملة الأساسية يجب أن يكون أكبر من صفر")
        }

        val desc = description.trim().ifBlank { "${voucherType.labelAr} - ${treasury.nameAr}" }

        suspend fun validateCounterAccount(accId: Long): Long {
            val acc = accountDao.getAccountById(accId)
                ?: throw AccountingException.EntityNotFound("الحساب المقابل #$accId")
            if (acc.companyId != companyId) {
                throw AccountingException.ValidationError("الحساب المقابل (${acc.code}) لا يتبع هذه الشركة")
            }
            if (!acc.isActive) throw AccountingException.InactiveAccount(acc.code)
            if (!acc.isPostable) throw AccountingException.NonPostableAccount(acc.code, acc.nameAr)
            if (acc.id == treasury.glAccountId) {
                throw AccountingException.ValidationError("الحساب المقابل لا يمكن أن يكون نفس حساب الخزينة/البنك")
            }
            return acc.id
        }

        var targetTreasury: TreasuryAccountEntity? = null
        val (journalLines, resolvedCounterId) = when (voucherType) {
            VoucherType.RECEIPT -> {
                val creditAccountId = when {
                    counterAccountId != null -> validateCounterAccount(counterAccountId)
                    party != null -> {
                        val defaultPartyAccId = if (party.partyType == PartyType.SUPPLIER) {
                            party.payableAccountId ?: accountDao.getAccountByCode(companyId, "210101")?.id
                        } else {
                            party.receivableAccountId ?: accountDao.getAccountByCode(companyId, "110301")?.id
                        } ?: throw AccountingException.ValidationError("تعذر تحديد الحساب الرقابي للطرف (${party.nameAr})")
                        validateCounterAccount(defaultPartyAccId)
                    }
                    else -> throw AccountingException.ValidationError("يرجى تحديد الطرف (عميل/مورد) أو الحساب المقابل لسند القبض")
                }
                listOf(
                    JournalLineInput(treasury.glAccountId, costCenterId, currencyCode, rate, amountF, DecimalMath.ZERO, desc),
                    JournalLineInput(creditAccountId, costCenterId, currencyCode, rate, DecimalMath.ZERO, amountF, desc)
                ) to creditAccountId
            }
            VoucherType.PAYMENT -> {
                val debitAccountId = when {
                    counterAccountId != null -> validateCounterAccount(counterAccountId)
                    party != null -> {
                        val defaultPartyAccId = if (party.partyType == PartyType.CUSTOMER) {
                            party.receivableAccountId ?: accountDao.getAccountByCode(companyId, "110301")?.id
                        } else {
                            party.payableAccountId ?: accountDao.getAccountByCode(companyId, "210101")?.id
                        } ?: throw AccountingException.ValidationError("تعذر تحديد الحساب الرقابي للطرف (${party.nameAr})")
                        validateCounterAccount(defaultPartyAccId)
                    }
                    else -> throw AccountingException.ValidationError("يرجى تحديد الطرف (مورد/عميل) أو حساب المصروف لسند الصرف")
                }
                if (!allowOverdraft && treasuryGlAcc.classification != AccountClassification.SHORT_TERM_LOAN) {
                    val available = computeTreasuryGlBalanceInTransaction(companyId, treasury.glAccountId)
                    if (amountBase > available) {
                        throw AccountingException.ValidationError(
                            "رصيد ${treasury.nameAr} غير كافٍ للصرف: المتاح ${DecimalMath.formatMoney(available, baseDecimals)} والمطلوب ${DecimalMath.formatMoney(amountBase, baseDecimals)}"
                        )
                    }
                }
                listOf(
                    JournalLineInput(debitAccountId, costCenterId, currencyCode, rate, amountF, DecimalMath.ZERO, desc),
                    JournalLineInput(treasury.glAccountId, costCenterId, currencyCode, rate, DecimalMath.ZERO, amountF, desc)
                ) to debitAccountId
            }
            VoucherType.TRANSFER -> {
                val target = targetTreasuryAccountId?.let { partyTreasuryDao.getTreasuryById(it) }
                    ?: throw AccountingException.ValidationError("يرجى تحديد الصندوق أو البنك المحول إليه")
                if (target.companyId != companyId || !target.isActive) {
                    throw AccountingException.ValidationError("الصندوق/البنك المحول إليه لا يتبع الشركة أو موقوف")
                }
                if (target.id == treasury.id || target.glAccountId == treasury.glAccountId) {
                    throw AccountingException.ValidationError("لا يمكن التحويل من الحساب إلى نفسه أو إلى حساب مرتبط بنفس حساب الأستاذ")
                }
                if (target.currencyCode != currencyCode) {
                    throw AccountingException.CurrencyMismatch(target.code, target.currencyCode, currencyCode)
                }
                val targetGl = accountDao.getAccountById(target.glAccountId)
                    ?: throw AccountingException.EntityNotFound("حساب الأستاذ للخزينة الهدف #${target.glAccountId}")
                if (targetGl.companyId != companyId || !targetGl.isActive || !targetGl.isPostable) {
                    throw AccountingException.ValidationError("حساب الأستاذ للحساب المحول إليه غير نشط أو غير قابل للترحيل")
                }
                if (!allowOverdraft && treasuryGlAcc.classification != AccountClassification.SHORT_TERM_LOAN) {
                    val available = computeTreasuryGlBalanceInTransaction(companyId, treasury.glAccountId)
                    if (amountBase > available) {
                        throw AccountingException.ValidationError(
                            "رصيد ${treasury.nameAr} غير كافٍ للتحويل: المتاح ${DecimalMath.formatMoney(available, baseDecimals)} والمطلوب ${DecimalMath.formatMoney(amountBase, baseDecimals)}"
                        )
                    }
                }
                targetTreasury = target
                listOf(
                    JournalLineInput(target.glAccountId, costCenterId, currencyCode, rate, amountF, DecimalMath.ZERO, "تحويل وارد إلى ${target.nameAr}"),
                    JournalLineInput(treasury.glAccountId, costCenterId, currencyCode, rate, DecimalMath.ZERO, amountF, "تحويل صادر من ${treasury.nameAr}")
                ) to target.glAccountId
            }
        }

        val docType = when (voucherType) {
            VoucherType.RECEIPT -> DocumentType.RECEIPT_VOUCHER
            VoucherType.PAYMENT -> DocumentType.PAYMENT_VOUCHER
            VoucherType.TRANSFER -> DocumentType.TRANSFER_VOUCHER
        }

        return ValidatedVoucherContext(
            baseDecimals = baseDecimals,
            fiscalYearCode = fy.code,
            treasury = treasury,
            targetTreasury = targetTreasury,
            party = party,
            rate = rate,
            amountForeign = amountF,
            amountBase = amountBase,
            description = desc,
            resolvedCounterAccountId = resolvedCounterId,
            journalLines = journalLines,
            docType = docType
        )
    }

    suspend fun saveDraftVoucher(cmd: CreateVoucherCommand): FinancialVoucherEntity {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.CREATE_INVOICES_VOUCHERS,
            companyId = cmd.companyId,
            entityType = "FinancialVoucher"
        )
        return accountingEngine.runInWriteTransaction {
            val cleanKey = cmd.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanKey != null && partyTreasuryDao.getVoucherBySyncUuid(cmd.companyId, cleanKey) != null) {
                throw AccountingException.ValidationError("يوجد سند مسجل مسبقاً بنفس معرف التكرار ($cleanKey)")
            }
            val ctx = validateAndPrepareVoucherInTransaction(
                companyId = cmd.companyId,
                branchId = cmd.branchId,
                costCenterId = cmd.costCenterId,
                voucherType = cmd.voucherType,
                voucherDate = cmd.voucherDate,
                treasuryAccountId = cmd.treasuryAccountId,
                targetTreasuryAccountId = cmd.targetTreasuryAccountId,
                partyId = cmd.partyId,
                counterAccountId = cmd.counterAccountId,
                currencyCode = cmd.currencyCode,
                exchangeRate = cmd.exchangeRate,
                amountForeign = cmd.amountForeign,
                description = cmd.description,
                allowOverdraft = true // Balance is enforced strictly upon posting
            )
            val draftNumber = "DRAFT-${ctx.docType.prefix}-${UUID.randomUUID().toString().take(8).uppercase()}"
            val voucher = FinancialVoucherEntity(
                companyId = cmd.companyId,
                branchId = cmd.branchId,
                costCenterId = cmd.costCenterId,
                voucherNumber = draftNumber,
                voucherType = cmd.voucherType,
                voucherDate = cmd.voucherDate,
                treasuryAccountId = ctx.treasury.id,
                targetTreasuryAccountId = ctx.targetTreasury?.id,
                partyId = ctx.party?.id,
                counterAccountId = ctx.resolvedCounterAccountId,
                currencyCode = cmd.currencyCode,
                exchangeRate = ctx.rate,
                amountForeign = ctx.amountForeign,
                amountBase = ctx.amountBase,
                description = ctx.description,
                referenceNo = cmd.referenceNo?.takeIf { it.isNotBlank() },
                status = DocumentStatus.DRAFT,
                journalEntryId = null,
                createdByUserId = actor.id,
                syncUuid = cleanKey ?: UUID.randomUUID().toString()
            )
            val voucherId = partyTreasuryDao.insertVoucher(voucher)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = cmd.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "FinancialVoucher",
                    entityId = voucherId.toString(),
                    summaryAr = "حفظ مسودة ${cmd.voucherType.labelAr} رقم $draftNumber"
                )
            )
            voucher.copy(id = voucherId)
        }
    }

    suspend fun postDraftVoucher(
        voucherId: Long,
        userId: Long,
        allowOverdraft: Boolean = false
    ): Pair<FinancialVoucherEntity, JournalEntryWithLines> {
        val loaded = partyTreasuryDao.getVoucherById(voucherId)
            ?: throw AccountingException.EntityNotFound("السند #$voucherId")
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.CREATE_INVOICES_VOUCHERS,
            companyId = loaded.companyId,
            entityType = "FinancialVoucher",
            entityId = voucherId.toString()
        )
        return accountingEngine.runInWriteTransaction {
            val v = partyTreasuryDao.getVoucherById(voucherId)
                ?: throw AccountingException.EntityNotFound("السند #$voucherId")
            if (v.status != DocumentStatus.DRAFT || v.journalEntryId != null) {
                throw AccountingException.DocumentAlreadyPosted(v.voucherNumber)
            }
            val ctx = validateAndPrepareVoucherInTransaction(
                companyId = v.companyId,
                branchId = v.branchId,
                costCenterId = v.costCenterId,
                voucherType = v.voucherType,
                voucherDate = v.voucherDate,
                treasuryAccountId = v.treasuryAccountId,
                targetTreasuryAccountId = v.targetTreasuryAccountId,
                partyId = v.partyId,
                counterAccountId = v.counterAccountId,
                currencyCode = v.currencyCode,
                exchangeRate = v.exchangeRate,
                amountForeign = v.amountForeign,
                description = v.description,
                allowOverdraft = allowOverdraft
            )
            val voucherNumber = accountingEngine.allocateNextDocNumberInTransaction(v.companyId, ctx.docType, ctx.fiscalYearCode)
            val postedEntry = accountingEngine.createJournalEntryInTransaction(
                CreateJournalCommand(
                    companyId = v.companyId,
                    branchId = v.branchId,
                    entryDate = v.voucherDate,
                    entryType = EntryType.STANDARD,
                    documentType = ctx.docType,
                    currencyCode = v.currencyCode,
                    exchangeRate = ctx.rate,
                    referenceNo = voucherNumber,
                    description = ctx.description,
                    lines = ctx.journalLines,
                    userId = actor.id,
                    postImmediately = true
                ),
                actor
            )
            val now = System.currentTimeMillis()
            val updatedRows = partyTreasuryDao.markVoucherPostedIfDraft(
                voucherId = v.id,
                voucherNumber = voucherNumber,
                journalEntryId = postedEntry.entry.id,
                updatedAt = now
            )
            if (updatedRows != 1) {
                throw AccountingException.DocumentAlreadyPosted(v.voucherNumber)
            }
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = v.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.POST,
                    entityType = "FinancialVoucher",
                    entityId = v.id.toString(),
                    summaryAr = "ترحيل مسودة ${v.voucherType.labelAr} برقم $voucherNumber (${postedEntry.entry.entryNumber})"
                )
            )
            v.copy(
                voucherNumber = voucherNumber,
                status = DocumentStatus.POSTED,
                journalEntryId = postedEntry.entry.id,
                updatedAt = now
            ) to postedEntry
        }
    }

    suspend fun deleteDraftVoucher(voucherId: Long, userId: Long) {
        val loaded = partyTreasuryDao.getVoucherById(voucherId)
            ?: throw AccountingException.EntityNotFound("السند #$voucherId")
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.CREATE_INVOICES_VOUCHERS,
            companyId = loaded.companyId,
            entityType = "FinancialVoucher",
            entityId = voucherId.toString()
        )
        accountingEngine.runInWriteTransaction {
            val v = partyTreasuryDao.getVoucherById(voucherId)
                ?: throw AccountingException.EntityNotFound("السند #$voucherId")
            if (v.status != DocumentStatus.DRAFT || v.journalEntryId != null) {
                throw AccountingException.DocumentAlreadyPosted(v.voucherNumber)
            }
            val deleted = partyTreasuryDao.deleteVoucherIfDraft(voucherId)
            if (deleted != 1) {
                throw AccountingException.DocumentAlreadyPosted(v.voucherNumber)
            }
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = v.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.DELETE,
                    entityType = "FinancialVoucher",
                    entityId = voucherId.toString(),
                    summaryAr = "حذف مسودة سند رقم ${v.voucherNumber}"
                )
            )
        }
    }

    suspend fun createAndPostVoucher(cmd: CreateVoucherCommand): Pair<FinancialVoucherEntity, JournalEntryWithLines> {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.CREATE_INVOICES_VOUCHERS,
            companyId = cmd.companyId,
            entityType = "FinancialVoucher"
        )

        return accountingEngine.runInWriteTransaction {
            val cleanKey = cmd.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanKey != null) {
                val existing = partyTreasuryDao.getVoucherBySyncUuid(cmd.companyId, cleanKey)
                if (existing != null) {
                    throw AccountingException.DocumentAlreadyPosted(existing.voucherNumber)
                }
            }

            val ctx = validateAndPrepareVoucherInTransaction(
                companyId = cmd.companyId,
                branchId = cmd.branchId,
                costCenterId = cmd.costCenterId,
                voucherType = cmd.voucherType,
                voucherDate = cmd.voucherDate,
                treasuryAccountId = cmd.treasuryAccountId,
                targetTreasuryAccountId = cmd.targetTreasuryAccountId,
                partyId = cmd.partyId,
                counterAccountId = cmd.counterAccountId,
                currencyCode = cmd.currencyCode,
                exchangeRate = cmd.exchangeRate,
                amountForeign = cmd.amountForeign,
                description = cmd.description,
                allowOverdraft = cmd.allowOverdraft
            )

            val voucherNumber = accountingEngine.allocateNextDocNumberInTransaction(cmd.companyId, ctx.docType, ctx.fiscalYearCode)

            val postedEntry = accountingEngine.createJournalEntryInTransaction(
                CreateJournalCommand(
                    companyId = cmd.companyId,
                    branchId = cmd.branchId,
                    entryDate = cmd.voucherDate,
                    entryType = EntryType.STANDARD,
                    documentType = ctx.docType,
                    currencyCode = cmd.currencyCode,
                    exchangeRate = ctx.rate,
                    referenceNo = voucherNumber,
                    description = ctx.description,
                    lines = ctx.journalLines,
                    userId = actor.id,
                    postImmediately = true
                ),
                actor
            )

            val voucher = FinancialVoucherEntity(
                companyId = cmd.companyId,
                branchId = cmd.branchId,
                costCenterId = cmd.costCenterId,
                voucherNumber = voucherNumber,
                voucherType = cmd.voucherType,
                voucherDate = cmd.voucherDate,
                treasuryAccountId = ctx.treasury.id,
                targetTreasuryAccountId = ctx.targetTreasury?.id,
                partyId = ctx.party?.id,
                counterAccountId = ctx.resolvedCounterAccountId,
                currencyCode = cmd.currencyCode,
                exchangeRate = ctx.rate,
                amountForeign = ctx.amountForeign,
                amountBase = ctx.amountBase,
                description = ctx.description,
                referenceNo = cmd.referenceNo?.takeIf { it.isNotBlank() },
                status = DocumentStatus.POSTED,
                journalEntryId = postedEntry.entry.id,
                createdByUserId = actor.id,
                syncUuid = cleanKey ?: UUID.randomUUID().toString()
            )
            val voucherId = partyTreasuryDao.insertVoucher(voucher)

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = cmd.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.POST,
                    entityType = "FinancialVoucher",
                    entityId = voucherId.toString(),
                    summaryAr = "إنشاء وترحيل ${cmd.voucherType.labelAr} رقم $voucherNumber بمبلغ ${DecimalMath.formatMoney(ctx.amountBase)} (${postedEntry.entry.entryNumber})"
                )
            )
            voucher.copy(id = voucherId) to postedEntry
        }
    }

    suspend fun reconcileBankVoucher(voucherId: Long, reconciled: Boolean, userId: Long): FinancialVoucherEntity {
        val pre = partyTreasuryDao.getVoucherById(voucherId)
            ?: throw AccountingException.EntityNotFound("السند #$voucherId")
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.CREATE_INVOICES_VOUCHERS,
            companyId = pre.companyId,
            entityType = "BankReconciliation",
            entityId = voucherId.toString()
        )
        return accountingEngine.runInWriteTransaction {
            val v = partyTreasuryDao.getVoucherById(voucherId)
                ?: throw AccountingException.EntityNotFound("السند #$voucherId")
            if (v.status != DocumentStatus.POSTED) {
                throw AccountingException.ValidationError("لا يمكن إجراء المطابقة البنكية إلا للسندات المرحلة")
            }
            val src = partyTreasuryDao.getTreasuryById(v.treasuryAccountId)
                ?: throw AccountingException.EntityNotFound("حساب الخزينة #${v.treasuryAccountId}")
            val dst = v.targetTreasuryAccountId?.let { partyTreasuryDao.getTreasuryById(it) }
            if (src.treasuryType != TreasuryType.BANK && dst?.treasuryType != TreasuryType.BANK) {
                throw AccountingException.ValidationError("المطابقة البنكية مخصصة للحركات التي تشمل حساباً بنكياً")
            }
            val now = System.currentTimeMillis()
            val updated = v.copy(
                isBankReconciled = reconciled,
                reconciledAt = if (reconciled) now else null,
                reconciledByUserId = if (reconciled) actor.id else null,
                updatedAt = now
            )
            partyTreasuryDao.updateVoucher(updated)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = v.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.UPDATE,
                    entityType = "BankReconciliation",
                    entityId = v.id.toString(),
                    summaryAr = "${if (reconciled) "تأكيد" else "إلغاء"} المطابقة البنكية للسند ${v.voucherNumber}"
                )
            )
            updated
        }
    }

    private suspend fun resolveControlAccountIds(companyId: Long, forReceivables: Boolean): Set<Long> {
        val targetClassification = if (forReceivables) {
            AccountClassification.ACCOUNTS_RECEIVABLE
        } else {
            AccountClassification.ACCOUNTS_PAYABLE
        }
        return accountDao.getAccountsForCompany(companyId)
            .filter { it.classification == targetClassification }
            .map { it.id }
            .toSet()
    }

    private fun isPartySettlementVoucher(
        v: FinancialVoucherEntity,
        party: PartyEntity,
        arControlIds: Set<Long>,
        apControlIds: Set<Long>,
        forReceivables: Boolean
    ): Boolean {
        if (v.partyId != party.id || v.status != DocumentStatus.POSTED) return false
        val counter = v.counterAccountId ?: return false
        return if (forReceivables) {
            counter == party.receivableAccountId || counter in arControlIds
        } else {
            counter == party.payableAccountId || counter in apControlIds
        }
    }

    /**
     * Computes Customers Receivable or Suppliers Payable Debt Aging using FIFO allocation of
     * returns and settlement vouchers (receipts/payments) against credit invoices.
     */
    suspend fun computeDebtAging(
        companyId: Long,
        forReceivables: Boolean,
        asOfDate: Long
    ): List<PartyAgingRow> {
        val parties = partyTreasuryDao.getPartiesForCompany(companyId).filter {
            if (forReceivables) it.partyType == PartyType.CUSTOMER || it.partyType == PartyType.BOTH
            else it.partyType == PartyType.SUPPLIER || it.partyType == PartyType.BOTH
        }
        val invoices = commercialDao.getInvoicesWithLinesForCompany(companyId).map { it.invoice }
            .filter { it.status == DocumentStatus.POSTED && it.invoiceDate <= asOfDate }
        val vouchers = partyTreasuryDao.getVouchersForCompany(companyId)
            .filter { it.status == DocumentStatus.POSTED && it.voucherDate <= asOfDate }
        val arIds = resolveControlAccountIds(companyId, forReceivables = true)
        val apIds = resolveControlAccountIds(companyId, forReceivables = false)

        return parties.mapNotNull { party ->
            val primaryType = if (forReceivables) InvoiceType.SALES else InvoiceType.PURCHASE
            val returnType = if (forReceivables) InvoiceType.SALES_RETURN else InvoiceType.PURCHASE_RETURN
            val settlementVoucherType = if (forReceivables) VoucherType.RECEIPT else VoucherType.PAYMENT

            val partyCreditInvoices = invoices
                .filter { it.partyId == party.id && it.invoiceType == primaryType && it.paymentMethod == PaymentMethod.CREDIT }
                .sortedWith(compareBy({ it.invoiceDate }, { it.id }))

            val returnsTotal = DecimalMath.sum(
                invoices.filter { it.partyId == party.id && it.invoiceType == returnType && it.paymentMethod == PaymentMethod.CREDIT }
                    .map { it.totalBase }
            )
            val vouchersTotal = DecimalMath.sum(
                vouchers.filter {
                    it.voucherType == settlementVoucherType &&
                        isPartySettlementVoucher(it, party, arIds, apIds, forReceivables)
                }.map { it.amountBase }
            )

            var remainingCreditToAllocate = returnsTotal.add(vouchersTotal)
            var b030 = DecimalMath.ZERO
            var b3160 = DecimalMath.ZERO
            var b6190 = DecimalMath.ZERO
            var bOver90 = DecimalMath.ZERO
            var openCount = 0

            for (inv in partyCreditInvoices) {
                var openAmt = inv.totalBase.subtract(inv.paidAmountBase).coerceAtLeast(DecimalMath.ZERO)
                if (DecimalMath.isPositive(remainingCreditToAllocate) && DecimalMath.isPositive(openAmt)) {
                    val settled = openAmt.min(remainingCreditToAllocate)
                    openAmt = openAmt.subtract(settled)
                    remainingCreditToAllocate = remainingCreditToAllocate.subtract(settled)
                }
                if (DecimalMath.isPositive(openAmt)) {
                    openCount++
                    val ageDays = TimeUnit.MILLISECONDS.toDays((asOfDate - inv.invoiceDate).coerceAtLeast(0L))
                    when {
                        ageDays <= 30L -> b030 = b030.add(openAmt)
                        ageDays <= 60L -> b3160 = b3160.add(openAmt)
                        ageDays <= 90L -> b6190 = b6190.add(openAmt)
                        else -> bOver90 = bOver90.add(openAmt)
                    }
                }
            }

            val totalOut = b030.add(b3160).add(b6190).add(bOver90)
            if (DecimalMath.isZero(totalOut) && openCount == 0) {
                null
            } else {
                PartyAgingRow(
                    party = party,
                    totalOutstandingBase = totalOut,
                    bucket0To30 = b030,
                    bucket31To60 = b3160,
                    bucket61To90 = b6190,
                    bucketOver90 = bOver90,
                    openInvoicesCount = openCount
                )
            }
        }
    }

    suspend fun computePartyReceivableBalanceBase(companyId: Long, partyId: Long): BigDecimal {
        val party = partyTreasuryDao.getPartyById(partyId) ?: return DecimalMath.ZERO
        if (party.companyId != companyId) return DecimalMath.ZERO
        val arIds = resolveControlAccountIds(companyId, forReceivables = true)
        val invoices = commercialDao.getInvoicesWithLinesForCompany(companyId)
            .map { it.invoice }
            .filter {
                it.partyId == partyId &&
                    it.status == DocumentStatus.POSTED &&
                    it.paymentMethod == PaymentMethod.CREDIT &&
                    (it.invoiceType == InvoiceType.SALES || it.invoiceType == InvoiceType.SALES_RETURN)
            }
        val vouchers = partyTreasuryDao.getVouchersForCompany(companyId)
            .filter { isPartySettlementVoucher(it, party, arIds, emptySet(), forReceivables = true) }

        var bal = DecimalMath.ZERO
        for (inv in invoices) {
            when (inv.invoiceType) {
                InvoiceType.SALES -> bal = bal.add(inv.totalBase)
                InvoiceType.SALES_RETURN -> bal = bal.subtract(inv.totalBase)
                else -> Unit
            }
        }
        for (v in vouchers) {
            when (v.voucherType) {
                VoucherType.RECEIPT -> bal = bal.subtract(v.amountBase)
                VoucherType.PAYMENT -> bal = bal.add(v.amountBase)
                VoucherType.TRANSFER -> Unit
            }
        }
        return DecimalMath.scaleAmount(bal)
    }

    suspend fun computePartyPayableBalanceBase(companyId: Long, partyId: Long): BigDecimal {
        val party = partyTreasuryDao.getPartyById(partyId) ?: return DecimalMath.ZERO
        if (party.companyId != companyId) return DecimalMath.ZERO
        val apIds = resolveControlAccountIds(companyId, forReceivables = false)
        val invoices = commercialDao.getInvoicesWithLinesForCompany(companyId)
            .map { it.invoice }
            .filter {
                it.partyId == partyId &&
                    it.status == DocumentStatus.POSTED &&
                    it.paymentMethod == PaymentMethod.CREDIT &&
                    (it.invoiceType == InvoiceType.PURCHASE || it.invoiceType == InvoiceType.PURCHASE_RETURN)
            }
        val vouchers = partyTreasuryDao.getVouchersForCompany(companyId)
            .filter { isPartySettlementVoucher(it, party, emptySet(), apIds, forReceivables = false) }

        var bal = DecimalMath.ZERO
        for (inv in invoices) {
            when (inv.invoiceType) {
                InvoiceType.PURCHASE -> bal = bal.add(inv.totalBase)
                InvoiceType.PURCHASE_RETURN -> bal = bal.subtract(inv.totalBase)
                else -> Unit
            }
        }
        for (v in vouchers) {
            when (v.voucherType) {
                VoucherType.PAYMENT -> bal = bal.subtract(v.amountBase)
                VoucherType.RECEIPT -> bal = bal.add(v.amountBase)
                VoucherType.TRANSFER -> Unit
            }
        }
        return DecimalMath.scaleAmount(bal)
    }

    suspend fun computePartyBalanceBase(companyId: Long, partyId: Long): BigDecimal {
        val party = partyTreasuryDao.getPartyById(partyId) ?: return DecimalMath.ZERO
        if (party.companyId != companyId) return DecimalMath.ZERO
        return when (party.partyType) {
            PartyType.CUSTOMER -> computePartyReceivableBalanceBase(companyId, partyId)
            PartyType.SUPPLIER -> computePartyPayableBalanceBase(companyId, partyId)
            PartyType.BOTH -> DecimalMath.scaleAmount(
                computePartyReceivableBalanceBase(companyId, partyId)
                    .subtract(computePartyPayableBalanceBase(companyId, partyId))
            )
        }
    }

    suspend fun generatePartyStatement(
        companyId: Long,
        partyId: Long,
        fromDate: Long,
        toDate: Long
    ): PartyStatementReport {
        val party = partyTreasuryDao.getPartyById(partyId)
            ?: throw AccountingException.EntityNotFound("العميل/المورد #$partyId")
        if (party.companyId != companyId) {
            throw AccountingException.ValidationError("الطرف المحدد لا يتبع هذه الشركة")
        }
        val arIds = resolveControlAccountIds(companyId, forReceivables = true)
        val apIds = resolveControlAccountIds(companyId, forReceivables = false)
        val isSupplierPerspective = party.partyType == PartyType.SUPPLIER

        data class RawDoc(
            val date: Long,
            val sortOrder: Long,
            val number: String,
            val typeLabel: String,
            val desc: String,
            val debit: BigDecimal,
            val credit: BigDecimal,
            val signedDeltaForParty: BigDecimal
        )

        val rawDocs = ArrayList<RawDoc>()
        val invoices = commercialDao.getInvoicesWithLinesForCompany(companyId)
            .map { it.invoice }
            .filter {
                it.partyId == partyId &&
                    it.status == DocumentStatus.POSTED &&
                    it.paymentMethod == PaymentMethod.CREDIT &&
                    it.invoiceDate <= toDate
            }

        for (inv in invoices) {
            val (d, c) = when (inv.invoiceType) {
                InvoiceType.SALES, InvoiceType.PURCHASE_RETURN -> inv.totalBase to DecimalMath.ZERO
                InvoiceType.SALES_RETURN, InvoiceType.PURCHASE -> DecimalMath.ZERO to inv.totalBase
            }
            val signed = if (isSupplierPerspective) c.subtract(d) else d.subtract(c)
            rawDocs.add(
                RawDoc(
                    date = inv.invoiceDate,
                    sortOrder = inv.id,
                    number = inv.invoiceNumber,
                    typeLabel = inv.invoiceType.labelAr,
                    desc = inv.notes.ifBlank { "${inv.invoiceType.labelAr} رقم ${inv.invoiceNumber}" },
                    debit = d,
                    credit = c,
                    signedDeltaForParty = signed
                )
            )
        }

        val vouchers = partyTreasuryDao.getVouchersForCompany(companyId)
            .filter { v ->
                v.partyId == partyId &&
                    v.status == DocumentStatus.POSTED &&
                    v.voucherDate <= toDate &&
                    (isPartySettlementVoucher(v, party, arIds, apIds, forReceivables = true) ||
                        isPartySettlementVoucher(v, party, arIds, apIds, forReceivables = false))
            }

        for (v in vouchers) {
            val (d, c) = when (v.voucherType) {
                VoucherType.PAYMENT -> v.amountBase to DecimalMath.ZERO
                VoucherType.RECEIPT -> DecimalMath.ZERO to v.amountBase
                VoucherType.TRANSFER -> continue
            }
            val signed = if (isSupplierPerspective) c.subtract(d) else d.subtract(c)
            rawDocs.add(
                RawDoc(
                    date = v.voucherDate,
                    sortOrder = v.id,
                    number = v.voucherNumber,
                    typeLabel = v.voucherType.labelAr,
                    desc = v.description,
                    debit = d,
                    credit = c,
                    signedDeltaForParty = signed
                )
            )
        }

        var openingBal = DecimalMath.ZERO
        val periodLines = ArrayList<PartyStatementLine>()
        var totDebit = DecimalMath.ZERO
        var totCredit = DecimalMath.ZERO

        for (doc in rawDocs.sortedWith(compareBy({ it.date }, { it.sortOrder }))) {
            if (doc.date < fromDate) {
                openingBal = openingBal.add(doc.signedDeltaForParty)
            } else {
                val prev = periodLines.lastOrNull()?.runningBalanceBase ?: openingBal
                val running = prev.add(doc.signedDeltaForParty)
                totDebit = totDebit.add(doc.debit)
                totCredit = totCredit.add(doc.credit)
                periodLines.add(
                    PartyStatementLine(
                        date = doc.date,
                        documentNumber = doc.number,
                        documentTypeLabelAr = doc.typeLabel,
                        description = doc.desc,
                        debitBase = doc.debit,
                        creditBase = doc.credit,
                        runningBalanceBase = running
                    )
                )
            }
        }

        val closingBal = periodLines.lastOrNull()?.runningBalanceBase ?: openingBal
        return PartyStatementReport(
            party = party,
            fromDate = fromDate,
            toDate = toDate,
            openingBalanceBase = DecimalMath.scaleAmount(openingBal),
            lines = periodLines,
            totalDebitBase = DecimalMath.scaleAmount(totDebit),
            totalCreditBase = DecimalMath.scaleAmount(totCredit),
            closingBalanceBase = DecimalMath.scaleAmount(closingBal)
        )
    }
}
