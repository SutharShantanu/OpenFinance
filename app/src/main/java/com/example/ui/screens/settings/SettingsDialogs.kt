package com.example.ui.screens.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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

@Composable
fun AccountEditorDialog(
    initial: AccountEntity?,
    onSave: (AccountEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var institution by remember { mutableStateOf(initial?.institution.orEmpty()) }
    var last4 by remember { mutableStateOf(initial?.lastFourDigits.orEmpty()) }
    var openingText by remember {
        mutableStateOf(initial?.let { MoneyFormatter.paiseToEditableString(it.openingBalancePaise) } ?: "0")
    }
    var type by remember {
        mutableStateOf(initial?.let { runCatching { AccountType.valueOf(it.type) }.getOrNull() } ?: AccountType.SAVINGS)
    }
    var archived by remember { mutableStateOf(initial?.isArchived ?: false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.CardLarge,
        title = { Text(if (initial == null) "Add Account" else "Edit Account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Account Name") },
                    isError = errorMsg != null && name.isBlank(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = institution,
                    onValueChange = { institution = it },
                    label = { Text("Bank / Wallet") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = last4,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) { last4 = it; errorMsg = null } },
                    label = { Text("Last 4 Digits (Optional)") },
                    isError = errorMsg != null && last4.isNotEmpty() && last4.length != 4,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = openingText,
                    onValueChange = { openingText = it; errorMsg = null },
                    label = { Text("Opening Balance (INR)") },
                    prefix = { Text("₹ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AccountType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                if (initial != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(
                                value = archived,
                                role = Role.Switch,
                                onValueChange = { archived = it }
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Archive Account", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Hide from active selectors while keeping historical records.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = archived, onCheckedChange = null)
                    }
                }
                DialogErrorText(errorMsg)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = "Enter an account name."
                        return@Button
                    }
                    if (last4.isNotEmpty() && last4.length != 4) {
                        errorMsg = "Last 4 digits must be empty or 4 digits."
                        return@Button
                    }
                    val paise = MoneyFormatter.parseRupeesToPaise(openingText)
                    if (paise == null) {
                        errorMsg = "Enter a valid numeric opening balance."
                        return@Button
                    }
                    val entity = (initial ?: AccountEntity(name = name.trim())).copy(
                        name = name.trim(),
                        type = type.name,
                        institution = institution.trim(),
                        lastFourDigits = last4,
                        openingBalancePaise = paise,
                        isArchived = archived,
                        balanceProvenance = initial?.balanceProvenance ?: BalanceProvenance.CALCULATED.name
                    )
                    onSave(entity)
                },
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Save") }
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
fun ReconcileBalanceDialog(
    accountName: String,
    currentBalancePaise: Long,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var actualText by remember { mutableStateOf(MoneyFormatter.paiseToEditableString(currentBalancePaise)) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.CardLarge,
        title = { Text("Reconcile: $accountName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Adjusts the reconciliation offset so the calculated balance matches your bank statement.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = actualText,
                    onValueChange = { actualText = it; errorMsg = null },
                    label = { Text("Actual Statement Balance (INR)") },
                    prefix = { Text("₹ ") },
                    isError = errorMsg != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                DialogErrorText(errorMsg)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paise = MoneyFormatter.parseRupeesToPaise(actualText)
                    if (paise == null) {
                        errorMsg = "Enter a valid statement balance in INR."
                        return@Button
                    }
                    onConfirm(paise)
                },
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Reconcile") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ByokAiConfigSheet(
    prefs: UserPreferences,
    onSave: (Boolean, AiProviderType, String, String, String?, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember { mutableStateOf(prefs.aiEnabled) }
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
                Text("BYOK AI Configuration", style = MaterialTheme.typography.titleLarge)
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
                            errorMsg = null
                        },
                        label = { Text(p.label) }
                    )
                }
            }

            OutlinedTextField(
                value = modelName,
                onValueChange = { modelName = it; errorMsg = null },
                label = { Text("Model ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it; errorMsg = null },
                label = { Text("Base URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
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
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinVisible by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.CardLarge,
        title = { Text("App Lock PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin = it; errorMsg = null } },
                    label = { Text("4-6 Digit PIN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = if (pinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { pinVisible = !pinVisible }) {
                            Icon(
                                if (pinVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (pinVisible) "Hide PIN" else "Show PIN"
                            )
                        }
                    },
                    isError = errorMsg != null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { confirmPin = it; errorMsg = null } },
                    label = { Text("Confirm PIN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = if (pinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    isError = errorMsg != null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                DialogErrorText(errorMsg)
                if (hasExistingPin) {
                    OutlinedButton(
                        onClick = { onSetPin(null); onDismiss() },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Disable App Lock")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (pin.length !in 4..6) {
                        errorMsg = "PIN must be 4 to 6 digits."
                        return@Button
                    }
                    if (pin != confirmPin) {
                        errorMsg = "PINs do not match."
                        return@Button
                    }
                    onSetPin(pin)
                    onDismiss()
                },
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Save PIN") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) { Text("Cancel") }
        }
    )
}
