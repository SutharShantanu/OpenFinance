package com.example.core.security

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Versioned header stored in cleartext inside every `.ofbak` archive and bound
 * cryptographically as AES-256-GCM Additional Authenticated Data (AAD).
 */
@Serializable
data class OfbakHeader(
    val magic: String = OfbakArchiveManager.MAGIC,
    val formatVersion: Int = OfbakArchiveManager.CURRENT_FORMAT_VERSION,
    val payloadSchemaVersion: Int = OfbakArchiveManager.CURRENT_PAYLOAD_SCHEMA_VERSION,
    val dbSchemaVersion: Int = OfbakArchiveManager.CURRENT_DB_SCHEMA_VERSION,
    val kdf: String = OfbakArchiveManager.KDF_PBKDF2_SHA256,
    val iterations: Int = OfbakArchiveManager.DEFAULT_ITERATIONS,
    val saltBase64: String,
    val nonceBase64: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val appVersion: String = "1.0"
)

data class OfbakBenchmarkResult(
    val iterations: Int,
    val elapsedMillis: Long,
    val recommendedIterations: Int
)

sealed class OfbakException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class MalformedArchive(message: String, cause: Throwable? = null) : OfbakException(message, cause)
    class UnsupportedFormat(message: String) : OfbakException(message)
    class UnsupportedSchema(val foundVersion: Int, val maxSupportedVersion: Int) :
        OfbakException("Unsupported backup schema version $foundVersion (max supported: $maxSupportedVersion).")
    class UnsupportedKdf(val kdf: String, val iterations: Int) :
        OfbakException("Unsupported KDF configuration: $kdf ($iterations iterations).")
    class WrongPasswordOrTampered(cause: Throwable? = null) :
        OfbakException("Incorrect password or the backup archive has been modified.", cause)
    class PasswordMismatch : OfbakException("Backup passwords do not match.")
    class PasswordTooWeak(minLength: Int) :
        OfbakException("Backup password must be at least $minLength characters.")
}

/**
 * Binary `.ofbak` archive format:
 *   [4 bytes]  ASCII magic: "OFBK"
 *   [4 bytes]  Big-endian unsigned/int header length (in bytes)
 *   [N bytes]  Canonical UTF-8 JSON [OfbakHeader] (also passed verbatim as GCM AAD)
 *   [M bytes]  AES-256-GCM ciphertext + 128-bit authentication tag
 *
 * Completely device-independent: uses PBKDF2-HMAC-SHA256 (never Android Keystore) so archives
 * restore cleanly on any device running OpenFinance.
 */
object OfbakArchiveManager {

    const val FILE_EXTENSION = "ofbak"
    const val MAGIC = "OFBK"
    const val CURRENT_FORMAT_VERSION = 1
    const val CURRENT_PAYLOAD_SCHEMA_VERSION = 3
    const val MAX_SUPPORTED_PAYLOAD_SCHEMA_VERSION = 3
    const val CURRENT_DB_SCHEMA_VERSION = 10
    const val KDF_PBKDF2_SHA256 = "PBKDF2WithHmacSHA256"

    const val MIN_PASSWORD_LENGTH = 8
    const val DEFAULT_ITERATIONS = 600_000
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 1_500_000

    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val MAX_HEADER_BYTES = 16 * 1024

    private val MAGIC_BYTES = MAGIC.toByteArray(Charsets.US_ASCII)
    private val headerJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** True when [bytes] starts with the `.ofbak` magic identifier. */
    fun isOfbakArchive(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        return MAGIC_BYTES.indices.all { bytes[it] == MAGIC_BYTES[it] }
    }

    /** Validates password and confirmation match before archive creation. */
    fun validatePasswordPair(password: String, confirmation: String) {
        if (password.length < MIN_PASSWORD_LENGTH) throw OfbakException.PasswordTooWeak(MIN_PASSWORD_LENGTH)
        if (password != confirmation) throw OfbakException.PasswordMismatch()
    }

