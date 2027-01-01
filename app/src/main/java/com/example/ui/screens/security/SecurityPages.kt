package com.example.ui.screens.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.security.AppLockSession
import com.example.data.preferences.UserPreferences
import com.example.ui.PIN_LENGTH
import com.example.ui.PinDots
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchTextStyles
import com.example.ui.screens.data.ChoiceRow
import com.example.ui.screens.data.Lead
import com.example.ui.screens.data.MainButton
import com.example.ui.screens.data.QuietButton
import com.example.ui.screens.data.TickRow
import com.example.ui.screens.guide.Aside
import com.example.ui.screens.guide.FactRow
import com.example.ui.screens.guide.GuidePage
import com.example.ui.screens.guide.Opening
import com.example.ui.screens.salary.LinkRow
import com.example.ui.screens.salary.Note
import com.example.ui.theme.LocalFinancialColors

internal tailrec fun Context.findActivity(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.findActivity(); else -> null }

/** Whether a fingerprint can be asked for now. */
internal fun Context.canUseFingerprint(): Boolean = when {
    // BiometricManager exists from Android 10 and canAuthenticate(int) from 11; before that the prompt works with any sensor.
    Build.VERSION.SDK_INT >= 30 -> getSystemService(android.hardware.biometrics.BiometricManager::class.java)?.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG) == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
    Build.VERSION.SDK_INT >= 28 -> packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FINGERPRINT)
    else -> false
}

/** Android's own fingerprint prompt. [onResult] gets null when it matched, else why not. A cancel counts as "why not". */
@RequiresApi(28)
internal fun Activity.askFingerprint(title: String, onResult: (String?) -> Unit) = android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle(title)
    .setNegativeButton("Use PIN", mainExecutor) { _, _ -> onResult("Cancelled. Your PIN still works.") }.build()
    .authenticate(CancellationSignal(), mainExecutor, object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) = onResult(null)
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = onResult(errString?.toString() ?: "The fingerprint could not be checked.")
    })

