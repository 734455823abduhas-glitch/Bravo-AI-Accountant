package com.example.domain.engine

import androidx.room.withTransaction
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AccountMappingEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.Permission

/**
 * Manages integration links between operational subledgers
 * (Customers, Suppliers, Cashboxes, Banks, Inventory, Fixed Assets)
 * and active postable GL accounts.
 */
class AccountLinkingEngine(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard
) {
    private val accountDao = db.accountDao()
    private val mappingDao = db.accountMappingDao()
    private val securityDao = db.securityDao()

    suspend fun upsertMapping(command: UpsertAccountMappingCommand): AccountMappingEntity {
        val actor = permissionGuard.requirePermission(
            userId = command.userId,
            permission = Permission.MANAGE_CHART_OF_ACCOUNTS,
            companyId = command.companyId,
            entityType = "AccountMapping"
        )

        val cleanCode = command.referenceCode.trim().uppercase()
        val cleanName = command.referenceNameAr.trim()
        if (cleanCode.isEmpty() || cleanName.isEmpty()) {
            throw AccountingException.ValidationError("رمز واسم الكيان المرتبط مطلوبان")
        }

        return db.withTransaction {
            val account = accountDao.getAccountById(command.accountId)
                ?: throw AccountingException.EntityNotFound("الحساب #${command.accountId}")
            if (account.companyId != command.companyId) {
                throw AccountingException.ValidationError("الحساب المختار لا يتبع الشركة النشطة")
            }
            if (!account.isPostable || !account.isActive) {
                throw AccountingException.MappingAccountMustBePostable(account.code)
            }

            val duplicate = mappingDao.findDuplicate(
                companyId = command.companyId,
                entityType = command.entityType,
                referenceCode = cleanCode,
                linkRole = command.linkRole
            )
            if (duplicate != null && duplicate.id != command.mappingId) {
                throw AccountingException.DuplicateAccountMapping(command.entityType.labelAr, cleanCode)
            }

            val now = System.currentTimeMillis()
            val existing = command.mappingId?.let { mappingDao.getMappingById(it) }
            val saved: AccountMappingEntity = if (existing != null) {
                val updated = existing.copy(
                    branchId = command.branchId,
                    entityType = command.entityType,
                    linkRole = command.linkRole,
                    referenceCode = cleanCode,
                    referenceNameAr = cleanName,
                    accountId = account.id,
                    currencyCode = command.currencyCode?.takeIf { it.isNotBlank() } ?: account.currencyCode,
                    isDefault = command.isDefault,
                    isActive = command.isActive,
                    notes = command.notes?.trim()?.takeIf { it.isNotEmpty() },
                    updatedAt = now
                )
                mappingDao.updateMapping(updated)
                updated
            } else {
                val inserted = AccountMappingEntity(
                    companyId = command.companyId,
                    branchId = command.branchId,
                    entityType = command.entityType,
                    linkRole = command.linkRole,
                    referenceCode = cleanCode,
                    referenceNameAr = cleanName,
                    accountId = account.id,
                    currencyCode = command.currencyCode?.takeIf { it.isNotBlank() } ?: account.currencyCode,
                    isDefault = command.isDefault,
                    isActive = command.isActive,
                    notes = command.notes?.trim()?.takeIf { it.isNotEmpty() },
                    updatedAt = now
                )
                val id = mappingDao.insertMapping(inserted)
                inserted.copy(id = id)
            }

            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = command.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = if (existing != null) AuditAction.UPDATE else AuditAction.CREATE,
                    entityType = "AccountMapping",
                    entityId = saved.id.toString(),
                    summaryAr = "ربط (${saved.entityType.singularAr}: ${saved.referenceNameAr}) بالحساب ${account.code} - ${account.nameAr}"
                )
            )
            saved
        }
    }

    suspend fun setMappingActive(mappingId: Long, isActive: Boolean, userId: Long) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_CHART_OF_ACCOUNTS,
            entityType = "AccountMapping",
            entityId = mappingId.toString()
        )
        db.withTransaction {
            val existing = mappingDao.getMappingById(mappingId)
                ?: throw AccountingException.EntityNotFound("الربط المحاسبي #$mappingId")
            mappingDao.updateMapping(
                existing.copy(isActive = isActive, updatedAt = System.currentTimeMillis())
            )
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = existing.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.UPDATE,
                    entityType = "AccountMapping",
                    entityId = mappingId.toString(),
                    summaryAr = if (isActive) {
                        "تفعيل ربط ${existing.referenceNameAr}"
                    } else {
                        "إيقاف ربط ${existing.referenceNameAr}"
                    }
                )
            )
        }
    }

    suspend fun deleteMapping(mappingId: Long, userId: Long) {
        val actor = permissionGuard.requirePermission(
            userId = userId,
            permission = Permission.MANAGE_CHART_OF_ACCOUNTS,
            entityType = "AccountMapping",
            entityId = mappingId.toString()
        )
        db.withTransaction {
            val existing = mappingDao.getMappingById(mappingId)
                ?: throw AccountingException.EntityNotFound("الربط المحاسبي #$mappingId")
            mappingDao.deleteMappingById(mappingId)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = existing.companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.DELETE,
                    entityType = "AccountMapping",
                    entityId = mappingId.toString(),
                    summaryAr = "حذف ربط ${existing.referenceNameAr} (${existing.referenceCode})"
                )
            )
        }
    }
}
