package com.example.ui.screens.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.preferences.AccentPalette
import com.example.data.preferences.DEFAULT_SUPPORTED_APPS
import com.example.data.preferences.ThemeMode
import com.example.domain.engine.AccountBalanceSummary
import com.example.domain.engine.ParsedTransactionResult
import com.example.platform.detection.PaisaWiseNotificationListener
import com.example.ui.components.AmountText
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ExpressiveShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    openAiConfigImmediately: Boolean = false,
    onConsumedAiShortcut: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    var showAccountEditor by remember { mutableStateOf<AccountEntity?>(null) }
    var showNewAccount by remember { mutableStateOf(false) }
    var reconcileTarget by remember { mutableStateOf<AccountBalanceSummary?>(null) }
    var deleteAccountTarget by remember { mutableStateOf<AccountEntity?>(null) }
    var showAiDialog by remember(openAiConfigImmediately) { mutableStateOf(openAiConfigImmediately) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showParserBench by remember { mutableStateOf(false) }
    var showBackupExportPassphrase by remember { mutableStateOf(false) }
    var pendingRestoreText by remember { mutableStateOf<String?>(null) }
    var pendingEncryptedPayload by remember { mutableStateOf<String?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            viewModel.showStatusMessage(
                if (granted) "Notification permission granted."
                else "Notification permission denied."
            )
        }
    )

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }.orEmpty()
                    }
                }
                res.onSuccess { content ->
                    viewModel.importCsvText(content)
                }.onFailure {
                    viewModel.showStatusMessage("Unable to read selected CSV file.")
                }
            }
        }
    }

    val exportEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val payload = pendingEncryptedPayload
        pendingEncryptedPayload = null
        if (uri != null && payload != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(payload.toByteArray(Charsets.UTF_8))
                        } ?: error("Output stream unavailable")
                    }
                }
                viewModel.showStatusMessage(
                    if (res.isSuccess) "Encrypted backup saved." else "Failed to write encrypted backup file."
                )
            }
        }
    }

    val restoreEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }.orEmpty()
                    }
                }
                res.onSuccess { content ->
                    if (content.isNotBlank()) pendingRestoreText = content
                    else viewModel.showStatusMessage("Selected backup file is empty.")
                }.onFailure {
                    viewModel.showStatusMessage("Unable to open backup file.")
                }
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = viewModel.exportJsonBackup()
                        context.contentResolver.openOutputStream(it)?.use { s ->
                            s.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("Output stream unavailable")
                    }
                }
                viewModel.showStatusMessage(
                    if (res.isSuccess) "JSON backup exported." else "Failed to export JSON backup."
                )
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val csv = viewModel.exportCsv()
                        context.contentResolver.openOutputStream(it)?.use { s ->
                            s.write(csv.toByteArray(Charsets.UTF_8))
                        } ?: error("Output stream unavailable")
                    }
                }
                viewModel.showStatusMessage(
                    if (res.isSuccess) "CSV ledger exported." else "Failed to export CSV."
                )
            }
        }
    }

    val listenerConnected = remember(state.prefs.enabledNotificationPackages) {
        PaisaWiseNotificationListener.isNotificationAccessEnabled(context)
    }

    Scaffold(
        modifier = modifier.testTag("settings_screen"),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Accounts Management
            item {
                SectionHeader(
                    title = "Accounts & Wallets",
                    actionLabel = "+ Add",
                    onActionClick = { showNewAccount = true }
                )
                Spacer(Modifier.height(6.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.accountSummaries.isEmpty()) {
                            Text("No accounts configured yet.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            state.accountSummaries.forEachIndexed { idx, summary ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showAccountEditor = summary.account }
                                        .padding(vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                summary.account.name + if (summary.account.isArchived) " (Archived)" else "",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                "${summary.account.institution.ifBlank { summary.account.type }} • ${summary.account.balanceProvenance}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        AmountText(paise = summary.balancePaise, masked = state.prefs.hideBalances)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = { showAccountEditor = summary.account },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) { Text("Edit") }
                                        TextButton(
                                            onClick = { reconcileTarget = summary },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) { Text("Reconcile") }
                                        IconButton(
                                            onClick = { deleteAccountTarget = summary.account },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete account ${summary.account.name}")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Transaction Detection (Play-Safe)
            item {
                SectionHeader(title = "Automated Detection (Play-Safe)")
                Spacer(Modifier.height(6.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Notification Listener", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (listenerConnected) "Connected • Strictly filters selected payment apps"
                                    else "Disabled • Tap to grant notification access",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                },
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(if (listenerConnected) "Manage" else "Enable")
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .toggleable(
                                    value = state.prefs.autoPostHighConfidence,
                                    role = Role.Switch,
                                    onValueChange = viewModel::setAutoPostHighConfidence
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-post >= 90% confidence", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Unchecked detections still enter Review Queue.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.prefs.autoPostHighConfidence,
                                onCheckedChange = null
                            )
                        }

                        Text("Supported Apps Allowlist", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DEFAULT_SUPPORTED_APPS.forEach { app ->
                                val enabled = app.packageName in state.prefs.enabledNotificationPackages
                                FilterChip(
                                    selected = enabled,
                                    onClick = { viewModel.toggleNotificationApp(app.packageName, !enabled) },
                                    label = { Text(app.appName) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { importCsvLauncher.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values")) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) { Text("Import CSV") }
                            OutlinedButton(
                                onClick = { showParserBench = true },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) { Text("Parser Bench") }
                        }
                    }
                }
            }

            // Notifications
            item {
                SectionHeader(title = "Notifications & Reminders")
                Spacer(Modifier.height(6.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            OutlinedButton(
                                onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Notifications, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Grant Notification Permission")
                            }
                        }
                        ToggleRow("Budget Threshold Alerts", state.prefs.notifyBudgetAlerts) {
                            viewModel.updateNotificationCategory(budget = it)
                        }
                        ToggleRow("EMI Due Reminders", state.prefs.notifyEmiReminders) {
                            viewModel.updateNotificationCategory(emi = it)
                        }
                        ToggleRow("Credit Card Due Reminders", state.prefs.notifyCardReminders) {
                            viewModel.updateNotificationCategory(card = it)
                        }
                        ToggleRow("Recurring Bill Reminders", state.prefs.notifyRecurringReminders) {
                            viewModel.updateNotificationCategory(recurring = it)
                        }
                        ToggleRow("Goal Milestone Reminders", state.prefs.notifyGoalMilestones) {
                            viewModel.updateNotificationCategory(goal = it)
                        }
                        ToggleRow("Salary Credit Reminders", state.prefs.notifySalaryReminders) {
                            viewModel.updateNotificationCategory(salary = it)
                        }
                    }
                }
            }

            // Appearance
            item {
                SectionHeader(title = "Appearance & Theme")
                Spacer(Modifier.height(6.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ExpressiveConnectedButtonGroup(
                            options = ThemeMode.entries.map { ConnectedGroupOption(it, it.label) },
                            selected = state.prefs.themeMode,
                            onSelect = viewModel::setThemeMode
                        )
                        ToggleRow("Dynamic Wallpaper Color (Android 12+)", state.prefs.dynamicColorEnabled) {
                            viewModel.setDynamicColor(it)
                        }
                        if (!state.prefs.dynamicColorEnabled) {
                            Text("Custom Accent Palette", style = MaterialTheme.typography.labelLarge)
                            ExpressiveConnectedButtonGroup(
                                options = AccentPalette.entries.map { ConnectedGroupOption(it, it.label) },
                                selected = state.prefs.accentPalette,
                                onSelect = viewModel::setAccentPalette,
                                scrollable = true
                            )
                        }
                    }
                }
            }

            // AI, Backup, Sync, Security & Demo Data
            item {
                SectionHeader(title = "AI, Backup & Privacy")
                Spacer(Modifier.height(6.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showAiDialog = true },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Optional BYOK AI Config (${if (state.prefs.aiEnabled) "Enabled" else "Off"})")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showBackupExportPassphrase = true },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Encrypted Backup")
                            }
                            OutlinedButton(
                                onClick = { restoreEncryptedLauncher.launch(arrayOf("*/*")) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) { Text("Restore Backup") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { exportCsvLauncher.launch("openfinance_ledger.csv") },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Export CSV")
                            }
                            OutlinedButton(
                                onClick = { exportJsonLauncher.launch("openfinance_full.json") },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Export JSON")
                            }
                        }
                        ToggleRow("Hide Financial Balances", state.prefs.hideBalances) {
                            viewModel.setHideBalances(it)
                        }
                        OutlinedButton(
                            onClick = { showPinDialog = true },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (state.prefs.appLockEnabled) "Manage App Lock PIN (Active)" else "Enable App Lock PIN")
                        }
                        ToggleRow("Record Local Sync Outbox", state.prefs.syncOutboxEnabled) {
                            viewModel.setSyncOutboxEnabled(it)
                        }
                        if (state.syncOutbox.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Outbox Queue: ${state.syncOutbox.size} entries", style = MaterialTheme.typography.bodySmall)
                                TextButton(
                                    onClick = viewModel::markOutboxSynced,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) { Text("Flush Outbox") }
                            }
                        }
                        Button(
                            onClick = { viewModel.toggleDemoData(state.prefs.demoDataLoaded) },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("settings_demo_toggle")
                        ) {
                            Text(if (state.prefs.demoDataLoaded) "Clear Demo Data" else "Load Realistic INR Demo Data")
                        }
                    }
                }
            }

            // About
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("About OpenFinance", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Version 1.0 • Privacy-first, offline-first personal finance ledger built with Kotlin, Jetpack Compose, Material 3 Expressive, Room, and integer-paise accounting. No mandatory cloud or AI subscriptions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(60.dp)) }
        }
    }

    if (showNewAccount || showAccountEditor != null) {
        AccountEditorDialog(
            initial = showAccountEditor,
            onSave = {
                viewModel.saveAccount(it)
                showNewAccount = false
                showAccountEditor = null
            },
            onDismiss = {
                showNewAccount = false
                showAccountEditor = null
            }
        )
    }

    reconcileTarget?.let { target ->
        ReconcileBalanceDialog(
            accountName = target.account.name,
            currentBalancePaise = target.balancePaise,
            onConfirm = { newBal ->
                viewModel.reconcileAccountBalance(target, newBal)
                reconcileTarget = null
            },
            onDismiss = { reconcileTarget = null }
        )
    }

    deleteAccountTarget?.let { acct ->
        ConfirmDestructiveDialog(
            title = "Remove Account?",
            message = "Soft-delete ${acct.name}? Existing transactions remain in history.",
            onConfirm = {
                viewModel.deleteAccount(acct)
                deleteAccountTarget = null
            },
            onDismiss = { deleteAccountTarget = null }
        )
    }

    if (showAiDialog) {
        ByokAiConfigSheet(
            prefs = state.prefs,
            onSave = viewModel::saveAiConfig,
            onDisconnect = viewModel::disconnectAi,
            onDismiss = {
                showAiDialog = false
                onConsumedAiShortcut()
            }
        )
    }

    if (showPinDialog) {
        SetPinDialog(
            hasExistingPin = state.prefs.hasAppPin,
            onSetPin = viewModel::setAppPin,
            onDismiss = { showPinDialog = false }
        )
    }

    if (showBackupExportPassphrase) {
        PassphraseDialog(
            title = "Encrypt Backup (.pwbackup)",
            warningText = "Your backup is encrypted with AES-256-GCM. Losing this passphrase means permanent inability to decrypt this backup file.",
            confirmLabel = "Encrypt & Save",
            requireConfirmation = true,
            onConfirm = { passphrase ->
                showBackupExportPassphrase = false
                scope.launch {
                    val payload = withContext(Dispatchers.Default) {
                        viewModel.exportEncryptedBackup(passphrase)
                    }
                    pendingEncryptedPayload = payload
                    exportEncryptedLauncher.launch("openfinance_backup.pwbackup")
                }
            },
            onDismiss = { showBackupExportPassphrase = false }
        )
    }

    pendingRestoreText?.let { cipherText ->
        PassphraseDialog(
            title = "Decrypt & Restore Backup",
            warningText = "Enter the passphrase used when creating this backup. Current local financial data will be replaced.",
            confirmLabel = "Restore",
            requireConfirmation = false,
            onConfirm = { passphrase ->
                viewModel.restoreEncryptedBackup(cipherText, passphrase)
                pendingRestoreText = null
            },
            onDismiss = { pendingRestoreText = null }
        )
    }

    if (showParserBench) {
        ParserTestBenchDialog(
            onPreview = viewModel::previewParseText,
            onQueue = { sample ->
                viewModel.queueTestedDetection(sample)
                showParserBench = false
            },
            onDismiss = { showParserBench = false }
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ParserTestBenchDialog(
    onPreview: (String) -> ParsedTransactionResult?,
    onQueue: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var rawText by remember {
        mutableStateOf("INR 649.00 debited from A/c XX4821 via UPI to Zomato. Avl Bal: INR 42,310.50")
    }
    var hasTested by remember { mutableStateOf(false) }
    var previewResult by remember { mutableStateOf<ParsedTransactionResult?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.CardLarge,
        title = { Text("Parser Test Bench") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Test Indian bank/UPI alert extraction, OTP filtering, and confidence scoring locally.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it; hasTested = false },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                if (hasTested) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = ExpressiveShapes.CardCompact
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            val r = previewResult
                            if (r == null) {
                                Text(
                                    "Ignored: OTP, promotional message, or missing INR amount.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            } else {
                                Text(
                                    "${r.merchant} • ${MoneyFormatter.formatPaise(r.amountPaise)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    "${r.direction.name} • Confidence ${r.confidencePercent}% • Hint: ${r.accountHint.ifBlank { "None" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hasTested && previewResult != null) {
                    TextButton(
                        onClick = { onQueue(rawText) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) { Text("Queue") }
                }
                Button(
                    onClick = {
                        previewResult = onPreview(rawText)
                        hasTested = true
                    },
                    enabled = rawText.isNotBlank(),
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Preview Parse") }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) { Text("Close") }
        }
    )
}