    /** Creates an encrypted `.ofbak` archive using PBKDF2-HMAC-SHA256 + AES-256-GCM with AAD-bound header. */
    fun createArchive(
        plainJson: String,
        password: String,
        payloadSchemaVersion: Int = CURRENT_PAYLOAD_SCHEMA_VERSION,
        dbSchemaVersion: Int = CURRENT_DB_SCHEMA_VERSION,
        iterations: Int = DEFAULT_ITERATIONS,
        appVersion: String = "1.0",
        nowMillis: Long = System.currentTimeMillis()
    ): ByteArray {
        if (password.length < MIN_PASSWORD_LENGTH) {
            throw OfbakException.PasswordTooWeak(MIN_PASSWORD_LENGTH)
        }
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
            throw OfbakException.UnsupportedKdf(KDF_PBKDF2_SHA256, iterations)
        }
        if (payloadSchemaVersion !in 1..MAX_SUPPORTED_PAYLOAD_SCHEMA_VERSION) {
            throw OfbakException.UnsupportedSchema(payloadSchemaVersion, MAX_SUPPORTED_PAYLOAD_SCHEMA_VERSION)
        }

        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val header = OfbakHeader(
            magic = MAGIC,
            formatVersion = CURRENT_FORMAT_VERSION,
            payloadSchemaVersion = payloadSchemaVersion,
            dbSchemaVersion = dbSchemaVersion,
            kdf = KDF_PBKDF2_SHA256,
            iterations = iterations,
            saltBase64 = base64Encode(salt),
            nonceBase64 = base64Encode(nonce),
            createdAtMillis = nowMillis,
            appVersion = appVersion
        )
        val headerBytes = headerJson.encodeToString(OfbakHeader.serializer(), header).toByteArray(Charsets.UTF_8)

