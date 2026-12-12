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
    private val permissionGuard: PermissionGuard,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val securityDao = db.securityDao()

    companion object {
        const val MAX_FAILED_ATTEMPTS = 3
        const val BASE_LOCKOUT_MS = 30_000L
        const val MAX_LOCKOUT_MS = 15 * 60_000L

        private val FORBIDDEN_TRIVIAL_PINS = setOf(
            "0000", "1111", "2222", "3333", "4444", "5555", "6666", "7777", "8888", "9999",
            "1234", "4321", "0123", "3210", "123456", "654321", "000000", "111111"
        )

        fun computeLockoutDurationMs(failedAttempts: Int): Long {
            if (failedAttempts < MAX_FAILED_ATTEMPTS) return 0L
            val exponent = (failedAttempts - MAX_FAILED_ATTEMPTS).coerceAtMost(6)
            return (BASE_LOCKOUT_MS * (1L shl exponent)).coerceAtMost(MAX_LOCKOUT_MS)
        }

        fun validateStrongInitialPin(pin: String): String {
            val clean = pin.trim()
            if (clean.length < 4) {
                throw AccountingException.ValidationError("رمز الدخول PIN يجب أن يتكون من 4 خانات على الأقل")
            }
            if (clean in FORBIDDEN_TRIVIAL_PINS || clean.toSet().size == 1) {
                throw AccountingException.ValidationError("يرجى اختيار رمز PIN أقوى غير مكرر أو متسلسل لحساب المدير")
            }
            return clean
        }
    }

    suspend fun authenticate(username: String, pin: String, companyId: Long? = null): UserEntity {
        val cleanUser = username.trim()
        val cleanPin = pin.trim()
        val now = clockMs()
        val user = securityDao.getUserByUsername(cleanUser)
            ?: throw AccountingException.InvalidPinCredentials()

        if (!user.isActive) {
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = user.id,
                    username = user.username,
                    action = AuditAction.LOGIN_FAILED,
                    entityType = "User",
                    entityId = user.id.toString(),
                    summaryAr = "محاولة دخول لحساب موقوف (${user.username})"
                )
            )
            throw AccountingException.InvalidPinCredentials()
        }

        if (user.lockedUntilEpochMs > now) {
            val remainingSeconds = ((user.lockedUntilEpochMs - now + 999L) / 1000L).coerceAtLeast(1L)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = user.id,
                    username = user.username,
                    action = AuditAction.LOGIN_FAILED,
                    entityType = "User",
                    entityId = user.id.toString(),
                    summaryAr = "محاولة دخول أثناء فترة الحظر المؤقت للمستخدم (${user.username})"
                )
            )
            throw AccountingException.AccountLockedOut(remainingSeconds)
        }

        if (!SecurityUtils.verifyPin(cleanPin, user.pinHash, user.pinSalt)) {
            val newAttempts = user.failedLoginAttempts + 1
            val lockoutMs = computeLockoutDurationMs(newAttempts)
            val lockedUntil = if (lockoutMs > 0L) now + lockoutMs else 0L
            securityDao.updateUser(
                user.copy(
                    failedLoginAttempts = newAttempts,
                    lockedUntilEpochMs = lockedUntil
                )
            )
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = user.id,
                    username = user.username,
                    action = AuditAction.LOGIN_FAILED,
                    entityType = "User",
                    entityId = user.id.toString(),
                    summaryAr = if (lockedUntil > now) {
                        "قفل مؤقت للحساب (${user.username}) بعد $newAttempts محاولات PIN خاطئة"
                    } else {
                        "محاولة تسجيل دخول فاشلة برمز PIN غير صحيح للمستخدم (${user.username})"
                    }
                )
            )
            if (lockedUntil > now) {
                throw AccountingException.AccountLockedOut((lockoutMs + 999L) / 1000L)
            }
            throw AccountingException.InvalidPinCredentials()
        }

        val upgradedUser = upgradePinHashIfNeededAndResetAttempts(user, cleanPin)
        securityDao.insertAuditLog(
            AuditLogEntity(
                companyId = companyId,
                userId = upgradedUser.id,
                username = upgradedUser.username,
                action = AuditAction.LOGIN,
                entityType = "User",
                entityId = upgradedUser.id.toString(),
                summaryAr = "تسجيل دخول ناجح: ${upgradedUser.fullNameAr} (${upgradedUser.role.labelAr})"
            )
        )
        return upgradedUser
    }

    suspend fun verifyUserSwitch(
        currentUserId: Long,
        targetUserId: Long,
        pin: String,
        companyId: Long? = null
    ): UserEntity {
        val actor = securityDao.getUserById(currentUserId)
        if (actor == null || !actor.isActive) {
            throw AccountingException.SessionLocked()
        }
        val target = securityDao.getUserById(targetUserId)
            ?: throw AccountingException.EntityNotFound("المستخدم #$targetUserId")
        if (!target.isActive) {
            throw AccountingException.PermissionDenied(target.username, "حساب المستخدم موقوف")
        }

        val now = clockMs()
        if (target.lockedUntilEpochMs > now) {
            val remainingSeconds = ((target.lockedUntilEpochMs - now + 999L) / 1000L).coerceAtLeast(1L)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.LOGIN_FAILED,
                    entityType = "User",
                    entityId = target.id.toString(),
                    summaryAr = "رفض التبديل إلى (${target.username}) أثناء القفل المؤقت"
                )
            )
            throw AccountingException.AccountLockedOut(remainingSeconds)
        }

        val cleanPin = pin.trim()
        if (!SecurityUtils.verifyPin(cleanPin, target.pinHash, target.pinSalt)) {
            val newAttempts = target.failedLoginAttempts + 1
            val lockoutMs = computeLockoutDurationMs(newAttempts)
            val lockedUntil = if (lockoutMs > 0L) now + lockoutMs else 0L
            securityDao.updateUser(
                target.copy(
                    failedLoginAttempts = newAttempts,
                    lockedUntilEpochMs = lockedUntil
                )
            )
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = actor.id,
                    username = actor.username,
                    action = AuditAction.LOGIN_FAILED,
                    entityType = "User",
                    entityId = target.id.toString(),
                    summaryAr = "فشل مصادقة التبديل من (${actor.username}) إلى (${target.username}) برمز PIN خاطئ"
                )
            )
            if (lockedUntil > now) {
                throw AccountingException.AccountLockedOut((lockoutMs + 999L) / 1000L)
            }
            throw AccountingException.InvalidPinCredentials()
        }

        val upgradedTarget = upgradePinHashIfNeededAndResetAttempts(target, cleanPin)
        securityDao.insertAuditLog(
            AuditLogEntity(
                companyId = companyId,
                userId = upgradedTarget.id,
                username = upgradedTarget.username,
                action = AuditAction.USER_SWITCH,
                entityType = "User",
                entityId = upgradedTarget.id.toString(),
                summaryAr = "تبديل المستخدم النشط بعد المصادقة من (${actor.username}) إلى (${upgradedTarget.fullNameAr} - ${upgradedTarget.role.labelAr})"
            )
        )
        return upgradedTarget
    }

    suspend fun createInitialAdmin(
        username: String,
        fullNameAr: String,
        pin: String,
        companyId: Long? = null
    ): UserEntity {
        val cleanUsername = username.trim().lowercase()
        val cleanFullName = fullNameAr.trim()
        if (cleanUsername.length < 3 || cleanFullName.isBlank()) {
            throw AccountingException.ValidationError("اسم المستخدم (3 أحرف+) والاسم الكامل مطلوبان")
        }
        val cleanPin = validateStrongInitialPin(pin)
        return db.withTransaction {
            if (securityDao.getAllUsers().isNotEmpty()) {
                throw AccountingException.ValidationError("تم إعداد مدير النظام مسبقاً؛ يرجى تسجيل الدخول")
            }
            val hashed = SecurityUtils.hashPin(cleanPin)
            val entity = UserEntity(
                username = cleanUsername,
                fullNameAr = cleanFullName,
                role = UserRole.ADMIN,
                pinHash = hashed.hash,
                pinSalt = hashed.salt,
                failedLoginAttempts = 0,
                lockedUntilEpochMs = 0L,
                mustChangePin = false,
                isActive = true
            )
            val id = securityDao.insertUser(entity)
            securityDao.insertAuditLog(
                AuditLogEntity(
                    companyId = companyId,
                    userId = id,
                    username = cleanUsername,
                    action = AuditAction.CREATE,
                    entityType = "User",
                    entityId = id.toString(),
                    summaryAr = "إنشاء حساب مدير النظام الأولي ($cleanUsername)"
                )
            )
            entity.copy(id = id)
        }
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
        val cleanPin = pin.trim()
        if (cleanUsername.length < 3 || fullNameAr.isBlank() || cleanPin.length < 4) {
            throw AccountingException.ValidationError("اسم المستخدم (3 أحرف+) والاسم والرمز (4 أرقام+) مطلوبة")
        }
        if (securityDao.getUserByUsername(cleanUsername) != null) {
            throw AccountingException.ValidationError("اسم المستخدم ($cleanUsername) مستخدم مسبقاً")
        }
        val csv = customPermissions?.joinToString(",") { it.name }
        val hashed = SecurityUtils.hashPin(cleanPin)
        return db.withTransaction {
            val entity = UserEntity(
                username = cleanUsername,
                fullNameAr = fullNameAr.trim(),
                role = role,
                pinHash = hashed.hash,
                pinSalt = hashed.salt,
                failedLoginAttempts = 0,
                lockedUntilEpochMs = 0L,
                mustChangePin = false,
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

        val effectiveNewPerms = customPermissions ?: role.permissions
        if (target.role == UserRole.ADMIN || target.effectivePermissions().contains(Permission.MANAGE_USERS)) {
            val losesAdminControl = !isActive ||
                role != UserRole.ADMIN ||
                !effectiveNewPerms.contains(Permission.MANAGE_USERS)
            if (losesAdminControl) {
                val otherActiveAdmins = securityDao.getAllUsers().count {
                    it.id != target.id &&
                        it.isActive &&
                        it.role == UserRole.ADMIN &&
                        it.effectivePermissions().contains(Permission.MANAGE_USERS)
                }
                if (otherActiveAdmins == 0) {
                    throw AccountingException.ValidationError("لا يمكن إيقاف أو تخفيض صلاحية آخر مدير نظام نشط")
                }
            }
        }

        val updatedPinPair = if (!newPin.isNullOrBlank()) {
            val clean = newPin.trim()
            if (clean.length < 4) throw AccountingException.ValidationError("رمز الدخول PIN يجب أن لا يقل عن 4 خانات")
            SecurityUtils.hashPin(clean)
        } else {
            null
        }

        val csv = customPermissions?.joinToString(",") { it.name }
        val updated = target.copy(
            role = role,
            customPermissionsCsv = csv,
            isActive = isActive,
            pinHash = updatedPinPair?.hash ?: target.pinHash,
            pinSalt = updatedPinPair?.salt ?: target.pinSalt,
            failedLoginAttempts = if (updatedPinPair != null || (isActive && !target.isActive)) 0 else target.failedLoginAttempts,
            lockedUntilEpochMs = if (updatedPinPair != null || (isActive && !target.isActive)) 0L else target.lockedUntilEpochMs,
            mustChangePin = false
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
        val now = clockMs()
        val user = securityDao.getUserById(userId)
            ?: throw AccountingException.EntityNotFound("المستخدم #$userId")
        if (!user.isActive) {
            throw AccountingException.PermissionDenied(user.username, "حساب المستخدم موقوف")
        }
        if (user.lockedUntilEpochMs > now) {
            val remainingSeconds = ((user.lockedUntilEpochMs - now + 999L) / 1000L).coerceAtLeast(1L)
            throw AccountingException.AccountLockedOut(remainingSeconds)
        }
        val cleanCurrent = currentPin.trim()
        if (!SecurityUtils.verifyPin(cleanCurrent, user.pinHash, user.pinSalt)) {
            val newAttempts = user.failedLoginAttempts + 1
            val lockoutMs = computeLockoutDurationMs(newAttempts)
            val lockedUntil = if (lockoutMs > 0L) now + lockoutMs else 0L
            securityDao.updateUser(user.copy(failedLoginAttempts = newAttempts, lockedUntilEpochMs = lockedUntil))
            if (lockedUntil > now) {
                throw AccountingException.AccountLockedOut((lockoutMs + 999L) / 1000L)
            }
            throw AccountingException.InvalidPinCredentials()
        }
        val cleanNew = newPin.trim()
        if (cleanNew.length < 4) {
            throw AccountingException.ValidationError("رمز PIN الجديد يجب أن يتكون من 4 خانات على الأقل")
        }
        val hashed = SecurityUtils.hashPin(cleanNew)
        db.withTransaction {
            securityDao.updateUser(
                user.copy(
                    pinHash = hashed.hash,
                    pinSalt = hashed.salt,
                    failedLoginAttempts = 0,
                    lockedUntilEpochMs = 0L,
                    mustChangePin = false
                )
            )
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

    private suspend fun upgradePinHashIfNeededAndResetAttempts(user: UserEntity, verifiedPin: String): UserEntity {
        val needsUpgrade = SecurityUtils.needsRehash(user.pinHash, user.pinSalt)
        if (!needsUpgrade && user.failedLoginAttempts == 0 && user.lockedUntilEpochMs == 0L) {
            return user
        }
        val updated = if (needsUpgrade) {
            val hashed = SecurityUtils.hashPin(verifiedPin)
            user.copy(
                pinHash = hashed.hash,
                pinSalt = hashed.salt,
                failedLoginAttempts = 0,
                lockedUntilEpochMs = 0L
            )
        } else {
            user.copy(
                failedLoginAttempts = 0,
                lockedUntilEpochMs = 0L
            )
        }
        securityDao.updateUser(updated)
        return updated
    }
}
