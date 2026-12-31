package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.StitchDot
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.screens.security.PinRecoveryPage
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.rememberHaptics

const val PIN_LENGTH = 4

/** One dot per digit. The digits themselves are never shown or read out. */
@Composable
internal fun PinDots(count: Int, isError: Boolean, modifier: Modifier = Modifier) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
    val color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    repeat(PIN_LENGTH) { i ->
        Box(Modifier.size(16.dp).then(if (i < count) Modifier.background(color, CircleShape) else Modifier.border(BorderStroke(1.5.dp, if (isError) color else MaterialTheme.colorScheme.outline), CircleShape)))
    }
}

/** PIN entry for unlocking: dots over the system number keyboard. */
@Composable
private fun PinField(pin: String, onPinChange: (String) -> Unit, onComplete: (String) -> Unit, isError: Boolean, resetKey: Any?, testTag: String) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(resetKey) { runCatching { focus.requestFocus() } }
    BasicTextField(
        // TextFieldValue overload: the String one drops a change equal to the last text it reported,
        // which swallowed a second attempt with the same PIN.
        value = TextFieldValue(pin, TextRange(pin.length)),
        onValueChange = { v ->
            val digits = v.text.filter(Char::isDigit).take(PIN_LENGTH)
            onPinChange(digits)
            if (digits.length == PIN_LENGTH) onComplete(digits)
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true,
        modifier = Modifier.focusRequester(focus).testTag(testTag).semantics { contentDescription = "PIN, ${pin.length} of $PIN_LENGTH digits entered" },
        decorationBox = { Box(Modifier.heightIn(min = 56.dp).padding(horizontal = 24.dp), contentAlignment = Alignment.Center) { PinDots(pin.length, isError) } }
    )
}

@Composable
fun AppLockOverlay(
    onVerifyPin: (String, onResult: (Boolean, String?) -> Unit) -> Unit,
    /** Shown as a fingerprint button only when the user turned on fingerprint unlock in Settings. */
    onBiometric: (() -> Unit)? = null,
    /**
     * Fails closed: triggers Android device-credential verification before removing the App Lock PIN.
     * Null when device-credential verification is unavailable on the current OS version.
     */
    onRecoverWithDeviceCredential: (() -> Unit)? = null
) {
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var attempts by remember { mutableIntStateOf(0) }
    var recovering by remember { mutableStateOf(false) }
    val haptic = rememberHaptics()

    Surface(modifier = Modifier.fillMaxSize().testTag("app_lock"), color = MaterialTheme.colorScheme.background) {
        if (recovering) {
            androidx.activity.compose.BackHandler { recovering = false }
            Column(Modifier.fillMaxSize()) {
                com.example.ui.components.StitchSubHeader("Authentication recovery", onBack = { recovering = false })
                PinRecoveryPage(biometric = onBiometric != null, onVerifyDevice = onRecoverWithDeviceCredential?.let { verify -> { recovering = false; verify() } }, onReset = null)
            }
            return@Surface
        }
        Column(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StitchDot(MaterialTheme.colorScheme.primary)
                Text("OpenFinance", style = StitchTextStyles.titleMd)
            }
            Spacer(Modifier.height(24.dp))
            Text("Unlock workspace", style = StitchTextStyles.headlineLg, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(8.dp))
            Text(
                errorMsg ?: if (onBiometric != null) "Enter your $PIN_LENGTH-digit PIN or use your fingerprint" else "Enter your $PIN_LENGTH-digit PIN",
                style = StitchTextStyles.bodyMd,
                color = if (errorMsg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("app_lock_message").semantics { liveRegion = LiveRegionMode.Assertive }
            )
            Spacer(Modifier.height(16.dp))
            PinField(
                pin = pinInput,
                onPinChange = { pinInput = it; if (it.isNotEmpty()) errorMsg = null },
                isError = errorMsg != null,
                resetKey = attempts,
                testTag = "app_lock_pin_input",
                onComplete = { entered ->
                    onVerifyPin(entered) { matched, message ->
                        if (matched) haptic(ExpressiveHaptic.Confirm)
                        else {
                            haptic(ExpressiveHaptic.Reject)
                            errorMsg = message ?: "Wrong PIN. Try again."
                            attempts++
                            pinInput = ""
                        }
                    }
                }
            )
            Spacer(Modifier.height(48.dp))
            if (onBiometric != null) StitchPillButton("Unlock with fingerprint", onBiometric, Modifier.widthIn(max = 480.dp).fillMaxWidth().semantics { contentDescription = "Unlock with fingerprint" }, icon = Icons.Filled.Fingerprint)
            StitchTextAction("Forgot PIN?", onClick = { recovering = true }, modifier = Modifier.padding(top = 8.dp), testTag = "app_lock_forgot")
        }
    }
}
