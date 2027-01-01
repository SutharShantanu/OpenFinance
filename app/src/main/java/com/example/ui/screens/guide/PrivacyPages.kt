package com.example.ui.screens.guide

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchGroupLabel
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchTag
import com.example.ui.screens.data.Lead
import com.example.ui.screens.data.MainButton
import com.example.ui.screens.data.QuietButton
import com.example.ui.screens.data.TickRow
import com.example.ui.screens.data.good
import com.example.ui.screens.salary.LinkRow
import com.example.ui.screens.salary.Note

/** What Android allows right now. Read again each time the page comes back into view. */
data class Access(
    val notifications: Boolean = false, val messages: Boolean = false, val alertsReader: Boolean = false, val folder: String? = null, val fingerprint: Boolean = false
)

@Composable
internal fun StoragePage(onBackup: () -> Unit) = GuidePage("guide_storage") {
    item { Opening("Where your records live", null, "Accounts, entries and payslips are in OpenFinance's private app storage. Other apps can't read it."); StitchHairline() }
    item { FactRow("Private app storage", "The database is encrypted with a key kept by this phone. Uninstalling OpenFinance deletes it.", icon = Icons.Outlined.Lock) }
    item { FactRow("Payslip PDFs and Drive payslip list", "Plain files in the same private storage, without encryption of their own. The list holds file names, months, and net, gross and PF amounts of payslips found in Google Drive. Your phone's screen lock protects them. Payslips you imported are encrypted inside an .ofbak backup. Receipts are encrypted in both places.", icon = Icons.Outlined.Description) }
    item { FactRow("Separate .ofbak backups", "An encrypted backup is its own file in a folder you choose, so it survives an uninstall and opens on a new phone with your passphrase.", icon = Icons.Outlined.CloudUpload) }
    item { QuietButton("Open Backup & data", "storage_backup", onBackup) }
}

@Composable
internal fun PrivacyPage(s: GuideState, go: (String) -> Unit, onSecurity: () -> Unit) = GuidePage("guide_privacy") {
    item { Lead("Local-first · No telemetry", note = "Your records stay on this phone. App lock, screen protection and Android permissions are separate, and you set each one here.") }
    item { StitchGroupLabel("Controls and permissions", Modifier.padding(top = 20.dp)) }
    item { LinkRow("App lock & biometrics", if (s.prefs.hasAppPin) lockLabel(s) else "Off", "privacy_lock", onSecurity) }
    item { LinkRow("Privacy preferences", "Screenshots, hidden balances and notifications", "privacy_prefs") { go("privacyPrefs") } }
    item { LinkRow("Permissions manager", "What Android allows OpenFinance to do", "privacy_permissions") { go("access") } }
    item { LinkRow("Data ownership", "Your copy, your exports", "privacy_ownership") { go("ownership") } }
    item { LinkRow("Privacy by architecture", "What leaves the phone, and when", "privacy_design") { go("design") } }
}

@Composable
internal fun PrivacyPreferencesPage(go: (String) -> Unit, onDiagnostics: () -> Unit, s: GuideState) = GuidePage("guide_privacy_prefs") {
    item { StitchGroupLabel("In OpenFinance") }
    item { LinkRow("Sensitive content protection", "Screenshots, recents and hidden balances", "prefs_sensitive") { go("sensitive") } }
    item { LinkRow("Notification privacy", if (s.prefs.hideNotificationAmounts) "Amounts are hidden" else "Amounts are shown", "prefs_notifications") { go("notifyPrivacy") } }
    item { LinkRow("Data collection & diagnostics", "Nothing is collected. See what is stored", "prefs_diagnostics", onDiagnostics) }
}

@Composable
internal fun SensitivePage(s: GuideState, onBlock: (Boolean) -> Unit, onHide: (Boolean) -> Unit) = GuidePage("guide_sensitive") {
    item { StitchHairline() }
    item { TickRow("Block screenshots and recents preview", "Keeps balances out of screenshots, recordings and the recent apps list", s.prefs.screenshotBlockingEnabled, "sensitive_block", onChange = onBlock) }
    item { TickRow("Hide balances", "Shows dots instead of amounts until you tap the eye on Home", s.prefs.hideBalances, "sensitive_hide", onChange = onHide) }
    item { Aside("Clipboard", "OpenFinance never reads the clipboard in the background. Text gets in only when you paste it yourself.") }
}

@Composable
internal fun OwnershipPage(onExport: () -> Unit, onManage: () -> Unit) = GuidePage("guide_ownership") {
    item { Opening("YOUR MONEY. YOUR DEVICE. YOUR CONTROL.", "You hold your own ledger", "OpenFinance has no servers and no lock-in. Take your records out in open formats, or make a backup, at any time.") }
    item { MainButton("Export as CSV, JSON or PDF", "ownership_export", onClick = onExport); QuietButton("Manage or delete my data", "ownership_manage", onManage) }
}

