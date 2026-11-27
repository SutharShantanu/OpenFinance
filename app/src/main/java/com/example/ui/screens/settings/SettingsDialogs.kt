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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ByokAiConfigSheet(
    prefs: UserPreferences,
    onSave: (Boolean, AiProviderType, String, String, String?, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
    loadModels: suspend (AiProviderType, String, String) -> List<String> = { _, _, _ -> emptyList() }
) {
    var enabled by remember { mutableStateOf(prefs.aiEnabled) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var loadingModels by remember { mutableStateOf(false) }
    val modelScope = androidx.compose.runtime.rememberCoroutineScope()
    var provider by remember { mutableStateOf(prefs.aiProvider) }
    var modelName by remember { mutableStateOf(prefs.aiModelName) }
    var baseUrl by remember { mutableStateOf(prefs.aiBaseUrl) }
    var apiKeyInput by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(prefs.aiConsentGranted) }
    var shareCat by remember { mutableStateOf(prefs.aiShareCategories) }
    var shareBud by remember { mutableStateOf(prefs.aiShareBudgets) }
    var shareDebt by remember { mutableStateOf(prefs.aiShareDebt) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Private AI", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Use your own API key. Requests go straight from this phone to the provider.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = enabled, role = Role.Switch, onValueChange = { enabled = it; errorMsg = null }),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Enable AI Assistant", style = MaterialTheme.typography.titleSmall)
                Switch(checked = enabled, onCheckedChange = null)
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiProviderType.entries.forEach { p ->
                    FilterChip(
                        selected = provider == p,
                        onClick = {
                            provider = p
                            modelName = p.defaultModel
                            baseUrl = p.defaultBaseUrl
                            models = emptyList()
                            errorMsg = null
                        },
                        label = { Text(p.label) }
                    )
                }
            }

            if (provider == AiProviderType.OPENAI_COMPATIBLE) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it; errorMsg = null },
                    label = { Text("Base URL (OpenAI-compatible)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it; errorMsg = null },
                label = { Text(if (prefs.hasAiKey) "Replace API Key (Stored Encrypted)" else "API Key") },
                visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { keyVisible = !keyVisible }) {
                        Icon(
                            if (keyVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (keyVisible) "Hide API key" else "Show API key"
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Model: load the provider's live list with this key and preselect the newest.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !loadingModels && (apiKeyInput.isNotBlank() || prefs.hasAiKey),
                    onClick = {
                        loadingModels = true
                        errorMsg = null
                        modelScope.launch {
                            runCatching { loadModels(provider, baseUrl, apiKeyInput) }
                                .onSuccess { list ->
                                    models = list.take(12)
                                    list.firstOrNull()?.let { modelName = it }
                                    if (list.isEmpty()) errorMsg = "No chat models returned for this key."
                                }
                                .onFailure { errorMsg = it.message ?: "Couldn't load models" }
                            loadingModels = false
                        }
                    }
                ) { Text(if (loadingModels) "Loading…" else "Load models") }
                Text(
                    "Model: $modelName",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
            if (models.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    models.forEachIndexed { idx, m ->
                        FilterChip(
                            selected = modelName == m,
                            onClick = { modelName = m },
                            label = { Text(if (idx == 0) "$m · newest" else m) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = consent, role = Role.Checkbox, onValueChange = { consent = it; errorMsg = null }),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = consent, onCheckedChange = null)
                Text(
                    "I consent to sending selected summary totals (never raw SMS/notifications) to this provider.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
            }

            Text("Data Scope", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = shareCat, role = Role.Checkbox, onValueChange = { shareCat = it }),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = shareCat, onCheckedChange = null)
                Text("Category Totals", style = MaterialTheme.typography.bodySmall)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = shareBud, role = Role.Checkbox, onValueChange = { shareBud = it }),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = shareBud, onCheckedChange = null)
                Text("Budgets & Goals", style = MaterialTheme.typography.bodySmall)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = shareDebt, role = Role.Checkbox, onValueChange = { shareDebt = it }),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = shareDebt, onCheckedChange = null)
                Text("Card & Loan Debt Summary", style = MaterialTheme.typography.bodySmall)
            }

            DialogErrorText(errorMsg)

            if (prefs.hasAiKey) {
                OutlinedButton(
                    onClick = { onDisconnect(); onDismiss() },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Disconnect & Wipe Stored Key")
                }
            }

            Button(
                onClick = {
                    if (enabled) {
                        if (!consent) {
                            errorMsg = "Please grant consent to enable the AI Assistant."
                            return@Button
                        }
                        if (modelName.isBlank() || baseUrl.isBlank()) {
                            errorMsg = "Model ID and Base URL are required."
                            return@Button
                        }
                        if (!prefs.hasAiKey && apiKeyInput.isBlank()) {
                            errorMsg = "Enter an API key or disable the AI Assistant."
                            return@Button
                        }
                    }
                    onSave(
                        enabled, provider, modelName.trim(), baseUrl.trim(),
                        apiKeyInput.trim().takeIf { it.isNotBlank() },
                        consent, shareCat, shareBud, shareDebt
                    )
                    onDismiss()
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) { Text("Save AI Settings") }
        }
    }
}

@Composable
fun PassphraseDialog(
    title: String,
    warningText: String,
    confirmLabel: String,
    requireConfirmation: Boolean = false,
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
                    label = { Text("Passphrase (min 6 chars)") },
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
                        label = { Text("Confirm Passphrase") },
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
                    if (passphrase.length < 6) {
                        errorMsg = "Passphrase must be at least 6 characters."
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
    onSetPin: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var first by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.CardLarge,
        title = { Text(if (first == null) "Choose a ${com.example.ui.PIN_LENGTH}-digit PIN" else "Confirm your PIN") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    errorMsg ?: if (first == null) "You'll enter it to open OpenFinance." else "Enter the same PIN again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (errorMsg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                PinBoxes(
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
                TextButton(onClick = { onSetPin(null); onDismiss() }) { Text("Turn off app lock") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) { Text("Cancel") }
        }
    )
}

/** 4 PIN boxes typed with the system number keyboard (OTP style); focused on open. */
@Composable
private fun PinBoxes(
    pin: String,
    onPinChange: (String) -> Unit,
    onComplete: (String) -> Unit,
    isError: Boolean,
    resetKey: Any?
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
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true,
        modifier = Modifier.focusRequester(focus).testTag("set_pin_input"),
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
