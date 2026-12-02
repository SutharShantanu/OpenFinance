package com.example.core.security

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PinHasherTest {

    @Test
    fun newHashVerifiesAndDoesNotNeedUpgrade() {
        val stored = PinHasher.hash("1234")
        val result = PinHasher.verify("1234", stored)
        assertTrue(result is PinHasher.VerifyResult.Success)
        assertFalse((result as PinHasher.VerifyResult.Success).needsUpgrade)
    }

    @Test
    fun wrongPinFails() {
        val stored = PinHasher.hash("1234")
        assertTrue(PinHasher.verify("9999", stored) is PinHasher.VerifyResult.Failure)
    }

    @Test
    fun legacyHashVerifiesAndNeedsUpgrade() {
        val stored = PinHasher.legacyHash("1234")
        val result = PinHasher.verify("1234", stored)
        assertTrue(result is PinHasher.VerifyResult.Success)
        assertTrue((result as PinHasher.VerifyResult.Success).needsUpgrade)
    }

    @Test
    fun lockoutStartsAtFiveAttemptsAndCapsAtFifteenMinutes() {
        assertEquals(0L, PinHasher.lockDelayMillis(4))
        assertEquals(30_000L, PinHasher.lockDelayMillis(5))
        assertEquals(60_000L, PinHasher.lockDelayMillis(6))
        assertEquals(15 * 60_000L, PinHasher.lockDelayMillis(20))
    }
}
