package com.example.core.security

import android.app.Application
import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class BackupCryptoManagerTest {

    @Test
    fun newBackupRoundTripsWithHardenedKdf() {
        val plain = """{"accounts":[],"transactions":[]}"""
        val envelope = BackupCryptoManager.encryptBackup(plain, "statement2026")
        assertTrue(envelope.contains("\"formatVersion\": 2"))
        assertTrue(envelope.contains("\"iterations\": 600000"))
        assertEquals(plain, BackupCryptoManager.decryptBackup(envelope, "statement2026"))
    }

    @Test
    fun oldBackupWithLowerIterationsStillDecrypts() {
        val plain = """{"transactions":[{"id":"1"}]}"""
        val envelope = legacyEnvelope(plain, "statement2026", iterations = 65536)
        assertEquals(plain, BackupCryptoManager.decryptBackup(envelope, "statement2026"))
    }

    @Test(expected = Exception::class)
    fun wrongPassphraseFails() {
        val envelope = BackupCryptoManager.encryptBackup("{}", "statement2026")
        BackupCryptoManager.decryptBackup(envelope, "wrong-pass")
    }

    @Test(expected = IllegalArgumentException::class)
    fun outOfRangeIterationsRejectedTooLow() {
        val envelope = legacyEnvelope("{}", "statement2026", iterations = 9999)
        BackupCryptoManager.decryptBackup(envelope, "statement2026")
    }

    @Test(expected = IllegalArgumentException::class)
    fun outOfRangeIterationsRejectedTooHigh() {
        val envelope = """
            {
              "formatVersion": 2,
              "kdf": "PBKDF2WithHmacSHA256",
              "iterations": 1000001,
              "saltBase64": "AQIDBA==",
              "ivBase64": "AQIDBAUGBwgJCgsM",
              "ciphertextBase64": "AQIDBA=="
            }
        """.trimIndent()
        BackupCryptoManager.decryptBackup(envelope, "statement2026")
    }

    private fun legacyEnvelope(plain: String, passphrase: String, iterations: Int): String {
        val salt = ByteArray(16) { it.toByte() }
        val iv = ByteArray(12) { (it + 16).toByte() }
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256))
            .encoded
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return """
            {
              "formatVersion": 1,
              "kdf": "PBKDF2WithHmacSHA256",
              "iterations": $iterations,
              "saltBase64": "${Base64.encodeToString(salt, Base64.NO_WRAP)}",
              "ivBase64": "${Base64.encodeToString(iv, Base64.NO_WRAP)}",
              "ciphertextBase64": "${Base64.encodeToString(ciphertext, Base64.NO_WRAP)}"
            }
        """.trimIndent()
    }
}
