package com.example.security

import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinCryptoHelper {
    private const val ITERATIONS = 12_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val ALG_SHA256 = "PBKDF2WithHmacSHA256"
    private const val ALG_SHA1 = "PBKDF2WithHmacSHA1"

    fun generateSaltHex(): String {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        return toHex(salt)
    }

    fun normalizeSecret(secret: String, isAnswer: Boolean): String {
        return if (isAnswer) secret.trim().lowercase() else secret.trim()
    }

    fun hashSecret(secret: String, saltHex: String, isAnswer: Boolean = false): String {
        val normalized = normalizeSecret(secret, isAnswer)
        val saltBytes = fromHex(saltHex)
        val (prefix, algorithm) = try {
            SecretKeyFactory.getInstance(ALG_SHA256)
            "v2" to ALG_SHA256
        } catch (_: NoSuchAlgorithmException) {
            "v1" to ALG_SHA1
        }
        val derived = deriveKey(normalized.toCharArray(), saltBytes, algorithm)
        return "$prefix$${toHex(derived)}"
    }

    fun verifySecret(
        candidate: String,
        saltHex: String,
        storedHash: String,
        isAnswer: Boolean = false
    ): Boolean {
        if (saltHex.isBlank() || storedHash.isBlank()) return false
        val parts = storedHash.split("$", limit = 2)
        if (parts.size != 2) return false
        val algorithm = when (parts[0]) {
            "v2" -> ALG_SHA256
            "v1" -> ALG_SHA1
            else -> return false
        }
        val expectedBytes = try {
            fromHex(parts[1])
        } catch (_: IllegalArgumentException) {
            return false
        }
        val normalized = normalizeSecret(candidate, isAnswer)
        val candidateBytes = deriveKey(normalized.toCharArray(), fromHex(saltHex), algorithm)
        return MessageDigest.isEqual(candidateBytes, expectedBytes)
    }

    private fun deriveKey(chars: CharArray, salt: ByteArray, algorithm: String): ByteArray {
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun toHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        val hexDigits = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = hexDigits[v ushr 4]
            chars[i * 2 + 1] = hexDigits[v and 0x0F]
        }
        return String(chars)
    }

    private fun fromHex(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "Invalid hex string length" }
        val result = ByteArray(hex.length / 2)
        for (i in result.indices) {
            val hi = hex[i * 2].digitToInt(16)
            val lo = hex[i * 2 + 1].digitToInt(16)
            result[i] = ((hi shl 4) or lo).toByte()
        }
        return result
    }
}