@Composable
internal fun PrivacyDesignPage(onExport: () -> Unit, onUsage: () -> Unit) = GuidePage("guide_design") {
    item { Opening("YOUR MONEY. YOUR DEVICE. YOUR CONTROL.", "Local-first by design", "Accounts, entries, payslips and EPF records stay on your phone. There are no ads, trackers or OpenFinance servers.") }
    item { StitchGroupLabel("Backups and readable exports") }
    item { FactRow("Encrypted .ofbak backups", "Protected by your passphrase, for a new phone or a full restore.", "Encrypted") }
    item { FactRow("CSV, JSON and PDF exports", "Readable by anyone who has the file. Handle with care.", "Not encrypted", MaterialTheme.colorScheme.error) }
    item { StitchGroupLabel("Leaves the phone only if you turn it on", Modifier.padding(top = 20.dp)) }
    item { FactRow("Google Drive backup", "Encrypted here first, then stored in your own Drive.", "Optional", MaterialTheme.colorScheme.onSurfaceVariant) }
    item { FactRow("AI assistant", "Your question and the data you allow go to the provider whose key you add.", "Optional", MaterialTheme.colorScheme.onSurfaceVariant) }
    item { FactRow("Gmail, Drive payslips and connected apps", "Read into this phone after you sign in.", "Optional", MaterialTheme.colorScheme.onSurfaceVariant) }
    item { Aside("Folder access", "Files are read and written only where you point Android's file picker. OpenFinance can't browse the rest of your storage.") }
    item { QuietButton("Review export options", "design_export", onExport); QuietButton("Storage & data usage", "design_usage", onUsage) }
}

// Permissions

@Composable
internal fun PermissionsPage(go: (String) -> Unit, next: String, onNext: () -> Unit) = GuidePage("guide_permissions", { MainButton(next, "guide_next", onClick = onNext) }) {
    item { Opening("Asked only when needed", null, "OpenFinance works with no Android permissions at all. Each one below is optional and explained first."); StitchHairline() }
    if (BuildConfig.DIRECT) item { LinkRow("Bank messages", "Optional · Fills in entries and balances from SMS", "perm_messages") { go("messages") } }
    item { LinkRow("Notifications", "Optional · Bills, EMIs, budgets and backups", "perm_notifications") { go("notifications") } }
    item { LinkRow("Files and folders", "Optional · Backups, statements and payslips", "perm_files") { go("files") } }
    item { LinkRow("Fingerprint and other access", "Optional · Only for what you turn on", "perm_optional") { go("optional") } }
    item { LinkRow("Current permission status", "Check or withdraw at any time", "perm_status") { go("access") } }
}

@Composable
internal fun MessagesPage(a: Access, onAllow: () -> Unit, onSkip: () -> Unit) = GuidePage("guide_messages", {
    if (a.messages) MainButton("Continue", "guide_next", onClick = onSkip) else { MainButton("Review and allow", "messages_allow", onClick = onAllow); QuietButton("Skip for now", "guide_next", onSkip) }
}) {
    item { Opening("Optional Android permission", "Let bank messages fill in your ledger", "If you allow it, OpenFinance reads messages from banks and lenders on this phone and turns them into entries. One-time codes and personal messages are ignored, and no message is sent anywhere.") }
    item { Aside(if (a.messages) "Allowed" else "Without it", if (a.messages) "You can withdraw this in Android's settings at any time. Your entries stay." else "Everything still works. Add entries yourself or import statements.") }
}

@Composable
internal fun NotificationsPage(a: Access, refused: Boolean, blocked: Boolean, onAllow: () -> Unit, onSettings: () -> Unit, onSkip: () -> Unit) = GuidePage("guide_notifications", {
    when {
        a.notifications -> MainButton("Continue", "guide_next", onClick = onSkip)
        blocked -> { MainButton("Open Android settings", "notifications_settings", onClick = onSettings); QuietButton("Skip for now", "guide_next", onSkip) }
        else -> { MainButton("Allow local reminders", "notifications_allow", onClick = onAllow); QuietButton("Skip for now", "guide_next", onSkip) }
    }
}) {
    item { Opening("Optional Android permission", "Stay ahead of due dates without noise", "Reminders cover card bills, EMIs, budgets and backups. They are made on this phone, and there are never marketing messages.") }
    if (refused && !a.notifications) item { Note("Notifications are not allowed. Your reminders still show inside OpenFinance.", Modifier.testTag("notifications_denied"), MaterialTheme.colorScheme.error) }
    item { Aside(if (a.notifications) "Allowed" else "Private on the lock screen", "You can hide rupee amounts in notifications under Privacy preferences, and choose each reminder in Settings.") }
}

