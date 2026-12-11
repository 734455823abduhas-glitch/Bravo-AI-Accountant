package com.example.domain.engine

import com.example.data.local.dao.SecurityDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.Permission

class PermissionGuard(private val securityDao: SecurityDao) {

    suspend fun requirePermission(
        userId: Long,
        permission: Permission,
        companyId: Long? = null,
        entityType: String = "System",
        entityId: String = "-"
    ): UserEntity {
        val user = securityDao.getUserById(userId)
            ?: throw AccountingException.EntityNotFound("المستخدم #$userId")

        if (!user.isActive) {
            throw AccountingException.PermissionDenied(user.username, "حساب المستخدم موقوف")
        }

        val granted = user.effectivePermissions()
        if (!granted.contains(permission)) {
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = user.id,
                    username = user.username,
                    action = AuditAction.PERMISSION_DENIED,
                    entityType = entityType,
                    entityId = entityId,
                    summaryAr = "محاولة تنفيذ إجراء غير مصرح به: ${permission.labelAr}"
                )
            )
            throw AccountingException.PermissionDenied(user.username, permission.labelAr)
        }
        return user
    }
}
