package com.example.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class HashedPin(
    val hash: String,
    val salt: String
)

object SecurityUtils {
    const val PBKDF2_SCHEME = "pbkdf2_sha256"
    const val DEFAULT_PBKDF2_ITERATIONS = 100_000
    private const val DERIVED_KEY_LENGTH_BITS = 256
    private const val SALT_BYTES_LENGTH = 16

    private val secureRandom = SecureRandom()

    fun generateSaltHex(numBytes: Int = SALT_BYTES_LENGTH): String {
        val bytes = ByteArray(numBytes)
        secureRandom.nextBytes(bytes)
        return bytes.toHexString()
    }

    fun hashPin(
        pin: String,
        saltHex: String = generateSaltHex(),
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS
    ): HashedPin {
        val cleanPin = pin.trim()
        val saltBytes = saltHex.hexToBytes()
        val derived = pbkdf2HmacSha256(cleanPin.toCharArray(), saltBytes, iterations, DERIVED_KEY_LENGTH_BITS / 8)
        val encoded = "$PBKDF2_SCHEME$$iterations$$saltHex$${derived.toHexString()}"
        return HashedPin(hash = encoded, salt = saltHex)
    }

    fun verifyPin(rawPin: String, storedHash: String, storedSalt: String? = null): Boolean {
        val cleanPin = rawPin.trim()
        if (cleanPin.isEmpty() || storedHash.isBlank()) return false

        if (storedHash.startsWith("$PBKDF2_SCHEME$")) {
            val parts = storedHash.split('$')
            if (parts.size != 4) return false
            val iterations = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return false
            val saltHex = parts[2].ifBlank { storedSalt ?: return false }
            val expectedBytes = runCatching { parts[3].hexToBytes() }.getOrNull() ?: return false
            val saltBytes = runCatching { saltHex.hexToBytes() }.getOrNull() ?: return false
            val actualBytes = pbkdf2HmacSha256(cleanPin.toCharArray(), saltBytes, iterations, expectedBytes.size)
            return MessageDigest.isEqual(actualBytes, expectedBytes)
        }

        if (!storedSalt.isNullOrBlank() && storedHash.length == 64) {
            val expectedBytes = runCatching { storedHash.hexToBytes() }.getOrNull() ?: return false
            val saltBytes = runCatching { storedSalt.hexToBytes() }.getOrNull() ?: return false
            val actualBytes = pbkdf2HmacSha256(cleanPin.toCharArray(), saltBytes, DEFAULT_PBKDF2_ITERATIONS, expectedBytes.size)
            return MessageDigest.isEqual(actualBytes, expectedBytes)
        }

        // Legacy unsalted SHA-256 fallback for v1-v3 migrated accounts
        val expectedLegacyBytes = storedHash.trim().lowercase().toByteArray(Charsets.UTF_8)
        val actualLegacyBytes = sha256(cleanPin).lowercase().toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(actualLegacyBytes, expectedLegacyBytes)
    }

    fun needsRehash(storedHash: String, storedSalt: String?): Boolean {
        if (storedSalt.isNullOrBlank() || !storedHash.startsWith("$PBKDF2_SCHEME$")) return true
        val parts = storedHash.split('$')
        if (parts.size != 4) return true
        val iterations = parts[1].toIntOrNull() ?: return true
        return iterations < DEFAULT_PBKDF2_ITERATIONS
    }

    fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return hashBytes.toHexString()
    }

    fun newUuid(): String = UUID.randomUUID().toString()

    private fun pbkdf2HmacSha256(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray {
        val factoryResult = runCatching {
            val spec = PBEKeySpec(password, salt, iterations, keyLengthBytes * 8)
            val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            skf.generateSecret(spec).encoded
        }
        if (factoryResult.isSuccess) {
            return factoryResult.getOrThrow()
        }
        // RFC 8018 / RFC 2898 PBKDF2-HMAC-SHA256 fallback for Android API 24-25 where SecretKeyFactory lacks SHA-256
        return pbkdf2HmacSha256Manual(String(password).toByteArray(Charsets.UTF_8), salt, iterations, keyLengthBytes)
    }

    private fun pbkdf2HmacSha256Manual(
        passwordBytes: ByteArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(passwordBytes, "HmacSHA256"))
        val hashLen = 32
        val blocks = (keyLengthBytes + hashLen - 1) / hashLen
        val out = ByteArray(blocks * hashLen)
        val u = ByteArray(hashLen)
        val t = ByteArray(hashLen)
        val blockCounter = ByteArray(4)

        for (block in 1..blocks) {
            blockCounter[0] = (block ushr 24).toByte()
            blockCounter[1] = (block ushr 16).toByte()
            blockCounter[2] = (block ushr 8).toByte()
            blockCounter[3] = block.toByte()

            mac.reset()
            mac.update(salt)
            mac.update(blockCounter)
            val initial = mac.doFinal()
            System.arraycopy(initial, 0, u, 0, hashLen)
            System.arraycopy(initial, 0, t, 0, hashLen)

            for (iter in 2..iterations) {
                mac.reset()
                val next = mac.doFinal(u)
                System.arraycopy(next, 0, u, 0, hashLen)
                for (j in 0 until hashLen) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, out, (block - 1) * hashLen, hashLen)
        }
        return out.copyOf(keyLengthBytes)
    }

    private fun ByteArray.toHexString(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray {
        val clean = trim()
        require(clean.length % 2 == 0) { "Invalid hex length" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