        val keyBytes = deriveKey(password, salt, iterations)
        val ciphertext = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
            cipher.updateAAD(headerBytes)
            cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        } finally {
            keyBytes.fill(0)
        }

        val out = ByteBuffer.allocate(MAGIC_BYTES.size + 4 + headerBytes.size + ciphertext.size)
        out.put(MAGIC_BYTES)
        out.putInt(headerBytes.size)
        out.put(headerBytes)
        out.put(ciphertext)
        return out.array()
    }

    /** Parses and validates only the archive header without decrypting the payload. */
    fun readHeader(archiveBytes: ByteArray): OfbakHeader = parseFrame(archiveBytes).first

    /** Decrypts and authenticates an `.ofbak` archive (header AAD + ciphertext tag). */
    fun openArchive(archiveBytes: ByteArray, password: String): Pair<OfbakHeader, String> {
        val (header, headerBytes, ciphertext) = parseFrame(archiveBytes)
        validateHeader(header)

        val salt = runCatching { base64Decode(header.saltBase64) }
            .getOrElse { throw OfbakException.MalformedArchive("Invalid salt encoding.", it) }
        val nonce = runCatching { base64Decode(header.nonceBase64) }
            .getOrElse { throw OfbakException.MalformedArchive("Invalid nonce encoding.", it) }

        if (salt.size < SALT_BYTES) {
            throw OfbakException.MalformedArchive("Archive salt is shorter than $SALT_BYTES bytes.")
        }
        if (nonce.size != NONCE_BYTES) {
            throw OfbakException.MalformedArchive("Archive nonce must be $NONCE_BYTES bytes.")
        }

        val keyBytes = deriveKey(password, salt, header.iterations)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
            cipher.updateAAD(headerBytes)
            val plainBytes = cipher.doFinal(ciphertext)
            header to String(plainBytes, Charsets.UTF_8)
        } catch (e: AEADBadTagException) {
            throw OfbakException.WrongPasswordOrTampered(e)
        } catch (e: Exception) {
            throw OfbakException.WrongPasswordOrTampered(e)
        } finally {
            keyBytes.fill(0)
        }
    }

    /**
     * Benchmarks PBKDF2-HMAC-SHA256 on the current device and returns a recommended iteration count
     * targeting ~350–650 ms per derivation, bounded within [MIN_ITERATIONS]..[MAX_ITERATIONS].
     */
    fun benchmarkKdf(sampleIterations: Int = 50_000, targetMillis: Long = 500L): OfbakBenchmarkResult {
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        val startNs = System.nanoTime()
        val key = deriveKey("benchmark-passphrase", salt, sampleIterations)
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        key.fill(0)
        val scaled = ((sampleIterations.toLong() * targetMillis) / elapsedMs).toInt()
        val recommended = scaled.coerceIn(MIN_ITERATIONS, MAX_ITERATIONS)
        return OfbakBenchmarkResult(
            iterations = sampleIterations,
            elapsedMillis = elapsedMs,
            recommendedIterations = recommended
        )
    }

    private fun parseFrame(archiveBytes: ByteArray): Triple<OfbakHeader, ByteArray, ByteArray> {
        if (!isOfbakArchive(archiveBytes)) {
            throw OfbakException.MalformedArchive("Missing OFBK archive signature.")
        }
        val buf = ByteBuffer.wrap(archiveBytes)
        buf.position(MAGIC_BYTES.size)
        val headerLen = buf.int
        if (headerLen <= 0 || headerLen > MAX_HEADER_BYTES || headerLen > buf.remaining()) {
            throw OfbakException.MalformedArchive("Invalid header length: $headerLen.")
        }
        val headerBytes = ByteArray(headerLen)
        buf.get(headerBytes)
        val ciphertext = ByteArray(buf.remaining())
        buf.get(ciphertext)
        if (ciphertext.size < GCM_TAG_BITS / 8) {
            throw OfbakException.MalformedArchive("Archive ciphertext is truncated.")
        }
        val header = runCatching {
            headerJson.decodeFromString(OfbakHeader.serializer(), String(headerBytes, Charsets.UTF_8))
        }.getOrElse {
            throw OfbakException.MalformedArchive("Corrupted archive header JSON.", it)
        }
        return Triple(header, headerBytes, ciphertext)
    }

    private fun validateHeader(header: OfbakHeader) {
        if (header.magic != MAGIC) {
            throw OfbakException.UnsupportedFormat("Unexpected archive magic '${header.magic}'.")
        }
        if (header.formatVersion != CURRENT_FORMAT_VERSION) {
            throw OfbakException.UnsupportedFormat("Unsupported archive format version ${header.formatVersion}.")
        }
        if (header.payloadSchemaVersion !in 1..MAX_SUPPORTED_PAYLOAD_SCHEMA_VERSION) {
            throw OfbakException.UnsupportedSchema(
                header.payloadSchemaVersion,
                MAX_SUPPORTED_PAYLOAD_SCHEMA_VERSION
            )
        }
        if (header.kdf != KDF_PBKDF2_SHA256) {
            throw OfbakException.UnsupportedKdf(header.kdf, header.iterations)
        }
        if (header.iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
            throw OfbakException.UnsupportedKdf(header.kdf, header.iterations)
        }
    }

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_PBKDF2_SHA256).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    // Pure-Kotlin RFC 4648 Base64 so .ofbak works identically on API 24+ Android and pure JVM unit tests.
    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private fun base64Encode(data: ByteArray): String {
        val out = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(B64_ALPHABET[(triple ushr 18) and 0x3F])
            out.append(B64_ALPHABET[(triple ushr 12) and 0x3F])
            out.append(if (i + 1 < data.size) B64_ALPHABET[(triple ushr 6) and 0x3F] else '=')
            out.append(if (i + 2 < data.size) B64_ALPHABET[triple and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    private fun base64Decode(encoded: String): ByteArray {
        val cleaned = encoded.trim()
        require(cleaned.isNotEmpty() && cleaned.length % 4 == 0) { "Invalid Base64 length." }
        val padding = when {
            cleaned.endsWith("==") -> 2
            cleaned.endsWith("=") -> 1
            else -> 0
        }
        val out = ByteArray((cleaned.length / 4) * 3 - padding)
        var outIdx = 0
        var i = 0
        while (i < cleaned.length) {
            val c0 = b64Index(cleaned[i])
            val c1 = b64Index(cleaned[i + 1])
            val c2 = if (cleaned[i + 2] == '=') 0 else b64Index(cleaned[i + 2])
            val c3 = if (cleaned[i + 3] == '=') 0 else b64Index(cleaned[i + 3])
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            if (outIdx < out.size) out[outIdx++] = ((triple ushr 16) and 0xFF).toByte()
            if (outIdx < out.size) out[outIdx++] = ((triple ushr 8) and 0xFF).toByte()
            if (outIdx < out.size) out[outIdx++] = (triple and 0xFF).toByte()
            i += 4
        }
        return out
    }

    private fun b64Index(ch: Char): Int {
        val idx = B64_ALPHABET.indexOf(ch)
        if (idx < 0) throw IllegalArgumentException("Invalid Base64 character: $ch")
        return idx
    }
}
