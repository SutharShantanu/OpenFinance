package com.example.ui.screens.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.AccountEntity
import com.example.data.preferences.AccentPalette
import com.example.data.preferences.DEFAULT_SUPPORTED_APPS
import com.example.data.preferences.ThemeMode
import com.example.domain.engine.AccountBalanceSummary
import com.example.domain.engine.ParsedTransactionResult
import com.example.platform.detection.OpenFinanceNotificationListener
import com.example.ui.components.AmountText
import com.example.ui.components.BankDiscoverySheet
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.expressivePressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Redesigned Material 3 Expressive Settings Screen for OpenFinance.
 * Organizes preferences into high-hierarchy, categorized groups with expressive iconography,
 * clear visual contrast, and accessible 48dp touch targets.
 */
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
    var showBankDiscoverySheet by remember { mutableStateOf(false) }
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
                    if (res.isSuccess) "CSV exported." else "Failed to export CSV."
                )
            }
        }
    }

    val listenerConnected = remember(state.prefs.enabledNotificationPackages) {
        OpenFinanceNotificationListener.isNotificationAccessEnabled(context)
    }

    Scaffold(
        modifier = modifier.testTag("settings_screen"),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Screen Header with expressive status badge
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Customize your accounts, automation, security & display",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. ACCOUNTS & WALLETS CATEGORY
            item {
                SettingsCategoryCard(
                    categoryTitle = "Accounts & Balances",
                    categorySubtitle = "Bank accounts, credit cards, cash & UPI balances",
                    categoryIcon = Icons.Filled.AccountBalance,
                    headerAction = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { showBankDiscoverySheet = true },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("btn_link_bank_sim")
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Link via SIM", style = MaterialTheme.typography.labelMedium)
                            }
                            FilledTonalButton(
                                onClick = { showNewAccount = true },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("btn_manual_add_account")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Manual Entry", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                ) {
                    if (state.accountSummaries.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "No accounts linked yet. Fetch automatically from your SIM card just like Google Pay & PhonePe.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Button(
                                onClick = { showBankDiscoverySheet = true },
                                shape = CircleShape,
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .testTag("btn_empty_link_sim")
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Auto-Fetch Accounts from SIM")
                            }
                        }
                    } else {
                        state.accountSummaries.forEachIndexed { idx, summary ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                )
                            }
                            AccountSettingsItem(
                                summary = summary,
                                hideBalances = state.prefs.hideBalances,
                                onEdit = { showAccountEditor = summary.account },
                                onReconcile = { reconcileTarget = summary },
                                onDelete = { deleteAccountTarget = summary.account }
                            )
                        }
                    }
                }
            }

            // 2. APPEARANCE & DISPLAY CATEGORY
            item {
                SettingsCategoryCard(
                    categoryTitle = "Appearance & Theme",
                    categorySubtitle = "Display modes, wallpaper palette & privacy masking",
                    categoryIcon = Icons.Filled.Palette
                ) {
                    // Theme Mode Selector
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Theme Mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        ExpressiveConnectedButtonGroup(
                            options = ThemeMode.entries.map { ConnectedGroupOption(it, it.label) },
                            selected = state.prefs.themeMode,
                            onSelect = viewModel::setThemeMode
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    // Dynamic Color Switch
                    SettingsSwitchRow(
                        icon = Icons.Filled.Palette,
                        title = "Dynamic Wallpaper Color",
                        subtitle = "Extracts accent tones from system wallpaper (Android 12+)",
                        checked = state.prefs.dynamicColorEnabled,
                        onCheckedChange = viewModel::setDynamicColor
                    )

                    // Accent Palette Selector (when dynamic color is off)
                    AnimatedVisibility(
                        visible = !state.prefs.dynamicColorEnabled,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Custom Accent Palette",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                            ExpressiveConnectedButtonGroup(
                                options = AccentPalette.entries.map { ConnectedGroupOption(it, it.label) },
                                selected = state.prefs.accentPalette,
                                onSelect = viewModel::setAccentPalette,
                                scrollable = true
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    // Privacy Balance Masking
                    SettingsSwitchRow(
                        icon = Icons.Filled.VisibilityOff,
                        title = "Hide Balances Everywhere",
                        subtitle = "Mask balances and amounts with asterisks for public privacy",
                        checked = state.prefs.hideBalances,
                        onCheckedChange = viewModel::setHideBalances
                    )
                }
            }

            // 3. SECURITY & PRIVACY CATEGORY
            item {
                SettingsCategoryCard(
                    categoryTitle = "Security & App Lock",
                    categorySubtitle = "Local-first encryption, authentication & device safety",
                    categoryIcon = Icons.Filled.Security
                ) {
                    SettingsActionRow(
                        icon = Icons.Filled.Lock,
                        title = "App Lock PIN",
                        subtitle = if (state.prefs.appLockEnabled) "Active • Requires 4-digit PIN upon app open" else "Disabled • Tap to setup PIN protection",
                        trailingContent = {
                            StatusBadge(
                                text = if (state.prefs.appLockEnabled) "Active" else "Off",
                                active = state.prefs.appLockEnabled
                            )
                        },
                        onClick = { showPinDialog = true }
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    SettingsActionRow(
                        icon = Icons.Filled.Shield,
                        title = "100% On-Device Privacy",
                        subtitle = "All accounts, transactions, and keys stay securely on your hardware. Zero tracking telemetry.",
                        trailingContent = {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = "Verified private",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = null
                    )
                }
            }

            // 4. AUTOMATED SMS & NOTIFICATION DETECTION
            item {
                SettingsCategoryCard(
                    categoryTitle = "Automated Detection (Play-Safe)",
                    categorySubtitle = "Zero-permission payment alerts, SMS notifications & bank CSVs",
                    categoryIcon = Icons.Filled.NotificationsActive
                ) {
                    // Notification Listener Status
                    SettingsActionRow(
                        icon = Icons.Filled.NotificationsActive,
                        title = "Notification Listener Service",
                        subtitle = if (listenerConnected) "Connected • Securely parses Indian payment alerts" else "Disabled • Grant access to detect UPI alerts",
                        trailingContent = {
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.heightIn(min = 36.dp)
                            ) {
                                Text(if (listenerConnected) "Manage" else "Enable")
                            }
                        },
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    // Auto-Post Switch
                    SettingsSwitchRow(
                        icon = Icons.Filled.CheckCircle,
                        title = "Auto-Post High Confidence",
                        subtitle = "Automatically record transactions with >= 90% confidence score",
                        checked = state.prefs.autoPostHighConfidence,
                        onCheckedChange = viewModel::setAutoPostHighConfidence
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    // Supported Apps Chips
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Supported Indian Payment Apps",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    // CSV Import & Parser Bench
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { importCsvLauncher.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values")) },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import CSV")
                        }
                        OutlinedButton(
                            onClick = { showParserBench = true },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Filled.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Parser Bench")
                        }
                    }
                }
            }

            // 5. NOTIFICATIONS & REMINDERS CATEGORY
            item {
                SettingsCategoryCard(
                    categoryTitle = "Notifications & Reminders",
                    categorySubtitle = "Due date reminders, budget thresholds & bill schedules",
                    categoryIcon = Icons.Filled.Notifications
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        OutlinedButton(
                            onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Grant Android Notification Permission")
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        )
                    }

                    SettingsSwitchRow(
                        icon = null,
                        title = "Budget Threshold Alerts",
                        subtitle = "Notify when category spending reaches 80% and 100% of limits",
                        checked = state.prefs.notifyBudgetAlerts,
                        onCheckedChange = { viewModel.updateNotificationCategory(budget = it) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    SettingsSwitchRow(
                        icon = null,
                        title = "Loan EMI Due Reminders",
                        subtitle = "Alert 3 days before scheduled loan repayment debits",
                        checked = state.prefs.notifyEmiReminders,
                        onCheckedChange = { viewModel.updateNotificationCategory(emi = it) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    SettingsSwitchRow(
                        icon = null,
                        title = "Credit Card Bill Reminders",
                        subtitle = "Notify when credit card statement generation and due dates arrive",
                        checked = state.prefs.notifyCardReminders,
                        onCheckedChange = { viewModel.updateNotificationCategory(card = it) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    SettingsSwitchRow(
                        icon = null,
                        title = "Recurring Bill Reminders",
                        subtitle = "Subscriptions, utility bills and scheduled transfers",
                        checked = state.prefs.notifyRecurringReminders,
                        onCheckedChange = { viewModel.updateNotificationCategory(recurring = it) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    SettingsSwitchRow(
                        icon = null,
                        title = "Salary Credit Reminders",
                        subtitle = "Prompt to log monthly salary breakdown on credit day",
                        checked = state.prefs.notifySalaryReminders,
                        onCheckedChange = { viewModel.updateNotificationCategory(salary = it) }
                    )
                }
            }

            // 6. DATA, BACKUPS & SYNC OUTBOX CATEGORY
            item {
                SettingsCategoryCard(
                    categoryTitle = "Data Management & Backups",
                    categorySubtitle = "Encrypted archives, CSV/JSON exports & local mutations",
                    categoryIcon = Icons.Filled.Backup
                ) {
                    // Encrypted Backup
                    SettingsActionRow(
                        icon = Icons.Filled.Lock,
                        title = "Encrypted Backup (.pwbackup)",
                        subtitle = "AES-256-GCM password-protected archive of all financial records",
                        trailingContent = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
                        onClick = { showBackupExportPassphrase = true }
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    // Restore Backup
                    SettingsActionRow(
                        icon = Icons.Filled.FileUpload,
                        title = "Restore from Encrypted Backup",
                        subtitle = "Decrypt and restore your data from a .pwbackup file",
                        trailingContent = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
                        onClick = { restoreEncryptedLauncher.launch(arrayOf("*/*")) }
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    // Export CSV & JSON
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportCsvLauncher.launch("openfinance_export.csv") },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export CSV")
                        }
                        OutlinedButton(
                            onClick = { exportJsonLauncher.launch("openfinance_full.json") },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export JSON")
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    // Sync Outbox
                    SettingsSwitchRow(
                        icon = Icons.Filled.Sync,
                        title = "Local Sync Outbox Queue",
                        subtitle = "Record mutation logs locally for audit or multi-device sync",
                        checked = state.prefs.syncOutboxEnabled,
                        onCheckedChange = viewModel::setSyncOutboxEnabled
                    )

                    if (state.syncOutbox.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Pending Mutations: ${state.syncOutbox.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = viewModel::markOutboxSynced,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Flush Outbox")
                            }
                        }
                    }
                }
            }

            // 7. AI & INTELLIGENCE (OPTIONAL BYOK)
            item {
                SettingsCategoryCard(
                    categoryTitle = "AI & Smart Advisory (Optional)",
                    categorySubtitle = "Bring Your Own Key (BYOK) Gemini intelligence",
                    categoryIcon = Icons.Filled.AutoAwesome
                ) {
                    SettingsActionRow(
                        icon = Icons.Filled.AutoAwesome,
                        title = "Gemini BYOK Configuration",
                        subtitle = if (state.prefs.aiEnabled) "Connected • ${state.prefs.aiModelName} active" else "Disabled • Tap to configure your personal Gemini API key",
                        trailingContent = {
                            StatusBadge(
                                text = if (state.prefs.aiEnabled) "Active" else "Off",
                                active = state.prefs.aiEnabled
                            )
                        },
                        onClick = { showAiDialog = true }
                    )
                }
            }

            // 8. DEMO DATA & DEVELOPER TOOLS
            item {
                SettingsCategoryCard(
                    categoryTitle = "Developer & Sample Data",
                    categorySubtitle = "Populate realistic Indian test records or reset data",
                    categoryIcon = Icons.Filled.Science
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (state.prefs.demoDataLoaded) "Realistic Indian test data is currently loaded." else "Load realistic Indian bank accounts, salary entries, EMIs & categorized expenses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { viewModel.toggleDemoData(state.prefs.demoDataLoaded) },
                            shape = CircleShape,
                            colors = if (state.prefs.demoDataLoaded) {
                                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            } else {
                                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_demo_toggle")
                        ) {
                            Icon(
                                if (state.prefs.demoDataLoaded) Icons.Filled.RestartAlt else Icons.Filled.Science,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (state.prefs.demoDataLoaded) "Clear Demo Data" else "Load Realistic INR Demo Data")
                        }
                    }
                }
            }

            // 9. ABOUT & ARCHITECTURE
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = ExpressiveShapes.SquircleIcon,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    "OpenFinance",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Version 1.0 (Build 2026.11)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "Privacy-first, offline-first personal financial manager for Indian accounts, UPI, credit cards, EMIs, salary, budgets, and insights. Built using Kotlin, Jetpack Compose, Material 3 Expressive, Room SQLite, and exact integer-paise accounting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(40.dp)) }
        }
    }

    // Modal dialogs & sheets
    if (showBankDiscoverySheet) {
        BankDiscoverySheet(
            existingAccounts = state.accountSummaries.map { it.account },
            notificationRecords = emptyList(),
            onLinkAccount = { acct ->
                viewModel.saveAccount(acct)
                viewModel.showStatusMessage("Linked ${acct.name} (${acct.institution}) from SIM!")
                showBankDiscoverySheet = false
            },
            onManualAddFallback = {
                showBankDiscoverySheet = false
                showNewAccount = true
            },
            onDismiss = { showBankDiscoverySheet = false }
        )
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

// -----------------------------------------------------------------------------
// REUSABLE EXPRESSIVE SETTINGS BUILDING BLOCKS
// -----------------------------------------------------------------------------

@Composable
private fun SettingsCategoryCard(
    categoryTitle: String,
    categorySubtitle: String,
    categoryIcon: ImageVector,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveShapes.CardLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column {
            // Category Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = ExpressiveShapes.SquircleIcon,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = categoryIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = categoryTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = categorySubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (headerAction != null) {
                    headerAction()
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            content()
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector?,
    title: String,
    subtitle: String,
    trailingContent: @Composable () -> Unit,
    onClick: (() -> Unit)?
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick
                        )
                        .expressivePressScale(interactionSource)
                } else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        trailingContent()
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector?,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null
        )
    }
}

@Composable
private fun AccountSettingsItem(
    summary: AccountBalanceSummary,
    hideBalances: Boolean,
    onEdit: () -> Unit,
    onReconcile: () -> Unit,
    onDelete: () -> Unit
) {
    val accountIcon = when (summary.account.type.lowercase()) {
        "credit", "credit_card" -> Icons.Filled.CreditCard
        "wallet", "cash" -> Icons.Filled.AccountBalanceWallet
        else -> Icons.Filled.AccountBalance
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = ExpressiveShapes.SquircleIcon,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = accountIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = summary.account.name + if (summary.account.isArchived) " (Archived)" else "",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${summary.account.institution.ifBlank { summary.account.type }} • ${summary.account.balanceProvenance}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            AmountText(paise = summary.balancePaise, masked = hideBalances)
        }

        // Action Buttons Row with clear touch targets
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onEdit,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Edit")
            }
            TextButton(
                onClick = onReconcile,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reconcile")
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Delete account ${summary.account.name}",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(
    text: String,
    active: Boolean
) {
    Surface(
        shape = CircleShape,
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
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
                    label = { Text("Sample SMS / Notification Text") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp)
                )

                if (hasTested) {
                    val res = previewResult
                    if (res != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Confidence: ${res.confidencePercent}%", style = MaterialTheme.typography.labelMedium)
                                Text("Amount: INR ${res.amountPaise / 100.0}", style = MaterialTheme.typography.bodySmall)
                                Text("Merchant: ${res.merchant}", style = MaterialTheme.typography.bodySmall)
                                Text("Account Hint: ${res.accountHint}", style = MaterialTheme.typography.bodySmall)
                                Text("Direction: ${res.direction.name}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    } else {
                        Text(
                            "No transaction recognized or confidence below threshold.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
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
