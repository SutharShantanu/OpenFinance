package com.example.core.security

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PIN hashing and verification.
 *
 * New PINs are stored as PBKDF2-HMAC-SHA256 with a random 16-byte salt and a per-hash iteration
 * count. The old app stored a bare SHA-256 of a fixed string; [verify] still accepts those hashes
 * once and reports that they need upgrading.
 */
object PinHasher {

    const val MAX_ATTEMPTS = 5
    private const val ITERATIONS = 210_000
    private const val MAX_ITERATIONS = 1_000_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private const val ALGORITHM_SHA256 = "PBKDF2WithHmacSHA256"
    private const val ALGORITHM_SHA1 = "PBKDF2WithHmacSHA1"
    private const val PREFIX_SHA256 = "pbkdf2_sha256"
    private const val PREFIX_SHA1 = "pbkdf2_sha1"
    private const val LEGACY_SALT = "openfinance_pin_salt_"

    private val random = SecureRandom()

    sealed interface VerifyResult {
        data class Success(val needsUpgrade: Boolean) : VerifyResult
        data object Failure : VerifyResult
    }

    fun hash(pin: String): String {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val (algorithm, prefix) = chooseAlgorithm()
        val derived = derive(pin, salt, ITERATIONS, algorithm)
        return listOf(
            prefix,
            ITERATIONS.toString(),
            Base64.encodeToString(salt, Base64.NO_WRAP),
            Base64.encodeToString(derived, Base64.NO_WRAP)
        ).joinToString("$")
    }

    fun verify(pin: String, stored: String): VerifyResult {
        val parts = stored.split('$')
        if (parts.size != 4 || (parts[0] != PREFIX_SHA256 && parts[0] != PREFIX_SHA1)) {
            return verifyLegacy(pin, stored)
        }
        val iterations = parts[1].toIntOrNull()?.takeIf { it in 1..MAX_ITERATIONS } ?: return VerifyResult.Failure
        val salt = runCatching { Base64.decode(parts[2], Base64.NO_WRAP) }.getOrNull() ?: return VerifyResult.Failure
        val expected = runCatching { Base64.decode(parts[3], Base64.NO_WRAP) }.getOrNull() ?: return VerifyResult.Failure
        if (salt.isEmpty() || expected.isEmpty()) return VerifyResult.Failure
        val algorithm = if (parts[0] == PREFIX_SHA256) ALGORITHM_SHA256 else ALGORITHM_SHA1
        val actual = runCatching { derive(pin, salt, iterations, algorithm) }.getOrNull() ?: return VerifyResult.Failure
        if (!MessageDigest.isEqual(expected, actual)) return VerifyResult.Failure
        val needsUpgrade = parts[0] != PREFIX_SHA256 || iterations < ITERATIONS || salt.size < SALT_BYTES
        return VerifyResult.Success(needsUpgrade)
    }

    internal fun legacyHash(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return Base64.encodeToString(digest.digest("$LEGACY_SALT$pin".toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun verifyLegacy(pin: String, stored: String): VerifyResult {
        val expected = runCatching { Base64.decode(stored, Base64.NO_WRAP) }.getOrNull() ?: return VerifyResult.Failure
        val actual = Base64.decode(legacyHash(pin), Base64.NO_WRAP)
        return if (MessageDigest.isEqual(expected, actual)) VerifyResult.Success(needsUpgrade = true) else VerifyResult.Failure
    }

    private fun chooseAlgorithm(): Pair<String, String> = try {
        SecretKeyFactory.getInstance(ALGORITHM_SHA256)
        ALGORITHM_SHA256 to PREFIX_SHA256
    } catch (_: Exception) {
        ALGORITHM_SHA1 to PREFIX_SHA1
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int, algorithm: String): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** 30s after the fifth failure, doubling up to 15 minutes. */
    fun lockDelayMillis(failedAttempts: Int): Long {
        if (failedAttempts < MAX_ATTEMPTS) return 0L
        val steps = (failedAttempts - MAX_ATTEMPTS).coerceAtMost(5)
        return (30_000L shl steps).coerceAtMost(15 * 60_000L)
    }
}

sealed interface PinVerification {
    data class Success(val upgraded: Boolean, val isDecoy: Boolean = false) : PinVerification
    data class Failure(
        val remainingAttempts: Int,
        val lockRemainingMillis: Long
    ) : PinVerification {
        fun message(): String {
            if (lockRemainingMillis > 0) {
                val totalSeconds = ((lockRemainingMillis + 999) / 1000).coerceAtLeast(1)
                val minutes = totalSeconds / 60
                val seconds = totalSeconds % 60
                val wait = if (minutes > 0) {
                    String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
                } else {
                    "${seconds}s"
                }
                return "Too many attempts. Try again in $wait."
            }
            return if (remainingAttempts == 1) {
                "Wrong PIN. 1 attempt left."
            } else {
                "Wrong PIN. $remainingAttempts attempts left."
            }
        }
    }
}
