@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BalanceProvenance
import com.example.data.preferences.AccentPalette
import com.example.data.preferences.DEFAULT_SUPPORTED_APPS
import com.example.data.preferences.ThemeMode
import com.example.domain.engine.AccountBalanceSummary
import com.example.domain.engine.ParsedTransactionResult
import com.example.domain.engine.SmsInsightEngine
import com.example.domain.engine.StatementTextParser
import com.example.platform.email.GmailStatements
import com.example.ui.components.AmountText
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ConnectedChoiceGroup
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.components.ExpressiveSwitch
import com.example.ui.components.HeaderIconButton
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.RoundBackButton
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.FontChoices
import com.example.ui.theme.ListStyle
import com.example.ui.theme.appButtonShapes
import com.example.ui.theme.appIconButtonShapes
import com.example.ui.theme.palettePreviewSwatches
import com.example.ui.theme.predictiveBack
import com.example.ui.theme.rememberHaptics
import com.example.ui.theme.rememberPredictiveBackProgress
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SettingsSection(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
) {
    ACCOUNTS("Accounts & SIM Discovery", "Bank accounts, reconciliation & SMS sync", Icons.Filled.AccountBalance),
    SALARY("Salary & Income", "CTC, fixed/variable split & PF: the base for Health", Icons.Filled.Work),
    STATEMENTS("Gmail Statements", "Automated credit-card PDF parsing & passwords", Icons.Filled.Email),
    APPEARANCE("Appearance & Motion", "Theme, palettes, typography, AMOLED & haptics", Icons.Filled.Palette),
    DETECTION("Detection, CSV & AI Lab", "Notification listener, auto-post, BYOK AI", Icons.Filled.AutoAwesome),
    SECURITY("Security & Backups", "Hide balances, App Lock PIN & .pwbackup vault", Icons.Filled.Security),
    ALERTS("Reminders & Sync", "Alert notifications & local outbox", Icons.Filled.Notifications)
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    openAiConfigImmediately: Boolean = false,
    onConsumedAiShortcut: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val salaryRecordsForOverview by viewModel.salaryRecords.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeSection by remember { mutableStateOf<SettingsSection?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var deleteAccountTarget by remember { mutableStateOf<AccountEntity?>(null) }
    var showAiConfig by remember { mutableStateOf(openAiConfigImmediately) }
    var showBackupExportPassphrase by remember { mutableStateOf(false) }
    var pendingEncryptedPayload by remember { mutableStateOf<String?>(null) }
    var restoreEnvelopeCandidate by remember { mutableStateOf<String?>(null) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showParserBench by remember { mutableStateOf(false) }
    var showStatementIdentity by remember { mutableStateOf(false) }
    var statementPasswordBank by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openAiConfigImmediately) {
        if (openAiConfigImmediately) {
            showAiConfig = true
            activeSection = SettingsSection.DETECTION
            onConsumedAiShortcut()
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val gmailAuthLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) viewModel.onGmailAuthorized()
        else viewModel.showStatusMessage("Gmail not connected.")
    }

    val connectGmail: () -> Unit = {
        Identity.getAuthorizationClient(context)
            .authorize(GmailStatements.authorizationRequest())
            .addOnSuccessListener { r ->
                val pending = r.pendingIntent
                if (r.hasResolution() && pending != null) {
                    gmailAuthLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else viewModel.onGmailAuthorized()
            }
            .addOnFailureListener { viewModel.showStatusMessage("Google sign-in failed: ${it.message}") }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }
                }
                if (text != null) viewModel.importCsvText(text)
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
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out -> out.write(payload.toByteArray()) }
                    }.isSuccess
                }
                viewModel.showStatusMessage(if (ok) "Encrypted vault backup saved." else "Could not write backup.")
            }
        }
    }

    val restoreEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }
                }
                if (raw != null) restoreEnvelopeCandidate = raw
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val json = viewModel.exportJsonBackup()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out -> out.write(json.toByteArray()) }
                    }.isSuccess
                }
                viewModel.showStatusMessage(if (ok) "JSON backup exported." else "Failed to export JSON.")
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val csv = viewModel.exportCsv()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out -> out.write(csv.toByteArray()) }
                    }.isSuccess
                }
                viewModel.showStatusMessage(if (ok) "CSV ledger exported." else "Failed to export CSV.")
            }
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.showStatusMessage(if (granted) "Notification permission granted." else "Notification permission denied.")
    }

    val backProgress = rememberPredictiveBackProgress(enabled = activeSection != null) {
        activeSection = null
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            val isWide = maxWidth >= 840.dp
            if (isWide) {
                val detailSection = activeSection ?: SettingsSection.ACCOUNTS
                Row(modifier = Modifier.fillMaxSize()) {
                    SettingsOverviewPane(
                        salaryRecords = salaryRecordsForOverview,
                        state = state,
                        searchQuery = searchQuery,
                        selectedSection = detailSection,
                        onSearchChange = { searchQuery = it },
                        onSelectSection = { activeSection = it },
                        onOpenDiscovery = { viewModel.syncFromSms() },
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight()
                    )
                    SettingsDetailPane(
                        section = detailSection,
                        state = state,
                        viewModel = viewModel,
                        showBack = false,
                        onBack = {},
                        onOpenDiscovery = { viewModel.syncFromSms() },
                        onDeleteAccount = { deleteAccountTarget = it },
                        onConnectGmail = connectGmail,
                        onOpenStatementIdentity = { showStatementIdentity = true },
                        onEditStatementPassword = { code -> statementPasswordBank = code },
                        onOpenAiConfig = { showAiConfig = true },
                        onOpenParserBench = { showParserBench = true },
                        onImportCsv = { importCsvLauncher.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values")) },
                        onOpenNotificationListener = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                        onRequestNotifPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onOpenSetPin = { showSetPinDialog = true },
                        onExportEncrypted = { showBackupExportPassphrase = true },
                        onRestoreEncrypted = { restoreEncryptedLauncher.launch(arrayOf("*/*")) },
                        onExportCsv = { exportCsvLauncher.launch("openfinance_export.csv") },
                        onExportJson = { exportJsonLauncher.launch("openfinance_full.json") },
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight()
                    )
                }
            } else {
                AnimatedContent(
                    targetState = activeSection,
                    transitionSpec = {
                        ExpressiveMotion.sharedAxisX(forward = targetState != null)
                    },
                    label = "settings_nav_transition"
                ) { section ->
                    if (section == null) {
                        SettingsOverviewPane(
                        salaryRecords = salaryRecordsForOverview,
                            state = state,
                            searchQuery = searchQuery,
                            selectedSection = null,
                            onSearchChange = { searchQuery = it },
                            onSelectSection = {
                                haptic(ExpressiveHaptic.Tap)
                                activeSection = it
                            },
                            onOpenDiscovery = { viewModel.syncFromSms() },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        SettingsDetailPane(
                            section = section,
                            state = state,
                            viewModel = viewModel,
                            showBack = true,
                            onBack = { activeSection = null },
                            onOpenDiscovery = { viewModel.syncFromSms() },
                            onDeleteAccount = { deleteAccountTarget = it },
                            onConnectGmail = connectGmail,
                            onOpenStatementIdentity = { showStatementIdentity = true },
                            onEditStatementPassword = { code -> statementPasswordBank = code },
                            onOpenAiConfig = { showAiConfig = true },
                            onOpenParserBench = { showParserBench = true },
                            onImportCsv = { importCsvLauncher.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values")) },
                            onOpenNotificationListener = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                            onRequestNotifPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onOpenSetPin = { showSetPinDialog = true },
                            onExportEncrypted = { showBackupExportPassphrase = true },
                            onRestoreEncrypted = { restoreEncryptedLauncher.launch(arrayOf("*/*")) },
                            onExportCsv = { exportCsvLauncher.launch("openfinance_export.csv") },
                            onExportJson = { exportJsonLauncher.launch("openfinance_full.json") },
                            modifier = Modifier
                                .fillMaxSize()
                                .predictiveBack(backProgress.value)
                        )
                    }
                }
            }
        }
    }


    deleteAccountTarget?.let { acct ->
        ConfirmDestructiveDialog(
            title = "Remove Account?",
            message = "Archive '${acct.name}'? Existing transactions remain preserved.",
            onConfirm = {
                viewModel.deleteAccount(acct)
                deleteAccountTarget = null
            },
            onDismiss = { deleteAccountTarget = null }
        )
    }

    if (showAiConfig) {
        ByokAiConfigSheet(
            prefs = state.prefs,
            onSave = { enabled, provider, modelName, baseUrl, key, consent, cats, budgets, debt ->
                haptic(ExpressiveHaptic.Confirm)
                viewModel.saveAiConfig(enabled, provider, modelName, baseUrl, key, consent, cats, budgets, debt)
                showAiConfig = false
            },
            onDisconnect = {
                viewModel.disconnectAi()
                showAiConfig = false
            },
            onDismiss = { showAiConfig = false }
        )
    }

    if (showBackupExportPassphrase) {
        PassphraseDialog(
            title = "Encrypt Vault Backup",
            warningText = "Choose a strong passphrase. OpenFinance cannot recover lost passphrases.",
            confirmLabel = "Export Encrypted",
            requireConfirmation = true,
            onConfirm = { passphrase ->
                showBackupExportPassphrase = false
                scope.launch {
                    pendingEncryptedPayload = viewModel.exportEncryptedBackup(passphrase)
                    exportEncryptedLauncher.launch("openfinance_backup.pwbackup")
                }
            },
            onDismiss = { showBackupExportPassphrase = false }
        )
    }

    restoreEnvelopeCandidate?.let { envelope ->
        PassphraseDialog(
            title = "Decrypt Vault Backup",
            warningText = "Enter the passphrase used when creating this .pwbackup file.",
            confirmLabel = "Restore Data",
            requireConfirmation = false,
            onConfirm = { passphrase ->
                viewModel.restoreEncryptedBackup(envelope, passphrase)
                restoreEnvelopeCandidate = null
            },
            onDismiss = { restoreEnvelopeCandidate = null }
        )
    }

    if (showSetPinDialog) {
        SetPinDialog(
            hasExistingPin = state.prefs.hasAppPin,
            onSetPin = { pin ->
                viewModel.setAppPin(pin)
                showSetPinDialog = false
            },
            onDismiss = { showSetPinDialog = false }
        )
    }

    if (showParserBench) {
        ParserTestBenchDialog(
            onPreview = viewModel::previewParseText,
            onQueue = { raw ->
                viewModel.queueTestedDetection(raw)
                showParserBench = false
            },
            onDismiss = { showParserBench = false }
        )
    }

    if (showStatementIdentity) {
        var name by remember { mutableStateOf("") }
        var dob by remember { mutableStateOf("") }
        val dobOk = dob.length == 8
        AlertDialog(
            onDismissRequest = { showStatementIdentity = false },
            shape = ExpressiveShapes.Dialog,
            title = { Text("Statement Unlock Identity", style = MaterialTheme.typography.titleLargeEmphasized) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Stored Keystore-encrypted on this phone to try bank PDF passwords (e.g. NAME4 + DDMM). Never uploaded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name as on card / statement") },
                        singleLine = true,
                        shape = ExpressiveShapes.CardCompact,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("field_statement_name")
                    )
                    OutlinedTextField(
                        value = dob,
                        onValueChange = { v -> dob = v.filter(Char::isDigit).take(8) },
                        label = { Text("Date of birth (DDMMYYYY)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        isError = dob.isNotEmpty() && !dobOk,
                        shape = ExpressiveShapes.CardCompact,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("field_statement_dob")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank() && dobOk,
                    onClick = {
                        viewModel.saveStatementIdentity(name, dob)
                        showStatementIdentity = false
                    },
                    shapes = appButtonShapes()
                ) {
                    Text("Save Details")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showStatementIdentity = false }, shapes = appButtonShapes()) {
                    Text("Cancel")
                }
            }
        )
    }

    statementPasswordBank?.let { code ->
        val parser = StatementTextParser
        val bank = SmsInsightEngine.bankForSender("AD-$code-S") ?: code
        var kind by remember(code) { mutableStateOf("CARD") }
        var identity by remember { mutableStateOf<Pair<String, String>?>(null) }
        var saved by remember(code) { mutableStateOf<Map<String, String>?>(null) }
        LaunchedEffect(code) {
            identity = viewModel.statementIdentity()
            saved = viewModel.statementTemplates()
        }
        val preset = parser.presetTemplates[code]?.let { if (kind == "CARD") it.first else it.second }.orEmpty()
        var tpl by remember(code, kind, saved) { mutableStateOf(saved?.get("${code}_$kind") ?: preset) }
        AlertDialog(
            onDismissRequest = { statementPasswordBank = null },
            shape = ExpressiveShapes.Dialog,
            title = { Text("$bank Password Recipe", style = MaterialTheme.typography.titleLargeEmphasized) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("CARD" to "Credit card", "ACCOUNT" to "Bank account").forEach { (k, label) ->
                            FilterChip(
                                selected = kind == k,
                                onClick = { kind = k },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                    }
                    Text(
                        "Tap tokens in order to match the bank's PDF password pattern:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        parser.templateTokens.forEach { (token, label) ->
                            AssistChip(
                                onClick = { tpl += token },
                                label = { Text(label) },
                                modifier = Modifier.testTag("chip_${label.replace(' ', '_')}")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = tpl,
                        onValueChange = { tpl = it },
                        label = { Text("Password recipe") },
                        singleLine = true,
                        shape = ExpressiveShapes.CardCompact,
                        trailingIcon = {
                            if (tpl.isNotEmpty()) {
                                IconButton(onClick = { tpl = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear recipe")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("field_statement_password")
                    )
                    val id = identity
                    Text(
                        text = when {
                            tpl.isBlank() -> "Empty: tries built-in automatic formats."
                            id == null -> "Save your identity details to preview resolved password."
                            else -> "Preview: ${parser.resolveTemplate(tpl, id.first, id.second, "1234")}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveStatementTemplate(code, kind, tpl)
                        statementPasswordBank = null
                    },
                    shapes = appButtonShapes()
                ) {
                    Text("Save & Unlock")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { statementPasswordBank = null }, shapes = appButtonShapes()) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsOverviewPane(
    state: SettingsUiState,
    searchQuery: String,
    selectedSection: SettingsSection?,
    onSearchChange: (String) -> Unit,
    onSelectSection: (SettingsSection) -> Unit,
    onOpenDiscovery: () -> Unit,
    modifier: Modifier = Modifier,
    salaryRecords: List<com.example.data.local.entity.SalaryRecordEntity> = emptyList()
) {
    val p = state.prefs
    val activeAccounts = remember(state.accountSummaries) { state.accountSummaries.filter { !it.account.isArchived } }
    val filteredSections = remember(searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) SettingsSection.entries
        else SettingsSection.entries.filter {
            it.title.contains(q, ignoreCase = true) || it.subtitle.contains(q, ignoreCase = true)
        }
    }

    Column(modifier = modifier) {
        MediumFlexibleTopAppBar(
            title = { Text("Settings", style = MaterialTheme.typography.headlineMediumEmphasized) },
            subtitle = {
                Text(
                    "LOCAL-FIRST VAULT · ${activeAccounts.size} ACCOUNTS",
                    style = ExpressiveTextStyles.eyebrow,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search settings, Gmail, backups…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }, shapes = appIconButtonShapes()) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    shape = CircleShape,
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (searchQuery.isBlank()) {
                item {
                    Card(
                        shape = ExpressiveShapes.CardLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ExpressiveShapeSeat(
                                    seed = "vault_shield",
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    size = 48.dp
                                ) {
                                    Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(24.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("On-Device Financial Vault", style = MaterialTheme.typography.titleMediumEmphasized)
                                    Text(
                                        "Zero cloud uploads. Encrypted PIN, Keystore AI key & local statement PDF parsing.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onOpenDiscovery,
                                    shapes = appButtonShapes(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("SIM Sync", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                    filteredSections.forEachIndexed { idx, section ->
                        val dynamicSubtitle = when (section) {
                            SettingsSection.ACCOUNTS -> "${activeAccounts.size} active accounts · SIM/SMS discovery"
                            SettingsSection.SALARY -> salaryRecords.firstOrNull()?.let {
                                "In-hand ${com.example.core.util.MoneyFormatter.formatCompactPaise(it.actualInHandPaise, p.hideBalances)}/mo · CTC ${com.example.core.util.MoneyFormatter.formatCompactPaise(it.annualCtcPaise, p.hideBalances)}"
                            } ?: "Add your CTC so Health uses salary, not all credits"
                            SettingsSection.STATEMENTS -> if (p.gmailConnected) {
                                p.gmailStatus.ifBlank { "Gmail connected · ${p.lockedStatementBanks.size} locked PDFs" }
                            } else {
                                "Connect Gmail for e-statements"
                            }
                            SettingsSection.APPEARANCE -> "${p.themeMode.label} · ${if (p.dynamicColorEnabled) "Wallpaper" else p.accentPalette.label}${if (p.amoledBlackEnabled) " · AMOLED" else ""}"
                            SettingsSection.DETECTION -> if (p.aiEnabled && p.hasAiKey) "Listener, parser & ${p.aiProvider.label}" else "SMS listener, CSV import & BYOK AI"
                            SettingsSection.SECURITY -> if (p.appLockEnabled) "PIN Lock active · Vault backup" else "Balance privacy, PIN & .pwbackup"
                            SettingsSection.ALERTS -> "Reminders & sync outbox"
                        }
                        ExpressiveSegmentedItem(
                            index = idx,
                            count = filteredSections.size,
                            selected = if (selectedSection != null) selectedSection == section else null,
                            headline = section.title,
                            supporting = dynamicSubtitle,
                            onClick = { onSelectSection(section) },
                            leading = {
                                ExpressiveShapeSeat(
                                    seed = section.name,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    size = 42.dp
                                ) {
                                    Icon(section.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                                }
                            },
                            trailing = {
                                Icon(Icons.Filled.ChevronRight, contentDescription = null)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDetailPane(
    section: SettingsSection,
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    showBack: Boolean,
    onBack: () -> Unit,
    onOpenDiscovery: () -> Unit,
    onDeleteAccount: (AccountEntity) -> Unit,
    onConnectGmail: () -> Unit,
    onOpenStatementIdentity: () -> Unit,
    onEditStatementPassword: (String) -> Unit,
    onOpenAiConfig: () -> Unit,
    onOpenParserBench: () -> Unit,
    onImportCsv: () -> Unit,
    onOpenNotificationListener: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    onOpenSetPin: () -> Unit,
    onExportEncrypted: () -> Unit,
    onRestoreEncrypted: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = state.prefs
    val context = LocalContext.current
    val isDark = when (p.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    Column(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        MediumFlexibleTopAppBar(
            title = { Text(section.title, style = MaterialTheme.typography.headlineSmallEmphasized) },
            navigationIcon = {
                if (showBack) RoundBackButton(onClick = onBack)
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (section) {
                SettingsSection.ACCOUNTS -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Accounts and balances come only from your bank SMS and e-mailed statements, so they can't drift from what the bank says.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onOpenDiscovery,
                                shapes = appButtonShapes(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("btn_link_bank_sim")
                            ) {
                                Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan bank SMS now", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    val active = state.accountSummaries.filter { !it.account.isArchived }
                    if (active.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.AccountBalance,
                                title = "No linked accounts",
                                subtitle = "Allow SMS access, then scan: accounts appear as soon as your bank sends a balance or transaction SMS.",
                                primaryActionLabel = "Scan bank SMS",
                                onPrimaryAction = onOpenDiscovery,
                                modifier = Modifier.testTag("btn_empty_link_sim")
                            )
                        }
                    } else {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                active.forEachIndexed { idx, summary ->
                                    ExpressiveSegmentedItem(
                                        index = idx,
                                        count = active.size,
                                        headline = summary.account.name,
                                        supporting = "${summary.account.institution.ifBlank { summary.account.type }} · ••${summary.account.lastFourDigits.ifBlank { "—" }} · " +
                                            when (summary.account.balanceProvenance) {
                                                BalanceProvenance.DISCOVERED.name -> "from bank SMS"
                                                BalanceProvenance.RECONCILED.name -> "set earlier, updates on next bank SMS"
                                                else -> summary.account.balanceProvenance.lowercase()
                                            },
                                        trailing = {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                AmountText(
                                                    paise = summary.balancePaise,
                                                    masked = p.hideBalances,
                                                    style = MaterialTheme.typography.titleSmallEmphasized
                                                )
                                                IconButton(onClick = { onDeleteAccount(summary.account) }, shapes = appIconButtonShapes()) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Archive account")
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsSection.SALARY -> {
                    item {
                        val salaries by viewModel.salaryRecords.collectAsStateWithLifecycle()
                        var editing by remember { mutableStateOf<com.example.data.local.entity.SalaryRecordEntity?>(null) }
                        var creating by remember { mutableStateOf(false) }
                        var deleting by remember { mutableStateOf<com.example.data.local.entity.SalaryRecordEntity?>(null) }
                        val latest = salaries.firstOrNull()
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = { creating = true },
                                shapes = appButtonShapes(),
                                modifier = Modifier.fillMaxWidth().testTag("btn_add_salary")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (latest == null) "Add salary record" else "Log new salary (hike / new job)")
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                salaries.forEachIndexed { i, rec ->
                                    ExpressiveSegmentedItem(
                                        index = i,
                                        count = salaries.size,
                                        overline = if (i == 0) "Current" else null,
                                        headline = listOf(rec.employerName, rec.designation).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Salary" },
                                        supporting = "In-hand ${com.example.core.util.MoneyFormatter.formatPaise(rec.actualInHandPaise, masked = p.hideBalances)}/mo · CTC ${com.example.core.util.MoneyFormatter.formatCompactPaise(rec.annualCtcPaise, p.hideBalances)}",
                                        onClick = { editing = rec },
                                        leading = { Icon(Icons.Filled.Work, contentDescription = null) },
                                        trailing = {
                                            IconButton(onClick = { deleting = rec }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete salary record")
                                            }
                                        }
                                    )
                                }
                            }
                        }
                        if (creating) {
                            com.example.ui.screens.planning.CreateSalarySheet(
                                previousCtcPaise = latest?.annualCtcPaise,
                                onSave = { viewModel.saveSalary(it); creating = false },
                                onDismiss = { creating = false }
                            )
                        }
                        editing?.let { rec ->
                            com.example.ui.screens.planning.CreateSalarySheet(
                                previousCtcPaise = salaries.firstOrNull { it.id != rec.id }?.annualCtcPaise,
                                initialRecord = rec,
                                onSave = { viewModel.saveSalary(it); editing = null },
                                onDismiss = { editing = null }
                            )
                        }
                        deleting?.let { rec ->
                            AlertDialog(
                                onDismissRequest = { deleting = null },
                                title = { Text("Delete salary record?") },
                                text = { Text("Health will fall back to other salary records or credited income.") },
                                confirmButton = {
                                    TextButton(onClick = { viewModel.deleteSalary(rec); deleting = null }) { Text("Delete") }
                                },
                                dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
                            )
                        }
                    }
                }

                SettingsSection.STATEMENTS -> {
                    item {
                        Card(
                            shape = ExpressiveShapes.CardLarge,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Gmail E-Statement Reader", style = MaterialTheme.typography.titleMediumEmphasized)
                                Text(
                                    if (p.gmailConnected) p.gmailStatus.ifBlank { "Connected (gmail.readonly)" }
                                    else "Pulls bank & card statement PDFs directly on-device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = if (p.gmailConnected) viewModel::syncEmailStatements else onConnectGmail,
                                        shapes = appButtonShapes(),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("btn_gmail_connect")
                                    ) {
                                        Icon(if (p.gmailConnected) Icons.Filled.Sync else Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (p.gmailConnected) "Sync Now" else "Connect Gmail")
                                    }
                                    if (p.gmailConnected) {
                                        OutlinedButton(onClick = viewModel::disconnectGmail, shapes = appButtonShapes()) {
                                            Text("Disconnect")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                            val bankCodes = (p.statementBanksSeen + p.lockedStatementBanks +
                                p.statementTemplateKeys.map { it.substringBefore('_') }).sorted()
                            val totalRows = 1 + bankCodes.size
                            ExpressiveSegmentedItem(
                                index = 0,
                                count = totalRows,
                                headline = "PDF Unlock Identity",
                                supporting = if (p.hasStatementIdentity) "Name + DOB saved (Keystore encrypted)" else "Add name & DOB to unlock bank PDFs",
                                onClick = onOpenStatementIdentity,
                                leading = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                trailing = { ProvenanceBadge(if (p.hasStatementIdentity) "Saved" else "Add") }
                            )
                            bankCodes.forEachIndexed { i, code ->
                                val bank = SmsInsightEngine.bankForSender("AD-$code-S") ?: code
                                val locked = code in p.lockedStatementBanks
                                ExpressiveSegmentedItem(
                                    index = i + 1,
                                    count = totalRows,
                                    headline = "$bank Statement Recipe",
                                    supporting = if (locked) "Password required for PDFs" else "Configured",
                                    onClick = { onEditStatementPassword(code) },
                                    trailing = {
                                        ProvenanceBadge(
                                            label = if (locked) "Locked" else "Ready",
                                            containerColor = if (locked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = if (locked) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                SettingsSection.APPEARANCE -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(title = "Theme Mode")
                            ExpressiveConnectedButtonGroup(
                                options = ThemeMode.entries.map { ConnectedGroupOption(it, it.label) },
                                selected = p.themeMode,
                                onSelect = viewModel::setThemeMode
                            )
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                            ExpressiveSegmentedItem(
                                index = 0,
                                count = 4,
                                headline = "Dynamic Wallpaper Colors",
                                supporting = "Derives Material You + Nothing OS wallpaper palette",
                                trailing = {
                                    ExpressiveSwitch(checked = p.dynamicColorEnabled, onCheckedChange = viewModel::setDynamicColor)
                                }
                            )
                            ExpressiveSegmentedItem(
                                index = 1,
                                count = 4,
                                headline = "AMOLED Pure Black",
                                supporting = "True #000000 surfaces in dark theme",
                                trailing = {
                                    ExpressiveSwitch(checked = p.amoledBlackEnabled, onCheckedChange = viewModel::setAmoledBlack)
                                }
                            )
                            ExpressiveSegmentedItem(
                                index = 2,
                                count = 4,
                                headline = "Expressive Haptics",
                                supporting = "Tactile ticks & confirmations on controls",
                                trailing = {
                                    ExpressiveSwitch(checked = p.hapticsEnabled, onCheckedChange = viewModel::setHapticsEnabled)
                                }
                            )
                            ExpressiveSegmentedItem(
                                index = 3,
                                count = 4,
                                headline = "Reduce Motion",
                                supporting = "Replaces spring physics & wavy curves with instant transitions",
                                trailing = {
                                    ExpressiveSwitch(checked = p.reduceMotionOverride, onCheckedChange = viewModel::setReduceMotion)
                                }
                            )
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(
                                title = "Curated Palettes",
                                subtitle = if (p.dynamicColorEnabled) "Applies when Dynamic Wallpaper is turned off" else "Active static scheme"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AccentPalette.entries.forEach { palette ->
                                    val selected = p.accentPalette == palette
                                    val (c1, c2, c3) = palettePreviewSwatches(palette, isDark)
                                    Surface(
                                        shape = ExpressiveShapes.CardMedium,
                                        color = if (selected && !p.dynamicColorEnabled) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { viewModel.setAccentPalette(palette) }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Box(Modifier.size(14.dp).clip(CircleShape).background(c1))
                                                Box(Modifier.size(14.dp).clip(CircleShape).background(c2))
                                                Box(Modifier.size(14.dp).clip(CircleShape).background(c3))
                                            }
                                            Text(
                                                text = palette.label.substringBefore(' '),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(title = "Typography")
                            val idx = FontChoices.indexOfFirst { it.first == p.appFontChoice }.coerceAtLeast(0)
                            ConnectedChoiceGroup(
                                options = FontChoices.map { it.second },
                                selectedIndex = idx,
                                onSelect = { i -> viewModel.setAppFontChoice(FontChoices[i].first) }
                            )
                        }
                    }
                }

                SettingsSection.DETECTION -> {
                    item {
                        val listenerConnected = remember(context) {
                            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                            ExpressiveSegmentedItem(
                                index = 0,
                                count = 5,
                                headline = "Notification Listener",
                                supporting = if (listenerConnected) "Connected for UPI & card alerts" else "Tap to grant Android notification access",
                                onClick = onOpenNotificationListener,
                                trailing = { ProvenanceBadge(if (listenerConnected) "Active" else "Enable") }
                            )
                            ExpressiveSegmentedItem(
                                index = 1,
                                count = 5,
                                headline = "Auto-Post High Confidence",
                                supporting = "Skip review queue when bank & amount confidence >= 90%",
                                trailing = {
                                    ExpressiveSwitch(checked = p.autoPostHighConfidence, onCheckedChange = viewModel::setAutoPostHighConfidence)
                                }
                            )
                            ExpressiveSegmentedItem(
                                index = 2,
                                count = 5,
                                headline = "Bank SMS Parser Test Bench",
                                supporting = "Preview how OpenFinance extracts fields & balances",
                                onClick = onOpenParserBench,
                                leading = { Icon(Icons.Filled.Science, contentDescription = null) },
                                trailing = { Icon(Icons.Filled.ChevronRight, contentDescription = null) }
                            )
                            ExpressiveSegmentedItem(
                                index = 3,
                                count = 5,
                                headline = "Import Bank Statement CSV",
                                supporting = "Import CSV rows into Activity > Review",
                                onClick = onImportCsv,
                                leading = { Icon(Icons.Filled.UploadFile, contentDescription = null) },
                                trailing = { Icon(Icons.Filled.ChevronRight, contentDescription = null) }
                            )
                            ExpressiveSegmentedItem(
                                index = 4,
                                count = 5,
                                headline = "Private AI (BYOK)",
                                supporting = if (p.aiEnabled && p.hasAiKey) "${p.aiProvider.label} · ${p.aiModelName}" else "Optional Gemini / OpenAI key stored in Keystore",
                                onClick = onOpenAiConfig,
                                leading = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                                trailing = { Icon(Icons.Filled.ChevronRight, contentDescription = null) }
                            )
                        }
                    }

                    item {
                        SectionHeader(title = "Monitored Payment Apps")
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                            DEFAULT_SUPPORTED_APPS.forEachIndexed { idx, app ->
                                val enabled = app.packageName in p.enabledNotificationPackages
                                ExpressiveSegmentedItem(
                                    index = idx,
                                    count = DEFAULT_SUPPORTED_APPS.size,
                                    headline = app.appName,
                                    supporting = app.packageName,
                                    trailing = {
                                        ExpressiveSwitch(
                                            checked = enabled,
                                            onCheckedChange = { viewModel.toggleNotificationApp(app.packageName, it) }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                SettingsSection.SECURITY -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                            ExpressiveSegmentedItem(
                                index = 0,
                                count = 5,
                                headline = "Hide Balances by Default",
                                supporting = "Mask rupee totals on launch",
                                trailing = {
                                    ExpressiveSwitch(checked = p.hideBalances, onCheckedChange = viewModel::setHideBalances)
                                }
                            )
                            ExpressiveSegmentedItem(
                                index = 1,
                                count = 5,
                                headline = if (p.hasAppPin) "Change / Disable App PIN" else "Set App Lock PIN",
                                supporting = if (p.appLockEnabled) "Vault asks for PIN on open" else "Protect financial vault with a PIN",
                                onClick = onOpenSetPin,
                                leading = { Icon(Icons.Filled.Key, contentDescription = null) },
                                trailing = { ProvenanceBadge(if (p.appLockEnabled) "Locked" else "Off") }
                            )
                            ExpressiveSegmentedItem(
                                index = 2,
                                count = 5,
                                headline = "Export Encrypted Backup (.pwbackup)",
                                supporting = "AES-GCM passphrase-protected vault snapshot",
                                onClick = onExportEncrypted,
                                leading = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                trailing = { Icon(Icons.Filled.ChevronRight, contentDescription = null) }
                            )
                            ExpressiveSegmentedItem(
                                index = 3,
                                count = 5,
                                headline = "Restore Encrypted Backup",
                                supporting = "Decrypt and import a .pwbackup file",
                                onClick = onRestoreEncrypted,
                                trailing = { Icon(Icons.Filled.ChevronRight, contentDescription = null) }
                            )
                            ExpressiveSegmentedItem(
                                index = 4,
                                count = 5,
                                headline = "Plain CSV / JSON Exports",
                                supporting = "Unencrypted ledger CSV or full JSON snapshot",
                                trailing = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(onClick = onExportCsv, shapes = appButtonShapes()) { Text("CSV") }
                                        OutlinedButton(onClick = onExportJson, shapes = appButtonShapes()) { Text("JSON") }
                                    }
                                }
                            )
                        }
                    }
                }

                SettingsSection.ALERTS -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                            ExpressiveSegmentedItem(
                                index = 0,
                                count = 5,
                                headline = "Budget Alerts",
                                supporting = "Warn at 50%, 75%, 90% and 100%",
                                trailing = {
                                    ExpressiveSwitch(checked = p.notifyBudgetAlerts, onCheckedChange = { viewModel.updateNotificationCategory(budget = it) })
                                }
                            )
                            ExpressiveSegmentedItem(
                                index = 1,
                                count = 5,
                                headline = "Loan EMI Reminders",
                                supporting = "Notify before monthly EMI due dates",
                                trailing = {
                                    ExpressiveSwitch(checked = p.notifyEmiReminders, onCheckedChange = { viewModel.updateNotificationCategory(emi = it) })
                                }
                            )
                            ExpressiveSegmentedItem(
                                index = 2,
                                count = 5,
                                headline = "Credit Card Bill Due Dates",
                                supporting = "Remind before card payment deadline",
                                trailing = {
                                    ExpressiveSwitch(checked = p.notifyCardReminders, onCheckedChange = { viewModel.updateNotificationCategory(card = it) })
                                }
                            )
                            ExpressiveSegmentedItem(
                                index = 3,
                                count = 5,
                                headline = "Recurring Bills",
                                supporting = "SIPs, rent & utility reminders",
                                trailing = {
                                    ExpressiveSwitch(checked = p.notifyRecurringReminders, onCheckedChange = { viewModel.updateNotificationCategory(recurring = it) })
                                }
                            )
                            ExpressiveSegmentedItem(
                                index = 4,
                                count = 5,
                                headline = "Notification Permission",
                                supporting = "Android system alert access",
                                onClick = onRequestNotifPermission,
                                trailing = { ProvenanceBadge("Check") }
                            )
                        }
                    }
                }
            }
        }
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
    var result by remember { mutableStateOf<ParsedTransactionResult?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.Dialog,
        title = { Text("Parser Test Bench", style = MaterialTheme.typography.titleLargeEmphasized) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Sample SMS / Alert text") },
                    minLines = 3,
                    shape = ExpressiveShapes.CardCompact,
                    modifier = Modifier.fillMaxWidth()
                )
                result?.let { r ->
                    Surface(
                        shape = ExpressiveShapes.CardCompact,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${r.merchant} (${r.confidencePercent}% confidence)", style = MaterialTheme.typography.titleSmallEmphasized)
                            Text("${r.direction} · ₹${r.amountPaise / 100.0}", style = ExpressiveTextStyles.dataSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { result = onPreview(rawText) },
                    shapes = appButtonShapes()
                ) {
                    Text("Test")
                }
                Button(
                    onClick = { onQueue(rawText) },
                    enabled = rawText.isNotBlank(),
                    shapes = appButtonShapes()
                ) {
                    Text("Queue")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = appButtonShapes()) {
                Text("Close")
            }
        }
    )
}
