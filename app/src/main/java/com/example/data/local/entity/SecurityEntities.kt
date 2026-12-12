package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.local.enums.AuditAction
import com.example.data.local.enums.Permission
import com.example.data.local.enums.UserRole

@Entity(
    tableName = "users",
    indices = [
        Index(value = ["username"], unique = true)
    ]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val username: String,
    val fullNameAr: String,
    val role: UserRole,
    val pinHash: String,
    val pinSalt: String? = null,
    val failedLoginAttempts: Int = 0,
    val lockedUntilEpochMs: Long = 0L,
    val mustChangePin: Boolean = false,
    val customPermissionsCsv: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun effectivePermissions(): Set<Permission> {
        val raw = customPermissionsCsv?.trim()
        if (raw.isNullOrEmpty()) return role.permissions
        return raw.split(",")
            .mapNotNull { token -> runCatching { Permission.valueOf(token.trim()) }.getOrNull() }
            .toSet()
    }
}

@Entity(
    tableName = "audit_logs",
    indices = [
        Index(value = ["companyId", "createdAt"]),
        Index(value = ["userId"])
    ]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val companyId: Long? = null,
    val userId: Long,
    val username: String,
    val action: AuditAction,
    val entityType: String,
    val entityId: String,
    val summaryAr: String,
    val oldValuesJson: String? = null,
    val newValuesJson: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
