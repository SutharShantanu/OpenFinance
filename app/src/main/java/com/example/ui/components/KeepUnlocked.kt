package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.core.security.AppLockSession

/** True in a decoy session. Files, messages and caches outside the database belong to the real one and must not be read there. */
val LocalDecoySession = staticCompositionLocalOf { false }

val LocalAppLockSession = staticCompositionLocalOf<AppLockSession?> { null }

/** While [busy], an untouched app doesn't lock. For work the user started and is waiting for; leaving the app still counts. */
@Composable
fun KeepUnlocked(busy: Boolean) {
    val session = LocalAppLockSession.current ?: return
    if (busy) DisposableEffect(session) {
        session.hold()
        onDispose { session.release(android.os.SystemClock.elapsedRealtime()) }
    }
}
