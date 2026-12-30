@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.settings

import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.AccountBalanceWallet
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.asImageBitmap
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
import com.example.ui.components.MoreActionsButton
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ExpressiveLoadingIndicator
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
    ACCOUNTS("Accounts & Cards", "Bank accounts and credit cards found from SMS", Icons.Filled.AccountBalance),
    SALARY("Salary & Income", "CTC, fixed/variable split & PF: the base for Health", Icons.Filled.Work),
    INSURANCE("Insurance Vault", "Health, life & motor policies with renewal alerts", Icons.Filled.Shield),
    STATEMENTS("Gmail Statements", "Automated credit-card PDF parsing & passwords", Icons.Filled.Email),
    APPEARANCE("Appearance & Motion", "Theme, palettes, typography, AMOLED & haptics", Icons.Filled.Palette),
    DETECTION("AI Assistant", "Optional private AI with your own key", Icons.Filled.AutoAwesome),
    CONNECTED_APPS("Connected apps (MCP)", "Splitup, MCP apps & local read-only server", Icons.Filled.Link),
    IMPORT_EXPORT("Import & Export", "CSV import, CSV / JSON export", Icons.Filled.ImportExport),
    SECURITY("Security & Backups", "App lock, fingerprint & Google Drive backup", Icons.Filled.Security),
    ALERTS("Reminders", "Bill, EMI, budget and goal alerts", Icons.Filled.Notifications),
    BACKGROUND("Automatic sync", "Daily tasks, their times and last results", Icons.Filled.Schedule),
    PERMISSIONS("Permissions", "SMS, notifications & Gmail access", Icons.Filled.Lock),
    ABOUT("About", "Version, privacy & where your data lives", Icons.Filled.Info)
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    openAiConfigImmediately: Boolean = false,
    onConsumedAiShortcut: () -> Unit = {},
    openSalaryImmediately: Boolean = false,
    onConsumedSalaryShortcut: () -> Unit = {},
    onSalarySectionVisibleChange: (Boolean) -> Unit = {},
    onOpenOnboarding: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val salaryRecordsForOverview by viewModel.salaryRecords.collectAsStateWithLifecycle()
    var accountsTab by remember { mutableStateOf(0) }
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
    var showOfbakExportPassphrase by remember { mutableStateOf(false) }
    var pendingOfbakBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingOfbakRestoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingOfbakRestorePassphrase by remember { mutableStateOf<String?>(null) }
    var pendingOfbakPreview by remember { mutableStateOf<com.example.data.repository.BackupRestorePreview?>(null) }
    var ofbakUnlockError by remember { mutableStateOf<String?>(null) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showSetDecoyPinDialog by remember { mutableStateOf(false) }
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

    LaunchedEffect(openSalaryImmediately) {
        if (openSalaryImmediately) {
            activeSection = SettingsSection.SALARY
            onConsumedSalaryShortcut()
        }
    }

    LaunchedEffect(activeSection) {
        onSalarySectionVisibleChange(activeSection == SettingsSection.SALARY)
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

    val googleAuthLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            val token = runCatching {
                com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(res.data).accessToken
            }.getOrNull()
            viewModel.onGoogleAuthorized(token)
        } else viewModel.showStatusMessage("Google sign-in cancelled.")
    }
    val googleSignIn: () -> Unit = {
        com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(context)
            .authorize(com.example.platform.auth.GoogleAccount.authorizationRequest())
            .addOnSuccessListener { r ->
                val pending = r.pendingIntent
                if (r.hasResolution() && pending != null) {
                    googleAuthLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(pending.intentSender).build())
                } else viewModel.onGoogleAuthorized(r.accessToken)
            }
            .addOnFailureListener { viewModel.showStatusMessage("Google sign-in failed: ${it.message}") }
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

    val exportOfbakLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val archiveBytes = pendingOfbakBytes
        pendingOfbakBytes = null
        if (uri != null && archiveBytes != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out -> out.write(archiveBytes) }
                    }.isSuccess
                }
                viewModel.showStatusMessage(
                    if (ok) "Encrypted .ofbak archive saved." else "Could not write .ofbak archive."
                )
            }
        }
    }

    val restoreEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val rawBytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(it)?.use { input -> input.readBytes() }
                }
                if (rawBytes != null) {
                    if (com.example.core.security.OfbakArchiveManager.isOfbakArchive(rawBytes)) {
                        pendingOfbakRestoreBytes = rawBytes
                        ofbakUnlockError = null
                    } else {
                        restoreEnvelopeCandidate = String(rawBytes, Charsets.UTF_8)
                    }
                }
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
                        onGoogleSignIn = googleSignIn,
                        onGoogleSignOut = viewModel::signOutGoogle,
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
                        accountsTab = accountsTab,
                        onAccountsTabChange = { accountsTab = it },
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
                        onOpenSetDecoyPin = { showSetDecoyPinDialog = true },
                        onExportEncrypted = { showBackupExportPassphrase = true },
                        onExportOfbak = { showOfbakExportPassphrase = true },
                        onRestoreEncrypted = { restoreEncryptedLauncher.launch(arrayOf("*/*")) },
                        onExportCsv = { exportCsvLauncher.launch("openfinance_export.csv") },
                        onExportJson = { exportJsonLauncher.launch("openfinance_full.json") },
                        onOpenOnboarding = onOpenOnboarding,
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
                        onGoogleSignIn = googleSignIn,
                        onGoogleSignOut = viewModel::signOutGoogle,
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
                        accountsTab = accountsTab,
                        onAccountsTabChange = { accountsTab = it },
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
                            onOpenSetDecoyPin = { showSetDecoyPinDialog = true },
                            onExportEncrypted = { showBackupExportPassphrase = true },
                            onExportOfbak = { showOfbakExportPassphrase = true },
                            onRestoreEncrypted = { restoreEncryptedLauncher.launch(arrayOf("*/*")) },
                            onExportCsv = { exportCsvLauncher.launch("openfinance_export.csv") },
                            onExportJson = { exportJsonLauncher.launch("openfinance_full.json") },
                            onOpenOnboarding = onOpenOnboarding,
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
            title = if (acct.isArchived) "Reactivate account?" else "Archive account?",
            message = if (acct.isArchived) {
                "Reactivate '${acct.name}' so it is included in active balances again?"
            } else {
                "Archive '${acct.name}'? Existing transaction history remains preserved and can be reactivated anytime."
            },
            onConfirm = {
                if (acct.isArchived) viewModel.reactivateAccount(acct) else viewModel.archiveAccount(acct)
                deleteAccountTarget = null
            },
            onDismiss = { deleteAccountTarget = null }
        )
    }

    if (showAiConfig) {
        var existingAiKeys by remember { mutableStateOf<Map<com.example.data.preferences.AiProviderType, String>>(emptyMap()) }
        LaunchedEffect(showAiConfig) {
            existingAiKeys = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { viewModel.getAiKeys() }.getOrDefault(emptyMap())
            }
        }
        ByokAiConfigSheet(
            prefs = state.prefs,
            existingKeys = existingAiKeys,
            onSave = { update ->
                haptic(ExpressiveHaptic.Confirm)
                viewModel.saveAiConfig(update)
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
            title = "Encrypt vault backup",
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

    if (showOfbakExportPassphrase) {
        PassphraseDialog(
            title = "Export encrypted archive (.ofbak)",
            warningText = "Uses PBKDF2-HMAC-SHA256 (600,000 iterations) + AES-256-GCM with an authenticated header. OpenFinance cannot recover lost passwords.",
            confirmLabel = "Create .ofbak",
            requireConfirmation = true,
            minLength = com.example.core.security.OfbakArchiveManager.MIN_PASSWORD_LENGTH,
            onConfirm = { passphrase ->
                showOfbakExportPassphrase = false
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) { viewModel.exportOfbakArchive(passphrase) }
                    }.onSuccess { bytes ->
                        pendingOfbakBytes = bytes
                        exportOfbakLauncher.launch("openfinance_backup.ofbak")
                    }.onFailure { err ->
                        viewModel.showStatusMessage(err.message ?: "Could not create .ofbak archive.")
                    }
                }
            },
            onDismiss = { showOfbakExportPassphrase = false }
        )
    }

    pendingOfbakRestoreBytes?.let { archiveBytes ->
        if (pendingOfbakPreview == null) {
            PassphraseDialog(
                title = "Unlock .ofbak archive",
                warningText = ofbakUnlockError
                    ?: "Enter the password used when creating this .ofbak backup. Your local data will not change until you confirm the preview.",
                confirmLabel = "Verify & Preview",
                requireConfirmation = false,
                onConfirm = { passphrase ->
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            viewModel.previewOfbakRestore(archiveBytes, passphrase)
                        }
                        result.onSuccess { preview ->
                            pendingOfbakRestorePassphrase = passphrase
                            pendingOfbakPreview = preview
                            ofbakUnlockError = null
                        }.onFailure { err ->
                            ofbakUnlockError = err.message ?: "Incorrect password or damaged .ofbak archive."
                            viewModel.showStatusMessage(ofbakUnlockError!!)
                        }
                    }
                },
                onDismiss = {
                    pendingOfbakRestoreBytes = null
                    pendingOfbakRestorePassphrase = null
                    ofbakUnlockError = null
                }
            )
        }
    }

    val activeOfbakPreview = pendingOfbakPreview
    val activeOfbakBytes = pendingOfbakRestoreBytes
    val activeOfbakPass = pendingOfbakRestorePassphrase
    if (activeOfbakPreview != null && activeOfbakBytes != null && activeOfbakPass != null) {
        OfbakRestorePreviewDialog(
            preview = activeOfbakPreview,
            onConfirmRestore = { replaceExisting ->
                viewModel.restoreOfbakArchive(activeOfbakBytes, activeOfbakPass, replaceExisting)
                pendingOfbakPreview = null
                pendingOfbakRestoreBytes = null
                pendingOfbakRestorePassphrase = null
                ofbakUnlockError = null
            },
            onDismiss = {
                pendingOfbakPreview = null
                pendingOfbakRestoreBytes = null
                pendingOfbakRestorePassphrase = null
                ofbakUnlockError = null
            }
        )
    }

    restoreEnvelopeCandidate?.let { envelope ->
        PassphraseDialog(
            title = "Decrypt vault backup",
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

    if (showSetDecoyPinDialog) {
        SetPinDialog(
            hasExistingPin = state.prefs.hasDecoyPin,
            title = "Choose a ${com.example.ui.PIN_LENGTH}-digit Decoy PIN",
            subtitle = "Opens a separate decoy profile with sample data instead of your real accounts.",
            disableLabel = "Remove decoy PIN",
            onSetPin = { pin ->
                viewModel.setDecoyPin(pin)
                showSetDecoyPinDialog = false
            },
            onDismiss = { showSetDecoyPinDialog = false }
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
            title = { Text("Statement unlock identity", style = MaterialTheme.typography.titleLargeEmphasized) },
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
                    // Real date picker; stored as DDMMYYYY for the password recipes.
                    var pickingDob by remember { mutableStateOf(false) }
                    OutlinedButton(
                        onClick = { pickingDob = true },
                        shapes = appButtonShapes(),
                        modifier = Modifier.fillMaxWidth().testTag("field_statement_dob")
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (dobOk) "Date of birth: ${dob.substring(0, 2)}/${dob.substring(2, 4)}/${dob.substring(4)}"
                            else "Pick date of birth"
                        )
                    }
                    if (pickingDob) {
                        val pickerState = androidx.compose.material3.rememberDatePickerState(
                            initialDisplayMode = androidx.compose.material3.DisplayMode.Input
                        )
                        androidx.compose.material3.DatePickerDialog(
                            onDismissRequest = { pickingDob = false },
                            confirmButton = {
                                TextButton(onClick = {
                                    pickerState.selectedDateMillis?.let { ms ->
                                        val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = ms }
                                        dob = "%02d%02d%04d".format(
                                            c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.YEAR)
                                        )
                                    }
                                    pickingDob = false
                                }) { Text("OK") }
                            },
                            dismissButton = { TextButton(onClick = { pickingDob = false }) { Text("Cancel") } }
                        ) {
                            androidx.compose.material3.DatePicker(state = pickerState, title = { Text("Date of birth", modifier = Modifier.padding(start = 24.dp, top = 16.dp)) })
                        }
                    }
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
                    Text("Save details")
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
                    Text("Save & unlock")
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
    salaryRecords: List<com.example.data.local.entity.SalaryRecordEntity> = emptyList(),
    onGoogleSignIn: () -> Unit = {},
    onGoogleSignOut: () -> Unit = {}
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
        TopAppBar(
            title = { Text("Settings", style = MaterialTheme.typography.headlineLarge) },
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
                    // Account card: who is signed in, or one tap to sign in with Google.
                    Card(
                        shape = ExpressiveShapes.CardLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            val signedIn = p.googleEmail.isNotBlank()
                            if (signedIn && p.googlePhotoUrl.isNotBlank()) {
                                coil.compose.AsyncImage(
                                    model = p.googlePhotoUrl,
                                    contentDescription = null,
                                    modifier = Modifier.size(52.dp).clip(CircleShape)
                                )
                            } else {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(52.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            p.googleName.take(1).ifBlank { "G" },
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (signedIn) p.googleName.ifBlank { "Google account" } else "Sign in with Google",
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (signedIn) p.googleEmail else "Your data stays on this phone either way.",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (signedIn) {
                                OutlinedButton(onClick = onGoogleSignOut, shapes = appButtonShapes()) { Text("Sign out") }
                            } else {
                                Button(onClick = onGoogleSignIn, shapes = appButtonShapes(), modifier = Modifier.testTag("btn_google_sign_in")) {
                                    Text("Sign in")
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
                            SettingsSection.ACCOUNTS -> "${activeAccounts.size} accounts · cards · from bank SMS"
                            SettingsSection.SALARY -> salaryRecords.firstOrNull()?.let {
                                "In-hand ${com.example.core.util.MoneyFormatter.formatCompactPaise(it.actualInHandPaise, p.hideBalances)}/mo · CTC ${com.example.core.util.MoneyFormatter.formatCompactPaise(it.annualCtcPaise, p.hideBalances)}"
                            } ?: "Add your CTC so Health uses salary, not all credits"
                            SettingsSection.INSURANCE -> {
                                val policies = com.example.domain.engine.InsuranceEngine.decodePolicies(p.insurancePoliciesJson)
                                if (policies.isEmpty()) "Add health, life & motor policies"
                                else "${policies.size} polic${if (policies.size == 1) "y" else "ies"} · ${com.example.core.util.MoneyFormatter.formatCompactPaise(com.example.domain.engine.InsuranceEngine.totalHealthCoverPaise(policies))} health cover"
                            }
                            SettingsSection.STATEMENTS -> if (p.gmailConnected) {
                                p.gmailStatus.ifBlank { "Gmail connected · ${p.lockedStatementBanks.size} locked PDFs" }
                            } else {
                                "Connect Gmail for e-statements"
                            }
                            SettingsSection.APPEARANCE -> "${p.themeMode.label} · ${if (p.dynamicColorEnabled) "Wallpaper" else p.accentPalette.label}"
                            SettingsSection.DETECTION -> if (p.aiEnabled && p.hasAiKey) "${p.aiProvider.label} · on" else "Optional · bring your own key"
                            SettingsSection.CONNECTED_APPS -> if (p.hasSplitupToken) "Splitup connected · local MCP server" else "Splitup, MCP apps & local read-only server"
                            SettingsSection.IMPORT_EXPORT -> "Bring in CSVs or take your data out"
                            SettingsSection.SECURITY -> listOfNotNull(if (p.hasAppPin) "App lock on" else "App lock off", if (p.driveBackupEnabled) "Drive backup on" else null).joinToString(" · ")
                            SettingsSection.ALERTS -> listOf(p.notifyCardReminders, p.notifyEmiReminders, p.notifyRecurringReminders, p.notifyBudgetAlerts, p.notifySalaryReminders, p.notifyGoalMilestones, p.notifyLowBalanceAlerts, p.notifyInsuranceReminders, p.notifyBankFeeAlerts).count { it }.let { "$it of 9 reminders on" }
                            SettingsSection.BACKGROUND -> com.example.platform.schedule.ScheduledTask.entries.count { it.name !in p.tasksOff && it.ready(p) }.let { "$it daily task${if (it == 1) "" else "s"} on" }
                            SettingsSection.PERMISSIONS -> "Check what OpenFinance can read"
                            SettingsSection.ABOUT -> "OpenFinance · on-device"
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
    accountsTab: Int = 0,
    onAccountsTabChange: (Int) -> Unit = {},
    onOpenStatementIdentity: () -> Unit,
    onEditStatementPassword: (String) -> Unit,
    onOpenAiConfig: () -> Unit,
    onOpenParserBench: () -> Unit,
    onImportCsv: () -> Unit,
    onOpenNotificationListener: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    onOpenSetPin: () -> Unit,
    onOpenSetDecoyPin: () -> Unit,
    onExportEncrypted: () -> Unit,
    onExportOfbak: () -> Unit = {},
    onRestoreEncrypted: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onOpenOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val p = state.prefs
    val context = LocalContext.current
    // Salary & PF header buttons ask the section below to act (its sheets and Drive sign-in live there).
    var addSalaryRequest by remember { mutableStateOf(0) }
    var slipSyncRequest by remember { mutableStateOf(0) }
    var statementsSyncRequest by remember { mutableStateOf(0) }
    var balanceCheckFor by remember { mutableStateOf<com.example.data.local.entity.AccountEntity?>(null) }
    var pendingBalanceSms by remember { mutableStateOf<Pair<String, String>?>(null) }
    val sendSmsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val sms = pendingBalanceSms
        pendingBalanceSms = null
        if (sms != null) viewModel.showStatusMessage(
            if (granted) sendBalanceSms(context, sms) else "SMS permission is needed to ask the bank for your balance."
        )
    }
    balanceCheckFor?.let { account ->
        val bank = account.institution.ifBlank { account.name }
        val wa = balanceWhatsApp(bank)
        val sms = balanceSms(bank)
        val number = balanceEnquiryNumber(bank)
        val used = remember(account.id) { BalanceCheckLimit.recent(context, account.id) }
        val left = BalanceCheckLimit.MAX - used.size
        if (left <= 0) {
            val next = java.text.SimpleDateFormat("d MMM, h:mm a", androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                .format(java.util.Date(used.min() + BalanceCheckLimit.WINDOW_MS))
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { balanceCheckFor = null },
                icon = { Icon(Icons.Filled.Info, contentDescription = null) },
                title = { Text("Daily limit reached") },
                text = { Text("You've checked ${account.name} ${BalanceCheckLimit.MAX} times in the last 24 hours. To avoid your bank flagging the account, the next check is available after $next.") },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { balanceCheckFor = null }) { Text("OK") } }
            )
        } else {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { balanceCheckFor = null },
                icon = { Icon(Icons.Filled.Sync, contentDescription = null) },
                title = { Text("Check ${account.name} balance?") },
                text = {
                    Text(
                        when {
                            wa != null -> "Opens WhatsApp with \"${wa.second}\" ready to send to +${wa.first}. Leave the chat after sending so OpenFinance auto-updates your balance from the reply."
                            sms != null -> "Sends \"${sms.second}\" by SMS to ${sms.first}. The bank replies with your balance by SMS."
                            else -> "Opens the dialer for a missed call to $number. The bank replies with your balance by SMS."
                        } + "\n\n$left of ${BalanceCheckLimit.MAX} checks left in the next 24 hours, to keep your account from being flagged."
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        balanceCheckFor = null
                        BalanceCheckLimit.record(context, account.id)
                        when {
                            wa != null -> viewModel.showStatusMessage(openBalanceWhatsApp(context, wa))
                            sms != null && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.SEND_SMS) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED -> viewModel.showStatusMessage(sendBalanceSms(context, sms))
                            sms != null -> { pendingBalanceSms = sms; sendSmsPermission.launch(android.Manifest.permission.SEND_SMS) }
                            number != null -> {
                                context.startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:$number")))
                                viewModel.showStatusMessage("Give the missed call; the bank's balance SMS updates this account automatically.")
                            }
                        }
                    }) { Text(if (wa != null) "Open WhatsApp" else "Check balance") }
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { balanceCheckFor = null }) { Text("Cancel") } }
            )
        }
    }
    val isDark = when (p.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    var addMcpOpen by remember { mutableStateOf(false) }
    Column(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text(section.title, style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                if (showBack) RoundBackButton(onClick = onBack)
            },
            actions = {
                // Accounts & Cards: scan bank SMS and sync all cards as one connected button group (like Home's header).
                if (section == SettingsSection.ACCOUNTS) com.example.ui.components.HeaderButtonGroup(
                    actions = listOf(
                        com.example.ui.components.MenuAction(
                            icon = Icons.Filled.Sms,
                            label = "Scan bank SMS",
                            testTag = "btn_link_bank_sim",
                            onClick = onOpenDiscovery
                        ),
                        com.example.ui.components.MenuAction(
                            icon = Icons.Filled.Sync,
                            label = if (p.gmailConnected) "Sync all (SMS + statements)" else "Sync all from SMS",
                            onClick = { if (p.gmailConnected) viewModel.syncEmailStatements() else viewModel.syncFromSms() }
                        )
                    ),
                    modifier = Modifier.padding(end = 8.dp)
                )
                if (section == SettingsSection.SALARY) com.example.ui.components.HeaderButtonGroup(
                    actions = listOf(
                        com.example.ui.components.MenuAction(
                            icon = Icons.Filled.Add,
                            label = "Add salary record",
                            testTag = "btn_add_salary",
                            onClick = { addSalaryRequest++ }
                        ),
                        com.example.ui.components.MenuAction(
                            icon = Icons.Filled.Sync,
                            label = "Sync salary slips",
                            spinTrigger = slipSyncRequest,
                            onClick = { slipSyncRequest++ }
                        ),
                        com.example.ui.components.MenuAction(
                            icon = Icons.Filled.Savings,
                            label = "Check PF balance (EPFO missed call)",
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:${com.example.platform.detection.EpfoSms.MISSED_CALL_NUMBER}")))
                            }
                        )
                    ),
                    modifier = Modifier.padding(end = 8.dp)
                )
                if (section == SettingsSection.CONNECTED_APPS) com.example.ui.components.HeaderButtonGroup(
                    actions = listOf(
                        com.example.ui.components.MenuAction(
                            icon = Icons.Filled.Add,
                            label = "Add MCP app",
                            testTag = "btn_add_mcp",
                            onClick = { addMcpOpen = true }
                        )
                    ),
                    modifier = Modifier.padding(end = 8.dp)
                )
                if (section == SettingsSection.STATEMENTS && p.gmailConnected) com.example.ui.components.HeaderButtonGroup(
                    actions = listOf(
                        com.example.ui.components.MenuAction(
                            icon = Icons.Filled.Sync,
                            label = "Sync statements now",
                            testTag = "btn_gmail_sync",
                            spinTrigger = statementsSyncRequest,
                            onClick = {
                                statementsSyncRequest++
                                viewModel.syncEmailStatements()
                            }
                        ),
                        com.example.ui.components.MenuAction(
                            icon = Icons.Filled.LinkOff,
                            label = "Disconnect Gmail",
                            testTag = "btn_gmail_disconnect",
                            destructive = true,
                            onClick = viewModel::disconnectGmail
                        )
                    ),
                    modifier = Modifier.padding(end = 8.dp)
                )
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
                        }
                    }

                    item {
                        ExpressiveConnectedButtonGroup(
                            options = listOf(ConnectedGroupOption(0, "Bank accounts"), ConnectedGroupOption(1, "Credit cards")),
                            selected = accountsTab,
                            onSelect = onAccountsTabChange
                        )
                    }
                    if (accountsTab == 1) {
                        item {
                            val cards by viewModel.cardSummaries.collectAsStateWithLifecycle()
                            var detailTarget by remember { mutableStateOf<Triple<com.example.domain.engine.CreditCardSummary, com.example.platform.email.CachedCardStatement, Pair<Int, Long>>?>(null) }
                            var historyTarget by remember { mutableStateOf<Triple<com.example.domain.engine.CreditCardSummary, List<com.example.platform.email.CachedCardStatement>, Pair<Int, Long>>?>(null) }
                            val statementScope = rememberCoroutineScope()

                            fun fallbackStatement(cs: com.example.domain.engine.CreditCardSummary): com.example.platform.email.CachedCardStatement =
                                com.example.platform.email.CachedCardStatement(
                                    id = "live-${cs.card.id}",
                                    last4 = cs.card.lastFourDigits,
                                    statementDateMillis = cs.card.lastStatementMillis ?: System.currentTimeMillis(),
                                    totalDuePaise = cs.card.statementBalancePaise.takeIf { it > 0L } ?: cs.currentOutstandingPaise,
                                    minDuePaise = cs.card.minimumDuePaise.takeIf { it >= 0L },
                                    dueDateMillis = cs.nextDueDateMillis,
                                    creditLimitPaise = cs.card.creditLimitPaise.takeIf { it > 0L },
                                    sourceLabel = if (cs.card.lastStatementMillis != null) "Bank SMS / statement" else "Current bill"
                                )

                            if (cards.isEmpty()) {
                                EmptyStateCard(
                                    icon = Icons.Filled.CreditCard,
                                    title = "No credit cards yet",
                                    subtitle = "Cards appear from card SMS (spends, payments, statements) and e-mailed card statements.",
                                    primaryActionLabel = "Scan bank SMS",
                                    onPrimaryAction = onOpenDiscovery
                                )
                            } else {
                                val syncCards = { if (p.gmailConnected) viewModel.syncEmailStatements() else viewModel.syncFromSms() }
                                val loans by viewModel.loans.collectAsStateWithLifecycle()
                                val emiByCard = cards.associate { cs ->
                                    val emis = loans.filter {
                                        it.loanType == com.example.data.local.entity.LoanType.CREDIT_CARD_EMI.name &&
                                            it.lender.endsWith("••${cs.card.lastFourDigits}") && it.paidInstallments < it.tenureMonths
                                    }
                                    cs.card.id to (emis.size to emis.sumOf { com.example.domain.engine.LoanEmiCalculator.effectiveOutstandingPaise(it) })
                                }
                                val totalLimitPaise = cards.sumOf { it.card.creditLimitPaise.coerceAtLeast(0L) }
                                val totalUsedPaise = cards.sumOf { it.currentOutstandingPaise + (emiByCard[it.card.id]?.second ?: 0L) }
                                val totalPct = if (totalLimitPaise > 0L) ((totalUsedPaise * 100L) / totalLimitPaise).toInt() else 0

                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Surface(
                                        shape = ExpressiveShapes.CardLarge,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                "TOTAL LIMIT USED · ${cards.size} CARD${if (cards.size == 1) "" else "S"}",
                                                style = com.example.ui.theme.ExpressiveTextStyles.eyebrow,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                            )
                                            AmountText(
                                                paise = totalUsedPaise,
                                                masked = p.hideBalances,
                                                style = MaterialTheme.typography.displaySmallEmphasized,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (totalLimitPaise > 0L) {
                                                    val tone = when {
                                                        totalPct >= 50 -> com.example.ui.components.BadgeTone.Urgent
                                                        totalPct >= 30 -> com.example.ui.components.BadgeTone.Soon
                                                        else -> com.example.ui.components.BadgeTone.Neutral
                                                    }
                                                    com.example.ui.components.DayBadge("Limit used $totalPct%", tone)
                                                    val avail = (totalLimitPaise - totalUsedPaise).coerceAtLeast(0L)
                                                    val availText = if (p.hideBalances) "••••" else com.example.core.util.MoneyFormatter.formatCompactPaise(avail)
                                                    com.example.ui.components.DayBadge("$availText available", com.example.ui.components.BadgeTone.Neutral)
                                                }
                                            }
                                        }
                                    }

                                    cards.forEach { cs ->
                                        val emiStats = emiByCard[cs.card.id] ?: (0 to 0L)
                                        val openLatest = {
                                            statementScope.launch {
                                                val cached = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                    GmailStatements.cardStatements(context, cs.card.lastFourDigits)
                                                }
                                                detailTarget = Triple(cs, cached.firstOrNull() ?: fallbackStatement(cs), emiStats)
                                            }
                                            Unit
                                        }
                                        val openHistory = {
                                            statementScope.launch {
                                                val cached = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                    GmailStatements.cardStatements(context, cs.card.lastFourDigits)
                                                }
                                                historyTarget = Triple(cs, cached.ifEmpty { listOf(fallbackStatement(cs)) }, emiStats)
                                            }
                                            Unit
                                        }
                                        CardSummaryRow(
                                            cs = cs,
                                            emiLeftPaise = emiStats.second,
                                            masked = p.hideBalances,
                                            onSync = syncCards,
                                            onOpenLatestStatement = openLatest,
                                            onOpenStatementHistory = openHistory,
                                            onRemove = { viewModel.archiveCard(cs.card) }
                                        )
                                    }
                                }
                            }

                            detailTarget?.let { (cs, st, emiStats) ->
                                CardStatementDetailSheet(
                                    cardLabel = "${cs.card.bankName} ••${cs.card.lastFourDigits}",
                                    last4 = cs.card.lastFourDigits,
                                    statement = st,
                                    emiCount = emiStats.first,
                                    emiLeftPaise = emiStats.second,
                                    masked = p.hideBalances,
                                    hasHistoryAction = true,
                                    onOpenHistory = {
                                        detailTarget = null
                                        statementScope.launch {
                                            val cached = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                GmailStatements.cardStatements(context, cs.card.lastFourDigits)
                                            }
                                            historyTarget = Triple(cs, cached.ifEmpty { listOf(fallbackStatement(cs)) }, emiStats)
                                        }
                                    },
                                    onDismiss = { detailTarget = null }
                                )
                            }

                            historyTarget?.let { (cs, list, emiStats) ->
                                CardStatementHistorySheet(
                                    cardLabel = "${cs.card.bankName} ••${cs.card.lastFourDigits}",
                                    last4 = cs.card.lastFourDigits,
                                    statements = list,
                                    masked = p.hideBalances,
                                    onSelectStatement = { selected ->
                                        historyTarget = null
                                        detailTarget = Triple(cs, selected, emiStats)
                                    },
                                    onDismiss = { historyTarget = null }
                                )
                            }
                        }
                    } else {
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
                                                    BalanceProvenance.DISCOVERED.name -> "from bank SMS / WhatsApp"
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
                                                    IconButton(onClick = {
                                                        val bank = summary.account.institution.ifBlank { summary.account.name }
                                                        // Banks without WhatsApp, SMS, or missed-call enquiry just re-read SMS: nothing to limit.
                                                        if (balanceWhatsApp(bank) == null && balanceSms(bank) == null && balanceEnquiryNumber(bank) == null) viewModel.syncFromSms()
                                                        else balanceCheckFor = summary.account
                                                    }, shapes = appIconButtonShapes()) {
                                                        Icon(Icons.Filled.Sync, contentDescription = "Check balance for ${summary.account.name}")
                                                    }
                                                    MoreActionsButton(
                                                        "More actions for ${summary.account.name}",
                                                        listOf(
                                                            com.example.ui.components.RowAction("Check balance in UPI app", androidx.compose.material.icons.Icons.Filled.AccountBalanceWallet) {
                                                                if (!openUpiApp(context)) viewModel.showStatusMessage("No UPI app installed. Try *99# instead.")
                                                            },
                                                            com.example.ui.components.RowAction("Check balance via *99#", androidx.compose.material.icons.Icons.Filled.Dialpad) {
                                                                context.startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + android.net.Uri.encode("*99#"))))
                                                            },
                                                            com.example.ui.components.RowAction(
                                                                if (summary.account.isArchived) "Reactivate account" else "Archive account",
                                                                androidx.compose.material.icons.Icons.Filled.Archive,
                                                                destructive = !summary.account.isArchived
                                                            ) { onDeleteAccount(summary.account) }
                                                        )
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                
                    }
}

                SettingsSection.SALARY -> {
                    item {
                        val salaries by viewModel.salaryRecords.collectAsStateWithLifecycle()
                        var editing by remember { mutableStateOf<com.example.data.local.entity.SalaryRecordEntity?>(null) }
                        var editingComponents by remember { mutableStateOf<com.example.data.local.entity.SalaryRecordEntity?>(null) }
                        var creating by remember { mutableStateOf(false) }
                        var deleting by remember { mutableStateOf<com.example.data.local.entity.SalaryRecordEntity?>(null) }
                        var showArchivedSalaries by remember { mutableStateOf(false) }
                        val activeSalaries = salaries.filter { !it.isArchived }
                        val visibleSalaries = salaries.filter { showArchivedSalaries || !it.isArchived }
                        val latest = activeSalaries.firstOrNull() ?: salaries.firstOrNull()
                        var salaryTab by rememberSaveable { mutableStateOf(0) }
                        androidx.compose.runtime.LaunchedEffect(addSalaryRequest) { if (addSalaryRequest > 0) creating = true }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                0 to "Salary",
                                1 to "Income",
                                2 to "Payslips",
                                3 to "Reconcile",
                                4 to "EPF/EPS",
                                5 to "Annual"
                            ).forEach { (idx, label) ->
                                androidx.compose.material3.FilterChip(
                                    selected = salaryTab == idx,
                                    onClick = { salaryTab = idx },
                                    label = { Text(label) }
                                )
                            }
                        }
                        when (salaryTab) {
                            1 -> IncomeManagementTab(viewModel = viewModel, masked = p.hideBalances)
                            2 -> PayslipsManagementTab(
                                viewModel = viewModel,
                                masked = p.hideBalances,
                                expectedInHandPaise = latest?.actualInHandPaise ?: 0L,
                                syncRequest = slipSyncRequest
                            )
                            3 -> ReconciliationTab(viewModel = viewModel, masked = p.hideBalances)
                            4 -> {
                                val withdrawals by viewModel.pfWithdrawals.collectAsStateWithLifecycle()
                                EpfEpsManagementTab(
                                    viewModel = viewModel,
                                    latestSalary = latest,
                                    withdrawals = withdrawals,
                                    masked = p.hideBalances
                                )
                            }
                            5 -> AnnualIncomeSummaryTab(viewModel = viewModel, masked = p.hideBalances)
                            else -> {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (salaries.any { it.isArchived }) {
                                        OutlinedButton(
                                            onClick = { showArchivedSalaries = !showArchivedSalaries },
                                            shapes = appButtonShapes()
                                        ) {
                                            Text(if (showArchivedSalaries) "Hide archived revisions" else "Show archived revisions (${salaries.count { it.isArchived }})")
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                        visibleSalaries.forEachIndexed { i, rec ->
                                            val prevRec = visibleSalaries.getOrNull(i + 1)
                                            val deltaBadge = if (prevRec != null && prevRec.annualCtcPaise > 0L) {
                                                val bps = com.example.domain.engine.SalaryEngine.computeChangeBps(prevRec.annualCtcPaise, rec.annualCtcPaise)
                                                " · ${com.example.domain.engine.SalaryEngine.formatBpsPercent(bps)}"
                                            } else ""
                                            val overlineText = when {
                                                rec.isArchived -> "Archived · ${rec.payFrequency}"
                                                i == 0 -> "Current · ${rec.payFrequency}$deltaBadge"
                                                else -> "${rec.payFrequency}$deltaBadge"
                                            }
                                            val epfEmp = if (rec.employeeEpfPaise > 0L) rec.employeeEpfPaise else rec.pfContributionPaise
                                            val epfLine = if (epfEmp > 0L || rec.employerEpfPaise > 0L || rec.epsPaise > 0L) {
                                                "\nEmp EPF ${com.example.core.util.MoneyFormatter.formatPaise(epfEmp, p.hideBalances)} · Empr EPF ${com.example.core.util.MoneyFormatter.formatPaise(rec.employerEpfPaise, p.hideBalances)} · EPS ${com.example.core.util.MoneyFormatter.formatPaise(rec.epsPaise, p.hideBalances)}"
                                            } else ""
                                            ExpressiveSegmentedItem(
                                                index = i,
                                                count = visibleSalaries.size,
                                                overline = overlineText,
                                                headline = listOf(rec.employerName, rec.designation).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Salary" },
                                                supporting = "In-hand ${com.example.core.util.MoneyFormatter.formatPaise(rec.actualInHandPaise, masked = p.hideBalances)}/mo · CTC ${com.example.core.util.MoneyFormatter.formatCompactPaise(rec.annualCtcPaise, p.hideBalances)}$epfLine",
                                                onClick = { editing = rec },
                                                leading = { Icon(Icons.Filled.Work, contentDescription = null) },
                                                trailing = {
                                                    MoreActionsButton(
                                                        "More actions for salary record",
                                                        listOf(
                                                            com.example.ui.components.RowAction("Edit", Icons.Filled.Edit) { editing = rec },
                                                            com.example.ui.components.RowAction("Components", Icons.Filled.Tune) { editingComponents = rec },
                                                            if (!rec.isArchived) {
                                                                com.example.ui.components.RowAction("Archive", Icons.Filled.Archive) { viewModel.archiveSalary(rec) }
                                                            } else {
                                                                com.example.ui.components.RowAction("Reactivate", Icons.Filled.Restore) { viewModel.reactivateSalary(rec) }
                                                            },
                                                            com.example.ui.components.RowAction("Delete", Icons.Filled.Delete, destructive = true) { deleting = rec }
                                                        )
                                                    )
                                                }
                                            )
                                        }
                                    }
                                    MonthlyPaySection(
                                        viewModel = viewModel,
                                        expectedInHandPaise = latest?.actualInHandPaise ?: 0L,
                                        syncRequest = slipSyncRequest,
                                        masked = p.hideBalances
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
                        editingComponents?.let { rec ->
                            SalaryComponentsDialog(
                                record = rec,
                                masked = p.hideBalances,
                                onSave = { viewModel.saveSalary(it); editingComponents = null },
                                onDismiss = { editingComponents = null }
                            )
                        }
                        deleting?.let { rec ->
                            ConfirmDestructiveDialog(
                                title = "Delete salary record?",
                                message = "Health will fall back to other salary records or credited income.",
                                onConfirm = { viewModel.deleteSalary(rec); deleting = null },
                                onDismiss = { deleting = null }
                            )
                        }
                    }
                }

                SettingsSection.STATEMENTS -> {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = ExpressiveShapes.CardLarge,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Gmail e-statement reader", style = MaterialTheme.typography.titleMediumEmphasized)
                                Text(
                                    if (p.gmailConnected) p.gmailStatus.ifBlank { "Connected (gmail.readonly)" }
                                    else "Pulls bank & card statement PDFs directly on-device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!p.gmailConnected) {
                                    Button(
                                        onClick = onConnectGmail,
                                        shapes = appButtonShapes(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("btn_gmail_connect")
                                    ) {
                                        Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Connect Gmail")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                            val bankCodes = (p.statementBanksSeen + p.lockedStatementBanks +
                                p.statementTemplateKeys.map { it.substringBefore('_') }).sorted()
                            val totalRows = 2 + bankCodes.size
                            ExpressiveSegmentedItem(
                                index = 0,
                                count = totalRows,
                                headline = "PDF Unlock Identity",
                                supporting = if (p.hasStatementIdentity) "Name + DOB saved (Keystore encrypted)" else "Add name & DOB to unlock bank PDFs",
                                onClick = onOpenStatementIdentity,
                                leading = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                trailing = { ProvenanceBadge(if (p.hasStatementIdentity) "Saved" else "Add") }
                            )
                            ExpressiveSegmentedItem(
                                index = 1,
                                count = totalRows,
                                headline = "Card spend alerts from Gmail",
                                supporting = "Catch card spends missed by SMS (last 7 days, deduplicated)",
                                trailing = {
                                    ExpressiveSwitch(
                                        checked = p.gmailCardAlertsEnabled,
                                        onCheckedChange = viewModel::setGmailCardAlertsEnabled
                                    )
                                }
                            )
                            bankCodes.forEachIndexed { i, code ->
                                val bank = SmsInsightEngine.bankForSender("AD-$code-S") ?: code
                                val locked = code in p.lockedStatementBanks
                                ExpressiveSegmentedItem(
                                    index = i + 2,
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
                            SectionHeader(title = "Theme mode")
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
                                count = 2,
                                headline = "Dynamic wallpaper colors",
                                supporting = "Derives Material You + Nothing OS wallpaper palette",
                                trailing = {
                                    ExpressiveSwitch(checked = p.dynamicColorEnabled, onCheckedChange = viewModel::setDynamicColor)
                                }
                            )
                            ExpressiveSegmentedItem(
                                index = 1,
                                count = 2,
                                headline = "Expressive haptics",
                                supporting = "Tactile ticks & confirmations on controls",
                                trailing = {
                                    ExpressiveSwitch(checked = p.hapticsEnabled, onCheckedChange = viewModel::setHapticsEnabled)
                                }
                            )
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(
                                title = "Curated palettes",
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
                                        // Selected palette also gets an outline (not colour alone) and is announced as a radio choice.
                                        border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .selectable(selected = selected, role = androidx.compose.ui.semantics.Role.RadioButton) { viewModel.setAccentPalette(palette) }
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
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Bank SMS and payment-app alerts are read automatically. Confident ones are added straight away; anything unclear waits in Activity → Review.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            ExpressiveSegmentedItem(
                                index = 0,
                                count = 1,
                                headline = "Private AI (bring your own key)",
                                supporting = if (p.aiEnabled && p.hasAiKey) "${p.aiProvider.label} first" + (if (p.aiKeyProviders.size > 1) " · ${p.aiKeyProviders.size - 1} fallback key${if (p.aiKeyProviders.size > 2) "s" else ""}" else "") + " · newest model, auto" else "Optional: ask questions about your money with your own API key",
                                onClick = onOpenAiConfig,
                                leading = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                                trailing = { ProvenanceBadge(if (p.aiEnabled && p.hasAiKey) "On" else "Set up") }
                            )
                        }
                    }
                }

                SettingsSection.CONNECTED_APPS -> {
                    item { ConnectedAppsSection(viewModel, connected = p.hasSplitupToken, hideBalances = p.hideBalances, syncedMillis = p.splitup.updatedMillis, addOpen = addMcpOpen, onAddClose = { addMcpOpen = false }) }
                }

                SettingsSection.INSURANCE -> {
                    item {
                        InsuranceVaultSection(
                            prefs = p,
                            onSavePolicy = viewModel::saveInsurancePolicy,
                            onDeletePolicy = viewModel::deleteInsurancePolicy
                        )
                    }
                }

                SettingsSection.BACKGROUND -> {
                    item {
                        val tasks by viewModel.taskStatuses.collectAsStateWithLifecycle()
                        AutomaticSyncSection(p, tasks, viewModel::setTaskEnabled, viewModel::setTaskTime, viewModel::runTaskNow)
                    }
                }

                SettingsSection.IMPORT_EXPORT -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                            ExpressiveSegmentedItem(
                                index = 0, count = 3,
                                headline = "Import bank statement CSV",
                                supporting = "Add past transactions from a CSV your bank lets you download",
                                onClick = onImportCsv,
                                leading = { Icon(Icons.Filled.FileUpload, contentDescription = null) }
                            )
                            ExpressiveSegmentedItem(
                                index = 1, count = 3,
                                headline = "Export transactions (CSV)",
                                supporting = "Opens in Excel / Google Sheets. Not encrypted.",
                                onClick = onExportCsv,
                                leading = { Icon(Icons.Filled.FileDownload, contentDescription = null) }
                            )
                            ExpressiveSegmentedItem(
                                index = 2, count = 3,
                                headline = "Export everything (JSON)",
                                supporting = "Full machine-readable copy. Not encrypted.",
                                onClick = onExportJson,
                                leading = { Icon(Icons.Filled.FileDownload, contentDescription = null) }
                            )
                        }
                    }
                }

                SettingsSection.SECURITY -> {
                    item {
                        var pendingDrive by remember { mutableStateOf<String?>(null) } // "backup" | "restore"
                        var showDrivePassphrasePrompt by remember { mutableStateOf<Boolean?>(null) } // true=backup, false=update only
                        val pendingDriveRestoreEnvelope by viewModel.pendingDriveRestoreEnvelope.collectAsStateWithLifecycle()
                        var showScreenshotOffWarning by remember { mutableStateOf(false) }
                        val driveResult = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
                            val token = if (res.resultCode == android.app.Activity.RESULT_OK) runCatching {
                                com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(context)
                                    .getAuthorizationResultFromIntent(res.data).accessToken
                            }.getOrNull() else null
                            val action = pendingDrive
                            pendingDrive = null
                            if (action == "restore") viewModel.restoreFromDrive(token) else viewModel.backupToDrive(token)
                        }
                        fun withDrive(action: String) {
                            pendingDrive = action
                            com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(context)
                                .authorize(com.example.platform.backup.DriveBackup.authorizationRequest())
                                .addOnSuccessListener { r ->
                                    val pi = r.pendingIntent
                                    if (r.hasResolution() && pi != null) {
                                        driveResult.launch(androidx.activity.result.IntentSenderRequest.Builder(pi.intentSender).build())
                                    } else {
                                        pendingDrive = null
                                        if (action == "restore") viewModel.restoreFromDrive(r.accessToken)
                                        else viewModel.backupToDrive(r.accessToken)
                                    }
                                }
                                .addOnFailureListener {
                                    pendingDrive = null
                                    viewModel.stageDriveBackupPassphrase(null)
                                    viewModel.showStatusMessage("Google Drive sign-in failed: ${it.message}")
                                }
                        }
                        fun startDriveBackup() {
                            if (!p.hasDriveBackupPassphrase) showDrivePassphrasePrompt = true
                            else withDrive("backup")
                        }
                        // BiometricManager exists from Android 10 and canAuthenticate(int) from 11; on Android 9 the
                        // fingerprint prompt still works, so fall back to "has a fingerprint sensor".
                        val biometricAvailable = when {
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                                context.getSystemService(android.hardware.biometrics.BiometricManager::class.java)
                                    ?.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                                    android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ->
                                context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FINGERPRINT)
                            else -> false
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            SectionHeader(title = "App lock & privacy")
                            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                ExpressiveSegmentedItem(
                                    index = 0, count = 4,
                                    headline = if (p.hasAppPin) "App lock PIN" else "Set an app lock PIN",
                                    supporting = if (p.hasAppPin) "On · asked every time the app opens" else "Locks OpenFinance with a PIN",
                                    onClick = onOpenSetPin,
                                    leading = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                    trailing = { ProvenanceBadge(if (p.hasAppPin) "On" else "Off") }
                                )
                                ExpressiveSegmentedItem(
                                    index = 1, count = 4,
                                    headline = if (p.hasDecoyPin) "Decoy PIN" else "Set a decoy PIN",
                                    supporting = if (!p.hasAppPin) "Set an app lock PIN first" else if (p.hasDecoyPin) "On · opens a clean separate workspace" else "Different PIN shows a separate workspace",
                                    onClick = { if (p.hasAppPin) onOpenSetDecoyPin() else viewModel.showStatusMessage("Set an app lock PIN first.") },
                                    leading = { Icon(Icons.Filled.Security, contentDescription = null) },
                                    trailing = { ProvenanceBadge(if (p.hasDecoyPin) "On" else "Off") }
                                )
                                ExpressiveSegmentedItem(
                                    index = 2, count = 4,
                                    headline = "Unlock with fingerprint",
                                    supporting = when {
                                        !biometricAvailable -> "No fingerprint enrolled on this phone"
                                        !p.hasAppPin -> "Set an app lock PIN first (used as fallback)"
                                        else -> "Fingerprint first, PIN as fallback"
                                    },
                                    leading = { Icon(Icons.Filled.Fingerprint, contentDescription = null) },
                                    trailing = {
                                        ExpressiveSwitch(
                                            checked = p.biometricEnabled && p.hasAppPin,
                                            onCheckedChange = { on -> if (biometricAvailable && p.hasAppPin) viewModel.setBiometricEnabled(on) },
                                            enabled = biometricAvailable && p.hasAppPin
                                        )
                                    }
                                )
                                ExpressiveSegmentedItem(
                                    index = 3, count = 4,
                                    headline = "Block screenshots & recents",
                                    supporting = if (p.screenshotBlockingEnabled) "On · screenshots, recordings and recents hide balances" else "Off · screenshots and recents can show balances",
                                    leading = { Icon(Icons.Filled.Shield, contentDescription = null) },
                                    trailing = {
                                        ExpressiveSwitch(
                                            checked = p.screenshotBlockingEnabled,
                                            onCheckedChange = { on ->
                                                if (on) viewModel.setScreenshotBlockingEnabled(true)
                                                else showScreenshotOffWarning = true
                                            }
                                        )
                                    }
                                )
                            }

                            SectionHeader(
                                title = "Google Drive backup",
                                subtitle = "Encrypted on this phone first; restores on a new phone with your Google account and passphrase"
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                ExpressiveSegmentedItem(
                                    index = 0, count = 4,
                                    headline = "Back up now",
                                    supporting = if (p.lastDriveBackup.isNotBlank()) "Last backup ${p.lastDriveBackup.take(16).replace('T', ' ')} UTC" else "Encrypted backup in a hidden Drive folder only OpenFinance can read",
                                    onClick = { startDriveBackup() },
                                    leading = { Icon(Icons.Filled.CloudUpload, contentDescription = null) }
                                )
                                ExpressiveSegmentedItem(
                                    index = 1, count = 4,
                                    headline = "Daily automatic backup",
                                    supporting = "On Wi-Fi, once a day",
                                    leading = { Icon(Icons.Filled.Sync, contentDescription = null) },
                                    trailing = {
                                        ExpressiveSwitch(checked = p.driveBackupEnabled, onCheckedChange = { on ->
                                            if (on) startDriveBackup() else viewModel.setDriveBackupEnabled(false)
                                        })
                                    }
                                )
                                ExpressiveSegmentedItem(
                                    index = 2, count = 4,
                                    headline = "Drive backup passphrase",
                                    supporting = if (p.hasDriveBackupPassphrase) "Saved on this phone · tap to change" else "Choose a passphrase before your first encrypted Drive backup",
                                    onClick = { showDrivePassphrasePrompt = false },
                                    leading = { Icon(Icons.Filled.Lock, contentDescription = null) }
                                )
                                ExpressiveSegmentedItem(
                                    index = 3, count = 4,
                                    headline = "Restore from Google Drive",
                                    supporting = "Merges your Drive backup with data on this phone",
                                    onClick = { withDrive("restore") },
                                    leading = { Icon(Icons.Filled.CloudDownload, contentDescription = null) }
                                )
                            }

                            SectionHeader(title = "Offline backup file")
                            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                ExpressiveSegmentedItem(
                                    index = 0, count = 3,
                                    headline = "Export encrypted archive (.ofbak)",
                                    supporting = "Recommended · PBKDF2-HMAC-SHA256 + AES-256-GCM with verified header",
                                    onClick = onExportOfbak,
                                    leading = { Icon(Icons.Filled.Lock, contentDescription = null) }
                                )
                                ExpressiveSegmentedItem(
                                    index = 1, count = 3,
                                    headline = "Export legacy backup (.pwbackup)",
                                    supporting = "Legacy password-protected JSON format",
                                    onClick = onExportEncrypted,
                                    leading = { Icon(Icons.Filled.FileDownload, contentDescription = null) }
                                )
                                ExpressiveSegmentedItem(
                                    index = 2, count = 3,
                                    headline = "Restore encrypted backup (.ofbak / .pwbackup)",
                                    supporting = "Preview & verify before restoring; external files are never deleted",
                                    onClick = onRestoreEncrypted,
                                    leading = { Icon(Icons.Filled.FileUpload, contentDescription = null) }
                                )
                            }
                        }
                        showDrivePassphrasePrompt?.let { backupImmediately ->
                            PassphraseDialog(
                                title = if (backupImmediately) "Encrypt Google Drive backup" else "Drive backup passphrase",
                                warningText = "Choose a strong passphrase to encrypt your Drive backups before upload. You will need it to restore on a new phone.",
                                confirmLabel = if (backupImmediately) "Back up now" else "Save passphrase",
                                requireConfirmation = true,
                                onConfirm = { passphrase ->
                                    showDrivePassphrasePrompt = null
                                    if (backupImmediately) {
                                        viewModel.stageDriveBackupPassphrase(passphrase)
                                        withDrive("backup")
                                    } else {
                                        viewModel.changeDriveBackupPassphrase(passphrase)
                                    }
                                },
                                onDismiss = { showDrivePassphrasePrompt = null }
                            )
                        }
                        if (pendingDriveRestoreEnvelope != null) {
                            PassphraseDialog(
                                title = "Decrypt Google Drive backup",
                                warningText = "Enter the passphrase used when encrypting this Google Drive backup.",
                                confirmLabel = "Restore Data",
                                requireConfirmation = false,
                                onConfirm = { passphrase -> viewModel.unlockAndRestoreDriveBackup(passphrase) },
                                onDismiss = { viewModel.dismissPendingDriveRestore() }
                            )
                        }
                        if (showScreenshotOffWarning) {
                            AlertDialog(
                                onDismissRequest = { showScreenshotOffWarning = false },
                                icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
                                title = { Text("Turn off screenshot protection?") },
                                text = {
                                    Text(
                                        "Screenshots, screen recordings and the Recent apps thumbnail will be able to show " +
                                            "your balances, bills and transactions. Anyone using this unlocked phone, or an app " +
                                            "with screen access, could capture them.\n\n" +
                                            "App lock stays on. You can turn screenshot protection back on here at any time."
                                    )
                                },
                                confirmButton = {
                                    TextButton(onClick = {
                                        showScreenshotOffWarning = false
                                        viewModel.setScreenshotBlockingEnabled(false)
                                    }) { Text("Turn off") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showScreenshotOffWarning = false }) { Text("Keep on") }
                                }
                            )
                        }
                    }
                }

                SettingsSection.PERMISSIONS -> {
                    item {
                        // Re-check every time the user comes back from system settings.
                        var resumeTick by remember { mutableStateOf(0) }
                        androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                            resumeTick++
                            onPauseOrDispose { }
                        }
                        fun granted(perm: String) = androidx.core.content.ContextCompat.checkSelfPermission(context, perm) ==
                            android.content.pm.PackageManager.PERMISSION_GRANTED
                        val smsGranted = remember(resumeTick) { granted(android.Manifest.permission.READ_SMS) && granted(android.Manifest.permission.RECEIVE_SMS) }
                        val notifGranted = remember(resumeTick) {
                            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                        val listenerOn = remember(resumeTick) {
                            androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
                        }
                        var showSmsConsent by remember { mutableStateOf(false) }
                        var smsPermissionError by remember { mutableStateOf<String?>(null) }
                        val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
                            resumeTick++
                            if (results.values.all { ok -> ok }) {
                                smsPermissionError = null
                                viewModel.syncFromSms()
                            } else {
                                smsPermissionError = "SMS permission denied. Manual entry and file import remain available."
                                viewModel.showStatusMessage(smsPermissionError!!)
                            }
                        }
                        val openAppSettings = {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                            )
                        }
                        val requestSmsWithConsent = {
                            if (p.smsConsentGranted) {
                                smsLauncher.launch(arrayOf(android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS))
                            } else {
                                showSmsConsent = true
                            }
                        }
                        val smsStatusLabel = when {
                            smsGranted && p.smsConsentGranted -> "Reading financial bank SMS on-device (OTPs & promos ignored)"
                            smsGranted && !p.smsConsentGranted -> "Android permission on, waiting for in-app consent"
                            smsPermissionError != null -> "Permission denied — manual entry & CSV/statement import remain available"
                            else -> "Optional: tap to review privacy & enable. Manual entry works without SMS."
                        }
                        if (showSmsConsent) {
                            SmsConsentDialog(
                                onGrantConsent = {
                                    showSmsConsent = false
                                    viewModel.setSmsConsentGranted(true)
                                    smsLauncher.launch(arrayOf(android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS))
                                },
                                onDecline = {
                                    showSmsConsent = false
                                    viewModel.setSmsConsentGranted(false)
                                },
                                errorHint = smsPermissionError
                            )
                        }
                        data class PermRow(val icon: ImageVector, val title: String, val why: String, val ok: Boolean, val action: () -> Unit)
                        val rows = listOf(
                            PermRow(Icons.Filled.Sms, "SMS (Consent required)", smsStatusLabel, smsGranted && p.smsConsentGranted, requestSmsWithConsent),
                            PermRow(Icons.Filled.Notifications, "Notifications", if (notifGranted) "Bill, EMI and budget reminders can show" else "Off: you won't get bill or EMI reminders", notifGranted, onRequestNotifPermission),
                            PermRow(Icons.Filled.Notifications, "Payment-app notifications", if (listenerOn) "Reading payment alerts and bank WhatsApp balance replies" else "Optional: catches UPI payments without SMS and bank WhatsApp balances", listenerOn, onOpenNotificationListener),
                            PermRow(Icons.Filled.Email, "Gmail (read-only)", if (p.gmailConnected) "Reading card and bank statement PDFs" else "Optional: exact card bills from e-mailed statements", p.gmailConnected, onConnectGmail)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                rows.forEachIndexed { i, r ->
                                    ExpressiveSegmentedItem(
                                        index = i,
                                        count = rows.size,
                                        headline = r.title,
                                        supporting = r.why,
                                        leading = { Icon(r.icon, contentDescription = null) },
                                        onClick = { if (r.ok) openAppSettings() else r.action() },
                                        trailing = {
                                            // On = allowed. Turning on asks Android; turning off opens app settings (apps can't revoke themselves).
                                            ExpressiveSwitch(checked = r.ok, onCheckedChange = { on -> if (on) r.action() else openAppSettings() })
                                        }
                                    )
                                }
                            }
                            SectionHeader(title = "WhatsApp banking")
                            ExpressiveSegmentedItem(
                                index = 0,
                                count = 1,
                                headline = "Bank balances from WhatsApp",
                                supporting = when {
                                    !listenerOn -> "Turn on Payment-app notifications above first"
                                    p.whatsappBalanceImportEnabled -> "Reads balance replies from known bank WhatsApp chats and updates matching accounts automatically"
                                    else -> "Off: WhatsApp balance replies are ignored"
                                },
                                leading = { Icon(Icons.Filled.Notifications, contentDescription = null) },
                                trailing = {
                                    ExpressiveSwitch(
                                        checked = p.whatsappBalanceImportEnabled,
                                        onCheckedChange = viewModel::setWhatsAppBalanceImportEnabled,
                                        enabled = listenerOn
                                    )
                                }
                            )
                            TextButton(onClick = openAppSettings) { Text("Open Android app settings") }
                        }
                    }
                }

                SettingsSection.ABOUT -> {
                    item {
                        val version = remember {
                            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "-"
                        }
                        val rows = listOf(
                            "Version" to version,
                            "Your data" to "Stored only on this phone, in app-private storage. There is no OpenFinance server.",
                            "What is read" to "Bank SMS, allowed payment-app and bank WhatsApp notifications, and connected Gmail statements (read-only).",
                            "AI (optional)" to "Only with your own API keys; you choose what is shared.",
                            "Backups" to "Encrypted Drive or .pwbackup backups you control (Security & Backups). Android's own backup is off.",
                            "Source" to "Open source under GPL-3.0 on GitHub"
                        )
                        var releases by remember { mutableStateOf<List<com.example.platform.update.Release>?>(null) }
                        var releaseError by remember { mutableStateOf<String?>(null) }
                        var checkTick by remember { mutableStateOf(0) }
                        LaunchedEffect(checkTick) {
                            releaseError = null
                            runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.example.platform.update.GitHubReleases.fetch() } }
                                .onSuccess { releases = it }
                                .onFailure { releaseError = it.message ?: "Couldn't reach GitHub" }
                        }
                        val fetchedReleases = releases
                        val newest = fetchedReleases?.firstOrNull()
                        val hasUpdate = newest != null && com.example.platform.update.GitHubReleases.isNewer(newest.tag, version)
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            // Update status
                            Surface(
                                shape = ExpressiveShapes.CardLarge,
                                color = if (hasUpdate) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        when {
                                            newest != null && hasUpdate -> "Update available: ${newest.name}"
                                            releaseError != null -> "Can't check for updates"
                                            fetchedReleases == null -> "Checking for updates…"
                                            else -> "You're on the latest version ($version)"
                                        },
                                        style = MaterialTheme.typography.titleMediumEmphasized
                                    )
                                    releaseError?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    if (newest != null && hasUpdate) com.example.ui.UpdateButton(newest, Modifier.fillMaxWidth())
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {

                                        OutlinedButton(onClick = { checkTick++ }, shapes = appButtonShapes()) { Text("Check again") }
                                        TextButton(onClick = {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(com.example.platform.update.GitHubReleases.REPO_URL)))
                                        }) { Text("GitHub") }
                                    }
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                rows.forEachIndexed { i, (k, v) ->
                                    ExpressiveSegmentedItem(index = i, count = rows.size, headline = k, supporting = v)
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenOnboarding,
                                shapes = appButtonShapes(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Getting started guide")
                            }
                            if (!fetchedReleases.isNullOrEmpty()) {
                                SectionHeader(title = "What's new")
                                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                    fetchedReleases.forEachIndexed { i, r ->
                                        ExpressiveSegmentedItem(
                                            index = i, count = fetchedReleases.size,
                                            overline = r.publishedAt,
                                            headline = r.name,
                                            supporting = r.changes.lines().filter { it.isNotBlank() }.take(8).joinToString("\n") { it.trim().removePrefix("- ").let { l -> "• $l" } }.ifBlank { "No notes" },
                                            onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(r.pageUrl))) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsSection.ALERTS -> {
                    item {
                        val notifAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
                            android.content.pm.PackageManager.PERMISSION_GRANTED
                        data class Rem(val title: String, val why: String, val on: Boolean, val set: (Boolean) -> Unit)
                        val rems = listOf(
                            Rem("Card bill due", "2 days before each card's due date", p.notifyCardReminders) { viewModel.updateNotificationCategory(card = it) },
                            Rem("EMI due", "Before each loan EMI date", p.notifyEmiReminders) { viewModel.updateNotificationCategory(emi = it) },
                            Rem("Recurring bills", "Rent, subscriptions and other bills", p.notifyRecurringReminders) { viewModel.updateNotificationCategory(recurring = it) },
                            Rem("Budget limits", "At 50%, 75%, 90% and 100% of a budget", p.notifyBudgetAlerts) { viewModel.updateNotificationCategory(budget = it) },
                            Rem("Salary credit", "When salary is expected but not seen yet", p.notifySalaryReminders) { viewModel.updateNotificationCategory(salary = it) },
                            Rem("Goal milestones", "When a savings goal crosses 25 / 50 / 75 / 100%", p.notifyGoalMilestones) { viewModel.updateNotificationCategory(goal = it) },
                            Rem("Low balance & shortfall", "Alert below ${com.example.core.util.MoneyFormatter.formatCompactPaise(p.lowBalanceThresholdPaise)} or short for 7-day bills", p.notifyLowBalanceAlerts) { viewModel.setLowBalanceAlerts(it) },
                            Rem("Insurance renewals", "30 days, 7 days and day of renewal", p.notifyInsuranceReminders) { viewModel.setNotifyInsuranceReminders(it) },
                            Rem("Bank & card charges", "Annual fees, late fees, IGST@18%, markups & penalties", p.notifyBankFeeAlerts) { viewModel.setNotifyBankFeeAlerts(it) }
                        )
                        var showFloorDialog by remember { mutableStateOf(false) }
                        var floorText by remember(p.lowBalanceThresholdPaise) {
                            mutableStateOf(com.example.core.util.MoneyFormatter.paiseToEditableString(p.lowBalanceThresholdPaise))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (!notifAllowed) {
                                Surface(shape = ExpressiveShapes.CardCompact, color = MaterialTheme.colorScheme.errorContainer) {
                                    Text(
                                        "Notifications are blocked, so no reminder can show. Allow them in Settings → Permissions.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                rems.forEachIndexed { idx, r ->
                                    ExpressiveSegmentedItem(
                                        index = idx, count = rems.size,
                                        headline = r.title, supporting = r.why,
                                        trailing = { ExpressiveSwitch(checked = r.on, onCheckedChange = r.set, enabled = notifAllowed) }
                                    )
                                }
                            }
                            if (p.notifyLowBalanceAlerts) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(2_000_00L to "₹2K", 5_000_00L to "₹5K", 10_000_00L to "₹10K").forEach { (paise, label) ->
                                        FilterChip(
                                            selected = p.lowBalanceThresholdPaise == paise,
                                            onClick = { viewModel.setLowBalanceThresholdPaise(paise) },
                                            label = { Text(label) }
                                        )
                                    }
                                    FilterChip(
                                        selected = p.lowBalanceThresholdPaise !in setOf(2_000_00L, 5_000_00L, 10_000_00L),
                                        onClick = { showFloorDialog = true },
                                        label = { Text("Custom") }
                                    )
                                }
                            }
                            if (showFloorDialog) {
                                AlertDialog(
                                    onDismissRequest = { showFloorDialog = false },
                                    title = { Text("Low balance floor") },
                                    text = {
                                        OutlinedTextField(
                                            value = floorText,
                                            onValueChange = { floorText = it },
                                            label = { Text("Minimum balance (INR)") },
                                            prefix = { Text("₹ ") },
                                            singleLine = true,
                                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                                            )
                                        )
                                    },
                                    confirmButton = {
                                        Button(onClick = {
                                            com.example.core.util.MoneyFormatter.parseNonNegativeRupeesToPaise(floorText)?.let {
                                                viewModel.setLowBalanceThresholdPaise(it)
                                            }
                                            showFloorDialog = false
                                        }) { Text("Save") }
                                    },
                                    dismissButton = { TextButton(onClick = { showFloorDialog = false }) { Text("Cancel") } }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        com.example.platform.notifications.AlertNotificationHelper.showReminderNotification(
                                            context, 9001, "Test reminder", "Reminders are working. You'll get bill and EMI alerts like this."
                                        )
                                    },
                                    enabled = notifAllowed,
                                    shapes = appButtonShapes(),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Test reminder") }
                                OutlinedButton(
                                    onClick = {
                                        com.example.platform.notifications.AlertNotificationHelper.showReminderNotification(
                                            context = context,
                                            notificationId = 9002,
                                            title = "Sample fee alert",
                                            body = "Real alerts show the bank, the amount and the reason. Nothing was charged.",
                                            bankBadgeName = "SBI",
                                            openRoute = "activity"
                                        )
                                    },
                                    enabled = notifAllowed,
                                    shapes = appButtonShapes(),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Test fee alert") }
                            }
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
        title = { Text("Parser test bench", style = MaterialTheme.typography.titleLargeEmphasized) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Sample SMS / alert text") },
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

/**
 * A credit card in Accounts & Cards following Material 3 Expressive containment:
 * spinner-style utilization progress ring with %, hero bill amount, status pills
 * (due date, statement generated / days left, and 1-tap latest statement), plus history menu.
 */
@Composable
private fun CardSummaryRow(
    cs: com.example.domain.engine.CreditCardSummary,
    emiLeftPaise: Long,
    masked: Boolean,
    onSync: () -> Unit,
    onOpenLatestStatement: () -> Unit,
    onOpenStatementHistory: () -> Unit,
    onRemove: () -> Unit
) {
    val now = System.currentTimeMillis()
    val dueIn = com.example.core.util.DateUtils.daysUntil(cs.nextDueDateMillis)
    val billIn = com.example.core.util.DateUtils.daysUntil(
        com.example.core.util.DateUtils.nextOccurrenceForDayOfMonth(cs.card.billingDayOfMonth, now)
    )
    val daysSinceStatement = cs.card.lastStatementMillis?.let { -com.example.core.util.DateUtils.daysUntil(it) }
    val used = cs.currentOutstandingPaise + emiLeftPaise
    val limit = cs.card.creditLimitPaise
    val pct = if (limit > 0) (used * 100 / limit).toInt() else 0
    val fin = com.example.ui.theme.LocalFinancialColors.current
    val ringColor = when {
        pct >= 50 -> fin.expense
        pct >= 30 -> fin.warning
        else -> MaterialTheme.colorScheme.primary
    }

    val topShape = androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp
    )
    val footerShape = androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp
    )
    val availablePaise = (limit - used).coerceAtLeast(0L)
    val compactMoney = { p: Long ->
        if (masked) "••••" else com.example.core.util.MoneyFormatter.formatCompactPaise(p)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Surface(
            onClick = onOpenLatestStatement,
            shape = topShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.size(58.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (limit > 0) {
                        CircularProgressIndicator(
                            progress = { (pct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxSize(),
                            color = ringColor,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            strokeWidth = 5.dp,
                            strokeCap = StrokeCap.Round
                        )
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = com.example.ui.theme.MoneyFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = ringColor,
                            maxLines = 1
                        )
                    } else {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxSize()) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.CreditCard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "${cs.card.bankName} ••${cs.card.lastFourDigits}",
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AmountText(
                        paise = used,
                        masked = masked,
                        style = MaterialTheme.typography.titleLargeEmphasized
                    )
                    val note = when {
                        emiLeftPaise > 0L -> "${compactMoney(emiLeftPaise)} blocked by EMI"
                        limit > 0L -> "${compactMoney(availablePaise)} left of ${compactMoney(limit)}"
                        else -> null
                    }
                    if (note != null) {
                        Text(
                            note,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = com.example.ui.theme.MoneyFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(1.dp))
                    if (cs.currentOutstandingPaise <= 0L) {
                        com.example.ui.components.DayBadge("Paid", com.example.ui.components.BadgeTone.Done)
                    } else {
                        com.example.ui.components.DayBadge(
                            "Due ${com.example.core.util.DateUtils.formatDayMonth(cs.nextDueDateMillis)}",
                            com.example.ui.components.dueTone(dueIn)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onSync, shapes = appIconButtonShapes()) {
                        Icon(
                            Icons.Filled.Sync,
                            contentDescription = "Sync card ${cs.card.lastFourDigits}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    MoreActionsButton(
                        "More actions for card ${cs.card.lastFourDigits}",
                        listOf(
                            com.example.ui.components.RowAction("Latest statement", Icons.AutoMirrored.Filled.ReceiptLong) { onOpenLatestStatement() },
                            com.example.ui.components.RowAction("Statement history", Icons.Filled.History) { onOpenStatementHistory() },
                            com.example.ui.components.RowAction("Remove card", Icons.Filled.Delete, destructive = true) { onRemove() }
                        )
                    )
                }
            }
        }

        val statementMonthMillis = cs.card.lastStatementMillis ?: now
        val statementMonth = remember(statementMonthMillis) {
            java.text.SimpleDateFormat("MMMM", java.util.Locale.getDefault())
                .format(java.util.Date(statementMonthMillis))
        }
        val recentlyGenerated = daysSinceStatement != null && daysSinceStatement in 0..5
        val pillText = when {
            recentlyGenerated -> "$statementMonth statement generated"
            billIn <= 0 -> "Statement due today · view $statementMonth"
            else -> "Next statement in ${com.example.ui.components.days(billIn)}"
        }
        Surface(
            onClick = onOpenLatestStatement,
            shape = footerShape,
            color = if (recentlyGenerated) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (recentlyGenerated) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    pillText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (recentlyGenerated) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Opens an installed UPI app (chooser when several). The balance check itself, and the UPI PIN,
 * happen in that app: NPCI only lets registered UPI apps run a balance enquiry.
 */
private fun openUpiApp(context: android.content.Context): Boolean {
    val pm = context.packageManager
    val launches = pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("upi://pay")), 0)
        .map { it.activityInfo.packageName }.distinct()
        .mapNotNull { pm.getLaunchIntentForPackage(it) }
    if (launches.isEmpty()) return false
    context.startActivity(
        if (launches.size == 1) launches[0]
        else Intent.createChooser(launches[0], "Check balance with").putExtra(Intent.EXTRA_INITIAL_INTENTS, launches.drop(1).toTypedArray())
    )
    return true
}

/**
 * At most [MAX] manual balance checks per account in any 24 hours, so repeated enquiry SMS or
 * missed calls don't get the account flagged by the bank. Kept per device in SharedPreferences.
 */
private object BalanceCheckLimit {
    const val MAX = 2
    const val WINDOW_MS = 24 * 60 * 60 * 1000L
    private fun prefs(context: android.content.Context) = context.getSharedPreferences("balance_checks", android.content.Context.MODE_PRIVATE)

    fun recent(context: android.content.Context, accountId: String, now: Long = System.currentTimeMillis()): List<Long> =
        prefs(context).getString(accountId, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.filter { now - it < WINDOW_MS }

    fun record(context: android.content.Context, accountId: String, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putString(accountId, (recent(context, accountId, now) + now).joinToString(",")).apply()
    }
}

/**
 * Official WhatsApp banking balance query (international number without '+' to pre-filled message).
 * Used where SMS balance enquiry is no longer supported (e.g. ICICI Bank "IBAL").
 */
private fun balanceWhatsApp(bank: String): Pair<String, String>? {
    val b = bank.lowercase()
    return when {
        "icici" in b -> "918640086400" to "Balance"
        else -> null
    }
}

/** Opens the bank's official WhatsApp chat with the balance query pre-filled. */
private fun openBalanceWhatsApp(context: android.content.Context, wa: Pair<String, String>): String = runCatching {
    val uri = android.net.Uri.parse("https://wa.me/${wa.first}?text=${android.net.Uri.encode(wa.second)}")
    val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    "Send the message in WhatsApp, then leave the chat so your balance updates automatically."
}.getOrElse { "Couldn't open WhatsApp: ${it.message ?: "WhatsApp not available"}" }

/**
 * Balance-enquiry SMS (number to text): sent from the bank-registered SIM, the bank replies with
 * the balance, and that reply updates the account like any bank SMS.
 * ponytail: SBI and HDFC only; ICICI uses WhatsApp banking; other banks fall back to the missed call.
 */
private fun balanceSms(bank: String): Pair<String, String>? {
    val b = bank.lowercase()
    return when {
        "state bank" in b || b.startsWith("sbi") -> "09223766666" to "BAL"
        "hdfc" in b -> "7308080808" to "Balance"
        else -> null
    }
}

/** Sends the balance-enquiry SMS. Returns a status line for the user. */
private fun sendBalanceSms(context: android.content.Context, sms: Pair<String, String>): String = runCatching {
    val manager = if (android.os.Build.VERSION.SDK_INT >= 31) context.getSystemService(android.telephony.SmsManager::class.java)
    else @Suppress("DEPRECATION") android.telephony.SmsManager.getDefault()
    manager.sendTextMessage(sms.first, null, sms.second, null, null)
    "Balance request sent. The bank's reply SMS updates this account in a minute or so."
}.getOrElse { "Couldn't send the balance SMS: ${it.message ?: "SMS failed"}" }

/**
 * Bank balance-enquiry missed-call numbers: the bank replies with a balance SMS, which the app reads.
 * ponytail: hard-coded public numbers for major banks; unknown banks fall back to an SMS re-scan.
 */
private fun balanceEnquiryNumber(bank: String): String? {
    val b = bank.lowercase()
    return when {
        "state bank" in b || b.startsWith("sbi") -> "09223766666"
        "hdfc" in b -> "18002703333"
        "icici" in b -> "9594612612"
        "axis" in b -> "18004195959"
        "kotak" in b -> "18002740110"
        "yes bank" in b -> "09223920000"
        "punjab national" in b || "pnb" in b -> "18001802223"
        "baroda" in b -> "8468001111"
        "idfc" in b -> "18002700720"
        "indusind" in b -> "9212299955"
        else -> null
    }
}

/**
 * PF: EPFO balance (missed-call SMS reply), monthly contributions EPFO texted, and withdrawals
 * (credits filed under PF Withdrawal).
 */
@Composable
internal fun PfPanel(
    monthlyPfPaise: Long,
    withdrawals: List<com.example.data.local.entity.TransactionEntity>,
    masked: Boolean = false
) {
    val context = LocalContext.current
    val money = { paise: Long -> com.example.core.util.MoneyFormatter.formatPaise(paise, masked = masked) }
    val dateFmt = remember { java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()) }
    val monthFmt = remember { java.text.SimpleDateFormat("MMM yyyy", java.util.Locale.getDefault()) }
    val keyFmt = remember { java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.ROOT) }
    val scope = rememberCoroutineScope()
    var pf by remember { mutableStateOf(com.example.platform.detection.PfSnapshot(null, null, emptyList())) }
    // Re-read on every return to the app: EPFO's reply SMS lands a minute after the missed call.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        val job = scope.launch(kotlinx.coroutines.Dispatchers.IO) { pf = com.example.platform.detection.EpfoSms.read(context) }
        onPauseOrDispose { job.cancel() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
            ExpressiveSegmentedItem(
                index = 0, count = 3,
                headline = "PF balance",
                supporting = pf.balanceAtMillis?.let { "EPFO SMS · ${dateFmt.format(java.util.Date(it))}" }
                    ?: "Tap the PF button at the top to give EPFO a missed call from your UAN mobile",
                leading = { Icon(Icons.Filled.Savings, contentDescription = null) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        pf.balancePaise?.let { AmountText(paise = it, masked = masked, style = MaterialTheme.typography.titleSmallEmphasized) }
                    }
                }
            )
            ExpressiveSegmentedItem(
                index = 1, count = 3,
                headline = "Monthly contribution",
                supporting = if (monthlyPfPaise > 0) "${money(monthlyPfPaise * 12)} a year, from your salary record" else "Set PF / mo in your salary record",
                leading = { Icon(Icons.Filled.Work, contentDescription = null) },
                trailing = { AmountText(paise = monthlyPfPaise, masked = masked, style = MaterialTheme.typography.titleSmallEmphasized) }
            )
            ExpressiveSegmentedItem(
                index = 2, count = 3,
                headline = "Withdrawn",
                supporting = "${withdrawals.size} withdrawal${if (withdrawals.size == 1) "" else "s"}",
                leading = { Icon(Icons.Filled.AccountBalance, contentDescription = null) },
                trailing = { AmountText(paise = withdrawals.sumOf { it.amountPaise }, masked = masked, style = MaterialTheme.typography.titleSmallEmphasized) }
            )
        }

        SectionHeader(title = "Contributions", subtitle = "Each month EPFO confirms by SMS")
        if (pf.contributions.isEmpty()) {
            Text(
                "No EPFO contribution SMS yet. EPFO texts your UAN mobile when your employer deposits a month's PF; those show up here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                pf.contributions.forEachIndexed { i, c ->
                    val month = runCatching { keyFmt.parse(c.monthKey)?.let { monthFmt.format(it) } }.getOrNull() ?: c.monthKey
                    val gap = c.amountPaise - monthlyPfPaise
                    ExpressiveSegmentedItem(
                        index = i, count = pf.contributions.size,
                        headline = month,
                        supporting = "Credited ${dateFmt.format(java.util.Date(c.atMillis))}" +
                            if (monthlyPfPaise > 0 && gap != 0L) " · ${money(kotlin.math.abs(gap))} ${if (gap < 0) "less" else "more"} than expected" else "",
                        trailing = { AmountText(paise = c.amountPaise, masked = masked, style = MaterialTheme.typography.titleSmallEmphasized) }
                    )
                }
            }
        }

        SectionHeader(title = "Withdrawals", subtitle = "Credits filed under PF Withdrawal in Activity")
        if (withdrawals.isEmpty()) {
            Text(
                "No PF withdrawals yet. EPFO credits are filed here automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                withdrawals.forEachIndexed { i, tx ->
                    ExpressiveSegmentedItem(
                        index = i, count = withdrawals.size,
                        headline = dateFmt.format(java.util.Date(tx.timestampMillis)),
                        supporting = tx.merchant.ifBlank { "PF withdrawal" },
                        trailing = { AmountText(paise = tx.amountPaise, masked = masked, style = MaterialTheme.typography.titleSmallEmphasized) }
                    )
                }
            }
        }
    }
}

/**
 * One list per pay month: the payslip from Google Drive (auto-synced; folders shared with this
 * account count), the salary credit for it and variable pay. Tapping a month opens its slip.
 */
@Composable
internal fun MonthlyPaySection(
    viewModel: SettingsViewModel,
    expectedInHandPaise: Long,
    syncRequest: Int,
    masked: Boolean = false
) {
    val context = LocalContext.current
    val months by viewModel.payMonths.collectAsStateWithLifecycle()
    val loading by viewModel.slipsLoading.collectAsStateWithLifecycle()
    val needConsent by viewModel.slipsNeedConsent.collectAsStateWithLifecycle()
    val money = { paise: Long -> com.example.core.util.MoneyFormatter.formatPaise(paise, masked = masked) }
    val keyFmt = remember { java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.ROOT) }
    val monthFmt = remember { java.text.SimpleDateFormat("MMMM", java.util.Locale.getDefault()) }
    val dayFmt = remember { java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()) }
    val client = remember { com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(context) }
    var viewing by remember { mutableStateOf<com.example.platform.drive.SalarySlip?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val token = if (res.resultCode == android.app.Activity.RESULT_OK) runCatching {
            client.getAuthorizationResultFromIntent(res.data).accessToken
        }.getOrNull() else null
        viewModel.fetchSalarySlips(context, token)
    }
    fun sync() {
        client.authorize(com.example.platform.drive.SalarySlips.authorizationRequest())
            .addOnSuccessListener { r ->
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) {
                    launcher.launch(androidx.activity.result.IntentSenderRequest.Builder(pi.intentSender).build())
                } else viewModel.fetchSalarySlips(context, r.accessToken)
            }
            .addOnFailureListener { viewModel.showStatusMessage("Google Drive sign-in failed: ${it.message}") }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.loadCachedSlips(context)
        viewModel.autoSyncSlips(context)
    }
    androidx.compose.runtime.LaunchedEffect(syncRequest) { if (syncRequest > 0) sync() }
    viewing?.let { slip -> SlipViewer(slip, onDismiss = { viewing = null }) }

    Column(modifier = Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeader(
                title = "Monthly pay",
                subtitle = when {
                    needConsent -> "Tap sync at the top to read your salary slips from Google Drive"
                    else -> "Slip, salary credit (around the ${SALARY_PAY_DAY}rd of next month) and variable pay"
                },
                modifier = Modifier.weight(1f)
            )
            if (loading) ExpressiveLoadingIndicator(size = 40.dp)
        }
        if (months.isEmpty()) {
            Text(
                "Nothing yet. Salary credits appear once filed under \"Salary\" in Activity, and slips once Drive is synced.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        months.groupBy { it.monthKey.take(4) }.forEach { (year, yearMonths) ->
            Text(year, style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                yearMonths.forEachIndexed { i, m ->
                    val slip = m.slip
                    val net = slip?.netPaise
                    val lines = buildList {
                        val bank = m.salaryPaise
                        val salaryDateText = m.salaryAtMillis?.let { dayFmt.format(java.util.Date(it)) }
                        add(
                            when {
                                bank == null && slip != null -> "Salary not credited yet"
                                bank == null -> "No salary credit"
                                net == null -> "Credited ${money(bank)}${salaryDateText?.let { " on $it" }.orEmpty()}"
                                bank == net -> "${salaryDateText?.let { "Credited on $it · " } ?: ""}matches slip"
                                else -> "Credited ${money(bank)}${salaryDateText?.let { " on $it" }.orEmpty()} · ${money(kotlin.math.abs(bank - net))} ${if (bank < net) "less" else "more"} than slip"
                            }
                        )
                        m.variable.forEach { (p, at) -> add("Variable ${money(p)} on ${dayFmt.format(java.util.Date(at))}") }
                        when {
                            slip == null -> add("No slip in Drive")
                            slip.locked -> add("Slip is password-protected")
                            else -> listOfNotNull(slip.grossPaise?.let { "Gross ${money(it)}" }, slip.pfPaise?.let { "PF ${money(it)}" })
                                .takeIf { it.isNotEmpty() }?.let { add(it.joinToString(" · ")) }
                        }
                    }
                    ExpressiveSegmentedItem(
                        index = i, count = yearMonths.size,
                        headline = runCatching { keyFmt.parse(m.monthKey)?.let { monthFmt.format(it) } }.getOrNull() ?: m.monthKey,
                        supporting = lines.joinToString("\n"),
                        onClick = slip?.let { { viewing = it } },
                        leading = { Icon(if (slip != null) Icons.Filled.Description else Icons.Filled.Work, contentDescription = null) },
                        trailing = {
                            (net ?: m.salaryPaise)?.let { AmountText(paise = it + m.variable.sumOf { v -> v.first }, masked = masked, style = MaterialTheme.typography.titleSmallEmphasized) }
                        }
                    )
                }
            }
        }
    }
}

