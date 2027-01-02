package com.example.ui.screens.security

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.StitchGroupLabel
import com.example.ui.components.StitchSubHeader
import com.example.ui.screens.data.Lead
import com.example.ui.screens.data.MainButton
import com.example.ui.screens.data.TickRow
import com.example.ui.screens.guide.GuidePage
import com.example.ui.screens.salary.LinkRow
import com.example.ui.screens.salary.Note
import com.example.ui.screens.settings.PassphraseDialog
import com.example.ui.screens.settings.SettingsViewModel

private val TITLES = mapOf(
    "" to "Security & Backups", "lock" to "App lock preferences", "timing" to "Automatic lock", "biometric" to "Fingerprint unlock", "decoyInfo" to "Decoy PIN", "recovery" to "Authentication recovery",
    "notifications" to "Notification privacy", "drive" to "Google Drive backup", "pin" to "App PIN", "decoy" to "Decoy PIN"
)

/** App lock, privacy on screen, and the way to backups. */
@Composable
internal fun SecurityScreen(viewModel: SettingsViewModel, onBack: (() -> Unit)?, onPinChosen: () -> Unit, onOpenData: (String) -> Unit, onExportLegacy: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val p = ui.prefs
    var stack by rememberSaveable { mutableStateOf(listOf("")) }
    val go = { page: String -> stack = ArrayList(stack + page) }
    val pop = { if (stack.size > 1) stack = ArrayList(stack.dropLast(1)) }
    BackHandler(enabled = stack.size > 1, onBack = pop)
    var fingerprint by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) { fingerprint = context.canUseFingerprint(); onPauseOrDispose { } }
    var fingerprintError by remember { mutableStateOf<String?>(null) }
    var turningOff by remember { mutableStateOf(false) }
    var unblocking by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("security_screen")) {
        StitchSubHeader(title = TITLES.getValue(stack.last()), onBack = if (stack.size > 1) pop else onBack)
        when (stack.last()) {
            "" -> GuidePage("security_page") {
                item { StitchGroupLabel("App lock") }
                item { LinkRow("App lock preferences", if (!p.hasAppPin) "Off" else if (p.biometricEnabled) "PIN and fingerprint" else "PIN", "security_lock") { go("lock") } }
                if (p.hasAppPin) item { LinkRow("Decoy PIN", if (p.hasDecoyPin) "On" else "Off", "security_decoy") { go("decoyInfo") } }
                item { StitchGroupLabel("On screen", Modifier.padding(top = 20.dp)) }
                item { TickRow("Block screenshots and recents preview", "Keeps balances out of screenshots, recordings and the recent apps list", p.screenshotBlockingEnabled, "security_screenshots") { if (it) viewModel.setScreenshotBlockingEnabled(true) else unblocking = true } }
                item { LinkRow("Notification privacy", if (p.hideNotificationAmounts) "Amounts are hidden" else "Amounts are shown", "security_notifications") { go("notifications") } }
                item { StitchGroupLabel("Backups", Modifier.padding(top = 20.dp)) }
                item { LinkRow("Google Drive backup", if (p.driveBackupEnabled) "On, once a day over Wi-Fi" else "Off", "security_drive") { go("drive") } }
                item { LinkRow("Encrypted backup file (.ofbak)", "Everything, protected by your passphrase", "security_backup") { onOpenData("create") } }
                item { LinkRow("Restore a backup", ".ofbak, .pwbackup and .json files", "security_restore") { onOpenData("select") } }
                item { LinkRow("Legacy backup (.pwbackup)", "Records only, for older OpenFinance versions", "security_legacy", onExportLegacy) }
                item { LinkRow("Lost backup passphrase", "What can and can't be done", "security_passphrase") { onOpenData("recovery") } }
            }
            "lock" -> LockPreferencesPage(p, fingerprint, go, { turningOff = true }) { viewModel.setBiometricEnabled(false) }
            "timing" -> LockTimingPage(p.autoLockSeconds, viewModel::setAutoLockSeconds)
            "biometric" -> FingerprintSetupPage(fingerprintError, {
                fingerprintError = null
                val activity = context.findActivity()
                // Turned on only after a finger matched, so a sensor that doesn't work can't be enabled by accident.
                if (Build.VERSION.SDK_INT >= 28 && activity != null) activity.askFingerprint("Turn on fingerprint unlock") { why -> if (why == null) { viewModel.setBiometricEnabled(true); pop() } else fingerprintError = why }
                else fingerprintError = "Fingerprint unlock needs Android 9 or newer."
            }, pop)
            "pin" -> PinSetupPage("PIN", "So you can always unlock OpenFinance, even without your fingerprint.") { onPinChosen(); viewModel.setAppPin(it); pop() }
            "decoyInfo" -> DecoyPage(p, { go("decoy") }) { viewModel.setDecoyPin(null) }
            "decoy" -> PinSetupPage("decoy PIN", "It has to differ from your app PIN.") { viewModel.setDecoyPin(it); pop() }
            "recovery" -> PinRecoveryPage(p.biometricEnabled, null, { onOpenData("reset") }) { onOpenData("recovery") }
            "notifications" -> NotificationPrivacyPage(p.hideNotificationAmounts, viewModel::setHideNotificationAmounts)
            "drive" -> DrivePage(viewModel)
        }
    }

    if (turningOff) ConfirmDestructiveDialog("Turn off the app lock?", "Anyone with this unlocked phone can then open OpenFinance." + if (p.hasDecoyPin) " Your decoy PIN is removed too." else "", confirmLabel = "Turn off", onConfirm = { turningOff = false; viewModel.setAppPin(null) }, onDismiss = { turningOff = false })
    if (unblocking) ConfirmDestructiveDialog(
        "Turn off screenshot protection?", "Screenshots, recordings and the recent apps list will be able to show your balances, bills and transactions. Anyone using this unlocked phone, or an app with screen access, could capture them. The app lock stays as it is.",
        confirmLabel = "Turn off", onConfirm = { unblocking = false; viewModel.setScreenshotBlockingEnabled(false) }, onDismiss = { unblocking = false }
    )
}

