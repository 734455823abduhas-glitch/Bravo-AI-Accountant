package com.example.domain.engine

import androidx.room.withTransaction
import com.example.core.decimal.DecimalMath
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

    suspend fun suggestNextCode(companyId: Long, parentId: Long?): String {
        val accounts = accountDao.getAccountsForCompany(companyId)
        val existingCodes = accounts.map { it.code }.toSet()
        if (parentId == null) {
            var nextRoot = (accounts.filter { it.parentId == null }
                .mapNotNull { it.code.toIntOrNull() }
                .maxOrNull() ?: 0) + 1
            while (nextRoot.toString() in existingCodes) {
                nextRoot++
            }
            return nextRoot.toString()
        }

        val parent = accounts.firstOrNull { it.id == parentId } ?: return ""
        val siblings = accounts.filter { it.parentId == parentId }
        val suffixLength = if (parent.level == 1 && siblings.any { it.code.length == parent.code.length + 1 }) {
            1
        } else {
            val detected = siblings.mapNotNull {
                if (it.code.startsWith(parent.code)) it.code.removePrefix(parent.code).length else null
            }.maxOrNull()
            (detected ?: 2).coerceIn(1, 4)
        }

        val maxSuffix = siblings.mapNotNull {
            if (it.code.startsWith(parent.code)) {
                it.code.removePrefix(parent.code).toIntOrNull()
            } else null
        }.maxOrNull() ?: 0

        var candidateNum = maxSuffix + 1
        while (true) {
            val formattedSuffix = candidateNum.toString().padStart(suffixLength, '0')
            val candidate = "${parent.code}$formattedSuffix"
            if (candidate !in existingCodes) {
                return candidate
            }
            candidateNum++
        }
    }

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
                if (accountDao.countJournalLines(p.id) > 0 ||
                    accountDao.countOpeningBalanceLines(p.id) > 0 ||
                    accountDao.countAccountMappings(p.id) > 0
                ) {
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
            val resolvedNormal = command.normalBalance ?: parent?.normalBalance ?: resolvedType.defaultNormalBalance

            val newAccount = AccountEntity(
                companyId = command.companyId,
                parentId = parent?.id,
                code = cleanCode,
                path = path,
                level = level,
                nameAr = cleanNameAr,
                nameEn = cleanNameEn,
                accountType = resolvedType,
                classification = command.classification,
                normalBalance = resolvedNormal,
                isPostable = command.isPostable,
                currencyCode = command.currencyCode?.takeIf { it.isNotBlank() },
                requireCostCenter = command.requireCostCenter,
                isSystemAccount = false,
                isActive = true,
                notes = command.notes?.trim()?.takeIf { it.isNotEmpty() }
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

    suspend fun updateAccount(command: UpdateAccountCommand): AccountEntity {
        val actor = permissionGuard.requirePermission(
            userId = command.userId,
            permission = Permission.MANAGE_CHART_OF_ACCOUNTS,
            companyId = command.companyId,
            entityType = "Account",
            entityId = command.accountId.toString()
        )

        val cleanCode = command.code.trim()
        val cleanNameAr = command.nameAr.trim()
        val cleanNameEn = command.nameEn.trim().ifBlank { cleanNameAr }
        if (cleanCode.isEmpty() || cleanNameAr.isEmpty()) {
            throw AccountingException.ValidationError("رمز الحساب والاسم العربي مطلوبان")
        }

        return db.withTransaction {
            val current = accountDao.getAccountById(command.accountId)
                ?: throw AccountingException.EntityNotFound("الحساب #${command.accountId}")
            if (current.companyId != command.companyId) {
                throw AccountingException.ValidationError("الحساب لا ينتمي لهذه الشركة")
            }

            val duplicate = accountDao.getAccountByCode(command.companyId, cleanCode)
            if (duplicate != null && duplicate.id != current.id) {
                throw AccountingException.DuplicateAccountCode(cleanCode)
            }

            val childrenCount = accountDao.countChildren(current.id)
            if (command.isPostable && childrenCount > 0) {
                throw AccountingException.AccountHasChildrenCannotBePostable(current.code)
            }

            val hasFinancialUsage = accountDao.countJournalLines(current.id) > 0 ||
                accountDao.countOpeningBalanceLines(current.id) > 0 ||
                accountDao.countAccountMappings(current.id) > 0
            if (!command.isPostable && hasFinancialUsage) {
                throw AccountingException.AccountHasMovementsCannotBeParent(current.code)
            }

            val allAccounts = accountDao.getAccountsForCompany(command.companyId)
            val newParent = command.parentId?.let { pid ->
                if (pid == current.id) {
                    throw AccountingException.AccountCycleNotAllowed(current.code)
                }
                val p = allAccounts.firstOrNull { it.id == pid }
                    ?: throw AccountingException.EntityNotFound("الحساب الأب #$pid")
                if (p.path.startsWith(current.path)) {
                    throw AccountingException.AccountCycleNotAllowed(current.code)
                }
                if (accountDao.countJournalLines(p.id) > 0 ||
                    accountDao.countOpeningBalanceLines(p.id) > 0 ||
                    accountDao.countAccountMappings(p.id) > 0
                ) {
                    throw AccountingException.AccountHasMovementsCannotBeParent(p.code)
                }
                if (p.isPostable) {
                    accountDao.updateAccount(p.copy(isPostable = false, updatedAt = System.currentTimeMillis()))
                }
                p
            }

            val resolvedLevel = (newParent?.level ?: 0) + 1
            val resolvedPath = if (newParent == null) "/$cleanCode/" else "${newParent.path}$cleanCode/"
            val resolvedType = newParent?.accountType ?: command.accountType
            val now = System.currentTimeMillis()

            val updated = current.copy(
                parentId = newParent?.id,
                code = cleanCode,
                path = resolvedPath,
                level = resolvedLevel,
                nameAr = cleanNameAr,
                nameEn = cleanNameEn,
                accountType = resolvedType,
                classification = command.classification,
                normalBalance = command.normalBalance,
                isPostable = command.isPostable,
                currencyCode = command.currencyCode?.takeIf { it.isNotBlank() },
                requireCostCenter = command.requireCostCenter,
                isActive = command.isActive,
                notes = command.notes?.trim()?.takeIf { it.isNotEmpty() },
                updatedAt = now
            )
            accountDao.updateAccount(updated)

            // Propagate path, level, and accountType updates to all descendants if parent/code/type changed
            if (current.path != resolvedPath || current.level != resolvedLevel || current.accountType != resolvedType) {
                propagateHierarchyChanges(updated, allAccounts, now)
            }

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = updated.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.UPDATE,
                    entityType = "Account",
                    entityId = updated.id.toString(),
                    summaryAr = "تعديل الحساب ${updated.code} - ${updated.nameAr} (${updated.normalBalance.labelAr})"
                )
            )
            updated
        }
    }

    private suspend fun propagateHierarchyChanges(
        parent: AccountEntity,
        allAccounts: List<AccountEntity>,
        now: Long
    ) {
        val children = allAccounts.filter { it.parentId == parent.id }
        for (child in children) {
            val updatedChild = child.copy(
                level = parent.level + 1,
                path = "${parent.path}${child.code}/",
                accountType = parent.accountType,
                updatedAt = now
            )
            accountDao.updateAccount(updatedChild)
            propagateHierarchyChanges(updatedChild, allAccounts, now)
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
                        "إعادة تفعيل الحساب ${account.code} - ${account.nameAr}"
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
                throw AccountingException.AccountCannotBeDeleted("مرتبط بحسابات فرعية")
            }
            if (accountDao.countJournalLines(accountId) > 0) {
                throw AccountingException.AccountCannotBeDeleted("مرتبط بحركات مالية في القيود")
            }
            if (accountDao.countOpeningBalanceLines(accountId) > 0) {
                throw AccountingException.AccountCannotBeDeleted("مرتبط بأرصدة افتتاحية")
            }
            if (accountDao.countAccountMappings(accountId) > 0 || accountDao.countOperationalReferences(accountId) > 0) {
                throw AccountingException.AccountCannotBeDeleted("مرتبط بربط محاسبي (عملاء/موردين/صناديق/مخزون/ضرائب/أصول)")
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

    suspend fun exportChartOfAccountsExcel(companyId: Long, userId: Long): ByteArray {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_CHART_OF_ACCOUNTS,
            companyId = companyId,
            entityType = "AccountExport"
        )
        val accounts = accountDao.getAccountsForCompany(companyId)
        val bytes = CoaExcelCodec.exportToXlsx(accounts)
        securityDao.insertAuditLog(
            AuditLogEntity(
                companyId = companyId,
                userId = actor.id,
                username = actor.username,
                action = AuditAction.EXPORT,
                entityType = "ChartOfAccounts",
                entityId = companyId.toString(),
                summaryAr = "تصدير شجرة الحسابات إلى ملف Excel (${accounts.size} حساب)"
            )
        )
        return bytes
    }

    suspend fun importChartOfAccountsExcel(
        companyId: Long,
        bytes: ByteArray,
        updateExisting: Boolean = false,
        userId: Long
    ): CoaExcelImportResult {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_CHART_OF_ACCOUNTS,
            companyId = companyId,
            entityType = "AccountImport"
        )

        val parseReport = try {
            CoaExcelCodec.parseImportWithReport(bytes)
        } catch (e: Exception) {
            throw AccountingException.ValidationError("تعذر قراءة ملف Excel: ${e.message}")
        }
        val rows = parseReport.rows
        if (rows.isEmpty()) {
            if (parseReport.rowErrors.isNotEmpty()) {
                throw AccountingException.ValidationError(
                    "تعذر استيراد ملف Excel:\n${parseReport.rowErrors.take(5).joinToString("\n")}"
                )
            }
            throw AccountingException.ValidationError("ملف Excel فارغ أو لا يحتوي على صفوف حسابات صالحة")
        }

        return db.withTransaction {
            val deduplicated = ArrayList<CoaExcelRow>(rows.size)
            val seenCodesInFile = HashSet<String>(rows.size)
            val errors = parseReport.rowErrors.toMutableList()
            var skipped = 0

            for (r in rows) {
                if (!seenCodesInFile.add(r.code)) {
                    errors.add("تكرار رقم الحساب داخل الملف: ${r.code}")
                    skipped++
                } else {
                    deduplicated.add(r)
                }
            }

            val remaining = deduplicated.toMutableList()
            var inserted = 0
            var updated = 0

            // Multi-pass topological resolution so parents created in the same file resolve cleanly
            var progressed = true
            while (remaining.isNotEmpty() && progressed) {
                progressed = false
                val iterator = remaining.iterator()
                while (iterator.hasNext()) {
                    val row = iterator.next()
                    val parentCode = row.parentCode
                    val parent = if (parentCode != null) {
                        val foundParent = accountDao.getAccountByCode(companyId, parentCode)
                        if (foundParent == null) {
                            // If parent might appear later in file, defer to next pass
                            if (remaining.any { it.code == parentCode && it.code != row.code }) {
                                continue
                            } else {
                                errors.add("الحساب ${row.code}: الحساب الأب ($parentCode) غير موجود")
                                iterator.remove()
                                progressed = true
                                continue
                            }
                        }
                        foundParent
                    } else null

                    iterator.remove()
                    progressed = true

                    val existing = accountDao.getAccountByCode(companyId, row.code)
                    if (existing != null) {
                        if (!updateExisting) {
                            skipped++
                            continue
                        }
                        val childrenCount = accountDao.countChildren(existing.id)
                        if (row.isPostable && childrenCount > 0) {
                            errors.add("الحساب ${row.code}: يحتوي على حسابات فرعية ولا يمكن تحويله لحساب حركة")
                            continue
                        }
                        val hasUsage = accountDao.countJournalLines(existing.id) > 0 ||
                            accountDao.countOpeningBalanceLines(existing.id) > 0 ||
                            accountDao.countAccountMappings(existing.id) > 0
                        if (!row.isPostable && hasUsage) {
                            errors.add("الحساب ${row.code}: مرتبط بحركات ولا يمكن تحويله لحساب تجميعي")
                            continue
                        }
                        accountDao.updateAccount(
                            existing.copy(
                                nameAr = row.nameAr,
                                nameEn = row.nameEn,
                                classification = row.classification,
                                normalBalance = if (row.hasExplicitNormalBalance) row.normalBalance else existing.normalBalance,
                                isPostable = row.isPostable,
                                currencyCode = row.currencyCode,
                                requireCostCenter = row.requireCostCenter,
                                isActive = row.isActive,
                                notes = row.notes,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        updated++
                    } else {
                        if (parent != null) {
                            val parentUsed = accountDao.countJournalLines(parent.id) > 0 ||
                                accountDao.countOpeningBalanceLines(parent.id) > 0 ||
                                accountDao.countAccountMappings(parent.id) > 0
                            if (parentUsed) {
                                errors.add("الحساب ${row.code}: الأب (${parent.code}) مرتبط بحركات مالية")
                                continue
                            }
                            if (row.hasExplicitAccountType && row.accountType != parent.accountType) {
                                errors.add("الحساب ${row.code}: نوع الحساب (${row.accountType.labelAr}) لا يطابق نوع الحساب الأب (${parent.accountType.labelAr})")
                                continue
                            }
                            if (parent.isPostable) {
                                accountDao.updateAccount(parent.copy(isPostable = false, updatedAt = System.currentTimeMillis()))
                            }
                        }
                        val level = (parent?.level ?: 0) + 1
                        val path = if (parent == null) "/${row.code}/" else "${parent.path}${row.code}/"
                        val resolvedType = parent?.accountType ?: row.accountType
                        val resolvedNormal = if (row.hasExplicitNormalBalance) {
                            row.normalBalance
                        } else {
                            parent?.normalBalance ?: resolvedType.defaultNormalBalance
                        }
                        accountDao.insertAccount(
                            AccountEntity(
                                companyId = companyId,
                                parentId = parent?.id,
                                code = row.code,
                                path = path,
                                level = level,
                                nameAr = row.nameAr,
                                nameEn = row.nameEn,
                                accountType = resolvedType,
                                classification = row.classification,
                                normalBalance = resolvedNormal,
                                isPostable = row.isPostable,
                                currencyCode = row.currencyCode,
                                requireCostCenter = row.requireCostCenter,
                                isSystemAccount = false,
                                isActive = row.isActive,
                                notes = row.notes
                            )
                        )
                        inserted++
                    }
                }
            }

            if (remaining.isNotEmpty()) {
                remaining.forEach {
                    errors.add("الحساب ${it.code}: تعذر حل التسلسل الهرمي للأب (${it.parentCode})")
                }
            }

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.IMPORT,
                    entityType = "ChartOfAccounts",
                    entityId = companyId.toString(),
                    summaryAr = "استيراد شجرة الحسابات من Excel: إضافة $inserted، تحديث $updated، تخطي $skipped"
                )
            )
            CoaExcelImportResult(inserted, updated, skipped, errors)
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
