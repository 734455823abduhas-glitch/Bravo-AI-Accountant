package com.example.domain.engine

import androidx.room.withTransaction
import com.example.core.security.SecurityUtils
import com.example.data.local.BravoAccountingDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.UserEntity
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.Permission
import com.example.data.local.enums.UserRole

class SecurityEngine(
    private val db: BravoAccountingDatabase,
    private val permissionGuard: PermissionGuard
) {
    private val securityDao = db.securityDao()

    suspend fun authenticate(username: String, pin: String, companyId: Long? = null): UserEntity {
        val cleanUser = username.trim()
        val user = securityDao.getUserByUsername(cleanUser)
        if (user == null || !user.isActive || user.pinHash != SecurityUtils.sha256(pin.trim())) {
            if (user != null) {
                securityDao.insertAuditLog(
                    AuditLogEntity(
                        companyId = companyId,
                        userId = user.id,
                        username = user.username,
                        action = AuditAction.LOGIN_FAILED,
                        entityType = "User",
                        entityId = user.id.toString(),
                        summaryAr = "محاولة تسجيل دخول فاشلة برمز PIN غير صحيح للمستخدم (${user.username})"
                    )
                )
            }
            throw AccountingException.InvalidPinCredentials()
        }
        securityDao.insertAuditLog(
            AuditLogEntity(
                companyId = companyId,
                userId = user.id,
                username = user.username,
                action = AuditAction.LOGIN,
                entityType = "User",
                entityId = user.id.toString(),
                summaryAr = "تسجيل دخول ناجح: ${user.fullNameAr} (${user.role.labelAr})"
            )
        )
        return user
    }

    suspend fun createUser(
        username: String,
        fullNameAr: String,
        role: UserRole,
        pin: String,
        customPermissions: Set<Permission>? = null,
        actorUserId: Long,
        companyId: Long? = null
    ): UserEntity {
        val actor = permissionGuard.requirePermission(actorUserId, Permission.MANAGE_USERS, companyId, "User")
        val cleanUsername = username.trim().lowercase()
        if (cleanUsername.length < 3 || fullNameAr.isBlank() || pin.trim().length < 4) {
            throw AccountingException.ValidationError("اسم المستخدم (3 أحرف+) والاسم والرمز (4 أرقام+) مطلوبة")
        }
        if (securityDao.getUserByUsername(cleanUsername) != null) {
            throw AccountingException.ValidationError("اسم المستخدم ($cleanUsername) مستخدم مسبقاً")
        }
        val csv = customPermissions?.joinToString(",") { it.name }
        return db.withTransaction {
            val entity = UserEntity(
                username = cleanUsername,
                fullNameAr = fullNameAr.trim(),
                role = role,
                pinHash = SecurityUtils.sha256(pin.trim()),
                customPermissionsCsv = csv,
                isActive = true
            )
            val id = securityDao.insertUser(entity)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.CREATE,
                    entityType = "User",
                    entityId = id.toString(),
                    summaryAr = "إنشاء مستخدم جديد: ${entity.fullNameAr} (${entity.username} - ${role.labelAr})"
                )
            )
            entity.copy(id = id)
        }
    }

    suspend fun updateUserPermissionsAndStatus(
        targetUserId: Long,
        role: UserRole,
        customPermissions: Set<Permission>?,
        isActive: Boolean,
        newPin: String? = null,
        actorUserId: Long,
        companyId: Long? = null
    ): UserEntity {
        val actor = permissionGuard.requirePermission(actorUserId, Permission.MANAGE_USERS, companyId, "User", targetUserId.toString())
        val target = securityDao.getUserById(targetUserId)
            ?: throw AccountingException.EntityNotFound("المستخدم #$targetUserId")
        if (target.role == UserRole.ADMIN && !isActive) {
            val activeAdmins = securityDao.getAllUsers().count { it.role == UserRole.ADMIN && it.isActive && it.id != target.id }
            if (activeAdmins == 0) {
                throw AccountingException.ValidationError("لا يمكن إيقاف آخر مدير نظام نشط")
            }
        }
        val pinHash = if (!newPin.isNullOrBlank()) {
            if (newPin.trim().length < 4) throw AccountingException.ValidationError("رمز الدخول PIN يجب أن لا يقل عن 4 خانات")
            SecurityUtils.sha256(newPin.trim())
        } else {
            target.pinHash
        }
        val csv = customPermissions?.joinToString(",") { it.name }
        val updated = target.copy(
            role = role,
            customPermissionsCsv = csv,
            isActive = isActive,
            pinHash = pinHash
        )
        return db.withTransaction {
            securityDao.updateUser(updated)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.UPDATE,
                    entityType = "User",
                    entityId = target.id.toString(),
                    summaryAr = "تحديث صلاحيات وحالة المستخدم: ${target.fullNameAr} (${role.labelAr})"
                )
            )
            updated
        }
    }

    suspend fun changeOwnPin(
        userId: Long,
        currentPin: String,
        newPin: String,
        companyId: Long? = null
    ) {
        val user = securityDao.getUserById(userId)
            ?: throw AccountingException.EntityNotFound("المستخدم #$userId")
        if (user.pinHash != SecurityUtils.sha256(currentPin.trim())) {
            throw AccountingException.InvalidPinCredentials()
        }
        if (newPin.trim().length < 4) {
            throw AccountingException.ValidationError("رمز PIN الجديد يجب أن يتكون من 4 خانات على الأقل")
        }
        db.withTransaction {
            securityDao.updateUser(user.copy(pinHash = SecurityUtils.sha256(newPin.trim())))
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = user.id,
                    username = user.username,
                    action = AuditAction.UPDATE,
                    entityType = "User",
                    entityId = user.id.toString(),
                    summaryAr = "تغيير رمز الدخول PIN للمستخدم (${user.username})"
                )
            )
        }
    }
}
