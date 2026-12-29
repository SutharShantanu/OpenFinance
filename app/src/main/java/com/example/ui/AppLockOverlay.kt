@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.appButtonShapes
import com.example.ui.theme.rememberHaptics
import com.example.ui.theme.statePulse

const val PIN_LENGTH = 4

/** PIN entry: boxes over the system number keyboard (no custom keypad). Used by PIN setup and the app lock. */
@Composable
fun PinBoxes(
    pin: String,
    onPinChange: (String) -> Unit,
    onComplete: (String) -> Unit,
    isError: Boolean,
    resetKey: Any?,
    testTag: String = "set_pin_input"
) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(resetKey) { runCatching { focus.requestFocus() } }
    androidx.compose.foundation.text.BasicTextField(
        // TextFieldValue overload: the String one drops a change equal to the last text it reported,
        // which swallowed the confirm step when the same PIN was typed again.
        value = androidx.compose.ui.text.input.TextFieldValue(pin, androidx.compose.ui.text.TextRange(pin.length)),
        onValueChange = { v ->
            val digits = v.text.filter(Char::isDigit).take(com.example.ui.PIN_LENGTH)
            onPinChange(digits)
            if (digits.length == com.example.ui.PIN_LENGTH) onComplete(digits)
        },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
        singleLine = true,
        modifier = Modifier.focusRequester(focus).testTag(testTag),
        decorationBox = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(com.example.ui.PIN_LENGTH) { i ->
                    val active = i == pin.length
                    androidx.compose.material3.Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = androidx.compose.foundation.BorderStroke(
                            2.dp,
                            when {
                                isError -> MaterialTheme.colorScheme.error
                                active -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.size(56.dp)
                    ) {
                        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                            if (i < pin.length) {
                                androidx.compose.material3.Surface(shape = CircleShape, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(14.dp)) {}
                            }
                        }
                    }
                }
            }
        }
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
    var errorPulse by remember { mutableStateOf(0) }
    var showRecoveryDialog by remember { mutableStateOf(false) }
    val haptic = rememberHaptics()

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            ExpressiveShapeSeat(
                seed = "vault_lock",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                size = 84.dp,
                modifier = Modifier.statePulse(errorPulse, squash = 0.9f)
            ) {
                Icon(imageVector = Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(36.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text("OpenFinance is locked", style = MaterialTheme.typography.headlineSmallEmphasized)
            Spacer(Modifier.height(6.dp))
            Text(
                errorMsg ?: "Enter your PIN",
                style = MaterialTheme.typography.bodyMedium,
                color = if (errorMsg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
            )
            Spacer(Modifier.height(24.dp))
            PinBoxes(
                pin = pinInput,
                onPinChange = { pinInput = it; errorMsg = null },
                isError = errorMsg != null,
                resetKey = errorPulse,
                testTag = "app_lock_pin_input",
                onComplete = { entered ->
                    onVerifyPin(entered) { matched, message ->
                        if (matched) {
                            haptic(ExpressiveHaptic.Confirm)
                        } else {
                            haptic(ExpressiveHaptic.Reject)
                            errorMsg = message ?: "Wrong PIN. Try again."
                            errorPulse++
                            pinInput = ""
                        }
                    }
                }
            )
            if (onBiometric != null) {
                Spacer(Modifier.height(28.dp))
                androidx.compose.material3.FilledTonalIconButton(
                    onClick = onBiometric,
                    modifier = Modifier.size(64.dp)
                ) {
                    Icon(androidx.compose.material.icons.Icons.Filled.Fingerprint, contentDescription = "Unlock with fingerprint", modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text("Use fingerprint", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(20.dp))
            androidx.compose.material3.TextButton(
                onClick = { showRecoveryDialog = true },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Forgot PIN?")
            }
        }
    }

    if (showRecoveryDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showRecoveryDialog = false },
            title = { Text("App Lock PIN recovery") },
            text = {
                Text(
                    buildString {
                        append("Your 4-digit PIN does not encrypt your database or your .ofbak backup files. ")
                        if (onRecoverWithDeviceCredential != null) {
                            append("Verify your phone's screen lock (biometric or device passcode) to remove the OpenFinance PIN. ")
                        } else {
                            append("To recover access without your PIN, clear OpenFinance storage in Android Settings → Apps and restore from a saved .ofbak backup. ")
                        }
                        append("External backups you saved are never deleted.")
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                if (onRecoverWithDeviceCredential != null) {
                    Button(
                        onClick = {
                            showRecoveryDialog = false
                            onRecoverWithDeviceCredential()
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Verify device lock")
                    }
                } else {
                    Button(
                        onClick = { showRecoveryDialog = false },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Got it")
                    }
                }
            },
            dismissButton = if (onRecoverWithDeviceCredential != null) {
                {
                    androidx.compose.material3.TextButton(
                        onClick = { showRecoveryDialog = false },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Cancel")
                    }
                }
            } else null
        )
    }
}
