package com.example.domain.engine

import androidx.room.withTransaction
import com.example.core.decimal.DecimalMath
import com.example.core.security.SecurityUtils
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.JournalLineEntity
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.NormalBalance
import com.example.data.local.enums.Permission
import java.math.BigDecimal

class ChartOfAccountsEngine(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard
) {
    private val accountDao = db.accountDao()
    private val securityDao = db.securityDao()

    suspend fun createAccount(command: CreateAccountCommand): AccountEntity {
        val actor = permissionGuard.requirePermission(
            userId = command.userId,
            permission = Permission.MANAGE_CHART_OF_ACCOUNTS,
            companyId = command.companyId,
            entityType = "Account"
        )

        val cleanCode = command.code.trim()
        val cleanNameAr = command.nameAr.trim()
        val cleanNameEn = command.nameEn.trim().ifBlank { cleanNameAr }

        if (cleanCode.isEmpty() || cleanNameAr.isEmpty()) {
            throw AccountingException.ValidationError("رمز الحساب والاسم العربي مطلوبان")
        }

        return db.withTransaction {
            val existing = accountDao.getAccountByCode(command.companyId, cleanCode)
            if (existing != null) {
                throw AccountingException.DuplicateAccountCode(cleanCode)
            }

            val parent = command.parentId?.let { pid ->
                val p = accountDao.getAccountById(pid)
                    ?: throw AccountingException.EntityNotFound("الحساب الأب #$pid")
                if (p.companyId != command.companyId) {
                    throw AccountingException.ValidationError("الحساب الأب ينتمي لشركة أخرى")
                }
                if (accountDao.countJournalLines(p.id) > 0) {
                    throw AccountingException.AccountHasMovementsCannotBeParent(p.code)
                }
                if (p.isPostable) {
                    accountDao.updateAccount(
                        p.copy(
                            isPostable = false,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                p
            }

            val level = (parent?.level ?: 0) + 1
            val path = if (parent == null) "/$cleanCode/" else "${parent.path}$cleanCode/"
            val resolvedType = parent?.accountType ?: command.accountType

            val newAccount = AccountEntity(
                companyId = command.companyId,
                parentId = parent?.id,
                code = cleanCode,
                path = path,
                level = level,
                nameAr = cleanNameAr,
                nameEn = cleanNameEn,
                accountType = resolvedType,
                normalBalance = resolvedType.defaultNormalBalance,
                isPostable = command.isPostable,
                currencyCode = command.currencyCode?.takeIf { it.isNotBlank() },
                requireCostCenter = command.requireCostCenter,
                isSystemAccount = false,
                isActive = true
            )

            val insertedId = accountDao.insertAccount(newAccount)
            val saved = newAccount.copy(id = insertedId)

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = command.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "Account",
                    entityId = insertedId.toString(),
                    summaryAr = "إضافة حساب جديد: ${saved.code} - ${saved.nameAr} (المستوى ${saved.level})"
                )
            )
            saved
        }
    }

    suspend fun setAccountActive(accountId: Long, isActive: Boolean, userId: Long) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_CHART_OF_ACCOUNTS,
            entityType = "Account",
            entityId = accountId.toString()
        )

        db.withTransaction {
            val account = accountDao.getAccountById(accountId)
                ?: throw AccountingException.EntityNotFound("الحساب #$accountId")
            accountDao.updateAccount(
                account.copy(
                    isActive = isActive,
                    updatedAt = System.currentTimeMillis()
                )
            )
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = account.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.UPDATE,
                    entityType = "Account",
                    entityId = account.id.toString(),
                    summaryAr = if (isActive) {
                        "تفعيل الحساب ${account.code} - ${account.nameAr}"
                    } else {
                        "إيقاف الحساب ${account.code} - ${account.nameAr}"
                    }
                )
            )
        }
    }

    suspend fun deleteAccount(accountId: Long, userId: Long) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_CHART_OF_ACCOUNTS,
            entityType = "Account",
            entityId = accountId.toString()
        )

        db.withTransaction {
            val account = accountDao.getAccountById(accountId)
                ?: throw AccountingException.EntityNotFound("الحساب #$accountId")
            if (account.isSystemAccount) {
                throw AccountingException.AccountCannotBeDeleted("حساب نظامي أساسي")
            }
            if (accountDao.countChildren(accountId) > 0) {
                throw AccountingException.AccountCannotBeDeleted("يحتوي على حسابات فرعية")
            }
            if (accountDao.countJournalLines(accountId) > 0) {
                throw AccountingException.AccountCannotBeDeleted("مرتبط بحركات مالية في القيود")
            }
            accountDao.deleteAccountById(accountId)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = account.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.DELETE,
                    entityType = "Account",
                    entityId = account.id.toString(),
                    summaryAr = "حذف الحساب ${account.code} - ${account.nameAr}"
                )
            )
        }
    }

    fun buildTreeNodes(
        accounts: List<AccountEntity>,
        postedLines: List<JournalLineEntity>
    ): List<AccountTreeNode> {
        if (accounts.isEmpty()) return emptyList()

        val directDebit = HashMap<Long, BigDecimal>()
        val directCredit = HashMap<Long, BigDecimal>()
        for (line in postedLines) {
            directDebit[line.accountId] =
                (directDebit[line.accountId] ?: DecimalMath.ZERO).add(line.debitBase)
            directCredit[line.accountId] =
                (directCredit[line.accountId] ?: DecimalMath.ZERO).add(line.creditBase)
        }

        val childrenMap = accounts.groupBy { it.parentId }
        val debitTotals = HashMap<Long, BigDecimal>()
        val creditTotals = HashMap<Long, BigDecimal>()

        fun computeSubtreeTotals(accountId: Long): Pair<BigDecimal, BigDecimal> {
            debitTotals[accountId]?.let { d ->
                return d to (creditTotals[accountId] ?: DecimalMath.ZERO)
            }
            var totalD = directDebit[accountId] ?: DecimalMath.ZERO
            var totalC = directCredit[accountId] ?: DecimalMath.ZERO
            val kids = childrenMap[accountId].orEmpty()
            for (child in kids) {
                val (cd, cc) = computeSubtreeTotals(child.id)
                totalD = totalD.add(cd)
                totalC = totalC.add(cc)
            }
            debitTotals[accountId] = totalD
            creditTotals[accountId] = totalC
            return totalD to totalC
        }

        accounts.forEach { computeSubtreeTotals(it.id) }

        val ordered = ArrayList<AccountTreeNode>(accounts.size)
        fun appendInPreOrder(parentId: Long?) {
            val kids = childrenMap[parentId].orEmpty().sortedBy { it.code }
            for (acc in kids) {
                val d = debitTotals[acc.id] ?: DecimalMath.ZERO
                val c = creditTotals[acc.id] ?: DecimalMath.ZERO
                val balance = when (acc.normalBalance) {
                    NormalBalance.DEBIT -> d.subtract(c)
                    NormalBalance.CREDIT -> c.subtract(d)
                }
                val hasKids = !childrenMap[acc.id].isNullOrEmpty()
                ordered.add(
                    AccountTreeNode(
                        account = acc,
                        balanceBase = balance,
                        totalDebitBase = d,
                        totalCreditBase = c,
                        hasChildren = hasKids
                    )
                )
                appendInPreOrder(acc.id)
            }
        }
        appendInPreOrder(null)
        return ordered
    }
}
