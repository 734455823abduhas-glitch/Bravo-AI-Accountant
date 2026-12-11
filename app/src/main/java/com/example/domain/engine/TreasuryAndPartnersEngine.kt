package com.example.domain.engine

import androidx.room.withTransaction
import com.example.core.decimal.DecimalMath
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.FinancialVoucherEntity
import com.example.data.local.entity.JournalEntryWithLines
import com.example.data.local.entity.PartyEntity
import com.example.data.local.entity.TreasuryAccountEntity
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.DocumentStatus
import com.example.data.local.enums.DocumentType
import com.example.data.local.enums.EntryType
import com.example.data.local.enums.InvoiceType
import com.example.data.local.enums.PartyType
import com.example.data.local.enums.PaymentMethod
import com.example.data.local.enums.Permission
import com.example.data.local.enums.TreasuryType
import com.example.data.local.enums.VoucherType
import java.math.BigDecimal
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
    val userId: Long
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

class TreasuryAndPartnersEngine(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard,
    private val accountingEngine: AccountingEngine
) {
    private val partyTreasuryDao = db.partyTreasuryDao()
    private val accountDao = db.accountDao()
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
        if (partyTreasuryDao.getPartyByCode(cmd.companyId, cleanCode) != null) {
            throw AccountingException.ValidationError("رمز العميل/المورد ($cleanCode) مسجل مسبقاً")
        }

        return db.withTransaction {
            val defaultAr = cmd.receivableAccountId ?: accountDao.getAccountByCode(cmd.companyId, "110301")?.id
            val defaultAp = cmd.payableAccountId ?: accountDao.getAccountByCode(cmd.companyId, "210101")?.id
            val entity = PartyEntity(
                companyId = cmd.companyId,
                code = cleanCode,
                nameAr = cmd.nameAr.trim(),
                nameEn = cmd.nameEn.trim().ifBlank { cmd.nameAr.trim() },
                partyType = cmd.partyType,
                phone = cmd.phone?.trim()?.takeIf { it.isNotEmpty() },
                taxNumber = cmd.taxNumber?.trim()?.takeIf { it.isNotEmpty() },
                creditLimit = DecimalMath.scaleAmount(cmd.creditLimit.coerceAtLeast(BigDecimal.ZERO)),
                paymentTermsDays = cmd.paymentTermsDays.coerceAtLeast(0),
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
        val glAccount = accountDao.getAccountById(cmd.glAccountId)
            ?: throw AccountingException.EntityNotFound("الحساب المحاسبي #${cmd.glAccountId}")
        if (!glAccount.isPostable || !glAccount.isActive) {
            throw AccountingException.NonPostableAccount(glAccount.code, glAccount.nameAr)
        }
        return db.withTransaction {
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

    suspend fun createAndPostVoucher(cmd: CreateVoucherCommand): Pair<FinancialVoucherEntity, JournalEntryWithLines> {
        val actor = permissionGuard.requirePermission(
            userId = cmd.userId,
            permission = Permission.CREATE_INVOICES_VOUCHERS,
            companyId = cmd.companyId,
            entityType = "FinancialVoucher"
        )
        if (!DecimalMath.isPositive(cmd.amountForeign)) {
            throw AccountingException.ValidationError("مبلغ السند يجب أن يكون أكبر من صفر")
        }

        return db.withTransaction {
            val company = orgDao.getCompanyById(cmd.companyId)
                ?: throw AccountingException.EntityNotFound("الشركة #${cmd.companyId}")
            val baseDecimals = currencyDao.getCurrencyByCode(company.baseCurrencyCode)?.decimalPlaces ?: 2
            val (fy, _) = accountingEngine.resolveOpenPeriodInTransaction(cmd.companyId, cmd.voucherDate)

            val treasury = partyTreasuryDao.getTreasuryById(cmd.treasuryAccountId)
                ?: throw AccountingException.EntityNotFound("حساب الخزينة/البنك #${cmd.treasuryAccountId}")
            if (treasury.companyId != cmd.companyId || !treasury.isActive) {
                throw AccountingException.ValidationError("حساب الخزينة/البنك غير صالح أو موقوف")
            }

            val rate = if (cmd.exchangeRate != null && DecimalMath.isPositive(cmd.exchangeRate)) {
                DecimalMath.scaleRate(cmd.exchangeRate)
            } else {
                accountingEngine.resolveHistoricalRate(cmd.companyId, cmd.currencyCode, company.baseCurrencyCode, cmd.voucherDate)
            }
            val amountF = DecimalMath.scaleAmount(cmd.amountForeign)
            val amountBase = DecimalMath.convertToBase(amountF, rate, baseDecimals)

            val docType = when (cmd.voucherType) {
                VoucherType.RECEIPT -> DocumentType.RECEIPT_VOUCHER
                VoucherType.PAYMENT -> DocumentType.PAYMENT_VOUCHER
                VoucherType.TRANSFER -> DocumentType.TRANSFER_VOUCHER
            }
            val voucherNumber = accountingEngine.allocateNextDocNumberInTransaction(cmd.companyId, docType, fy.code)
            val desc = cmd.description.ifBlank { "${cmd.voucherType.labelAr} - ${treasury.nameAr}" }

            val (journalLines, resolvedCounterId) = when (cmd.voucherType) {
                VoucherType.RECEIPT -> {
                    val party = cmd.partyId?.let { partyTreasuryDao.getPartyById(it) }
                    val creditAccountId = cmd.counterAccountId
                        ?: party?.receivableAccountId
                        ?: accountDao.getAccountByCode(cmd.companyId, "110301")?.id
                        ?: throw AccountingException.ValidationError("يرجى تحديد الحساب المقابل أو حساب العميل")
                    listOf(
                        JournalLineInput(treasury.glAccountId, cmd.costCenterId, cmd.currencyCode, rate, amountF, DecimalMath.ZERO, desc),
                        JournalLineInput(creditAccountId, cmd.costCenterId, cmd.currencyCode, rate, DecimalMath.ZERO, amountF, desc)
                    ) to creditAccountId
                }
                VoucherType.PAYMENT -> {
                    val party = cmd.partyId?.let { partyTreasuryDao.getPartyById(it) }
                    val debitAccountId = cmd.counterAccountId
                        ?: party?.payableAccountId
                        ?: accountDao.getAccountByCode(cmd.companyId, "210101")?.id
                        ?: throw AccountingException.ValidationError("يرجى تحديد حساب المصروف أو المورد")
                    listOf(
                        JournalLineInput(debitAccountId, cmd.costCenterId, cmd.currencyCode, rate, amountF, DecimalMath.ZERO, desc),
                        JournalLineInput(treasury.glAccountId, cmd.costCenterId, cmd.currencyCode, rate, DecimalMath.ZERO, amountF, desc)
                    ) to debitAccountId
                }
                VoucherType.TRANSFER -> {
                    val target = cmd.targetTreasuryAccountId?.let { partyTreasuryDao.getTreasuryById(it) }
                        ?: throw AccountingException.ValidationError("يرجى تحديد الصندوق أو البنك المحول إليه")
                    if (target.id == treasury.id) {
                        throw AccountingException.ValidationError("لا يمكن التحويل من الحساب إلى نفسه")
                    }
                    listOf(
                        JournalLineInput(target.glAccountId, cmd.costCenterId, cmd.currencyCode, rate, amountF, DecimalMath.ZERO, "تحويل وارد إلى ${target.nameAr}"),
                        JournalLineInput(treasury.glAccountId, cmd.costCenterId, cmd.currencyCode, rate, DecimalMath.ZERO, amountF, "تحويل صادر من ${treasury.nameAr}")
                    ) to target.glAccountId
                }
            }

            val postedEntry = accountingEngine.createJournalEntryInTransaction(
                CreateJournalCommand(
                    companyId = cmd.companyId,
                    branchId = cmd.branchId,
                    entryDate = cmd.voucherDate,
                    entryType = EntryType.STANDARD,
                    documentType = docType,
                    currencyCode = cmd.currencyCode,
                    exchangeRate = rate,
                    referenceNo = voucherNumber,
                    description = desc,
                    lines = journalLines,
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
                treasuryAccountId = treasury.id,
                targetTreasuryAccountId = cmd.targetTreasuryAccountId,
                partyId = cmd.partyId,
                counterAccountId = resolvedCounterId,
                currencyCode = cmd.currencyCode,
                exchangeRate = rate,
                amountForeign = amountF,
                amountBase = amountBase,
                description = desc,
                referenceNo = cmd.referenceNo?.takeIf { it.isNotBlank() },
                status = DocumentStatus.POSTED,
                journalEntryId = postedEntry.entry.id,
                createdByUserId = actor.id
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
                    summaryAr = "إنشاء وترحيل ${cmd.voucherType.labelAr} رقم $voucherNumber بمبلغ ${DecimalMath.formatMoney(amountBase)} (${postedEntry.entry.entryNumber})"
                )
            )
            voucher.copy(id = voucherId) to postedEntry
        }
    }

    suspend fun reconcileBankVoucher(voucherId: Long, reconciled: Boolean, userId: Long): FinancialVoucherEntity {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.CREATE_INVOICES_VOUCHERS,
            entityType = "BankReconciliation",
            entityId = voucherId.toString()
        )
        return db.withTransaction {
            val v = partyTreasuryDao.getVoucherById(voucherId)
                ?: throw AccountingException.EntityNotFound("السند #$voucherId")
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

        return parties.mapNotNull { party ->
            val primaryType = if (forReceivables) InvoiceType.SALES else InvoiceType.PURCHASE
            val returnType = if (forReceivables) InvoiceType.SALES_RETURN else InvoiceType.PURCHASE_RETURN
            val settlementVoucherType = if (forReceivables) VoucherType.RECEIPT else VoucherType.PAYMENT

            val partyCreditInvoices = invoices
                .filter { it.partyId == party.id && it.invoiceType == primaryType && it.paymentMethod == PaymentMethod.CREDIT }
                .sortedBy { it.invoiceDate }

            val returnsTotal = DecimalMath.sum(
                invoices.filter { it.partyId == party.id && it.invoiceType == returnType && it.paymentMethod == PaymentMethod.CREDIT }
                    .map { it.totalBase }
            )
            val vouchersTotal = DecimalMath.sum(
                vouchers.filter { it.partyId == party.id && it.voucherType == settlementVoucherType }
                    .map { it.amountBase }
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

    suspend fun computePartyBalanceBase(companyId: Long, partyId: Long): BigDecimal {
        val party = partyTreasuryDao.getPartyById(partyId) ?: return DecimalMath.ZERO
        val invoices = commercialDao.getInvoicesWithLinesForCompany(companyId)
            .map { it.invoice }
            .filter { it.partyId == partyId && it.status == DocumentStatus.POSTED && it.paymentMethod == PaymentMethod.CREDIT }
        val vouchers = partyTreasuryDao.getVouchersForCompany(companyId)
            .filter { it.partyId == partyId && it.status == DocumentStatus.POSTED }

        var bal = DecimalMath.ZERO
        for (inv in invoices) {
            when (inv.invoiceType) {
                InvoiceType.SALES -> bal = bal.add(inv.totalBase)
                InvoiceType.SALES_RETURN -> bal = bal.subtract(inv.totalBase)
                InvoiceType.PURCHASE -> bal = bal.subtract(inv.totalBase)
                InvoiceType.PURCHASE_RETURN -> bal = bal.add(inv.totalBase)
            }
        }
        for (v in vouchers) {
            when (v.voucherType) {
                VoucherType.RECEIPT -> bal = bal.subtract(v.amountBase)
                VoucherType.PAYMENT -> bal = bal.add(v.amountBase)
                VoucherType.TRANSFER -> Unit
            }
        }
        return if (party.partyType == PartyType.SUPPLIER) bal.negate() else bal
    }
}
