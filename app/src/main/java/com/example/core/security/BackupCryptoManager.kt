package com.example.core.security

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class EncryptedBackupEnvelope(
    val formatVersion: Int = 1,
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int = 65536,
    val saltBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String
)

object BackupCryptoManager {

    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    internal const val ITERATIONS = 600_000
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 1_000_000
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun encryptBackup(plainJson: String, passphrase: String): String {
        require(passphrase.length >= 6) { "Passphrase must be at least 6 characters." }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val secretKey = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        val envelope = EncryptedBackupEnvelope(
            formatVersion = 2,
            iterations = ITERATIONS,
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            ciphertextBase64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        )
        return json.encodeToString(envelope)
    }

    fun decryptBackup(envelopeJson: String, passphrase: String): String {
        val envelope = json.decodeFromString<EncryptedBackupEnvelope>(envelopeJson)
        require(envelope.iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
            "Unsupported backup encryption cost."
        }
        val salt = Base64.decode(envelope.saltBase64, Base64.NO_WRAP)
        val iv = Base64.decode(envelope.ivBase64, Base64.NO_WRAP)
        val cipherBytes = Base64.decode(envelope.ciphertextBase64, Base64.NO_WRAP)
        val secretKey = deriveKey(passphrase, salt, envelope.iterations)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, Charsets.UTF_8)
    }

    private fun deriveKey(
        passphrase: String,
        salt: ByteArray,
        iterations: Int = ITERATIONS
    ): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_BITS)
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }
}