@Composable
private fun DrivePage(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val p = ui.prefs
    // "backup" | "restore". Saved, because Android may rebuild this page while Google's permission page is open.
    var pendingDrive by rememberSaveable { mutableStateOf<String?>(null) }
    var showDrivePassphrasePrompt by remember { mutableStateOf<Boolean?>(null) } // true=backup, false=update only
    val pendingDriveRestoreEnvelope by viewModel.pendingDriveRestoreEnvelope.collectAsStateWithLifecycle()
    val unlockProblem by viewModel.driveUnlockProblem.collectAsStateWithLifecycle()
    val unlocking by viewModel.driveUnlocking.collectAsStateWithLifecycle()
    val driveResult = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val token = if (res.resultCode == android.app.Activity.RESULT_OK) runCatching {
            com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(res.data).accessToken
        }.getOrNull() else null
        val action = pendingDrive
        pendingDrive = null
        when (action) {
            "restore" -> viewModel.restoreFromDrive(token)
            "backup" -> viewModel.backupToDrive(token)
            // A backup replaces the one in Drive, so it never runs on a guess.
            else -> viewModel.showStatusMessage("Google Drive was interrupted. Please try again.")
        }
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
    GuidePage("drive_page") {
        item {
            Lead(if (p.lastDriveBackup.isBlank()) "No Drive backup yet" else "Last backup", if (p.lastDriveBackup.isBlank()) "Keep an encrypted copy in your own Drive" else "${p.lastDriveBackup.take(16).replace('T', ' ')} UTC", "Encrypted on this phone first, then stored in a hidden Drive folder. Holds your records, not payslip files or receipts.") {
                MainButton("Back up now", "drive_now") { startDriveBackup() }
            }
        }
        item { TickRow("Back up once a day", "Over Wi-Fi", p.driveBackupEnabled, "drive_daily") { if (it) startDriveBackup() else viewModel.setDriveBackupEnabled(false) } }
        item { LinkRow("Backup passphrase", if (p.hasDriveBackupPassphrase) "Saved on this phone. Tap to change" else "Choose one before the first backup", "drive_passphrase") { showDrivePassphrasePrompt = false } }
        item { LinkRow("Restore from Google Drive", "Merges the Drive backup with the data on this phone", "drive_restore") { withDrive("restore") } }
        item { Note("You need this passphrase on a new phone. OpenFinance can't recover it.", Modifier.padding(top = 12.dp)) }
    }
    showDrivePassphrasePrompt?.let { backupImmediately ->
        PassphraseDialog(
            title = if (backupImmediately) "Encrypt Drive backup" else "Backup passphrase",
            warningText = "Encrypts your Drive backups before upload, and automatic backups on this phone. You need it to restore on a new phone. OpenFinance can't recover it.",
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
            title = "Unlock Drive backup",
            warningText = "Enter the passphrase this Drive backup was made with. Its records are merged with the ones on this phone.",
            confirmLabel = "Unlock and merge",
            problem = unlockProblem,
            busy = unlocking,
            onConfirm = { passphrase -> viewModel.unlockAndRestoreDriveBackup(passphrase) },
            onDismiss = { viewModel.dismissPendingDriveRestore() }
        )
    }
}
