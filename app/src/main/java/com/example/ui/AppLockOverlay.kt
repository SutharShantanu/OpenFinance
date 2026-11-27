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

/**
 * Standard PIN entry: [PIN_LENGTH] dots plus a 3x4 number pad. Calls [onComplete] as soon as the
 * last digit is typed; the caller clears [pin] to retry.
 */
@Composable
fun PinPad(
    pin: String,
    onPinChange: (String) -> Unit,
    onComplete: (String) -> Unit,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptic = rememberHaptics()
    fun type(d: String) {
        if (pin.length >= PIN_LENGTH) return
        haptic(ExpressiveHaptic.Tap)
        val next = pin + d
        onPinChange(next)
        if (next.length == PIN_LENGTH) onComplete(next)
    }
    Column(
        modifier = modifier.widthIn(max = 288.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(bottom = 14.dp)
                .testTag("app_lock_pin_input")
                .semantics { contentDescription = "${pin.length} of $PIN_LENGTH digits entered" }
        ) {
            repeat(PIN_LENGTH) { index ->
                val filled = index < pin.length
                Surface(
                    shape = CircleShape,
                    color = when {
                        isError -> MaterialTheme.colorScheme.error
                        filled -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier.size(if (filled) 16.dp else 14.dp)
                ) {}
            }
        }
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "<")).forEach { rowKeys ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowKeys.forEach { k ->
                    val keyModifier = Modifier.weight(1f).height(58.dp)
                    when (k) {
                        "" -> Spacer(keyModifier)
                        "<" -> FilledTonalButton(
                            onClick = {
                                if (pin.isNotEmpty()) { haptic(ExpressiveHaptic.Tick); onPinChange(pin.dropLast(1)) }
                            },
                            shapes = appButtonShapes(),
                            modifier = keyModifier
                        ) { Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Delete digit") }
                        else -> FilledTonalButton(onClick = { type(k) }, shapes = appButtonShapes(), modifier = keyModifier) {
                            Text(k, style = ExpressiveTextStyles.numeralMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppLockOverlay(
    onVerifyPin: (String, onResult: (Boolean) -> Unit) -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var errorPulse by remember { mutableStateOf(0) }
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
            PinPad(
                pin = pinInput,
                onPinChange = { pinInput = it; errorMsg = null },
                isError = errorMsg != null,
                onComplete = { entered ->
                    onVerifyPin(entered) { matched ->
                        if (matched) {
                            haptic(ExpressiveHaptic.Confirm)
                        } else {
                            haptic(ExpressiveHaptic.Reject)
                            errorMsg = "Wrong PIN. Try again."
                            errorPulse++
                            pinInput = ""
                        }
                    }
                }
            )
        }
    }
}
