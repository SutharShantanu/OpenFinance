package com.example.core.security

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.Menu
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputConnection
import android.view.inspector.WindowInspector
import androidx.annotation.RequiresApi
import androidx.compose.ui.window.DialogWindowProvider
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.WeakHashMap
import kotlinx.coroutines.delay

/**
 * Locks an app nobody touches. An activity only hears about its own window, so every dialog and sheet of the process is
 * listened to as well. Counted are touches, keys, typing and moving with a screen reader; never work in the background.
 */
class IdleWatcher(private val activity: Activity, private val session: AppLockSession, private val onWarning: (secondsLeft: Int) -> Unit) {
    private val known: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private var popups = 0

    private fun touched() = session.touched(SystemClock.elapsedRealtime())

    /** Starting to watch is no use of the app: Android starts this again at every rotation. */
    suspend fun run() {
        var warned = false
        while (true) {
            watchWindows()
            val left = session.idleLeft(SystemClock.elapsedRealtime())
            if (left <= 0) { session.lock(); return }
            if (left <= AppLockSession.WARNING_MILLIS) {
                if (!warned) onWarning(((left + 999) / 1000).toInt())
                warned = true
            } else warned = false
            delay(minOf(1000L, left))
        }
    }

    private fun watchWindows() {
        val roots = roots()
        // Menus have no window to listen to. Opening or choosing from one is an action of the user.
        val open = roots.count { (it.layoutParams as? WindowManager.LayoutParams)?.type in WindowManager.LayoutParams.FIRST_SUB_WINDOW..WindowManager.LayoutParams.LAST_SUB_WINDOW }
        if (open != popups) { popups = open; touched() }
        roots.filter(known::add).forEach { root ->
            root.accessibilityDelegate = ScreenReaderMoves(::touched)
            val window = if (root === activity.window.decorView) activity.window else root.dialogWindow()
            window?.callback?.takeIf { it !is Listening }?.let { window.callback = Listening(it, ::touched) }
        }
    }

    private fun View.dialogWindow(depth: Int = 0): Window? = when {
        this is DialogWindowProvider -> window
        this is ViewGroup && depth < 5 -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).dialogWindow(depth + 1) }
        else -> null
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi") // Android 7 to 9 have no public list of windows.
    private fun roots(): List<View> = if (Build.VERSION.SDK_INT >= 29) WindowInspector.getGlobalWindowViews() else runCatching {
        val type = Class.forName("android.view.WindowManagerGlobal")
        val global = type.getMethod("getInstance").invoke(null)
        (type.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<*>).filterIsInstance<View>()
    }.getOrDefault(listOf(activity.window.decorView))

    private class ScreenReaderMoves(private val touched: () -> Unit) : View.AccessibilityDelegate() {
        override fun onRequestSendAccessibilityEvent(host: ViewGroup, child: View, event: AccessibilityEvent): Boolean {
            if (event.eventType in USED) touched()
            return super.onRequestSendAccessibilityEvent(host, child, event)
        }
    }

    private class Listening(private val inner: Window.Callback, private val touched: () -> Unit) : Window.Callback by inner {
        override fun dispatchTouchEvent(event: MotionEvent): Boolean { touched(); return inner.dispatchTouchEvent(event) }
        override fun dispatchKeyEvent(event: KeyEvent): Boolean { touched(); return inner.dispatchKeyEvent(event) }
        override fun dispatchKeyShortcutEvent(event: KeyEvent): Boolean { touched(); return inner.dispatchKeyShortcutEvent(event) }
        override fun dispatchTrackballEvent(event: MotionEvent): Boolean { touched(); return inner.dispatchTrackballEvent(event) }
        override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean { touched(); return inner.dispatchGenericMotionEvent(event) }

        // Kotlin doesn't pass on methods that have a default in Java.
        override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>?, menu: Menu?, deviceId: Int) = inner.onProvideKeyboardShortcuts(data, menu, deviceId)
        @RequiresApi(26)
        override fun onPointerCaptureChanged(hasCapture: Boolean) = inner.onPointerCaptureChanged(hasCapture)
    }

    companion object {
        private val USED = setOf(AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED, AccessibilityEvent.TYPE_VIEW_CLICKED, AccessibilityEvent.TYPE_VIEW_LONG_CLICKED)

        /** What a keyboard app calls when the user types. On-screen keyboards send neither touches nor keys to the app. */
        private val TYPING = setOf(
            "commitText", "setComposingText", "setComposingRegion", "deleteSurroundingText", "deleteSurroundingTextInCodePoints", "replaceText",
            "sendKeyEvent", "performEditorAction", "performContextMenuAction", "setSelection", "commitCompletion", "commitCorrection", "commitContent"
        )

        /** [inner] with every kind of typing reported. A proxy, because newer Android versions add methods to the interface. */
        fun listeningTo(inner: InputConnection, touched: () -> Unit): InputConnection = Proxy.newProxyInstance(InputConnection::class.java.classLoader, arrayOf(InputConnection::class.java)) { _, method, args ->
            if (method.name in TYPING) touched()
            try { method.invoke(inner, *(args ?: emptyArray())) } catch (e: InvocationTargetException) { throw e.targetException }
        } as InputConnection
    }
}
