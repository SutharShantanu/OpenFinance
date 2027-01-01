package com.example.core.security

import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Decides when an unlocked app counts as locked again. An unlock is remembered as the [round] it happened in; a new
 * round ends every earlier unlock. The first round is random per process, so an unlock saved by Android and brought
 * back after the process was killed never fits.
 */
class AppLockSession(first: Int = Random.nextInt()) {
    private val rounds = MutableStateFlow(first)
    val round: StateFlow<Int> = rounds.asStateFlow()
    private var leftAt: Long? = null
    private var forResult = false
    private var touchedAt: Long? = null
    private var holds = 0

    /** How long the app may be away before it locks. 0 = at once. */
    var timeoutMillis: Long = DEFAULT_SECONDS * 1000L

    /** The app opened a file picker or sign-in itself. Coming back from it soon doesn't lock, or its result would be lost. */
    fun openedForResult() { forResult = true }

    /** The user touched, typed or moved with a screen reader. Never called for work in the background. */
    fun touched(now: Long) { touchedAt = now }

    /** A backup, restore or import the user started and watches. Its result page must not be locked away unseen. */
    @Synchronized fun hold() { holds++ }
    @Synchronized fun release(now: Long) { holds--; touched(now) }

    /** How long until an open but untouched app locks. "Immediately" is about leaving the app; on screen it means [DEFAULT_SECONDS]. */
    fun idleLeft(now: Long): Long {
        if (holds > 0) touched(now)
        val allowed = maxOf(timeoutMillis, DEFAULT_SECONDS * 1000L)
        return allowed - (now - (touchedAt ?: now.also(::touched)))
    }

    /** The time away starts with the last touch: a screen that went dark by itself was already left alone before. */
    fun left(now: Long) { leftAt = if (holds > 0) now else minOf(now, touchedAt ?: now) }

    /** [now] is time since boot, which nobody can turn back. */
    fun returned(now: Long) {
        val away = leftAt?.let { now - it }
        leftAt = null
        val allowed = if (forResult) maxOf(timeoutMillis, DEFAULT_SECONDS * 1000L) else timeoutMillis
        forResult = false
        if (away != null) if (away >= allowed) lock() else touched(now)
    }

    fun lock() { rounds.value++ }

    companion object {
        const val DEFAULT_SECONDS = 30
        const val WARNING_MILLIS = 10_000L
        val CHOICES = listOf(0, DEFAULT_SECONDS, 60, 300, 900)
        fun label(seconds: Int): String = when {
            seconds == 0 -> "Immediately on leaving the app"
            seconds < 60 -> "After $seconds seconds"
            else -> (seconds / 60).let { "After $it minute${if (it == 1) "" else "s"}" }
        }
    }
}
