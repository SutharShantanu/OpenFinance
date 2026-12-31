package com.example.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AppLockSessionTest {
    private val s = AppLockSession()
    /** Whether an unlock made before leaving still counts after [away]. */
    private fun survives(away: Long): Boolean { val unlocked = s.round.value; s.left(1_000); s.returned(1_000 + away); return s.round.value == unlocked }

    @Test
    fun `each timeout locks at its time and not before`() {
        for (seconds in AppLockSession.CHOICES) {
            s.timeoutMillis = seconds * 1000L
            if (seconds > 0) assertEquals(AppLockSession.label(seconds), true, survives(seconds * 1000L - 1))
            assertEquals(AppLockSession.label(seconds), false, survives(seconds * 1000L))
        }
    }

    @Test
    fun `an own file picker gets a short grace, once`() {
        s.timeoutMillis = 0
        s.openedForResult()
        assertEquals(true, survives(29_000))
        assertEquals("only for that trip", false, survives(0))
        s.openedForResult()
        assertEquals(false, survives(30_000))
        s.timeoutMillis = 300_000; s.openedForResult()
        assertEquals("never shorter than chosen", true, survives(200_000))
    }

    @Test
    fun `an unlock saved by a killed process doesn't fit the next one`() = repeat(20) { assertNotEquals(AppLockSession().round.value, AppLockSession().round.value) }

    @Test
    fun `starting without having left keeps the round`() { val r = s.round.value; s.returned(5); assertEquals(r, s.round.value) }
}