/** Full-screen view of a saved payslip PDF, rendered with the platform PdfRenderer. */
@Composable
private fun SlipViewer(slip: com.example.platform.drive.SalarySlip, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val widthPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.roundToPx()
    }
    val pages by androidx.compose.runtime.produceState<List<android.graphics.Bitmap>?>(null, slip.fileId) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val file = com.example.platform.drive.SalarySlips.pdfFile(context, slip.fileId) ?: return@runCatching emptyList()
                android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    android.graphics.pdf.PdfRenderer(fd).use { r ->
                        (0 until r.pageCount).map { i ->
                            r.openPage(i).use { page ->
                                val bmp = android.graphics.Bitmap.createBitmap(widthPx, widthPx * page.height / page.width, android.graphics.Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bmp
                            }
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                TopAppBar(
                    title = { Text(slip.fileName.removeSuffix(".pdf"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { RoundBackButton(onClick = onDismiss) }
                )
                when (val loadedPages = pages) {
                    null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
                    else -> if (loadedPages.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text("This slip isn't saved on the phone yet. Tap Refresh payslips, then open it again.", textAlign = TextAlign.Center)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(loadedPages.size, key = { i -> "${slip.fileName}_$i" }) { i ->
                                androidx.compose.foundation.Image(
                                    bitmap = loadedPages[i].asImageBitmap(),
                                    contentDescription = "Page ${i + 1} of ${slip.fileName}",
                                    modifier = Modifier.fillMaxWidth(),
                                    contentScale = androidx.compose.ui.layout.ContentScale.FillWidth
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
