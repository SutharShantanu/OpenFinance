package com.example.platform.email

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.engine.CardEmiPlan
import com.example.domain.engine.EmiPurchase
import com.example.domain.engine.SmsMessage
import com.example.domain.engine.StatementEmis
import java.io.File
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class GmailStatementsCacheTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private val testCipher = object : StatementCacheCipher {
        private val key = SecretKeySpec(ByteArray(32) { (it + 7).toByte() }, "AES")
        private val iv = ByteArray(12) { (it + 3).toByte() }

        override fun encrypt(plainBytes: ByteArray): ByteArray {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            return cipher.doFinal(plainBytes)
        }

        override fun decrypt(cipherBytes: ByteArray): ByteArray? = runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.doFinal(cipherBytes)
        }.getOrNull()
    }

    @After
    fun cleanup() {
        val dir = context().filesDir
        listOf(
            GmailStatements.CACHE_ENC,
            GmailStatements.EMI_CACHE_ENC,
            "email_statements_v7.json",
            "card_emis_v3.json"
        ).forEach { File(dir, it).delete() }
    }

    @Test
    fun saveAndLoadCacheEncryptsStatementDataAndDeletesLegacyPlaintext() {
        val ctx = context()
        val legacyCache = File(ctx.filesDir, "email_statements_v7.json")
        val legacyEmi = File(ctx.filesDir, "card_emis_v3.json")
        legacyCache.writeText("[]")
        legacyEmi.writeText("{}")

        val messages = mapOf(
            "msg-1" to SmsMessage("VK-HDFCBK-S", "HDFC Credit Card xx1234 statement total Rs.45,000.00", 1_700_000_000_000L)
        )
        val emis = mapOf(
            "msg-1" to StatementEmis(
                last4 = "1234",
                millis = 1_700_000_000_000L,
                plans = listOf(CardEmiPlan("Laptop Store", 6, "2026-10", 3, 500_000L, 1_500_000L, 3_000_000L)),
                purchases = listOf(EmiPurchase("Laptop Store", 3_000_000L))
            )
        )

        GmailStatements.saveCache(ctx, messages, testCipher)
        GmailStatements.saveEmis(ctx, emis, testCipher)

        assertFalse(legacyCache.exists())
        assertFalse(legacyEmi.exists())
        val encCacheBytes = File(ctx.filesDir, GmailStatements.CACHE_ENC).readBytes()
        val encEmiBytes = File(ctx.filesDir, GmailStatements.EMI_CACHE_ENC).readBytes()
        assertFalse(String(encCacheBytes).contains("HDFC Credit Card"))
        assertFalse(String(encEmiBytes).contains("Laptop Store"))

        val loadedMessages = GmailStatements.loadCache(ctx, testCipher)
        val loadedEmis = GmailStatements.loadEmis(ctx, testCipher)
        assertEquals(messages, loadedMessages)
        assertEquals("Laptop Store", loadedEmis["msg-1"]?.plans?.single()?.product)
    }

    @Test
    fun loadCacheMigratesLegacyPlaintextCacheToEncryptedAndDeletesPlaintext() {
        val ctx = context()
        val legacyCache = File(ctx.filesDir, "email_statements_v7.json")
        legacyCache.writeText(
            """[{"id":"msg-legacy","a":"AD-ICICIB-S","b":"ICICI statement xx9999 due Rs.1200","d":1700000100000}]"""
        )

        val loaded = GmailStatements.loadCache(ctx, testCipher)
        assertEquals(1, loaded.size)
        assertEquals("AD-ICICIB-S", loaded["msg-legacy"]?.sender)
        assertFalse(legacyCache.exists())
        assertTrue(File(ctx.filesDir, GmailStatements.CACHE_ENC).exists())
        assertFalse(File(ctx.filesDir, GmailStatements.CACHE_ENC).readText().contains("ICICI statement"))
    }
}
