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

@Composable
fun AppLockOverlay(
    onVerifyPin: (String, onResult: (Boolean) -> Unit) -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var errorPulse by remember { mutableStateOf(0) }
    val haptic = rememberHaptics()

    val submitUnlock = {
        if (pinInput.length >= 4) {
            onVerifyPin(pinInput) { matched ->
                if (matched) {
                    haptic(ExpressiveHaptic.Confirm)
                } else {
                    haptic(ExpressiveHaptic.Reject)
                    errorMsg = "Incorrect PIN. Try again."
                    errorPulse++
                    pinInput = ""
                }
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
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
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text("VAULT LOCKED", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            Text("OpenFinance", style = MaterialTheme.typography.headlineMediumEmphasized)
            Spacer(Modifier.height(6.dp))
            Text(
                "Enter your App Lock PIN to access your accounts and statements.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))

            // Tactile dot strip showing entered PIN length (minimum 4)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val dotCount = maxOf(4, pinInput.length)
                repeat(dotCount.coerceAtMost(6)) { index ->
                    val filled = index < pinInput.length
                    Surface(
                        shape = CircleShape,
                        color = when {
                            errorMsg != null -> MaterialTheme.colorScheme.error
                            filled -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        modifier = Modifier.size(if (filled) 14.dp else 12.dp)
                    ) {}
                }
            }

            Spacer(Modifier.height(18.dp))

            OutlinedTextField(
                value = pinInput,
                onValueChange = {
                    if (it.length <= 6 && it.all(Char::isDigit)) {
                        pinInput = it
                        errorMsg = null
                    }
                },
                label = { Text("App PIN") },
                isError = errorMsg != null,
                supportingText = errorMsg?.let { msg ->
                    {
                        Text(
                            text = msg,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                        )
                    }
                },
                shape = ExpressiveShapes.CardLarge,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submitUnlock() }),
                singleLine = true,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth()
                    .testTag("app_lock_pin_input")
            )
            Spacer(Modifier.height(14.dp))

            // Expressive tactile digit pad for one-handed unlock without relying only on keyboard
            Column(
                modifier = Modifier.widthIn(max = 288.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                ).forEach { rowDigits ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowDigits.forEach { d ->
                            FilledTonalButton(
                                onClick = {
                                    if (pinInput.length < 6) {
                                        haptic(ExpressiveHaptic.Tap)
                                        pinInput += d
                                        errorMsg = null
                                    }
                                },
                                shapes = appButtonShapes(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                            ) {
                                Text(d, style = ExpressiveTextStyles.numeralMedium)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (pinInput.isNotEmpty()) {
                                haptic(ExpressiveHaptic.Tick)
                                pinInput = pinInput.dropLast(1)
                            }
                        },
                        shapes = appButtonShapes(),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace")
                    }
                    FilledTonalButton(
                        onClick = {
                            if (pinInput.length < 6) {
                                haptic(ExpressiveHaptic.Tap)
                                pinInput += "0"
                                errorMsg = null
                            }
                        },
                        shapes = appButtonShapes(),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                    ) {
                        Text("0", style = ExpressiveTextStyles.numeralMedium)
                    }
                    Button(
                        onClick = submitUnlock,
                        enabled = pinInput.length >= 4,
                        shapes = appButtonShapes(),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("app_lock_unlock_button")
                    ) {
                        Icon(Icons.Filled.LockOpen, contentDescription = "Unlock")
                    }
                }
            }
        }
    }
}
