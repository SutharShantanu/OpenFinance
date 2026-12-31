package com.example.core.security

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.ByokAiService
import com.example.data.network.NavLookupService
import com.example.data.preferences.AiProviderType
import com.example.data.preferences.UserPreferencesRepository
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SecurityHardeningTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun monotonicPinLockoutResistsWallClockRollbackWithinSameBoot(): Unit = runBlocking {
        val prefsRepo = UserPreferencesRepository(context(), isDecoy = false)
        prefsRepo.setAppLockPin("1357")
        try {
            var wallTime = 1_700_000_000_000L
            var elapsedTime = 500_000L

            repeat(4) {
                val res = prefsRepo.verifyPinDetailed("9999", { wallTime }, { elapsedTime })
                assertTrue(res is PinVerification.Failure && res.lockRemainingMillis == 0L)
            }
            val fifth = prefsRepo.verifyPinDetailed("9999", { wallTime }, { elapsedTime })
            assertTrue(fifth is PinVerification.Failure && fifth.lockRemainingMillis > 0L)

            // Even if the device clock jumps forward or backward inside the same boot, monotonic elapsed time governs lockout.
            val jumpedForward = prefsRepo.verifyPinDetailed("1357", { wallTime + 3_600_000L }, { elapsedTime + 10_000L })
            assertTrue(jumpedForward is PinVerification.Failure && jumpedForward.lockRemainingMillis > 0L)

            val rolledBack = prefsRepo.verifyPinDetailed("1357", { wallTime - 3_600_000L }, { elapsedTime + 15_000L })
            assertTrue(rolledBack is PinVerification.Failure && rolledBack.lockRemainingMillis > 0L)

            // Once elapsed time advances past the full lock window, verification unlocks cleanly.
            val unlocked = prefsRepo.verifyPinDetailed("1357", { wallTime - 3_600_000L }, { elapsedTime + 120_000L })
            assertTrue(unlocked is PinVerification.Success)
        } finally {
            prefsRepo.setAppLockPin(null)
        }
    }

    @Test
    fun removingThePinAlsoTurnsOffFingerprintUnlock(): Unit = runBlocking {
        val prefsRepo = UserPreferencesRepository(context(), isDecoy = false)
        prefsRepo.setAppLockPin("1357")
        prefsRepo.setBiometricEnabled(true)
        prefsRepo.setAppLockPin("2468")
        assertTrue("changing the PIN keeps it", prefsRepo.preferences.first().biometricEnabled)
        prefsRepo.setAppLockPin(null)
        prefsRepo.setAppLockPin("1357")
        try { assertEquals(false, prefsRepo.preferences.first().biometricEnabled) } finally { prefsRepo.setAppLockPin(null) }
    }

    @Test
    fun navLookupServiceRejectsUnsafeSchemeCodes() {
        assertEquals("https://api.mfapi.in/mf/120503", NavLookupService.buildNavRequestUrl("120503"))
        assertEquals("https://api.mfapi.in/mf/INF209K01157", NavLookupService.buildNavRequestUrl("  INF209K01157  "))
        assertNull(NavLookupService.buildNavRequestUrl(""))
        assertNull(NavLookupService.buildNavRequestUrl("120503?admin=1"))
        assertNull(NavLookupService.buildNavRequestUrl("../etc/passwd"))
    }

    @Test
    fun geminiListModelsSendsApiKeyInHeaderRatherThanQueryUrl(): Unit = runBlocking {
        val capturedRequestLine = StringBuilder()
        val capturedHeaders = mutableListOf<String>()
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val t = thread(start = true) {
            server.use { ss ->
                ss.accept().use { sock ->
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                    val reqLine = reader.readLine().orEmpty()
                    capturedRequestLine.append(reqLine)
                    while (true) {
                        val h = reader.readLine() ?: break
                        if (h.isEmpty()) break
                        capturedHeaders += h
                    }
                    val json = """{"models":[{"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]}]}"""
                    val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${json.length}\r\n\r\n$json"
                    sock.getOutputStream().write(resp.toByteArray())
                    sock.getOutputStream().flush()
                }
            }
        }
        val models = ByokAiService().listModels(
            provider = AiProviderType.GEMINI,
            baseUrl = "http://127.0.0.1:${server.localPort}",
            apiKey = "AIzaTestHeaderKey99"
        )
        t.join(3000)

        assertFalse(capturedRequestLine.toString().contains("AIzaTestHeaderKey99"))
        assertFalse(capturedRequestLine.toString().contains("key="))
        assertTrue(capturedHeaders.any { it.equals("x-goog-api-key: AIzaTestHeaderKey99", ignoreCase = true) })
        assertEquals(listOf("gemini-2.5-flash"), models)
    }

    @Test
    fun secretPreferenceSavesFailClosedWhenKeystoreUnavailable(): Unit = runBlocking {
        val prefsRepo = UserPreferencesRepository(context(), isDecoy = false)
        val identitySave = runCatching { prefsRepo.saveStatementIdentity("Asha", "01011990") }
        assertTrue(identitySave.isFailure)
        assertNull(prefsRepo.getStatementIdentity())

        val aiSave = runCatching {
            prefsRepo.saveAiConfig(
                enabled = true,
                primary = AiProviderType.GEMINI,
                baseUrl = AiProviderType.GEMINI.defaultBaseUrl,
                newKeys = mapOf(AiProviderType.GEMINI to "secret-key"),
                removedKeys = emptySet(),
                consentGranted = true,
                shareCategories = true,
                shareBudgets = true,
                shareDebt = false
            )
        }
        assertTrue(aiSave.isFailure)
        assertTrue(prefsRepo.getAiKeys().isEmpty())
    }
}
