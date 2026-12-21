package com.bodymist.openbudgetbook.feature.settings.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinHasher {
    fun hash(pin: String): String = MessageDigest.getInstance("SHA-256")
        .digest(pin.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Persist only the salted, stretched form. */
    fun create(pin: String): String = derive(pin, ByteArray(16).also { SecureRandom().nextBytes(it) })

    private fun derive(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 210_000, 256)
        val key = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        val encoder = Base64.getEncoder()
        return "v1:${encoder.encodeToString(salt)}:${encoder.encodeToString(key)}"
    }

    fun verify(pin: String, expected: String): Boolean {
        val actual = if (expected.startsWith("v1:")) {
            if (expected.length != 72) return false
            val salt = try {
                Base64.getDecoder().decode(expected.substringAfter(':').substringBefore(':'))
            } catch (_: IllegalArgumentException) {
                return false
            }
            if (salt.size != 16) return false
            derive(pin, salt)
        } else hash(pin)
        return MessageDigest.isEqual(actual.toByteArray(), expected.toByteArray())
    }
}
