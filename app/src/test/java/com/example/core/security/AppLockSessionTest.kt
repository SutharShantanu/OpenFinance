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

    /** Whether an unlock survives [idle] on screen since the last touch. */
    private fun idleLeft(idle: Long): Long { s.touched(1_000); return s.idleLeft(1_000 + idle) }

    @Test
    fun `an untouched app has the chosen time, at least the shortest one`() {
        for (seconds in AppLockSession.CHOICES) {
            s.timeoutMillis = seconds * 1000L
            val allowed = maxOf(seconds, 30) * 1000L
            assertEquals(1L, idleLeft(allowed - 1)); assertEquals(0L, idleLeft(allowed))
        }
        s.touched(500_000)
        assertEquals("a touch starts the time again", 900_000L, s.idleLeft(500_000))
        assertEquals("without any touch it starts at the first look", 30_000L, AppLockSession().idleLeft(77))
    }

    @Test
    fun `the time on screen and the time away add up`() {
        s.timeoutMillis = 60_000
        val r = s.round.value
        s.touched(0); s.left(50_000); s.returned(59_999)
        assertEquals(r, s.round.value)
        s.touched(60_000); s.left(110_000); s.returned(120_000)
        assertNotEquals("screen went dark after 50 s, back after 10 more", r, s.round.value)
    }

    @Test
    fun `coming back in time counts as use`() {
        s.touched(0); s.left(20_000); s.returned(25_000)
        assertEquals(30_000L, s.idleLeft(25_000))
        s.returned(40_000) // a rotation: started again without having left
        assertEquals(15_000L, s.idleLeft(40_000))
    }

    @Test
    fun `work the user waits for holds the time on screen, not the time away`() {
        s.touched(0); s.hold()
        assertEquals(30_000L, s.idleLeft(600_000))
        s.release(600_000)
        assertEquals(1L, s.idleLeft(629_999))
        val r = s.round.value
        s.hold(); s.left(700_000); s.returned(730_000); s.release(730_000)
        assertNotEquals(r, s.round.value)
    }

    @Test
    fun `typing counts and reading a field does not`() {
        var typed = 0
        val field = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(android.view.inputmethod.InputConnection::class.java)) { _, m, a ->
            when (m.name) { "commitText" -> a!![0] == "5"; "getTextBeforeCursor" -> "abc"; else -> if (m.returnType == Boolean::class.javaPrimitiveType) true else null }
        } as android.view.inputmethod.InputConnection
        val c = IdleWatcher.listeningTo(field) { typed++ }
        assertEquals("abc", c.getTextBeforeCursor(3, 0)); assertEquals(0, typed)
        assertEquals("passed on with its result", true, c.commitText("5", 1)); assertEquals(1, typed)
    }

    @Test
    fun `starting without having left keeps the round`() { val r = s.round.value; s.returned(5); assertEquals(r, s.round.value) }
}