/** Chooses a PIN on a keypad and asks for it again. It is held in memory only, never in saved state. */
@Composable
internal fun PinSetupPage(what: String, confirmNote: String, onDone: (String) -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun add(d: Char) { if (pin.length < PIN_LENGTH) { pin += d; error = null } }
    fun next() {
        val chosen = first
        when {
            pin.length < PIN_LENGTH -> Unit
            chosen == null -> { first = pin; pin = "" }
            chosen == pin -> onDone(pin)
            else -> { first = null; pin = ""; error = "The two PINs are different. Start again." }
        }
    }
    val confirming = first != null
    GuidePage("pin_setup", { MainButton(if (confirming) "Confirm PIN & continue" else "Continue to confirm PIN", "pin_next", enabled = pin.length == PIN_LENGTH) { next() } }) {
        item {
            Column(
                Modifier.fillMaxWidth().focusRequester(focus).focusable().onPreviewKeyEvent { e ->
                    // A connected keyboard works too.
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val c = e.utf16CodePoint.toChar()
                    when { c in '0'..'9' -> { add(c); true }; e.key == Key.Backspace -> { pin = pin.dropLast(1); true }; e.key == Key.Enter && pin.length == PIN_LENGTH -> { next(); true }; else -> false }
                },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(if (confirming) "Re-enter your $PIN_LENGTH-digit PIN" else "Choose a $PIN_LENGTH-digit $what", style = StitchTextStyles.headlineMd, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite })
                Text(
                    error ?: if (confirming) confirmNote else "Avoid easy ones like 1234 or your birth year.", style = StitchTextStyles.bodySm, textAlign = TextAlign.Center,
                    color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("pin_note").semantics { liveRegion = LiveRegionMode.Assertive }
                )
                PinDots(pin.length, error != null, Modifier.padding(vertical = 20.dp).testTag("pin_dots").clearAndSetSemantics { contentDescription = "${pin.length} of $PIN_LENGTH digits entered"; liveRegion = LiveRegionMode.Polite })
                listOf("123", "456", "789", " 0<").forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        line.forEach { c ->
                            when (c) {
                                ' ' -> Spacer(Modifier.width(80.dp))
                                '<' -> PadKey("Delete last digit", "pin_delete", { pin = pin.dropLast(1) }) { Icon(Icons.AutoMirrored.Outlined.Backspace, null, Modifier.size(22.dp)) }
                                else -> PadKey("$c", "pin_$c", { add(c) }) { Text("$c", style = StitchTextStyles.headlineMd) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PadKey(name: String, tag: String, onClick: () -> Unit, content: @Composable () -> Unit) = Box(
    Modifier.width(80.dp).heightIn(min = 56.dp).clip(CircleShape).background(if (tag == "pin_delete") androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow).clickable(role = Role.Button, onClick = onClick).testTag(tag).semantics { contentDescription = name },
    contentAlignment = Alignment.Center
) { Box(Modifier.clearAndSetSemantics {}) { content() } }

@Composable
internal fun LockPreferencesPage(p: UserPreferences, fingerprint: Boolean, go: (String) -> Unit, onTurnOff: () -> Unit, onFingerprintOff: () -> Unit) = GuidePage("lock_preferences") {
    item { StitchHairline() }
    item { TickRow("Require PIN on launch", if (p.hasAppPin) "$PIN_LENGTH-digit PIN active" else "Off. Anyone with this unlocked phone can open OpenFinance", p.hasAppPin, "lock_require") { on -> if (on) go("pin") else onTurnOff() } }
    item {
        val on = p.biometricEnabled && p.hasAppPin
        TickRow("Fingerprint unlock", when { !p.hasAppPin -> "Set a PIN first. It stays the fallback"; !fingerprint -> "No fingerprint enrolled on this phone"; else -> "Fingerprint first, PIN as fallback" }, on, "lock_biometric", enabled = p.hasAppPin && (fingerprint || on)) { if (it) go("biometric") else onFingerprintOff() }
    }
    if (p.hasAppPin) {
        item { LinkRow("Automatic lock timing", AppLockSession.label(p.autoLockSeconds), "lock_timing") { go("timing") } }
        item { LinkRow("Change app PIN", "Choose a new $PIN_LENGTH-digit PIN", "lock_change") { go("pin") } }
        item { LinkRow("Decoy PIN", if (p.hasDecoyPin) "On. Opens a separate profile with sample data" else "A second PIN that opens a separate profile", "lock_decoy") { go("decoyInfo") } }
    }
    item { LinkRow("Authentication recovery", "What happens if you forget your PIN", "lock_recovery") { go("recovery") } }
}

@Composable
internal fun LockTimingPage(seconds: Int, onChoose: (Int) -> Unit) = GuidePage("lock_timing_page") {
    item { Opening("Time without use", null, "Choose how soon OpenFinance asks for the PIN after you stop using it: when you switch to another app, turn the screen off, or leave it open without touching it. It always asks after the app was closed."); StitchHairline() }
    items(AppLockSession.CHOICES) { s -> ChoiceRow(AppLockSession.label(s), when (s) { 0 -> "Most private"; AppLockSession.DEFAULT_SECONDS -> "Recommended. Long enough to copy a code from another app"; else -> "" }, seconds == s, "timing_$s") { onChoose(s) } }
    item { Note("File pickers and sign-ins that OpenFinance opens get 30 seconds even with \"Immediately\", or their result would be lost. While the app stays open on screen, the shortest time is 30 seconds. A message comes 10 seconds before.", Modifier.padding(top = 12.dp)) }
}

@Composable
internal fun FingerprintSetupPage(error: String?, onEnable: () -> Unit, onSkip: () -> Unit) = GuidePage("biometric_setup", { MainButton("Enable fingerprint unlock", "biometric_enable", onClick = onEnable); QuietButton("Use PIN only", "biometric_skip", onSkip) }) {
    item { Icon(Icons.Outlined.Fingerprint, null, Modifier.padding(bottom = 12.dp).size(40.dp), tint = MaterialTheme.colorScheme.primary); Opening(null, "Unlock faster with your fingerprint", "Use Android's fingerprint check to open OpenFinance without typing your PIN every time.") }
    error?.let { item { Note(it, Modifier.testTag("biometric_error").semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.colorScheme.error) } }
    item { Aside("Convenience only", "It never replaces your PIN or your backup passphrase. Any fingerprint enrolled on this phone unlocks the app. You can turn this off at any time.") }
}

@Composable
internal fun DecoyPage(p: UserPreferences, onSet: () -> Unit, onRemove: () -> Unit) = GuidePage("decoy_page") {
    item { Lead(if (p.hasDecoyPin) "On" else "Off", "A second, harmless profile", "Enter the decoy PIN on the lock screen and OpenFinance opens a separate profile with sample data. Your real accounts, backups and settings can't be reached from it.") }
    item { FactRow("Looks the same", "Nothing on the lock screen says that a decoy PIN exists.") }
    item { FactRow("Must differ", "It can't be the same as your app PIN. Turning the app lock off removes it too.") }
    item { MainButton(if (p.hasDecoyPin) "Change decoy PIN" else "Set a decoy PIN", "decoy_set", onClick = onSet); if (p.hasDecoyPin) QuietButton("Remove decoy PIN", "decoy_remove", onRemove) }
}

/** What to do without the PIN. Shown on the lock screen and in Settings. */
@Composable
internal fun PinRecoveryPage(biometric: Boolean, onVerifyDevice: (() -> Unit)?, onReset: (() -> Unit)?, onBackupHelp: (() -> Unit)? = null) = GuidePage("pin_recovery") {
    val device = Build.VERSION.SDK_INT >= 29
    item { Lead("No silent bypass", "OpenFinance can't look up a forgotten PIN", "There is no account or email to reset it with. If you are locked out, these are the ways back in.", LocalFinancialColors.current.warning) }
    item { StitchHairline(Modifier.padding(top = 20.dp)) }
    val ways = buildList {
        if (biometric) add("Unlock with your fingerprint" to "Then set a new PIN in Security & Backups.")
        if (device) add("Verify your phone's screen lock" to "Android checks it. After that the PIN is removed and your records stay.")
        add("Reset and restore a backup" to "Clearing OpenFinance's storage in Android's settings removes the PIN and all records here. Backup files in your own folders stay, and one of them brings the records back.")
    }
    items(ways) { (title, detail) -> FactRow("${ways.indexOfFirst { it.first == title } + 1}. $title", detail) }
    onVerifyDevice?.let { item { MainButton("Verify screen lock", "recovery_device", onClick = it) } }
    onReset?.let { item { QuietButton("Review application reset", "recovery_reset", it) } }
    onBackupHelp?.let { item { QuietButton("Lost backup passphrase", "recovery_backup", it) } }
    item { Note("The PIN locks the app. It does not encrypt your backups; those have their own passphrase.", Modifier.padding(top = 12.dp)) }
}

/** Whether reminders name amounts. Shows what each choice looks like. */
@Composable
internal fun NotificationPrivacyPage(hidden: Boolean, onChange: (Boolean) -> Unit) = GuidePage("notification_privacy") {
    item { Lead("How a reminder looks", "Card Bill Due Soon: Millennia", (if (hidden) "₹•••" else "₹18,420") + " due on 2 Jan.", MaterialTheme.colorScheme.onSurfaceVariant) }
    item { StitchHairline(Modifier.padding(top = 20.dp)); ChoiceRow("Hide amounts", "Says what is due, with dots instead of rupees", hidden, "notify_hide") { onChange(true) } }
    item { ChoiceRow("Show full reminder details", "With the rupee amount", !hidden, "notify_show") { onChange(false) } }
    item { Note("To hide whole notifications on the lock screen, use Android's notification settings.", Modifier.padding(top = 12.dp)) }
}
