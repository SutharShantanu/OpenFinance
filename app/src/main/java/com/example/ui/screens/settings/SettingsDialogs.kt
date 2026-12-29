package com.example.ui.screens.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.BalanceProvenance
import com.example.data.preferences.AiProviderType
import com.example.data.preferences.UserPreferences
import com.example.ui.theme.ExpressiveShapes

@Composable
private fun DialogErrorText(errorMsg: String?) {
    if (errorMsg != null) {
        Text(
            text = errorMsg,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
        )
    }
}

/** What the AI settings sheet saves: primary provider, keys added or removed, consent and data scope. */
data class AiSettingsUpdate(
    val enabled: Boolean,
    val primary: AiProviderType,
    val baseUrl: String,
    val newKeys: Map<AiProviderType, String>,
    val removedKeys: Set<AiProviderType>,
    val consent: Boolean,
    val shareCategories: Boolean,
    val shareBudgets: Boolean,
    val shareDebt: Boolean
)

private fun maskApiKey(key: String): String {
    val t = key.trim()
    return if (t.length >= 12) "${t.take(4)}…${t.takeLast(4)}" else "••••"
}

/**
 * Private AI (bring your own key). One key per provider, as many providers as you like; the
 * starred one is asked first. The model is picked automatically (newest available), and when its
 * quota runs out the assistant falls back to a free model, then to your other keys.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ByokAiConfigSheet(
    prefs: UserPreferences,
    existingKeys: Map<AiProviderType, String> = emptyMap(),
    onSave: (AiSettingsUpdate) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember { mutableStateOf(prefs.aiEnabled) }
    var primary by remember { mutableStateOf(prefs.aiProvider) }
    var baseUrl by remember { mutableStateOf(prefs.aiBaseUrl) }
    var newKeys by remember { mutableStateOf(mapOf<AiProviderType, String>()) }
    var removed by remember { mutableStateOf(setOf<AiProviderType>()) }
    var editing by remember { mutableStateOf<AiProviderType?>(if (prefs.aiKeyProviders.isEmpty()) prefs.aiProvider else null) }
    var keyInput by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(prefs.aiConsentGranted) }
    var shareCat by remember { mutableStateOf(prefs.aiShareCategories) }
    var shareBud by remember { mutableStateOf(prefs.aiShareBudgets) }
    var shareDebt by remember { mutableStateOf(prefs.aiShareDebt) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var hydratedFromPrefs by remember { mutableStateOf(prefs != UserPreferences()) }

    // If the sheet opened straight from another tab on frame 1 (before DataStore emitted),
    // sync the toggles/consent/provider once real prefs arrive.
    androidx.compose.runtime.LaunchedEffect(prefs) {
        if (!hydratedFromPrefs && prefs != UserPreferences()) {
            hydratedFromPrefs = true
            enabled = prefs.aiEnabled
            primary = prefs.aiProvider
            baseUrl = prefs.aiBaseUrl
            consent = prefs.aiConsentGranted
            shareCat = prefs.aiShareCategories
            shareBud = prefs.aiShareBudgets
            shareDebt = prefs.aiShareDebt
            if (prefs.aiKeyProviders.isNotEmpty() && editing == prefs.aiProvider &&
                (keyInput.isEmpty() || keyInput == existingKeys[editing])
            ) {
                editing = null
                keyInput = ""
            }
        }
    }
    fun currentKeyFor(p: AiProviderType): String? = when {
        p in removed -> null
        p in newKeys -> newKeys[p]
        else -> existingKeys[p]
    }
    fun hasKey(p: AiProviderType) = p in newKeys || (p in prefs.aiKeyProviders && p !in removed)

    androidx.compose.runtime.LaunchedEffect(existingKeys, editing) {
        val active = editing ?: return@LaunchedEffect
        if (keyInput.isEmpty() && active !in removed) {
            currentKeyFor(active)?.let { keyInput = it }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Private AI", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Your own API keys. Requests go straight from this phone to the provider.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }

            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .toggleable(value = enabled, role = Role.Switch, onValueChange = { enabled = it; errorMsg = null })
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("AI Assistant", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = null)
                }
            }

            // How the model is chosen: nothing to pick or load.
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                    Text(
                        "Always uses the newest model your key can reach. If its quota runs out, it switches to a free model, then to your other keys, in the order below.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Text("API keys", style = MaterialTheme.typography.titleSmall)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AiProviderType.entries.forEachIndexed { i, p ->
                    val saved = hasKey(p)
                    val shape = when {
                        AiProviderType.entries.size == 1 -> MaterialTheme.shapes.large
                        i == 0 -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                        i == AiProviderType.entries.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
                        else -> RoundedCornerShape(6.dp)
                    }
                    Surface(
                        onClick = {
                            if (editing == p) {
                                editing = null
                                keyInput = ""
                            } else {
                                editing = p
                                keyInput = currentKeyFor(p).orEmpty()
                            }
                            keyVisible = false
                            errorMsg = null
                        },
                        shape = shape,
                        color = if (editing == p) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        val savedKey = currentKeyFor(p)
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        when {
                                            !saved -> "No key"
                                            primary == p && !savedKey.isNullOrBlank() -> "Key saved (${maskApiKey(savedKey)}) · asked first"
                                            primary == p -> "Key saved · asked first"
                                            !savedKey.isNullOrBlank() -> "Key saved (${maskApiKey(savedKey)}) · fallback"
                                            else -> "Key saved · fallback"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (saved) IconButton(onClick = { primary = p }) {
                                    Icon(
                                        if (primary == p) Icons.Filled.Star else Icons.Filled.StarBorder,
                                        contentDescription = if (primary == p) "${p.label} is asked first" else "Ask ${p.label} first",
                                        tint = if (primary == p) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(if (editing == p) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
                            }
                            if (editing == p) {
                                if (p == AiProviderType.OPENAI_COMPATIBLE) OutlinedTextField(
                                    value = baseUrl,
                                    onValueChange = { baseUrl = it },
                                    label = { Text("Base URL") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = keyInput,
                                    onValueChange = { keyInput = it; errorMsg = null },
                                    label = { Text(if (saved) "Saved ${p.label} key" else "${p.label} API key") },
                                    visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { keyVisible = !keyVisible }) {
                                            Icon(if (keyVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (keyVisible) "Hide API key" else "Show API key")
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val trimmed = keyInput.trim()
                                    androidx.compose.material3.FilledTonalButton(
                                        enabled = trimmed.isNotBlank() && trimmed != savedKey,
                                        onClick = {
                                            newKeys = newKeys + (p to trimmed)
                                            removed = removed - p
                                            if (!hasKey(primary) || primary !in prefs.aiKeyProviders && primary !in newKeys) primary = p
                                            editing = null
                                            keyInput = ""
                                            keyVisible = false
                                        }
                                    ) { Text(if (saved) "Replace key" else "Add key") }
                                    if (saved) TextButton(onClick = {
                                        newKeys = newKeys - p
                                        removed = removed + p
                                        if (primary == p) primary = AiProviderType.entries.firstOrNull { it != p && hasKey(it) } ?: p
                                        editing = null
                                    }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                }
            }

            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    listOf(
                        Triple("I consent to sending summary totals, and payee names with typical amounts and tags (never raw SMS or full UPI IDs), to these providers", consent) { v: Boolean -> consent = v; errorMsg = null },
                        Triple("Share category totals", shareCat) { v: Boolean -> shareCat = v },
                        Triple("Share budgets & goals", shareBud) { v: Boolean -> shareBud = v },
                        Triple("Share card & loan debt", shareDebt) { v: Boolean -> shareDebt = v }
                    ).forEach { (label, checked, set) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .toggleable(value = checked, role = Role.Checkbox, onValueChange = set)
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            DialogErrorText(errorMsg)

            Button(
                onClick = {
                    val anyKey = AiProviderType.entries.any { hasKey(it) }
                    if (enabled && !consent) { errorMsg = "Please grant consent to enable the AI Assistant."; return@Button }
                    if (enabled && !anyKey) { errorMsg = "Add at least one API key, or turn the assistant off."; return@Button }
                    val first = if (hasKey(primary)) primary else AiProviderType.entries.firstOrNull { hasKey(it) } ?: primary
                    onSave(AiSettingsUpdate(enabled, first, baseUrl.trim(), newKeys, removed, consent, shareCat, shareBud, shareDebt))
                    onDismiss()
                },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) { Text("Save") }

            if (prefs.hasAiKey) TextButton(
                onClick = { onDisconnect(); onDismiss() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Turn off and wipe all keys", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
fun PassphraseDialog(
    title: String,
    warningText: String,
    confirmLabel: String,
    requireConfirmation: Boolean = false,
    minLength: Int = 6,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.CardLarge,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(warningText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it; errorMsg = null },
                    label = { Text("Passphrase (min $minLength chars)") },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (visible) "Hide passphrase" else "Show passphrase"
                            )
                        }
                    },
                    isError = errorMsg != null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (requireConfirmation) {
                    OutlinedTextField(
                        value = confirmPassphrase,
                        onValueChange = { confirmPassphrase = it; errorMsg = null },
                        label = { Text("Confirm passphrase") },
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = errorMsg != null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                DialogErrorText(errorMsg)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (passphrase.length < minLength) {
                        errorMsg = "Passphrase must be at least $minLength characters."
                        return@Button
                    }
                    if (requireConfirmation && passphrase != confirmPassphrase) {
                        errorMsg = "Passphrases do not match."
                        return@Button
                    }
                    onConfirm(passphrase)
                },
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) { Text("Cancel") }
        }
    )
}

@Composable
fun SetPinDialog(
    hasExistingPin: Boolean,
    title: String = "Choose a ${com.example.ui.PIN_LENGTH}-digit PIN",
    subtitle: String = "You'll enter it to open OpenFinance.",
    disableLabel: String = "Turn off app lock",
    onSetPin: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var first by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.CardLarge,
        title = { Text(if (first == null) title else "Confirm your PIN") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    errorMsg ?: if (first == null) subtitle else "Enter the same PIN again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (errorMsg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                com.example.ui.PinBoxes(
                    pin = pin,
                    onPinChange = { pin = it; errorMsg = null },
                    isError = errorMsg != null,
                    resetKey = first,
                    onComplete = { entered ->
                        val chosen = first
                        when {
                            chosen == null -> { first = entered; pin = "" }
                            chosen == entered -> { onSetPin(entered); onDismiss() }
                            else -> { first = null; pin = ""; errorMsg = "PINs didn't match. Start again." }
                        }
                    }
                )
            }
        },
        confirmButton = {
            if (hasExistingPin) {
                TextButton(onClick = { onSetPin(null); onDismiss() }) { Text(disableLabel) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) { Text("Cancel") }
        }
    )
}

/** 4 PIN boxes typed with the system number keyboard (OTP style); focused on open. */
