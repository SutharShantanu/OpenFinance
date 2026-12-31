package com.example.ui.screens.guide

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.platform.backup.BackupConfig
import com.example.platform.notifications.AlertNotificationHelper
import com.example.ui.components.StitchSubHeader
import com.example.ui.components.StitchTextAction
import com.example.ui.screens.settings.SetPinDialog
import com.example.ui.screens.settings.SmsConsentDialog

private val TITLES = mapOf(
    "welcome" to "OpenFinance", "how" to "How OpenFinance works", "visibility" to "Complete visibility", "private" to "Privacy by design", "ready" to "Ready to configure",
    "setup" to "Initial setup", "personal" to "Personal preferences", "currency" to "Currency & locale", "financial" to "Financial preferences", "summary" to "Setup summary",
    "local" to "Local-first setup", "offline" to "Offline capabilities", "start" to "Starting data", "account" to "Add your first account", "entry" to "Record first transaction",
    "budget" to "First budget", "goal" to "First savings goal", "lock" to "App lock", "complete" to "Setup complete", "dashboard" to "OpenFinance",
    "checklist" to "Getting started checklist", "progress" to "Setup progress", "resume" to "Resume setup", "help" to "Help & getting started", "terms" to "Financial terminology",
    "storage" to "Data storage explained", "privacy" to "Privacy & security", "privacyPrefs" to "Privacy preferences", "sensitive" to "Sensitive content", "ownership" to "Data ownership",
    "design" to "Privacy & data ownership", "permissions" to "Permissions & consent", "messages" to "Bank messages", "notifications" to "Notifications", "files" to "File & folder access",
    "optional" to "Optional permissions", "access" to "Permissions manager"
)

/** The order of the guided setup. Every page can be skipped. */
internal val GUIDED = listOf("personal", "currency", "financial", "summary", "local", "start", "permissions", "messages", "notifications", "files", "lock", "account", "entry", "budget", "goal", "complete", "dashboard")

/** Pages of a first run that make sense to come back to after a restart. */
internal fun canResume(page: String) = page in GUIDED || page in setOf("how", "visibility", "private", "ready", "setup")

/** Places outside the guide. Each one closes it first. */
class GuideActions(
    val openData: (String) -> Unit = {},
    val openSecurity: () -> Unit = {},
    /** Called before a new PIN is stored, so choosing one doesn't lock the user out of the page they are on. */
    val pinChosen: () -> Unit = {}
)

/**
 * Introduction, setup, help, guides, privacy and permissions. Pages are a back stack of "name" or "name:id".
 * [firstRun] remembers the page across restarts and offers Skip; opened later, nothing here resets anything.
 */