@Composable
internal fun FilesPage(a: Access, onChoose: () -> Unit, onSkip: () -> Unit) = GuidePage("guide_files", {
    MainButton(if (a.folder == null) "Choose a backup folder" else "Choose another folder", "files_choose", onClick = onChoose); QuietButton(if (a.folder == null) "Skip for now" else "Continue", "guide_next", onSkip)
}) {
    item { Opening("Android's file picker", "Only the files and folders you pick", "OpenFinance never asks for access to all your files. When you import a statement or choose a backup folder, Android opens just that one to it.") }
    item { Aside(if (a.folder == null) "Used for" else "Backup folder: ${a.folder}", "Writing backups, saving CSV, JSON and PDF files, and reading statements and payslips.") }
}

@Composable
internal fun OptionalAccessPage(onStatus: () -> Unit) = GuidePage("guide_optional") {
    item { Opening("What OpenFinance never asks for", null, if (!BuildConfig.DIRECT) "Messages, contacts, location, microphone and call history are never requested. The rest belongs to a feature you turn on." else "Contacts, location, microphone and call history are never requested. The rest belongs to a feature you turn on."); StitchHairline() }
    item { FactRow("Fingerprint", "Unlocks the app next to your PIN.", "Optional", MaterialTheme.colorScheme.onSurfaceVariant) }
    item { FactRow("Photos and documents", "Android's own picker or camera, when you attach a receipt or payslip.", "On demand", MaterialTheme.colorScheme.onSurfaceVariant) }
    item { FactRow("Payment-app notifications", "Reads payment alerts and bank replies, if you turn it on in Android's settings.", "Optional", MaterialTheme.colorScheme.onSurfaceVariant) }
    if (BuildConfig.DIRECT) item { FactRow("Sending an SMS", "Only when you tap to ask your bank for a balance by message.", "On demand", MaterialTheme.colorScheme.onSurfaceVariant) }
    if (BuildConfig.DIRECT) item { FactRow("Installing updates", "Only when you install a new version from inside the app.", "On demand", MaterialTheme.colorScheme.onSurfaceVariant) }
    item { QuietButton("Review permission status", "optional_status", onStatus) }
}

@Composable
internal fun AccessPage(a: Access, s: GuideState, go: (String) -> Unit, onListener: () -> Unit, onSecurity: () -> Unit, onSettings: () -> Unit) = GuidePage("guide_access") {
    item { Opening("Permissions on this phone", null, "Android enforces these. You can withdraw any of them in its settings."); StitchHairline() }
    @Composable fun row(title: String, detail: String, on: Boolean, onWord: String, offWord: String, tag: String, open: () -> Unit) = StitchListRow(title, supporting = detail, onClick = open, showBottomDivider = true, modifier = Modifier.testTag(tag),
        trailing = { StitchTag(if (on) onWord else offWord, if (on) good() else MaterialTheme.colorScheme.onSurfaceVariant); StitchChevron() })
    // Android's permission alone reads nothing: the in-app consent has to be there too.
    if (BuildConfig.DIRECT) item { row("Bank messages", "Entries and balances from SMS", a.messages && s.prefs.smsConsentGranted, "Allowed", if (a.messages) "Paused" else "Not allowed", "access_messages") { go("messages") } }
    item { row("Notifications", "Due dates, budgets and backups", a.notifications, "Allowed", "Not allowed", "access_notifications") { go("notifications") } }
    item { row("Payment-app notifications", "Payment alerts and bank replies", a.alertsReader, "Allowed", "Not allowed", "access_listener", onListener) }
    item { row("Backup folder", a.folder ?: "No folder chosen", a.folder != null, "Allowed", "Not set", "access_folder") { go("files") } }
    item { row("Fingerprint", if (a.fingerprint) "Unlock next to your PIN" else "None enrolled on this phone", s.prefs.biometricEnabled && s.prefs.hasAppPin, "On", "Off", "access_fingerprint", onSecurity) }
    item { QuietButton("Open Android settings", "access_settings", onSettings) }
}

@Composable
internal fun LockIntroPage(s: GuideState, a: Access, onSetPin: () -> Unit, onBiometric: (Boolean) -> Unit, next: String, onNext: () -> Unit) = GuidePage("guide_lock", {
    if (s.prefs.hasAppPin) MainButton(next, "guide_next", onClick = onNext) else { MainButton("Set up app PIN", "lock_set", onClick = onSetPin); QuietButton("Skip for now", "guide_next", onNext) }
}) {
    item { Opening("Optional app lock", "Protect OpenFinance when your phone is unlocked", "Add a PIN, and your fingerprint if you like, so balances and payslips stay private when you hand your phone to someone.") }
    if (s.prefs.hasAppPin) {
        item { StitchHairline(); FactRow("App lock PIN", "Asked each time OpenFinance opens", "On") }
        if (a.fingerprint) item { TickRow("Unlock with fingerprint", "Your PIN still works", s.prefs.biometricEnabled, "lock_fingerprint", onChange = onBiometric) }
    }
    item { Aside("Not your backup passphrase", "The lock guards the app on this phone. Backup files have their own passphrase, and OpenFinance can reset neither.") }
}
