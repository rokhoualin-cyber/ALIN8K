package com.alin8k.tv

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Salted, deliberately slow PIN hashing with transparent migration from legacy SHA-256. */
object PinSecurity {
    private const val PREFIX = "pbkdf2_sha1"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private val random = SecureRandom()

    fun hash(pin: String): String {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val derived = derive(pin, salt, ITERATIONS)
        return "$PREFIX\$$ITERATIONS\$${encode(salt)}\$${encode(derived)}"
    }

    fun verify(pin: String, stored: String): Boolean {
        if (!stored.startsWith("$PREFIX\$")) {
            val legacy = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray(Charsets.UTF_8))
            val expected = stored.chunked(2).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
            return expected.size == legacy.size && MessageDigest.isEqual(legacy, expected)
        }
        val parts = stored.split('$')
        if (parts.size != 4 || parts[0] != PREFIX) return false
        val iterations = parts[1].toIntOrNull()?.takeIf { it in 50_000..1_000_000 } ?: return false
        val salt = decode(parts[2]) ?: return false
        val expected = decode(parts[3]) ?: return false
        if (salt.size != SALT_BYTES || expected.size != KEY_BITS / 8) return false
        return MessageDigest.isEqual(derive(pin, salt, iterations), expected)
    }

    fun needsUpgrade(stored: String): Boolean = !stored.startsWith("$PREFIX\$")

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encode(bytes: ByteArray): String =
        android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)

    private fun decode(value: String): ByteArray? =
        runCatching { android.util.Base64.decode(value, android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING) }.getOrNull()
}
