package com.example.core.security

import java.security.MessageDigest
import java.util.UUID

object SecurityUtils {
    fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    fun newUuid(): String = UUID.randomUUID().toString()
}