@Composable
fun GuideScreen(viewModel: GuideViewModel, backups: BackupConfig, onFolder: (Uri) -> Unit, start: String, firstRun: Boolean, actions: GuideActions, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val s by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.message.value = null } }

    var stack by rememberSaveable { mutableStateOf(listOf(start)) }
    var guided by rememberSaveable { mutableStateOf(firstRun && start in GUIDED) }
    val pages = rememberSaveableStateHolder()
    val here = stack.last()
    val name = here.substringBefore(':')
    val go = { page: String -> stack = ArrayList(stack + page) }
    val leave = { if (firstRun) viewModel.finishFirstRun(); onClose() }
    val pop = { if (stack.size > 1) stack = ArrayList(stack.dropLast(1)) else if (firstRun && name != "welcome") stack = arrayListOf("welcome") else leave() }
    BackHandler(onBack = pop)
    LaunchedEffect(here) { if (firstRun && canResume(name)) viewModel.rememberPage(name) }

    /** The next guided page, or back to where the page was opened from. */
    val next: () -> Unit = {
        val following = GUIDED.getOrNull(GUIDED.indexOf(name) + 1)
        if (!guided) pop() else if (following == null) leave() else stack = ArrayList((stack + following).takeLast(40))
    }
    val forward = if (guided) "Continue" else "Done"
    val out = { page: String -> leave(); actions.openData(page) }
    val security = { leave(); actions.openSecurity() }

    var access by remember { mutableStateOf(Access()) }
    LifecycleResumeEffect(backups.folderUri) { access = readAccess(context, backups); onPauseOrDispose { } }
    var refused by rememberSaveable { mutableStateOf(false) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> 
        access = readAccess(context, backups)
        refused = !ok
        // After a second refusal Android stops showing its question.
        blocked = !ok && (context.findActivity()?.let { !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS) } ?: true)
    }
    var consent by remember { mutableStateOf(false) }
    val askMessages = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        access = readAccess(context, backups)
        if (r.values.all { it }) viewModel.readMessages() else viewModel.message.value = "Not allowed. You can still add entries yourself or import statements."
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? -> if (uri != null) onFolder(uri) }
    var settingPin by remember { mutableStateOf(false) }
    fun open(intent: Intent) { runCatching { context.startActivity(intent) }.onFailure { viewModel.message.value = "Android couldn't open that page." } }
    val appSettings = { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("guide_screen")) {
        Column(Modifier.fillMaxSize()) {
            StitchSubHeader(title = if (name == "lesson") LESSONS.firstOrNull { it.id == here.substringAfter(':') }?.title ?: "Guide" else TITLES[name] ?: "Help", onBack = if (name == "welcome" && firstRun || name == "dashboard") null else pop) {
                when {
                    firstRun && name in setOf("welcome", "how", "visibility", "private") -> StitchTextAction("Skip", leave, testTag = "guide_skip")
                    firstRun && name == "setup" -> StitchTextAction("Skip all", leave, testTag = "guide_skip")
                    guided && name in setOf("account", "entry", "budget", "goal") -> StitchTextAction("Skip", next, testTag = "guide_skip")
                    name == "checklist" -> StitchTextAction("Progress", { go("progress") })
                }
            }
            pages.SaveableStateProvider(here) {
                when (name) {
                    "welcome" -> WelcomePage(go) { go("start") }
                    "how" -> HowPage(go, pop)
                    "visibility" -> VisibilityPage(go, pop)
                    "private" -> PrivateByDesignPage(go, pop)
                    "ready" -> ReadyPage(go, leave)
                    "setup" -> SetupPage(go, { guided = true; go(GUIDED.first()) }) { guided = true; go("summary") }
                    "personal" -> PersonalPage(s, viewModel::setTheme, viewModel::setHideBalances, forward, next)
                    "currency" -> CurrencyPage(forward, next)
                    "financial" -> FinancialPage(forward, next)
                    "summary" -> SummaryPage(s, forward, next) { go("personal") }
                    "local" -> LocalSetupPage(go, forward, next)
                    "offline" -> OfflinePage()
                    "start" -> StartingDataPage({ out("select") }, { out("import") }, if (guided) "Start empty" else "Done", next)
                    "account" -> FirstAccountPage { n, t, b -> viewModel.addAccount(n, t, b, next) }
                    "entry" -> FirstEntryPage(s) { i, p, c, a, n -> viewModel.addEntry(i, p, c, a, n, next) }
                    "budget" -> FirstBudgetPage(s) { c, p -> s.categories.firstOrNull { it.id == c }?.let { viewModel.addBudget(it, p, next) } }
                    "goal" -> FirstGoalPage { n, p, d -> viewModel.addGoal(n, p, d, next) }
                    "lock" -> LockIntroPage(s, access, { settingPin = true }, viewModel::setBiometric, forward, next)
                    "complete" -> CompletePage(s, if (guided) next else leave)
                    "dashboard" -> DashboardWelcomePage(leave) { guided = false; go("checklist") }
                    "checklist" -> ChecklistPage(s, go)
                    "progress" -> ProgressPage(s, go, leave)
                    "resume" -> ResumePage(s, go) { viewModel.dismissReminder(); leave() }
                    "help" -> HelpPage(go)
                    "terms" -> TermsPage(go)
                    "lesson" -> LessonPage(here.substringAfter(':'), { page -> stack = ArrayList(stack.dropLast(1) + page) }, pop)
                    "storage" -> StoragePage { out("") }
                    "privacy" -> PrivacyPage(s, go, security)
                    "privacyPrefs" -> PrivacyPreferencesPage(go, { out("diagnostics") }, s, viewModel::setHideNotificationAmounts)
                    "sensitive" -> SensitivePage(s, viewModel::setBlockScreenshots, viewModel::setHideBalances)
                    "ownership" -> OwnershipPage({ out("export") }, { out("personal") })
                    "design" -> PrivacyDesignPage({ out("export") }, { out("usage") })
                    "permissions" -> PermissionsPage(go, forward, next)
                    "messages" -> MessagesPage(access.copy(messages = access.messages && s.prefs.smsConsentGranted), { consent = true }, next)
                    "notifications" -> NotificationsPage(access, refused, blocked, { if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else appSettings() }, appSettings, next)
                    "files" -> FilesPage(access, { folder.launch(null) }, next)
                    "optional" -> OptionalAccessPage { go("access") }
                    "access" -> AccessPage(access, s, go, { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, security, appSettings)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }

    if (settingPin) SetPinDialog(hasExistingPin = s.prefs.hasAppPin, onSetPin = { pin -> if (pin != null) actions.pinChosen(); viewModel.setPin(pin) {}; settingPin = false }, onDismiss = { settingPin = false })
    if (consent) SmsConsentDialog(
        onGrantConsent = { consent = false; viewModel.setMessageConsent(true); askMessages.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)) },
        onDecline = { consent = false; viewModel.setMessageConsent(false) }
    )
}

private tailrec fun Context.findActivity(): android.app.Activity? = when (this) { is android.app.Activity -> this; is android.content.ContextWrapper -> baseContext.findActivity(); else -> null }

private fun readAccess(context: Context, backups: BackupConfig): Access {
    fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    return Access(
        notifications = AlertNotificationHelper.canNotify(context) && androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled(),
        messages = has(Manifest.permission.READ_SMS) && has(Manifest.permission.RECEIVE_SMS),
        alertsReader = androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName),
        folder = backups.folderName.takeIf { backups.folderUri != null && context.contentResolver.persistedUriPermissions.any { p -> p.uri.toString() == backups.folderUri && p.isWritePermission } },
        fingerprint = when {
            Build.VERSION.SDK_INT >= 30 -> context.getSystemService(android.hardware.biometrics.BiometricManager::class.java)?.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG) == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
            Build.VERSION.SDK_INT >= 28 -> context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
            else -> false
        }
    )
}
